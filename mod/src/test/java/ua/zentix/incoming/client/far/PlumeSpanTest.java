package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.util.Stability;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fire plume's span on an eye ray ({@link PlumeShape#span}, {@code hero.glsl} plumeSpan): the volume marches a plume only
 * within its path pieces' boxes, so every visible bit of its smoke must lie inside the span. Review of the cost work found a
 * closed form at the ray's crossing of the plume's plane that dropped the smoke for 77 % of the rays from downwind; this test
 * integrates the law itself along random rays from every side (along the wind, across, from above and below, near the steep
 * source of a calm evening, a put-out source, a young front): the matter within three σ of the axis (the march's own support,
 * plumeGap) lies wholly in the span, and the law's tails beyond it that a ray grazing the plume for hundreds of metres gathers
 * stay under 3 % of the light.
 */
class PlumeSpanTest {
    record Plume(String name, float[] t, double far) {}

    static Plume plume(FirePlumeRowTest.Case c, double from, double toShare, double sx, double sy, double sz, double windAngle) {
        FireSmoke.Fuel f = FirePlumeRowTest.fuel();
        FirePlume p = FirePlumeRowTest.law(f, c);
        double far = p.visible(FireSmoke.REACH);
        int n = PlumeShape.KNOTS;
        double[] rise = new double[n], sy0 = new double[n], sz0 = new double[n], lambda = new double[n];
        assertTrue(FireSmoke.knots(f, c.u(), c.stability(), far, p.size, x -> x < from ? 0 : 1, x -> 1, rise, sy0, sz0, lambda));
        float[] t = new float[HeroShape.TEXELS * 4];
        assertTrue(PlumeShape.write(sx, sy, sz, Math.cos(windAngle), Math.sin(windAngle), far, rise, sy0, sz0, lambda, from, toShare * far, 8, 0, t,
                0));
        return new Plume(c.name() + (from > 0 ? ", out " + (int) from + " m" : "") + (toShare < 1 ? ", front " + toShare : ""), t, far);
    }

    /** The ray's span through the plume's bounds (texels 10, 11), from the eye on. */
    static double[] box(float[] t, double dx, double dy, double dz) {
        double tn = 0, tf = 1e9;
        double[] d = {dx, dy, dz};
        for (int k = 0; k < 3; k++) {
            double inv = 1 / (Math.abs(d[k]) > 1e-9 ? d[k] : 1e-9), a = t[40 + k] * inv, b = t[44 + k] * inv;
            tn = Math.max(tn, Math.min(a, b));
            tf = Math.min(tf, Math.max(a, b));
        }
        return new double[]{tn, tf};
    }

    @Test
    void everyVisibleBitOfSmokeLiesInTheSpan() throws Exception {
        FirePlumeRowTest.Case day = FirePlumeRowTest.CASES[0], calm = FirePlumeRowTest.CASES[1];
        FirePlumeRowTest.Case unstable = new FirePlumeRowTest.Case("noon 2 m/s B", 2, Stability.B);
        Plume[] plumes = {
                plume(day, 0, 1, 40, -20, 30, 0.3),
                plume(calm, 0, 1, -60, -5, 10, 2.1),
                plume(unstable, 0, 1, 10, -30, -80, -1.2),
                plume(day, 120, 1, 200, -15, -40, 4.0),
                plume(day, 0, 0.35, -30, -10, 20, 1.0),
        };
        Random rnd = new Random(856);
        StringBuilder report = new StringBuilder();
        double worst = 0;
        for (Plume pl : plumes) {
            float[] t = pl.t;
            double spanSum = 0, boxSum = 0, worstHere = 0;
            int rays = 0, hits = 0;
            for (int r = 0; r < 1500; r++) {
                // a direction toward a random point of the box (most rays meet the smoke), a quarter toward anywhere
                double tx = t[40] + rnd.nextDouble() * (t[44] - t[40]), ty = t[41] + rnd.nextDouble() * (t[45] - t[41]),
                        tz = t[42] + rnd.nextDouble() * (t[46] - t[42]);
                if (r % 4 == 3) {
                    tx = rnd.nextGaussian();
                    ty = rnd.nextGaussian();
                    tz = rnd.nextGaussian();
                }
                double l = Math.sqrt(tx * tx + ty * ty + tz * tz);
                double dx = tx / l, dy = ty / l, dz = tz / l;
                double[] b = box(t, dx, dy, dz);
                if (b[1] <= b[0]) continue;
                rays++;
                double[] s = PlumeShape.span(t, 0, dx, dy, dz, b[0], b[1]);
                // the law along the whole box span, at a step well under the smallest σ (σ_y at the source ≥ the source's size)
                double step = 0.25, in = 0, out = 0, outCore = 0;
                for (double u = b[0] + 0.5 * step; u < b[1]; u += step) {
                    double e = PlumeShape.extinction(t, 0, dx * u, dy * u, dz * u) * step;
                    if (u >= s[0] && u <= s[1]) {
                        in += e;
                    } else {
                        out += e;
                        if (PlumeShape.across(t, 0, dx * u, dy * u, dz * u) < 9) outCore += e;
                    }
                }
                if (in + out > 0.01) hits++;
                if (s[1] > s[0]) spanSum += s[1] - s[0];
                boxSum += b[1] - b[0];
                // within three σ: nothing outside the span; the tails: under 0.03 of optical depth, or 1 % of a dense crossing's
                double excess = Math.max(outCore / 1e-4, out / Math.max(0.03, 0.01 * (in + out)));
                worstHere = Math.max(worstHere, excess);
                assertTrue(excess <= 1, String.format(Locale.ROOT, "%s: ray (%.3f, %.3f, %.3f) leaves τ %.4f (%.5f within 3σ) of %.4f outside its span [%.0f, %.0f] (box [%.0f, %.0f])",
                        pl.name, dx, dy, dz, out, outCore, in + out, s[0], s[1], b[0], b[1]));
            }
            worst = Math.max(worst, worstHere);
            report.append(String.format(Locale.ROOT, "%s (path %.0f m): %d rays through the box, %d meet the smoke; span %.0f %% of the box's length; worst left out %.2f of the limit%n",
                    pl.name, pl.far, rays, hits, 100 * spanSum / boxSum, worstHere));
            assertTrue(hits > 100, pl.name + ": the rays meet the smoke");
        }
        System.out.print(report);
        Path dir = Path.of("build", "probes");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("plume-span.txt"), report.toString());
    }
}
