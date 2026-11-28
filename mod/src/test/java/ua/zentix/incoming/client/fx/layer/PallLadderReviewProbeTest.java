package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The pall ladder keeps the settings' pictures (review probe of PR #812, round 1).
 */
class PallLadderReviewProbeTest {

    /**
     * The LOW setting's own rung (its picture, also every secondary view and pinned scenario / Flashback-export frames) keeps
     * every near-volume cell every frame. At the same e-fold time a cell's history then
     * averages fewer points: the steady-state variance of an exponential average with weight a is a/(2−a) of one point's.
     */
    @Test
    void lowSettingKeepsItsPicture() {
        PallPass.Step low = PallPass.LADDER[PallPass.Quality.LOW.step()];
        double a1 = PallPass.VOLUME_CURRENT, an = PallPass.volumeShare(low.volume());
        double noise = Math.sqrt((an / (2 - an)) / (a1 / (2 - a1)));
        System.out.printf(java.util.Locale.ROOT, "LOW rung %d: %s; near-volume noise ×%.2f (std) against every cell every frame%n",
                PallPass.Quality.LOW.step(), low.describe(), noise);
        assertEquals(1, low.volume(), "LOW's own picture: near-volume noise ×" + String.format(java.util.Locale.ROOT, "%.2f", noise));
    }

    /** The sums' blocks (fx_pall.glsl PALL_SUM_BLOCK 8 slices) fill exactly one row of the atlas's tiles (PallPass volume). */
    @Test
    void sumBlocksFillOneTileRow() throws java.io.IOException {
        String glsl = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"));
        org.junit.jupiter.api.Assertions.assertTrue(glsl.contains("const int PALL_SUM_BLOCK = 8;"), "the shader's block size");
        assertEquals(PallPass.VOLUME_COLUMNS, PallPass.VOLUME_SLICES / 8, "one row of tiles holds every block");
    }
}
