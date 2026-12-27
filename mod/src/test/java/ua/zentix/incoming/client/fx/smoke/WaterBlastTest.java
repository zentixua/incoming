package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Water explosion: the column of the Swisdak table (charge and depth), foam and the water wave. */
class WaterBlastTest {
    private static final double DEEP = Double.POSITIVE_INFINITY;

    /** Swisdak's table at every charge, before its margins: the column's height and radius. */
    @Test
    void everyWeaponThrowsAColumnOfTheLawSize() {
        for (WeaponType wt : WeaponType.values()) {
            double kg = wt.spec().charge();
            if (kg <= 0) continue;
            WaterBlast w = new WaterBlast(kg, 0, DEEP);
            double law = 29.7 * Math.cbrt(kg) / 1.4, wide = 8.3 * Math.cbrt(kg) / 1.3;
            assertEquals(law, w.height, 1e-9 * law, wt.name());
            assertEquals(wide, w.radius, 1e-9 * wide, wt.name());
        }
        // Shahed order of magnitude: tens of meters (report example, 500 kg at 30 m: table height 56 m)
        WaterBlast shahed = new WaterBlast(50, 0, DEEP);
        assertTrue(shahed.height > 60 && shahed.height < 100, "Shahed column " + shahed.height);
    }

    /** The table matches the report: chapter 14 example (500 kg at 30 m: radius 61.5 m, height 56 m, before margin). */
    @Test
    void tableMatchesTheReportExample() {
        double scaled = 30 / Math.pow(500, 0.25);
        assertEquals(7.75, WaterBlast.table(WaterBlast.SCALED_R, scaled), 0.03);
        assertEquals(7.05, WaterBlast.table(WaterBlast.SCALED_H, scaled), 0.05);
        WaterBlast w = new WaterBlast(500, 30, DEEP);
        assertEquals(56.0 / 1.4, w.height, 0.5);
    }

    /** Charge ×8 gives column ×2 (cube-root similarity at the same scaled depth, at the surface). */
    @Test
    void sizeScalesWithTheCubeRoot() {
        WaterBlast a = new WaterBlast(50, 0, DEEP), b = new WaterBlast(400, 0, DEEP);
        assertEquals(2, b.height / a.height, 1e-9);
        assertEquals(2, b.radius / a.radius, 1e-9);
    }

    /** Beyond the optimum depth the column is lower: at 9 m/kg^¼, 5.9 versus 29.7 at the surface. */
    @Test
    void deepChargeThrowsLess() {
        double kg = 50, deep = 9 * Math.pow(kg, 0.25);
        assertEquals(5.9 / 29.7, new WaterBlast(kg, deep, DEEP).height / new WaterBlast(kg, 0, DEEP).height,
                1e-9);
    }

    /** Foam: immediate at the cavity, elsewhere when water lands; fades. Wave: shallow-water limit and dω/dk at finite depth. */
    @Test
    void foamAndWaveOnTheWater() {
        WaterBlast w = new WaterBlast(50, 0, DEEP);
        assertEquals(1, w.foam(0, 0.01), 0.01);
        // the curtain lands to 2H'·sin2θ, the range of outer jet centers; beyond it, follow the jet cross-section
        double reach = w.speed * w.speed * Math.sin(2 * w.cone) / WaterBlast.G, fall = reach + 0.5 * w.jet;
        assertTrue(fall > w.radius / 2, "the curtain lands beyond the cavity");
        assertEquals(0, w.foam(fall, w.rise), 0, "the curtain has not landed yet");
        assertTrue(w.foam(fall, 2 * w.rise) > 0.5, "landed: foam");
        assertTrue(w.foam(fall, 2 * w.rise + 60) < 0.05, "after a minute, almost gone");
        assertTrue(w.foam(reach + w.jet, 2 * w.rise) > 0.3 && w.foam(reach + w.jet, 2 * w.rise) < 0.7, "beyond the centers' range, follow the jet cross-section");
        assertEquals(0, w.foam(reach + 1.01 * w.halo * w.jet, 2 * w.rise), 0, "no foam beyond the visible curtain edge");
        WaterBlast pond = new WaterBlast(50, 0, 1);
        assertEquals(Math.sqrt(9.80665), pond.waveSpeed(), 0.01 * Math.sqrt(9.80665));
        assertTrue(pond.waveSpeed() < w.waveSpeed());
        // Independent comparison: numerical derivative of dispersion, rather than another copy of the group-speed formula.
        double k = 2 * Math.PI / w.waveLength(), dk = k * 1e-5;
        for (double depth : new double[]{0.01, 1, 4, 20, 1000}) {
            WaterBlast finite = new WaterBlast(50, 0, depth);
            double hi = Math.sqrt(9.80665 * (k + dk) * Math.tanh((k + dk) * depth));
            double lo = Math.sqrt(9.80665 * (k - dk) * Math.tanh((k - dk) * depth));
            assertEquals((hi - lo) / (2 * dk), finite.waveSpeed(), 1e-7, "depth " + depth);
        }
        assertTrue(w.waveRadius(10) > w.waveRadius(1));
    }
}
