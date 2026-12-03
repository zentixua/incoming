package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.Puffs;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of PR #852, finding 1: the nuclear sources (BlastDust breach streaks, FrontDust, the flash's smoke) are hundreds of
 * small clumps over kilometres; ten capsules in emission order smeared 256 streaks over a city into 304–660 m blobs (clear
 * air 300 m inside the breach ring at τ 0.14). They are matter rows with each clump its own capsule
 * ({@link SmokeGrid.Source#matterExact}, {@code MatterRows.exact}); conventional sources keep their ten bins.
 */
class Review852RoutingTest {
    static SmokeGrid.Source mock(String className) throws Exception {
        return (SmokeGrid.Source) Mockito.mock(Class.forName(className), Mockito.CALLS_REAL_METHODS);
    }

    @Test
    void nuclearSourcesTakeACapsuleEach() throws Exception {
        assertTrue(mock("ua.zentix.incoming.client.nuclear.BlastDust").matterExact(), "breach streaks");
        assertTrue(mock("ua.zentix.incoming.client.fx.FrontDust").matterExact(), "front dust");
        assertTrue(new Puffs(CloudModel.Air.STANDARD, 0.7f, 0.7f, 0.7f, 1, s -> s).exact().matterExact(), "the flash's smoke (FlashAftermath)");
        String flash = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/nuclear/FlashAftermath.java"));
        assertTrue(flash.contains(".exact()"), "FlashAftermath's smoke is exact");
    }

    @Test
    void conventionalSourcesKeepTheirBins() throws Exception {
        assertFalse(new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.2f, 0.2f, 1).matterExact(), "burning debris smoke");
        assertFalse(mock("ua.zentix.incoming.client.fx.smoke.LaunchCloud").matterExact(), "launch clouds");
        assertFalse(mock("ua.zentix.incoming.client.far.FarBlasts$Event").matterExact(), "blast clouds, curtain, water");
    }

    /**
     * 256 breach streaks scattered over a 3 km city, as BlastDust emits them: every streak is drawn as its own capsule, at its
     * own place and σ (no capsule wider than a streak), and the city between them stays clear air.
     */
    @Test
    void scatteredStreaksStayWhereTheyAre() {
        SmokeGrid.Source city = new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public boolean matterExact() { return true; }
        };
        SmokeGrid.Sink s = MatterRows.sink(city, 11);
        java.util.Random r = new java.util.Random(852);
        double[][] at = new double[256][];
        for (int i = 0; i < 256; i++) {
            double x = 3000 * r.nextDouble() - 1500, z = 3000 * r.nextDouble() - 1500, sigma = 3 + 6 * r.nextDouble();
            at[i] = new double[]{x, 4, z, sigma};
            s.segment(x, 4, z, 12, 1, 3, sigma, sigma, 0, 0.5, 0, 0.6f, 0.55f, 0.5f, 300, 0);
        }
        float[] table = new float[512 * HeroShape.TEXELS * 4];
        int rows = MatterRows.write(Vec3.ZERO, table, 0, 0, 512);
        assertEquals(256, MatterRows.capsules, MatterRows.describe());
        assertEquals((256 + MatterRows.PER_ROW - 1) / MatterRows.PER_ROW, rows);
        int found = 0;
        for (int row = 0; row < rows; row++)
            for (int j = 0; j < MatterRows.PER_ROW; j++) {
                int ta = row * HeroShape.TEXELS * 4 + MatterRows.CAPSULE_TEXELS[2 * j] * 4;
                double x = table[ta], z = table[ta + 2], sigma = table[ta + 3];
                if (!(sigma > 0)) continue;
                boolean match = false;
                for (double[] a : at) match |= Math.abs(a[0] - x) < 0.01 && Math.abs(a[2] - z) < 0.01 && Math.abs(a[3] - sigma) < 1e-3;
                assertTrue(match, String.format(Locale.ROOT, "capsule at %.1f %.1f σ %.2f is one of the streaks", x, z, sigma));
                found++;
            }
        assertEquals(256, found);
        MatterRows.reset();
    }

    /** Past the rows an exact source is binned into what is left, never into one capsule over the whole city. */
    @Test
    void anExactSourcePastTheRowsKeepsItsRows() {
        SmokeGrid.Source city = new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public boolean matterExact() { return true; }
        };
        SmokeGrid.Sink s = MatterRows.sink(city, 12);
        for (int i = 0; i < 300; i++) s.segment(10 * i, 4, 0, 1, 0, 0, 3, 3, 0, 0.5, 0, 0.6f, 0.6f, 0.6f, 300, 0);
        float[] table = new float[512 * HeroShape.TEXELS * 4];
        int rows = MatterRows.write(Vec3.ZERO, table, 0, 0, 20);
        assertEquals(20, rows);
        assertEquals(100, MatterRows.capsules, MatterRows.describe());
        MatterRows.reset();
    }
}
