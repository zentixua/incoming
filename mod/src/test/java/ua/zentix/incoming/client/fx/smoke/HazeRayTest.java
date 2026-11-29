package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Closed-form smooth haze ({@link HazeRay}), measurements (a) and E7 of the review brief:
 * (a) optical depth of one Gaussian along a ray against a fine quadrature of the density itself, in double and in a float32
 * mirror of the shader ({@code hazeSetup}); pass ≤ 1 %.
 * E7: the order approximation (each clump's light through the share of every other one in front, Φ of their depth
 * distributions) against an exact front-to-back march of the same clumps with the same light per clump, on a synthetic
 * set (soot plume over dust haze and thin ground-dust layers, 20 views); pass ΔE2000 &lt; 3 on 99 % of pixels.
 */
class HazeRayTest {
    /** Quadrature of k·e^(−q²/2) along the ray over [t0, t1] (Simpson, 2·10⁵ panels over the clump's ±10 s). */
    static double reference(float[] c, double ox, double oy, double oz, double dx, double dy, double dz, double t0, double t1) {
        double[] p = new double[4];
        HazeRay.along(c, 0, ox, oy, oz, dx, dy, dz, t0, t1, p);
        double a = Math.max(t0, p[1] - 10 * p[2]), b = Math.min(t1, p[1] + 10 * p[2]);
        if (b <= a) return 0;
        int n = 200_000;
        double h = (b - a) / n, sum = 0;
        for (int i = 0; i <= n; i++) {
            double t = a + i * h, x = ox + dx * t - c[0], y = oy + dy * t - c[1], z = oz + dz * t - c[2];
            double e = c[5] * Math.exp(-0.5 * ((x * x + z * z) / (c[3] * (double) c[3]) + y * y / (c[4] * (double) c[4])));
            sum += e * (i == 0 || i == n ? 1 : i % 2 == 1 ? 4 : 2);
        }
        return sum * h / 3;
    }

    /** float32 mirror of {@code hazeSetup}'s depth (same operations, the shader's erf). */
    static float shaderTau(float[] c, float dx, float dy, float dz, float near, float scene) {
        float ih = 1f / c[3], iv = 1f / c[4];
        float ux = dx * ih, uy = dy * iv, uz = dz * ih, vx = c[0] * ih, vy = c[1] * iv, vz = c[2] * ih;
        float a = ux * ux + uy * uy + uz * uz, mean = (ux * vx + uy * vy + uz * vz) / a, k = (float) Math.sqrt(0.5f * a);
        float fx = vx - ux * mean, fy = vy - uy * mean, fz = vz - uz * mean;
        float amp = c[5] * (float) Math.exp(-0.5f * (fx * fx + fy * fy + fz * fz)) * (float) Math.sqrt(3.14159265f / (2f * a));
        return amp * Math.max(erf(k * (scene - mean)) - erf(k * (near - mean)), 0f);
    }

    static float erf(float x) {
        float ax = Math.abs(x), t = 1f / (1f + 0.3275911f * ax);
        float y = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t
                * (float) Math.exp(-ax * ax);
        return Math.signum(x) * y;
    }

