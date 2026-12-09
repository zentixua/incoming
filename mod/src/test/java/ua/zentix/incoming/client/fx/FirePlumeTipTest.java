package ua.zentix.incoming.client.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.util.Stability;

/**
 * A crater fire's smoke is released at its flame's tip ({@link FireSmoke#origin}): the fire under it is flame, seen through no
 * more smoke than its plume sheds there. Rooted at the pool, the plume's foot laid its densest soot over the burning crater (a
 * cruise missile's lower flame, rays 0.25-0.75 m up across the crater's upwind half, seen through optical depth 4.8 at 2 m/s and
 * 6.3 at 1 m/s; released at the tip 0.23 and 0.48), a black ball a camera at the impact point flew into as an opaque lump.
 */
class FirePlumeTipTest {
    static FireSmoke.Fuel fuel(WeaponSpec spec) {
        var pool = spec.pool();
        return new FireSmoke.Fuel(pool.watts(), pool.area(), pool.fuel().sootYield / pool.fuel().heatJPerKg);
    }

    /** The row of a steady source at the origin (surface y 0), wind toward +x, released at {@code origin}. */
    static float[] row(FireSmoke.Fuel f, double u, double stability, double[] origin) {
        int n = PlumeShape.KNOTS;
        double[] rise = new double[n], sy = new double[n], sz = new double[n], lambda = new double[n];
        FirePlume p = f.plume(1, u, stability);
        double far = p.visible(FireSmoke.REACH);
        assertTrue(FireSmoke.knots(f, u, stability, far, p.size, x -> 1, x -> 1, rise, sy, sz, lambda));
        float[] t = new float[HeroShape.TEXELS * 4];
        assertTrue(PlumeShape.write(origin[0], origin[1], origin[2], 1, 0, far, rise, sy, sz, lambda, 0, far, 8, 0, t, 0));
        return t;
    }

    /** Optical depth of a crosswind ray at downwind x and height y. */
    static double across(float[] t, double x, double y) {
        double sum = 0, h = 0.05;
        for (double z = -30; z <= 30; z += h) sum += PlumeShape.extinction(t, 0, x, y, z) * h;
        return sum;
    }

    /** Extinction over the vertical cross-section at downwind x around height h (1/m · m²: the extinction per metre of path). */
    static double section(float[] t, double x, double h, double s) {
        double sum = 0, step = s / 12;
        for (double c = -6 * s; c <= 6 * s; c += step)
            for (double y = h - 12 * s; y <= h + 12 * s; y += step) sum += PlumeShape.extinction(t, 0, x, y, c) * step * step;
        return sum;
    }

    @Test
    void theFireIsNotBuriedInItsOwnSmoke() {
        for (WeaponSpec spec : new WeaponSpec[] {WeaponSpec.MISSILE, WeaponSpec.DRONE}) {
            FireSmoke.Fuel f = fuel(spec);
            double r = Math.sqrt(f.area() / Math.PI);
            for (double[] c : new double[][] {{0.5, Stability.F}, {1, Stability.F}, {2, Stability.D}, {3, Stability.D}, {5, Stability.D}, {8, Stability.D}}) {
                FirePlume own = f.plume(1, c[0], c[1]);
                float[] tip = row(f, c[0], c[1], FireSmoke.origin(own, 0, 0, 0, 1, 0, FireSmoke.CELL_FLAME, r)), pool = row(f, c[0], c[1], new double[3]);
                double worst = 0, rooted = 0;
                for (double x = -r; x <= 0; x += 0.25 * r)
                    for (double y = 0.25; y <= 0.75; y += 0.25) {
                        worst = Math.max(worst, across(tip, x, y));
                        rooted = Math.max(rooted, across(pool, x, y));
                    }
                // the smoke is released, not lost: past the tip each metre of path carries the law's soot, ṁ/u at its extinction
                double[] o = FireSmoke.origin(own, 0, 0, 0, 1, 0, FireSmoke.CELL_FLAME, r);
                double d = 10, x = o[0] + d, section = section(tip, x, o[1] + own.rise(d), Math.max(own.sigmaY(d), own.sigmaZ(d)));
                double lambda = ua.zentix.incoming.client.fx.smoke.CloudModel.SOOT_K * own.sootPerMetre();
                String name = String.format(Locale.ROOT, "%s u %.1f", spec == WeaponSpec.MISSILE ? "missile" : "drone", c[0]);
                System.out.printf(Locale.ROOT, "%s: law's tip %.2f up %.2f along (cos %.2f), drawn tip %.2f up %.2f along, flame zone depth %.2f (rooted at the pool %.2f), section 10 m past the tip %.3f (law %.3f)%n",
                        name, own.tipHeight(), own.tipPath(), own.flameTilt(), o[1], o[0], worst, rooted, section, lambda);
                // the fire's lower half seen through at most a quarter of what the foot laid on it, and clear in any wind. Released
                // at the drawn flame's top (a block, below the law's 1.25-1.76 m tip in light air) the foot is that much nearer the
                // flame: a calm missile crater's 1.38 (1.20 at the law's tip), 0.50 at 1 m/s (0.48)
                assertTrue(worst <= 0.25 * rooted, name + ": flame zone depth " + worst + " against " + rooted + " rooted at the pool");
                if (c[0] >= 1) assertTrue(worst <= 0.55, name + ": flame zone depth " + worst);
                assertEquals(lambda, section, 0.03 * lambda, name + ": soot per metre past the tip");
            }
        }
    }

