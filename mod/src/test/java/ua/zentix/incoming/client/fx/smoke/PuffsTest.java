package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Smoke emissions: thermal rise, mass, life in thickness, general calculation of thermals, wave duration and end of the source. */
class PuffsTest {
    /** billows one frame. */
    private record Blob(double y, double sh, double soot, double dust) {}

    private static List<Blob> frame(Puffs p, double seconds) {
        List<Blob> out = new ArrayList<>();
        p.emit(seconds, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, r, g, b, kelvin, rise) -> out.add(new Blob(y, sh, soot, dust)));
        return out;
    }

    /**
     * Burning debris (as in {@code Exhaust.debris}): for 0,1 s - 17,5 kJ of wood fire, 70% - into the air, soot
     * 0,015 kg per 12,4 MJ. The ejection floats up with its heat, grows and melts in seconds; soot is the one that burned.
     */
    @Test
    void debrisPuffRisesAndFades() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.2f, 0.2f, 1);
        double watts = FirePlume.BLOCK_WATTS * 0.1;
        p.add(0, 10, 0, 0, FirePlume.CONVECTIVE * watts, 800, 0.5, FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN);
        assertEquals(1, p.size());
        Blob a = frame(p, 0.5).getFirst(), b = frame(p, 3).getFirst();
        assertEquals(FirePlume.SOOT_PER_JOULE * watts, a.soot, 1e-12, "soot - burnt wood");
        assertTrue(b.y > a.y, "pops up: " + a.y + " → " + b.y);
        assertTrue(b.sh > a.sh, "growing: " + a.sh + " → " + b.sh);
        // melts when the thickness across the middle is below the threshold: a gram of soot has seconds, not minutes
        List<Blob> late = frame(p, 120);
        assertTrue(late.isEmpty(), "still visible after 2 minutes");
    }

    /** The smoldering aerosol becomes dust with the same attenuation: the thickness of the billows is its mass × its attenuation. */
    @Test
    void aerosolKeepsItsOwnExtinction() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.71f, 0.68f, 0.65f, 2);
        double kg = 0.2, k = 4.4e3;
        p.add(0, 0, 0, 0, 1e6, 600, 3, 0, kg, k, Double.NaN);
        Blob b = frame(p, 1).getFirst();
        float w = SmokeGrid.dustAlbedo(0.68f);
        assertEquals(kg * k, b.dust * SmokeGrid.dustK(SmokeGrid.dustAlbedo(0.71f), w, SmokeGrid.dustAlbedo(0.65f)), 1e-6 * kg * k);
    }

    /** The wave sweeps away the smoke: after the deadline there is no release. A source without new emissions ends on its own when the released ones have melted. */
    @Test
    void waveEndsThePuffAndTheSourceEndsByItself() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.7f, 0.7f, 0.7f, 3);
        p.add(0, 0, 0, 0, 1e6, 600, 3, 0, 0.2, 4.4e3, 2.0);
        assertEquals(1, frame(p, 0.5).size());
        assertFalse(p.ended(), "just fed, release alive");
        assertEquals(1, frame(p, 1.9).size());
        assertTrue(frame(p, 2.1).isEmpty(), "the wave passed - the smoke remained");
        assertTrue(p.ended(), "without emissions longer than QUIET and without living ones - the end");
        // thinner than the threshold from the very beginning - not an outlier
        p = new Puffs(CloudModel.Air.STANDARD, 0.7f, 0.7f, 0.7f, 4);
        p.add(0, 0, 0, 0, 1e3, 600, 3, 1e-9, 0, 0, Double.NaN);
        assertEquals(0, p.size());
    }

    /** Thermals of close buoyancy and radius - one calculation (thousands of steps RK4 for release would cost frames). */
    @Test
    void similarPuffsShareOneThermal() {
        Thermal a = Puffs.thermal(CloudModel.Air.STANDARD, 1.0e5, 800, 0.5), b = Puffs.thermal(CloudModel.Air.STANDARD, 1.1e5, 810, 0.52);
        assertSame(a, b);
    }

    /**
     * Technique "ribbon": a flying burning fragment's puffs (as {@code Exhaust.debris}: one per 0.1 s at 10 m/s) are drawn as one
     * noisy strip through them in birth order ({@link Puffs#ribbon}, the {@link Puffs#chain} pieces): every piece a strip, none
     * across a tracking gap, the matter the puffs' (each over its share of the chain), the noise place along it only growing.
     */
    @Test
    void ribbonLaysOneStripThroughTheFragmentsPuffs() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 4).ribbon();
        double watts = FirePlume.BLOCK_WATTS * 0.1, soot = FirePlume.SOOT_PER_JOULE * watts;
        for (int i = 0; i < 10; i++) p.add(i, 10, 0, 0.1 * i, FirePlume.CONVECTIVE * watts, 800, 0.5, soot, 0, 0, Double.NaN);
        // the fragment comes back into tracking 30 m away (past Puffs.RIBBON_GAP)
        for (int i = 0; i < 3; i++) p.add(40 + i, 10, 0, 1.0 + 0.1 * i, FirePlume.CONVECTIVE * watts, 800, 0.5, soot, 0, 0, Double.NaN);
        List<double[]> pieces = new ArrayList<>();
        p.emit(1.25, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                throw new AssertionError("a ribbon chain draws no clumps");
            }

            @Override
            public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                             double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                             double sigma0) {
                throw new AssertionError("a ribbon chain draws strips, not plain tubes");
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                              double sigma0, double alongA, double alongB, double ageA, double ageB, double sparseA, double sparseB) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                pieces.add(new double[]{len, sootA, sootB, alongA, alongB, ageA, ageB, sparseA, sparseB});
            }
        });
        assertEquals(9 + 2, pieces.size(), "two strips: 9 and 2 pieces, none across the gap");
        for (int i = 0; i < 9; i++) {
            double[] q = pieces.get(i);
            assertTrue(q[4] > q[3], "the place along the strip grows from old to new");
            assertTrue(q[5] > q[6], "the older end is older");
            assertTrue(q[7] >= q[8] && q[7] >= 0 && q[7] <= 1, "sparseness by age");
        }
        // the same puffs as a flipbook chain: the same pieces with the same matter, only drawn otherwise
        Puffs tubes = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 4).chain();
        for (int i = 0; i < 10; i++) tubes.add(i, 10, 0, 0.1 * i, FirePlume.CONVECTIVE * watts, 800, 0.5, soot, 0, 0, Double.NaN);
        for (int i = 0; i < 3; i++) tubes.add(40 + i, 10, 0, 1.0 + 0.1 * i, FirePlume.CONVECTIVE * watts, 800, 0.5, soot, 0, 0, Double.NaN);
        List<double[]> plain = new ArrayList<>();
        tubes.emit(1.25, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                throw new AssertionError();
            }

            @Override
            public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                             double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                             double sigma0) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                plain.add(new double[]{len, sootA, sootB});
            }
        });
        assertEquals(plain.size(), pieces.size());
        for (int i = 0; i < plain.size(); i++)
            for (int k = 0; k < 3; k++) assertEquals(plain.get(i)[k], pieces.get(i)[k], 1e-12, "piece " + i + " field " + k);
    }

    /** A fast burning piece (50 m/s: puffs 5 m apart) is one strip in the ribbon technique, not lone puffs that read as beads. */
    @Test
    void ribbonJoinsAFastPiecesPuffs() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 5).ribbon();
        double watts = FirePlume.BLOCK_WATTS * 0.1, soot = FirePlume.SOOT_PER_JOULE * watts;
        for (int i = 0; i < 6; i++) p.add(5 * i, 10, 0, 0.1 * i, FirePlume.CONVECTIVE * watts, 800, 0.5, soot, 0, 0, Double.NaN);
        int[] strips = new int[1];
        p.emit(0.6, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                throw new AssertionError();
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                              double sigma0, double alongA, double alongB, double ageA, double ageB, double sparseA, double sparseB) {
                assertTrue(Math.abs(by - ay) < 5, "a piece between puffs, not a lone vertical piece");
                strips[0]++;
            }
        });
        assertEquals(5, strips[0], "one strip through six puffs");
    }
}
