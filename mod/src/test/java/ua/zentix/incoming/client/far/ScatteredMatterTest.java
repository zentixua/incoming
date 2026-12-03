package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.Puffs;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Scattered sources in the matter rows ({@link SmokeGrid.Source#scattered}): breach streaks and the flash's wisps are
 * hundreds of small clumps over a city; ten capsules in emission order smeared 256 streaks into 304–660 m blobs (clear air 300 m
 * inside the breach ring at τ 0.14). Each part is its own capsule instead, its matter and place exact.
 */
class ScatteredMatterTest {
    static boolean scattered(String className) throws Exception {
        SmokeGrid.Source s = (SmokeGrid.Source) Mockito.mock(Class.forName(className), Mockito.CALLS_REAL_METHODS);
        return s.scattered();
    }

    @Test
    void sourcesSayWhetherTheyAreScattered() throws Exception {
        assertTrue(scattered("ua.zentix.incoming.client.nuclear.BlastDust"), "breach streaks");
        assertFalse(scattered("ua.zentix.incoming.client.fx.FrontDust"), "front dust: ten sectors of its ring (FrontDustTest)");
        assertTrue(new Puffs(CloudModel.Air.STANDARD, 0.7f, 0.7f, 0.7f, 1, s -> s).spread().scattered(), "the flash's smoke");
        assertFalse(new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.2f, 0.2f, 1).scattered(), "burning debris smoke");
        assertFalse(scattered("ua.zentix.incoming.client.fx.smoke.LaunchCloud"), "launch clouds");
        assertFalse(scattered("ua.zentix.incoming.client.far.FarBlasts$Event"), "blast clouds, curtain, water");
        String flash = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/nuclear/FlashAftermath.java"));
        assertTrue(flash.contains(".spread()"), "FlashAftermath's smoke is scattered");
    }

    /** 256 breach streaks over a 1.2 km city: 256 capsules, each its streak's centre, half-axis, σ and extinction. */
    @Test
    void eachStreakIsItsOwnCapsule() {
        SmokeGrid.Source city = new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public boolean scattered() { return true; }
        };
        Random rnd = new Random(852);
        double[][] streaks = new double[256][];
        MatterRows.Capture c = MatterRows.sink(city, 7);
        for (int i = 0; i < streaks.length; i++) {
            double x = 1200 * (rnd.nextDouble() - 0.5), z = 1200 * (rnd.nextDouble() - 0.5), y = 70 + 5 * rnd.nextDouble();
            double ax = 3 + 10 * rnd.nextDouble(), az = 2 * rnd.nextDouble(), sigma = 0.5 + 3 * rnd.nextDouble(), dust = 0.01 + 0.2 * rnd.nextDouble();
            streaks[i] = new double[]{x, y, z, ax, az, sigma};
            c.part();
            c.segment(x, y, z, ax, 0, az, sigma, sigma, 0, dust, 0, 0.6f, 0.55f, 0.5f, CloudModel.T_AIR_K, 0);
        }
        assertEquals(256, c.parts);
        Vec3 eye = new Vec3(0, 80, 0);
        float[] table = new float[512 * HeroShape.TEXELS * 4];
        int rows = MatterRows.write(eye, table, 0, 0, 512);
        assertEquals(256 / MatterRows.PER_ROW + 1, rows, "five capsules a row");
        boolean[] found = new boolean[streaks.length];
        int capsules = 0;
        for (int r = 0; r < rows; r++) {
            int at = r * HeroShape.TEXELS * 4;
            for (int j = 0; j < MatterRows.PER_ROW; j++) {
                int ta = at + MatterRows.CAPSULE_TEXELS[2 * j] * 4, tb = at + MatterRows.CAPSULE_TEXELS[2 * j + 1] * 4;
                if (!(table[tb + 3] > 0)) continue;
                capsules++;
                double x = table[ta] + eye.x, z = table[ta + 2] + eye.z, sigma = table[ta + 3], half = Math.hypot(table[tb], Math.hypot(table[tb + 1], table[tb + 2]));
                int match = -1;
                for (int i = 0; i < streaks.length; i++) if (Math.hypot(streaks[i][0] - x, streaks[i][2] - z) < 0.05) match = i;
                assertTrue(match >= 0, String.format(Locale.ROOT, "capsule at %.1f %.1f is a streak", x, z));
                found[match] = true;
                double[] s = streaks[match];
                assertEquals(s[5], sigma, 1e-3 * s[5] + 1e-4, "σ");
                assertEquals(Math.hypot(s[3], s[4]), half, 1e-3 * half + 1e-3, "half-axis");
            }
        }
        assertEquals(256, capsules);
        for (boolean f : found) assertTrue(f, "every streak drawn");
    }

    /** Parts within their share of the rows, the nearest first: a raid of scattered matter never takes the clouds' rows. */
    @Test
    void scatteredPartsKeepToTheirShare() {
        SmokeGrid.Source many = new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public boolean scattered() { return true; }
        };
        MatterRows.Capture c = MatterRows.sink(many, 8);
        for (int i = 0; i < 2000; i++) {
            c.part();
            c.blob(i, 70, 0, 1, 1, 0, 0.1, 0, 0.6f, 0.6f, 0.6f, CloudModel.T_AIR_K, 0);
        }
        float[] table = new float[100 * HeroShape.TEXELS * 4];
        int rows = MatterRows.write(new Vec3(0, 70, 0), table, 0, 0, 100);
        assertEquals((int) (MatterRows.SCATTERED_ROWS * 100), rows, "its share, full");
        // the drawn ones are the nearest: every capsule within the 250 parts nearest the eye at x 0
        for (int r = 0; r < rows; r++)
            for (int j = 0; j < MatterRows.PER_ROW; j++) {
                float x = table[r * HeroShape.TEXELS * 4 + MatterRows.CAPSULE_TEXELS[2 * j] * 4];
                assertTrue(x < 250, "capsule at " + x);
            }
    }

    @Test
    void partsOfANonScatteredSourceAreIgnored() {
        MatterRows.Capture c = MatterRows.sink(MatterRowsTest.source(0), 9);
        for (int i = 0; i < 10; i++) {
            c.part();
            c.blob(i * 100, 70, 0, 1, 1, 0, 0.1, 0, 0.6f, 0.6f, 0.6f, CloudModel.T_AIR_K, 0);
        }
        assertEquals(1, c.parts);
    }

    /**
     * A nuke over a raid: scattered matter at its full share and 1000 ordinary sources besides; every ordinary source still gets
     * a capsule (one capsule each, five a row, in the other half of the rows).
     */
    @Test
    void scatteredShareLeavesEveryOtherSourceACapsule() {
        long frame = 77;
        SmokeGrid.Source city = new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public boolean scattered() { return true; }
        };
        MatterRows.Capture c = MatterRows.sink(city, frame);
        for (int i = 0; i < 2000; i++) {
            c.part();
            c.blob(i, 70, 50, 1, 1, 0, 0.1, 0, 0.6f, 0.6f, 0.6f, CloudModel.T_AIR_K, 0);
        }
        for (int i = 0; i < 1000; i++) {
            MatterRows.Capture o = MatterRows.sink(MatterRowsTest.source(0), frame);
            o.blob(3 * i, 70, -50, 2, 2, 0, 0.1, 0, 0.6f, 0.6f, 0.6f, CloudModel.T_AIR_K, 0);
        }
        float[] table = new float[512 * HeroShape.TEXELS * 4];
        int rows = MatterRows.write(new Vec3(0, 70, 0), table, 0, 0, 512);
        assertEquals(512, rows);
        java.util.Set<Long> drawn = new java.util.HashSet<>();
        for (int r = 0; r < rows; r++)
            for (int j = 0; j < MatterRows.PER_ROW; j++) {
                int ta = r * HeroShape.TEXELS * 4 + MatterRows.CAPSULE_TEXELS[2 * j] * 4, tb = r * HeroShape.TEXELS * 4 + MatterRows.CAPSULE_TEXELS[2 * j + 1] * 4;
                if (table[tb + 3] > 0 && table[ta + 2] < 0) drawn.add(Math.round(table[ta] / 3.0));
            }
        assertEquals(1000, drawn.size(), "every ordinary source drawn");
    }
}
