package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fire plume's light cache ({@code hero.glsl} plumeLightCell, plumeLightPoint; {@link PlumeShape#lightCell}): its nodes lie in
 * the plume's own frame, so the cache keeps the shade across the column. Review of the cost work: with nodes over the plume's
 * box the sun transmittance inside a fire's column was off by 0.22 on average at its 6 m base (one interpolated value across its
 * sunlit and shaded sides). Here the sun depth of {@code heroLightDepths} (group 0, a row: three samples toward the sun at 0.3,
 * 0.6, 1.4 noise sizes) at points spread over the plume as its matter, against the cache's trilinear read of the same depths at
 * its nodes, in the plume's frame and, for comparison, over its box.
 */
class PlumeLightTest {
    static final int N = 12;

    static double sunDepth(float[] t, double[] p, double[] sun) {
        double r = Math.max(t[37], 1), sum = 0;
        double[][] at = {{0.3, 0.15}, {0.6, 0.5}, {1.4, 0.9}};
        for (double[] a : at)
            sum += PlumeShape.extinction(t, 0, p[0] + sun[0] * a[0] * r, p[1] + sun[1] * a[0] * r, p[2] + sun[2] * a[0] * r) * a[1] * r;
        return sum;
    }

    interface Cell {
        double[] of(double[] p);
    }

    interface Point {
        double[] at(double x, double y, double z);
    }

    /** Trilinear read of a node table (index z·N² + y·N + x) at cell c. */
    static double read(double[] nodes, double[] c) {
        int x0 = Math.min((int) c[0], N - 2), y0 = Math.min((int) c[1], N - 2), z0 = Math.min((int) c[2], N - 2);
        double fx = c[0] - x0, fy = c[1] - y0, fz = c[2] - z0, sum = 0;
        for (int k = 0; k < 8; k++) {
            int dx = k & 1, dy = (k >> 1) & 1, dz = k >> 2;
            double w = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            sum += w * nodes[(z0 + dz) * N * N + (y0 + dy) * N + x0 + dx];
        }
        return sum;
    }

    static double[] bake(float[] t, double[] sun, Point point) {
        double[] nodes = new double[N * N * N];
        for (int z = 0; z < N; z++)
            for (int y = 0; y < N; y++)
                for (int x = 0; x < N; x++) nodes[z * N * N + y * N + x] = sunDepth(t, point.at(x, y, z), sun);
        return nodes;
    }

    /** Transmittance errors (base: the first tenth of the path; all) of a cache: mean and 95th percentile. */
    static double[] errors(float[] t, double far, double[] sun, double[] nodes, Cell cell, Random rnd) {
        double[] base = new double[2000], all = new double[2000];
        for (int i = 0; i < 4000; i++) {
            // a point of the plume's matter: along the path (base or anywhere), Gaussian across the axis
            double share = i < 2000 ? 0.1 * rnd.nextDouble() : rnd.nextDouble();
            double cz = Math.sqrt(share) * (N - 1), cx = (0.5 + rnd.nextGaussian() / 6) * (N - 1), cy = (0.5 + rnd.nextGaussian() / 6) * (N - 1);
            double[] p = PlumeShape.lightPoint(t, 0, N, cx, cy, cz);
            double exact = Math.exp(-sunDepth(t, p, sun)), cached = Math.exp(-read(nodes, cell.of(p)));
            if (i < 2000) base[i] = Math.abs(exact - cached);
            else all[i - 2000] = Math.abs(exact - cached);
        }
        Arrays.sort(base);
        Arrays.sort(all);
        return new double[]{Arrays.stream(base).average().orElse(0), base[1900], Arrays.stream(all).average().orElse(0), all[1900]};
    }

    @Test
    void theCacheKeepsTheShadeAcrossTheColumn() throws Exception {
        StringBuilder report = new StringBuilder();
        Random rnd = new Random(856);
        for (FirePlumeRowTest.Case c : FirePlumeRowTest.CASES) {
            FireSmoke.Fuel f = FirePlumeRowTest.fuel();
            FirePlume law = FirePlumeRowTest.law(f, c);
            double far = law.visible(FireSmoke.REACH);
            float[] t = FirePlumeRowTest.row(f, c, far, 0, x -> 1);
            for (double[] sun : new double[][]{{0.57, 0.57, 0.59}, {-0.8, 0.35, 0.49}, {0.1, 0.9, -0.42}}) {
                double l = Math.sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]);
                double[] s = {sun[0] / l, sun[1] / l, sun[2] / l};
                double[] frame = errors(t, far, s, bake(t, s, (x, y, z) -> PlumeShape.lightPoint(t, 0, N, x, y, z)),
                        p -> PlumeShape.lightCell(t, 0, N, p[0], p[1], p[2]), rnd);
                double[] lo = {t[40], t[41], t[42]}, hi = {t[44], t[45], t[46]};
                double[] box = errors(t, far, s, bake(t, s, (x, y, z) -> new double[]{lo[0] + (hi[0] - lo[0]) * x / (N - 1),
                                lo[1] + (hi[1] - lo[1]) * y / (N - 1), lo[2] + (hi[2] - lo[2]) * z / (N - 1)}),
                        p -> new double[]{Math.clamp((p[0] - lo[0]) / (hi[0] - lo[0]), 0, 1) * (N - 1),
                                Math.clamp((p[1] - lo[1]) / (hi[1] - lo[1]), 0, 1) * (N - 1), Math.clamp((p[2] - lo[2]) / (hi[2] - lo[2]), 0, 1) * (N - 1)}, rnd);
                report.append(String.format(Locale.ROOT, "%s, sun (%.2f, %.2f, %.2f): sun transmittance error, plume frame: base %.3f (95 %% %.3f), all %.3f (95 %% %.3f); "
                        + "box: base %.3f (95 %% %.3f), all %.3f (95 %% %.3f)%n", c.name(), s[0], s[1], s[2], frame[0], frame[1], frame[2], frame[3], box[0], box[1], box[2], box[3]));
                assertTrue(frame[0] < 0.03 && frame[1] < 0.1, c.name() + ": base error " + frame[0] + ", 95 % " + frame[1]);
                assertTrue(frame[2] < 0.03 && frame[3] < 0.1, c.name() + ": error " + frame[2] + ", 95 % " + frame[3]);
            }
        }
        System.out.print(report);
        Path dir = Path.of("build", "probes");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("plume-light.txt"), report.toString());
    }
}
