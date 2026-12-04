package ua.zentix.incoming.client.fx.smoke;

import java.util.Locale;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

public class Probe873 {
    static final float[] W = {0.6f, 0.55f, 0.5f};
    static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);

    static double ang(int k) { return 2 * Math.PI * (k + 0.5) / GroundDust.SECTORS; }

    static GroundDust.Ground slope(double s) {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (int k = 0; k < h.length; k++) for (int b = 0; b < h[k].length; b++) h[k][b] = -s * GroundDust.BANDS[b] * Math.cos(ang(k));
        return new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h, (x, z) -> -s * x);
    }

    static GroundDust.Ground roof(double top, double drop) {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (double[] row : h) for (int b = 0; b < row.length; b++) row[b] = GroundDust.BANDS[b] < top ? 0 : -drop;
        return new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h,
                (x, z) -> Math.hypot(x, z) < top ? 0 : -drop);
    }

    // flat, one outer cell (sector 0, 48 m) in a gully `depth` deep
    static GroundDust.Ground gully(double depth) {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        h[0][4] = -depth;
        double cx = 48 * Math.cos(ang(0)), cz = 48 * Math.sin(ang(0));
        return new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h,
                (x, z) -> Math.hypot(x - cx, z - cz) < 5 ? -depth : 0);
    }

    /** [part][0 W, 1 Σy, 2 Σ(max(y+hob,0)²+sv²), 3 min(y-0.8sv), 4 weight at the min level (±0.5 m), 5 Σ(y²+sv²)] */
    static double[][] moments(CloudModel m, double t) {
        double[][] a = new double[2][6];
        a[0][3] = a[1][3] = Double.MAX_VALUE;
        java.util.List<double[]>[] cl = new java.util.List[]{new java.util.ArrayList<>(), new java.util.ArrayList<>()};
        m.blobs(t, new CloudModel.Blobs() {
            @Override public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {}
            @Override public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) { if (dust > 0) cl[0].add(new double[]{y, sv, dust}); }
            @Override public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) { if (dust > 0) cl[1].add(new double[]{y, sv, dust}); }
        });
        for (int p = 0; p < 2; p++) {
            for (double[] c : cl[p]) {
                double e = c[2], h = Math.max(c[0] + m.hob, 0);
                a[p][0] += e; a[p][1] += e * c[0]; a[p][2] += e * (h * h + c[1] * c[1]); a[p][3] = Math.min(a[p][3], c[0] - 0.8 * c[1]);
                a[p][5] += e * (c[0] * c[0] + c[1] * c[1]);
            }
            for (double[] c : cl[p]) if (c[0] - 0.8 * c[1] < a[p][3] + 0.5) a[p][4] += c[2];
        }
        return a;
    }

    static void scene(String name, GroundDust.Ground g) {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR, false, 0, g);
            for (double t : new double[]{1, 3, 10, 30}) {
                if (t >= m.life) break;
                float[] out = new float[HeroShape.TEXELS * 4];
                if (!HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
                double[][] a = moments(m, t);
                String[] nm = {"skirt", "wave"};
                int[] tex = {5, 13};
                for (int p = 0; p < 2; p++) {
                    if (a[p][0] <= 0) continue;
                    double oldH = Math.max(0.5, Math.sqrt(a[p][2] / a[p][0] / HeroShape.SKIRT_Y2)), oldBase = -m.hob;
                    double base = out[tex[p] * 4 + 1], hs = out[(tex[p] + 1) * 4];
                    double mean = a[p][1] / a[p][0];
                    System.out.printf(Locale.ROOT, "%-14s %-8s t=%4.0f %-5s old base %6.1f h %5.1f | new base %6.1f h %5.1f (top %6.1f) | mean clump y %6.1f | share at min level %5.1f %% | peak ×%.2f%n",
                            name, w, t, nm[p], oldBase, oldH, base, hs, base + hs, mean, 100 * a[p][4] / a[p][0], oldH / hs);
                }
            }
        }
    }

    static void pops(String name, GroundDust.Ground g, WeaponType w) {
        CloudModel m = new CloudModel(BlastSource.of(w, false), AIR, false, 0, g);
        double[] prevB = {Double.NaN, Double.NaN}, prevH = {Double.NaN, Double.NaN}, worstB = new double[2], worstH = new double[2], atB = new double[2], atH = new double[2];
        int[] tex = {5, 13};
        for (double t = 0.1; t < Math.min(60, m.life); t += 0.05) {
            float[] out = new float[HeroShape.TEXELS * 4];
            if (!HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
            for (int p = 0; p < 2; p++) {
                double b = out[tex[p] * 4 + 1], h = out[(tex[p] + 1) * 4];
                if (out[(tex[p] + 1) * 4 + 1] <= 0) { prevB[p] = Double.NaN; continue; }
                if (!Double.isNaN(prevB[p])) {
                    if (Math.abs(b - prevB[p]) > worstB[p]) { worstB[p] = Math.abs(b - prevB[p]); atB[p] = t; }
                    if (Math.abs(h - prevH[p]) > worstH[p]) { worstH[p] = Math.abs(h - prevH[p]); atH[p] = t; }
                }
                prevB[p] = b; prevH[p] = h;
            }
        }
        System.out.printf(Locale.ROOT, "POP %-14s %-8s skirt: base step %.2f m at %.2f s, height step %.2f m at %.2f s | wave: base step %.2f m at %.2f s, height step %.2f m at %.2f s (0.05 s apart)%n",
                name, w, worstB[0], atB[0], worstH[0], atH[0], worstB[1], atB[1], worstH[1], atH[1]);
    }

    public static void main(String[] args) {
        scene("slope 0.1", slope(0.1));
        scene("slope 0.3", slope(0.3));
        scene("roof r14 d10", roof(14, 10));
        scene("gully 48m d6", gully(6));
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            pops("flat", gully(0), w);
            pops("slope 0.3", slope(0.3), w);
            pops("roof r14 d10", roof(14, 10), w);
            pops("gully 48m d6", gully(6), w);
        }
    }
}