    @Test
    void depthMatchesAFineMarch() throws IOException {
        Random r = new Random(7);
        double worstD = 0, worstF = 0;
        String worstCase = "";
        int cases = 0;
        for (int i = 0; i < 3000; i++) {
            // σh 0.3–400 m, σv 0.3–80 m (flat ground layers to old haze), 10–3000 m away, rays through, beside, grazing,
            // from inside, and cut by the world behind the pixel
            double sh = Math.exp(Math.log(0.3) + r.nextDouble() * Math.log(400 / 0.3));
            double sv = Math.min(sh, Math.exp(Math.log(0.3) + r.nextDouble() * Math.log(80 / 0.3)));
            double d = Math.exp(Math.log(10) + r.nextDouble() * Math.log(300));
            double az = r.nextDouble() * 2 * Math.PI, el = (r.nextDouble() - 0.5) * (r.nextInt(3) == 0 ? 0.01 : 0.6);
            float[] c = {(float) (d * Math.cos(el) * Math.cos(az)), (float) (d * Math.sin(el)), (float) (d * Math.cos(el) * Math.sin(az)),
                    (float) sh, (float) sv, (float) Math.exp(-6 + r.nextDouble() * 8)};
            // ray aimed at the centre, offset across by up to 2.5 σ on each axis
            double tx = c[0] + (r.nextDouble() - 0.5) * 5 * sh, ty = c[1] + (r.nextDouble() - 0.5) * 5 * sv, tz = c[2] + (r.nextDouble() - 0.5) * 5 * sh;
            double l = Math.sqrt(tx * tx + ty * ty + tz * tz);
            double dx = tx / l, dy = ty / l, dz = tz / l;
            double scene = r.nextInt(4) == 0 ? d * (0.8 + 0.4 * r.nextDouble()) : 1e6;
            double ref = reference(c, 0, 0, 0, dx, dy, dz, 0, scene);
            if (ref < 1e-4) continue;
            double[] p = new double[4];
            HazeRay.along(c, 0, 0, 0, 0, dx, dy, dz, 0, scene, p);
            double ed = Math.abs(p[0] / ref - 1);
            double ef = Math.abs(shaderTau(c, (float) dx, (float) dy, (float) dz, 0f, (float) scene) / ref - 1);
            cases++;
            if (ef > worstF) {
                worstF = ef;
                worstCase = String.format(Locale.ROOT, "sh %.2f sv %.2f d %.0f el %.4f scene %.0f tau %.4g", sh, sv, d, el, scene, ref);
            }
            worstD = Math.max(worstD, ed);
        }
        String out = String.format(Locale.ROOT, "(a) closed-form tau vs fine march: %d rays (tau >= 1e-4), max relative error double %.2e, "
                + "float32 shader mirror %.2e (worst: %s)%n", cases, worstD, worstF, worstCase);
        report("haze-tau.txt", out);
        assertTrue(worstD <= 0.01 && worstF <= 0.01, out);
    }

