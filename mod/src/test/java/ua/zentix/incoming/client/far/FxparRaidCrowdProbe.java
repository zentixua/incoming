package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Independent review (fxpar) probe: the volume ray's per-pixel work against the number of strikes. {@code hero.glsl heroSetup}
 * walks every entry of the pixel's tile list; once the pixel's sample budget ({@code PallHeroBudget}) is spent, each further
 * crossing still takes {@code heroChord} and two stratified samples (a cloud) or one crowd sample (a matter row), so a pixel's
 * cost follows its tile's list length. Raids of 50 to 200 strikes from {@link RaidTilesTest} in its raid view: the densest and
 * mean tile lists, and the tiles longer than {@code hero_list.glsl HERO_LIST_SCAN} (64), past which the composite's split at a
 * pane or water ({@code heroBoxesTo}) ignores the farther boxes. Frame cost must not grow with the number of strikes
 * (AGENTS.md); the check asks the densest list at 200 strikes to stay within 1.5 × that at 50.
 */
class FxparRaidCrowdProbe {
    @Test
    void tileListsDoNotGrowWithTheRaid() {
        int[] raids = {50, 100, 150, 200};
        int[] densest = new int[raids.length];
        for (int i = 0; i < raids.length; i++) {
            float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
            int n = RaidTilesTest.raid(table, raids[i], 7);
            HeroTiles.bin(table, n, RaidTilesTest.view());
            int tiles = HeroTiles.TILES_X * HeroTiles.TILES_Y, over = 0;
            long sum = 0;
            for (int t = 0; t < tiles; t++) {
                int c = (int) table[(MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4 + t * 4 + 1];
                sum += c;
                if (c > 64) over++;
            }
            densest[i] = HeroTiles.densest();
            System.out.printf(Locale.ROOT, "fxpar raid %d strikes: %d rows, densest tile %d entries, mean %.1f, tiles over 64: %d of %d%n", raids[i], n,
                    densest[i], sum / (double) tiles, over, tiles);
        }
        assertTrue(densest[raids.length - 1] <= 1.5 * densest[0],
                "the densest tile's crossings grow with the raid: " + densest[0] + " at 50 strikes, " + densest[raids.length - 1] + " at 200");
    }
}