    /**
     * The smoke leaves the fire the world draws: over a crater it is a block of fire on each burning cell, so the plume's foot is
     * no higher than that block and no farther downwind than it leans past the cells' edge; substation oil has no cells and its drawn
     * flame is the law's own, so its plume starts at the law's tip, never inside that flame. The law's tip alone stood it 1.8-2 m over a calm crater.
     */
    @Test
    void theSmokeLeavesTheDrawnFire() {
        for (WeaponSpec spec : new WeaponSpec[] {WeaponSpec.MISSILE, WeaponSpec.DRONE}) {
            FireSmoke.Fuel f = fuel(spec);
            for (double u : new double[] {0, 0.5, 1, 2, 5, 8}) {
                FirePlume own = f.plume(1, u, Stability.D);
                // one burning cell: its downwind edge half a block from its centre
                double[] one = FireSmoke.origin(own, 0, 0, 0, 1, 0, FireSmoke.CELL_FLAME, 0.5);
                assertTrue(one[1] <= FireSmoke.CELL_FLAME + 1e-9 && one[1] > 0, "one cell, u " + u + ": foot " + one[1] + " up");
                assertTrue(one[0] <= 0.5 + FireSmoke.CELL_FLAME + 1e-9, "one cell, u " + u + ": foot " + one[0] + " downwind");
                // in calm the law's tip stands over the drawn fire: the foot is the drawn flame's top
                if (u == 0) assertEquals(FireSmoke.CELL_FLAME, one[1], 1e-9);
                // no cells (substation oil): the law's tip, above the flame drawn from the same law
                double inf = Double.POSITIVE_INFINITY;
                double[] oil = FireSmoke.origin(own, 3, 4, 5, 1, 0, inf, inf);
                assertEquals(3 + own.tipPath(), oil[0], 1e-9);
                assertEquals(4 + own.tipHeight(), oil[1], 1e-9);
                assertEquals(5, oil[2], 1e-12);
            }
        }
    }

    /** Thomas's tilt: upright in calm, 0.7·u*^−0.49 past u* 0.48, never a step. */
    @Test
    void flameLeansWithTheWind() {
        FireSmoke.Fuel f = fuel(WeaponSpec.MISSILE);
        assertEquals(1, f.plume(1, 0, Stability.D).flameTilt(), 1e-12);
        double last = 1;
        for (double u = 0.01; u < 20; u += 0.01) {
            double c = f.plume(1, u, Stability.D).flameTilt();
            assertTrue(c <= last + 1e-12 && last - c < 0.02, "tilt at " + u + " m/s: " + c + " after " + last);
            last = c;
        }
    }
}