    /** sRGB screen value → CIELAB (D65). */
    static double[] lab(double r, double g, double b) {
        double[] lin = {dec(r), dec(g), dec(b)};
        double x = 0.4124 * lin[0] + 0.3576 * lin[1] + 0.1805 * lin[2];
        double y = 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2];
        double z = 0.0193 * lin[0] + 0.1192 * lin[1] + 0.9505 * lin[2];
        double fx = f(x / 0.95047), fy = f(y), fz = f(z / 1.08883);
        return new double[] {116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)};
    }

    static double dec(double v) {
        v = Math.max(0, Math.min(1, v));
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    static double f(double t) {
        return t > 216.0 / 24389 ? Math.cbrt(t) : (24389.0 / 27 * t + 16) / 116;
    }

    /** CIEDE2000 (Sharma, Wu, Dalal 2005). */
    static double de2000(double[] a, double[] b) {
        double l1 = a[0], a1 = a[1], b1 = a[2], l2 = b[0], a2 = b[1], b2 = b[2];
        double c1 = Math.hypot(a1, b1), c2 = Math.hypot(a2, b2), cm = (c1 + c2) / 2;
        double g = 0.5 * (1 - Math.sqrt(Math.pow(cm, 7) / (Math.pow(cm, 7) + Math.pow(25, 7))));
        double ap1 = (1 + g) * a1, ap2 = (1 + g) * a2;
        double cp1 = Math.hypot(ap1, b1), cp2 = Math.hypot(ap2, b2);
        double hp1 = cp1 == 0 ? 0 : Math.toDegrees(Math.atan2(b1, ap1)), hp2 = cp2 == 0 ? 0 : Math.toDegrees(Math.atan2(b2, ap2));
        if (hp1 < 0) hp1 += 360;
        if (hp2 < 0) hp2 += 360;
        double dl = l2 - l1, dc = cp2 - cp1, dh;
        if (cp1 * cp2 == 0) dh = 0;
        else if (Math.abs(hp2 - hp1) <= 180) dh = hp2 - hp1;
        else dh = hp2 - hp1 > 180 ? hp2 - hp1 - 360 : hp2 - hp1 + 360;
        double dH = 2 * Math.sqrt(cp1 * cp2) * Math.sin(Math.toRadians(dh / 2));
        double lm = (l1 + l2) / 2, cpm = (cp1 + cp2) / 2, hm;
        if (cp1 * cp2 == 0) hm = hp1 + hp2;
        else if (Math.abs(hp1 - hp2) <= 180) hm = (hp1 + hp2) / 2;
        else hm = hp1 + hp2 < 360 ? (hp1 + hp2 + 360) / 2 : (hp1 + hp2 - 360) / 2;
        double t = 1 - 0.17 * Math.cos(Math.toRadians(hm - 30)) + 0.24 * Math.cos(Math.toRadians(2 * hm)) + 0.32 * Math.cos(Math.toRadians(3 * hm + 6))
                - 0.20 * Math.cos(Math.toRadians(4 * hm - 63));
        double dTheta = 30 * Math.exp(-Math.pow((hm - 275) / 25, 2));
        double rc = 2 * Math.sqrt(Math.pow(cpm, 7) / (Math.pow(cpm, 7) + Math.pow(25, 7)));
        double sl = 1 + 0.015 * Math.pow(lm - 50, 2) / Math.sqrt(20 + Math.pow(lm - 50, 2)), sc = 1 + 0.045 * cpm, sh = 1 + 0.015 * cpm * t;
        double rt = -Math.sin(Math.toRadians(2 * dTheta)) * rc;
        return Math.sqrt(Math.pow(dl / sl, 2) + Math.pow(dc / sc, 2) + Math.pow(dH / sh, 2) + rt * (dc / sc) * (dH / sh));
    }

    @Test
    void de2000MatchesSharmaTable() {
        // Sharma et al. 2005, table 1, pairs 1 and 17
        assertTrue(Math.abs(de2000(new double[] {50, 2.6772, -79.7751}, new double[] {50, 0, -82.7485}) - 2.0425) < 1e-3);
        assertTrue(Math.abs(de2000(new double[] {50, 2.5, 0}, new double[] {73, 25, -18}) - 27.1492) < 1e-3);
    }

    /** Synthetic set: dust haze, thin ground-dust layers and a soot plume through them (one source: its own light depths). */
    static HazeFrame.Snapshot scene(Random r) {
        HazeFrame.Collect in = new HazeFrame.Collect();
        float dr = SmokeGrid.dustAlbedo(0.70f), dg = SmokeGrid.dustAlbedo(0.62f), db = SmokeGrid.dustAlbedo(0.50f);
        double dk = SmokeGrid.dustK(dr, dg, db);
        for (int i = 0; i < 24; i++) {
            double sh = 60 + 140 * r.nextDouble(), sv = 15 + 35 * r.nextDouble(), tau = 0.1 + 0.5 * r.nextDouble();
            double mass = tau * 2 * Math.PI * sh * sv / dk;
            in.segment(r.nextDouble() * 600 - 300, sv + 10 * r.nextDouble(), r.nextDouble() * 600 - 300, 0, 0, 0, sh, sv, 0, mass, 0, dr, dg, db, 288, 0);
        }
        for (int i = 0; i < 10; i++) {
            double sh = 20 + 70 * r.nextDouble(), sv = 0.5 + 2.5 * r.nextDouble(), tau = 0.5 + 3 * r.nextDouble();
            double mass = tau * 2 * Math.PI * sh * sv / dk;
            in.segment(r.nextDouble() * 400 - 200, sv, r.nextDouble() * 400 - 200, 0, 0, 0, sh, sv, 0, mass, 0, dr, dg, db, 288, 0);
        }
        for (int i = 0; i < 12; i++) {
            double f = i / 11.0, s = 6 + 34 * f, tau = 1 + 2 * r.nextDouble();
            double soot = tau * 2 * Math.PI * s * s / SmokeGrid.SOOT_K;
            in.segment(80 * f, 5 + 295 * f, 40 * f, 0, 0, 0, s, s, soot, 0, 0, dr, dg, db, 288, 0);
        }
        HazeFrame.Snapshot snap = new HazeFrame.Snapshot();
        double el = Math.toRadians(40), az = Math.toRadians(120);
        // no merge here: the order error is the closed form's, not the merge's (the merge keeps moments; tested apart)
        System.arraycopy(in.c, 0, snap.c = new double[in.c.length], 0, in.n * HazeFrame.F);
        snap.n = in.n;
        HazeFrame.lightDepths(snap.c, snap.n, Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
        return snap;
    }

    static final double[] SUN = {0.80, 0.76, 0.68}, SKY = {0.18, 0.22, 0.30}, SKY_BG = {0.35, 0.45, 0.65}, GROUND_BG = {0.12, 0.11, 0.09};

    /** Exact-order march of the same clumps with the same per-clump light: only the order differs from {@link HazeRay#shade}. */
    static void march(float[] c, float[] j, int n, double ox, double oy, double oz, double dx, double dy, double dz, double scene, double[] out) {
        double[] p = new double[4];
        List<double[]> spans = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            HazeRay.along(c, k * HazeRay.STRIDE, ox, oy, oz, dx, dy, dz, 0, scene, p);
            if (p[0] < 1e-7) continue;
            double a = Math.max(0, p[1] - 7 * p[2]), b = Math.min(scene, p[1] + 7 * p[2]);
            if (b > a) spans.add(new double[] {a, b, p[2]});
        }
        spans.sort((u, v) -> Double.compare(u[0], v[0]));
        double tr = 1, lr = 0, lg = 0, lb = 0, t = 0;
        // walk the union of spans, step a twelfth of the finest spread covering the point
        double[] cuts = spans.stream().flatMapToDouble(s -> Arrays.stream(new double[] {s[0], s[1]})).sorted().toArray();
        for (int q = 0; q + 1 < cuts.length; q++) {
            double a = cuts[q], b = cuts[q + 1], fine = Double.MAX_VALUE;
            for (double[] s : spans) if (s[0] < b && s[1] > a) fine = Math.min(fine, s[2]);
            if (fine == Double.MAX_VALUE || b <= a) continue;
            int steps = (int) Math.min(20000, Math.ceil((b - a) / (fine / 12)));
            double ds = (b - a) / steps;
            for (int i = 0; i < steps; i++) {
                t = a + (i + 0.5) * ds;
                double x = ox + dx * t, y = oy + dy * t, z = oz + dz * t, sig = 0, jr = 0, jg = 0, jb = 0;
                for (int k = 0; k < n; k++) {
                    int at = k * HazeRay.STRIDE;
                    double qx = (x - c[at]) / c[at + 3], qy = (y - c[at + 1]) / c[at + 4], qz = (z - c[at + 2]) / c[at + 3];
                    double e2 = qx * qx + qy * qy + qz * qz;
                    if (e2 > 100) continue;
                    double e = c[at + 5] * Math.exp(-0.5 * e2);
                    sig += e;
                    jr += e * j[k * 3];
                    jg += e * j[k * 3 + 1];
                    jb += e * j[k * 3 + 2];
                }
                if (sig <= 0) continue;
                double step = Math.exp(-sig * ds), w = tr * (1 - step) / sig;
                lr += w * jr;
                lg += w * jg;
                lb += w * jb;
                tr *= step;
            }
        }
        out[0] = lr;
        out[1] = lg;
        out[2] = lb;
        out[3] = tr;
    }

    @Test
    void orderErrorOfTheClosedFormIsBelowVisibility() throws IOException {
        String sweep = System.getenv("HAZE_EDGES");
        if (sweep != null) {
            StringBuilder all = new StringBuilder();
            double kept = HazeRay.EDGE;
            for (String e : sweep.split(",")) {
                HazeRay.EDGE = Double.parseDouble(e);
                for (long seed : new long[] {11, 12}) {
                    all.append("EDGE ").append(e).append(" set ").append(seed).append(": ").append(orderError(seed).lines().findFirst().orElse("")).append('\n');
                }
            }
            HazeRay.EDGE = kept;
            report("haze-e7-edges.txt", all.toString());
        }
        // the chosen edge on the set it was chosen on (11) and on an independent one (12)
        String out = "set 11: " + orderError(11) + "set 12: " + orderError(12);
        report("haze-e7.txt", out);
        assertTrue(!out.contains("FAIL"), out);
    }

    String orderError(long seed) {
        Random r = new Random(seed);
        HazeFrame.Snapshot s = scene(r);
        int n = s.n;
        double el = Math.toRadians(40), az = Math.toRadians(120);
        double[] sun = {Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az)};
        int w = 96, h = 60, views = 20;
        List<Double> errors = new ArrayList<>();
        StringBuilder per = new StringBuilder();
        for (int v = 0; v < views; v++) {
            // eye 150–2000 m from the plume, 2–300 m up (some inside the haze), looking at the plume's middle
            double dist = 150 * Math.pow(2000 / 150.0, v / (views - 1.0)), ang = v * 2.39996, height = v % 4 == 0 ? 2 : v % 4 == 1 ? 12 : v % 4 == 2 ? 60 : 300;
            double ex = dist * Math.cos(ang), ey = height, ez = dist * Math.sin(ang);
            double fx = 40 - ex, fy = 120 - ey, fz = 20 - ez, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
            fx /= fl;
            fy /= fl;
            fz /= fl;
            double rx = -fz, rz = fx, rl = Math.hypot(rx, rz);
            rx /= rl;
            rz /= rl;
            double ux = -fy * rz, uy = fz * rx - fx * rz, uz = fy * rx;
            float[] c = new float[n * HazeRay.STRIDE];
            float[] j = new float[n * 3];
            int[] list = new int[n];
            for (int k = 0; k < n; k++) {
                int at = k * HazeFrame.F;
                double sh = Math.sqrt(s.c[at + 3]), sv = Math.sqrt(s.c[at + 4]), m = s.c[at + 5];
                c[k * 6] = (float) (s.c[at] - ex);
                c[k * 6 + 1] = (float) (s.c[at + 1] - ey);
                c[k * 6 + 2] = (float) (s.c[at + 2] - ez);
                c[k * 6 + 3] = (float) sh;
                c[k * 6 + 4] = (float) sv;
                c[k * 6 + 5] = (float) (m / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv));
                list[k] = k;
            }
            double tanY = Math.tan(Math.toRadians(35)), tanX = tanY * w / h;
            double[] a = new double[4], b = new double[4], lit = new double[3];
            int over3 = 0;
            double worst = 0;
            for (int py = 0; py < h; py++) {
                for (int px = 0; px < w; px++) {
                    double sx = ((px + 0.5) / w * 2 - 1) * tanX, sy = (1 - (py + 0.5) / h * 2) * tanY;
                    double dx = fx + sx * rx + sy * ux, dy = fy + sy * uy, dz = fz + sx * rz + sy * uz, dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= dl;
                    dy /= dl;
                    dz /= dl;
                    double scene = dy < -1e-4 ? ey / -dy : 1e5;
                    double[] d = {dx, dy, dz};
                    for (int k = 0; k < n; k++) {
                        int at = k * HazeFrame.F;
                        double m = s.c[at + 5];
                        double[] alb = {s.c[at + 6] / m, s.c[at + 7] / m, s.c[at + 8] / m};
                        HazeRay.lit(alb, s.c[at + 9] / m, s.c[at + 10] / m, s.c[at + 11] / m, s.c[at + 12] / m, s.c[at + 13] / m, d, sun, true, SUN, SKY, lit);
                        for (int q = 0; q < 3; q++) j[k * 3 + q] = (float) (alb[q] * lit[q]);
                    }
                    HazeRay.shade(c, j, list, n, 0, 0, 0, dx, dy, dz, 0, scene, a);
                    march(c, j, n, 0, 0, 0, dx, dy, dz, scene, b);
                    double[] bg = dy < 0 ? GROUND_BG : SKY_BG;
                    double[] ca = new double[3], cb = new double[3];
                    for (int q = 0; q < 3; q++) {
                        ca[q] = Math.pow(Math.max(a[q] + a[3] * bg[q], 0), 1 / 2.2);
                        cb[q] = Math.pow(Math.max(b[q] + b[3] * bg[q], 0), 1 / 2.2);
                    }
                    double e = de2000(lab(ca[0], ca[1], ca[2]), lab(cb[0], cb[1], cb[2]));
                    errors.add(e);
                    worst = Math.max(worst, e);
                    if (e >= 3) over3++;
                }
            }
            per.append(String.format(Locale.ROOT, "  view %2d: eye %.0f m off, %.0f m up: max dE %.2f, pixels >= 3: %d of %d%n", v, dist, height, worst, over3, w * h));
        }
        double[] e = errors.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        long under = Arrays.stream(e).filter(x -> x < 3).count();
        return String.format(Locale.ROOT, "E7 order error (closed form vs exact-order march, same per-clump light, %d clumps, %d views of 96x60): "
                        + "dE2000 < 3 on %.3f %% of pixels (%s), p99 %.2f, p99.9 %.2f, max %.2f, mean %.3f%n%s", n, views, 100.0 * under / e.length,
                under >= 0.99 * e.length ? "PASS" : "FAIL", e[(int) (0.99 * e.length)], e[(int) (0.999 * e.length)], e[e.length - 1],
                Arrays.stream(e).average().orElse(0), per);
    }

    static void report(String name, String text) throws IOException {
        Path file = Path.of("build/reports/" + name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        System.out.println(text);
    }
}
