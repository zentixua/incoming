package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Water throws water. The drawn spray column ({@link WaterBlast#jetLook}, {@link WaterBlast#band}) is a crown of spikes of
 * different heights, yet carries the law's water and stays inside the law's column.
 */
class WaterCrownTest {
    private static final double DEEP = 1e9;

    /** Segments a spray column lays at age t: centre (x, y, z), half-axis length and water, kg. */
    private static List<double[]> column(WaterBlast w, double t, long seed) {
        List<double[]> out = new ArrayList<>();
        w.blobs(t, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, r, g, b, k, rise) -> {
            if (water > 0 && sh == w.jet) out.add(new double[]{x, y, z, Math.sqrt(ax * ax + ay * ay + az * az), water});
        }, 0, 0, 0, seed);
        return out;
    }

    /** Before any jet lands, the drawn column holds exactly the law's water. */
    @Test
    void crownCarriesTheLawsWater() {
        WaterBlast w = new WaterBlast(WeaponType.MISSILE.spec().charge(), 0, DEEP, CloudModel.Air.STANDARD);
        double t = 0.3 * w.rise;
        double law = column(w, t, WaterBlast.LAW_JETS).stream().mapToDouble(s -> s[4]).sum();
        double drawn = column(w, t, 7).stream().mapToDouble(s -> s[4]).sum();
        assertEquals(law, drawn, 1e-9 * law);
    }

    /** Every drawn piece stays within the law's column (its cone around the axis, no higher than the vertical jet's top). */
    @Test
    void crownStaysInsideTheLawsColumn() {
        WaterBlast w = new WaterBlast(WeaponType.DRONE.spec().charge(), 0, DEEP, CloudModel.Air.STANDARD);
        for (double f : new double[]{0.3, 0.7, 1.0, 1.3}) {
            double t = f * w.rise, top = 0;
            for (double[] s : column(w, t, WaterBlast.LAW_JETS)) top = Math.max(top, s[1] + s[3]);
            double highest = 0;
            for (double[] s : column(w, t, 11)) {
                double up = Math.max(s[1] + 0.5 * 9.80665 * t * t, 1e-9);
                assertTrue(Math.hypot(s[0], s[2]) <= up * Math.tan(w.cone) + 1e-6, "piece outside the cone at " + f);
                highest = Math.max(highest, s[1] + s[3]);
            }
            assertTrue(highest <= top + 1e-6, "drawn column above the law's at " + f);
        }
    }

    /** The side jets reach different heights: a crown, not the law's flat top. */
    @Test
    void sideJetsReachDifferentHeights() {
        double[] own = new double[2];
        double lo = 1, hi = 0;
        for (int j = 1; j < WaterBlast.directions(); j++) {
            WaterBlast.jetLook(7, j, own);
            lo = Math.min(lo, own[0]);
            hi = Math.max(hi, own[0]);
            assertTrue(own[0] >= WaterBlast.TOP_MIN && own[0] <= 1);
        }
        WaterBlast.jetLook(7, 0, own);
        assertEquals(1, own[0], "the vertical jet keeps the column's top");
        assertTrue(hi - lo > 0.1, "side jets " + lo + "–" + hi);
    }
}
