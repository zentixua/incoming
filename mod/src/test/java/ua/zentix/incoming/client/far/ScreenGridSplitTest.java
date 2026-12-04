package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTilesAccess;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The screen grid at a raid's peak (RaidTilesTest's 150 clouds and their crater-fire plumes): with the grid on, every volume goes
 * to the grid's clusters and none to the per-pixel ray's lists, whatever the number of strikes; each volume on screen is listed
 * where it is drawn, and nothing is dropped.
 */
class ScreenGridSplitTest {
    static final int BASE = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;

    static float weight(float[] table, int k) {
        return table[BASE + k * HeroShape.TEXELS * 4 + 47];
    }

    @Test
    void everyVolumeGoesToTheGridAtAnyStrikeCount() {
        for (int strikes : new int[]{10, 40, 150, 300}) {
            float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
            int n = RaidTilesTest.raid(table, strikes, 7);
            HeroTilesAccess.bin(table, n, RaidTilesTest.view(), true);
            long t0 = System.nanoTime();
            for (int rep = 0; rep < 20; rep++) HeroTilesAccess.bin(table, n, RaidTilesTest.view(), true);
            System.out.printf(Locale.ROOT, "%d strikes: binning %.2f ms%n", strikes, (System.nanoTime() - t0) * 1e-6 / 20);
            for (int k = 0; k < n; k++) assertEquals(0, weight(table, k), 0, "volume " + k + " in the grid");
            int tiles = ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_X * ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_Y;
            for (int t = 0; t < tiles; t++) assertEquals(0, HeroTilesAccess.count(table, t), "ray tile " + t + " lists nothing");
            System.out.printf(Locale.ROOT, "%d strikes: %d volumes, %s%n", strikes, n, ua.zentix.incoming.client.fx.layer.HeroTiles.describe());
            // a 300-strike raid seen from inside it (500 volumes, the table full): the densest clusters keep their nearest
            if (strikes <= 150) assertEquals(0, HeroTilesAccess.gridDropped(), "grid lists dropped nothing");
            else assertTrue(HeroTilesAccess.gridDropped() < 0.2 * HeroTilesAccess.gridDemand(), "grid lists dropped " + HeroTilesAccess.gridDropped());
            assertTrue(HeroTilesAccess.gridFar() >= 256, "a grid at " + HeroTilesAccess.gridFar());
        }
    }

    /** Every volume is listed where it is drawn: in a ray tile list when its flag is 1, in a grid cluster when 0, never both. */
    @Test
    void everyVolumeIsListedWhereItIsDrawn() {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, 150, 11);
        HeroTilesAccess.bin(table, n, RaidTilesTest.view(), true);
        boolean[] inRay = new boolean[n], inGrid = new boolean[n];
        int tiles = ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_X * ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_Y;
        for (int t = 0; t < tiles; t++)
            for (int i = 0; i < HeroTilesAccess.count(table, t); i++) inRay[(int) HeroTilesAccess.entry(table, t, i) - 1] = true;
        for (int c = 0; c < ua.zentix.incoming.client.fx.layer.HeroTiles.GRID_CLUSTERS; c++)
            for (int i = 0; i < HeroTilesAccess.gridCount(table, c); i++) inGrid[(int) HeroTilesAccess.gridEntry(table, c, i) - 1] = true;
        int onScreen = 0;
        for (int k = 0; k < n; k++) {
            float w = weight(table, k);
            if (!inRay[k] && !inGrid[k]) continue;
            onScreen++;
            assertEquals(w > 0, inRay[k], "volume " + k + " flag " + w + " in the ray's lists");
            assertEquals(w == 0, inGrid[k], "volume " + k + " flag " + w + " in the grid's lists");
        }
        assertTrue(onScreen > 100, "volumes on screen " + onScreen);
    }

    /** Every grid cluster lists a volume once, with slices that reach the cluster's depth bin. */
    @Test
    void gridClustersHoldTheirBins() {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, 150, 7);
        HeroTilesAccess.bin(table, n, RaidTilesTest.view(), true);
        int lists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4, pool = lists + ua.zentix.incoming.client.fx.layer.HeroTiles.GRID_HEADER * 4;
        int clusters = ua.zentix.incoming.client.fx.layer.HeroTiles.GRID_CLUSTERS, perTile = clusters / ua.zentix.incoming.client.fx.layer.HeroTiles.BINS;
        int perBin = 64 / ua.zentix.incoming.client.fx.layer.HeroTiles.BINS, checked = 0;
        for (int c = 0; c < clusters; c++) {
            int first = (int) table[lists + c * 4], count = (int) table[lists + c * 4 + 1], bin = c / perTile;
            int earlier = (int) table[lists + c * 4 + 2];
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (int i = 0; i < count; i++) {
                int v = (int) table[pool + first + i], s0 = (v >> 10) & 63, s1 = v >> 16;
                assertTrue(s1 >= s0, "cluster " + c + " entry " + i + " slices " + s0 + ".." + s1);
                // the walks start each bin at its header's third value: the volumes begun in an earlier bin before it, the bin's own after
                assertTrue(i < earlier ? s0 / perBin < bin : s0 / perBin == bin, "cluster " + c + " (bin " + bin + ", " + earlier
                        + " begun earlier) entry " + i + " begins in slice " + s0);
                assertTrue(s0 / perBin <= bin && s1 / perBin >= bin, "cluster " + c + " (bin " + bin + ") entry slices " + s0 + ".." + s1);
                assertTrue(seen.add(v & 1023), "cluster " + c + " lists volume " + (v & 1023) + " once");
                checked++;
            }
        }
        assertTrue(checked > 10000, "entries " + checked);
    }

    /**
     * A raid seen from 3 km (the far clouds the raid haze once dropped: a Shahed-136 cloud vanished at 0.6 of its life): every
     * volume on screen is listed where it is drawn, nothing is dropped, and the grid reaches past the farthest.
     */
    @Test
    void farCloudsStayDrawn() {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, 150, 5, new net.minecraft.world.phys.Vec3(0, 40, -3000));
        org.joml.Matrix4f view = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 8000f)
                .lookAt(0, 0, 0, 0, -0.01f, 1, 0, 1, 0);
        HeroTilesAccess.bin(table, n, view, true);
        assertTrue(HeroTilesAccess.gridFar() >= 3200, "grid far " + HeroTilesAccess.gridFar());
        assertEquals(0, HeroTilesAccess.gridDropped(), "grid entries dropped");
        boolean[] listed = new boolean[n];
        int tiles = ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_X * ua.zentix.incoming.client.fx.layer.HeroTiles.TILES_Y;
        for (int t = 0; t < tiles; t++)
            for (int i = 0; i < HeroTilesAccess.count(table, t); i++) listed[(int) HeroTilesAccess.entry(table, t, i) - 1] = true;
        for (int c = 0; c < ua.zentix.incoming.client.fx.layer.HeroTiles.GRID_CLUSTERS; c++)
            for (int i = 0; i < HeroTilesAccess.gridCount(table, c); i++) listed[(int) HeroTilesAccess.gridEntry(table, c, i) - 1] = true;
        int drawn = 0;
        for (int k = 0; k < n; k++) if (listed[k]) drawn++;
        assertTrue(drawn > 0.9 * n, "volumes listed from 3 km: " + drawn + " of " + n);
    }

    /** Without the grid (a frame with nuclear matter) every volume keeps the ray (flag 1). */
    @Test
    void withoutTheGridEveryVolumeIsInTheRay() {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, 150, 7);
        HeroTilesAccess.bin(table, n, RaidTilesTest.view(), false);
        for (int k = 0; k < n; k++) assertEquals(1, weight(table, k), 0, "volume " + k);
        assertEquals(0, HeroTilesAccess.gridFar(), 0, "no grid");
    }

    /** Slices follow the grid's boundaries (pall.glsl froxelBoundary), and a packed entry holds its number and slices exactly. */
    @Test
    void entriesHoldTheirSlices() {
        float far = 4096;
        int last = -1;
        double growth = Math.log(far) / 64;
        for (float w = 0; w < far * 1.5f; w += 0.5f + w * 0.01f) {
            int k = HeroTilesAccess.slice(w, far);
            assertTrue(k >= last, "monotonic at " + w);
            last = k;
            if (w > 1.2f && w < far) {
                assertTrue(Math.exp(k * growth) <= w * 1.0001 && w < Math.exp((k + 1) * growth) * 1.0001, "slice " + k + " holds depth " + w);
            }
        }
        assertEquals(0, HeroTilesAccess.slice(0.5f, far));
        assertEquals(63, HeroTilesAccess.slice(far * 2, far));
        for (int id : new int[]{1, 300, 512})
            for (int a = 0; a < 64; a += 7)
                for (int b = a; b < 64; b += 5) {
                    int v = (int) HeroTilesAccess.packed(id, a, b);
                    assertEquals(id, v & 1023);
                    assertEquals(a, (v >> 10) & 63);
                    assertEquals(b, v >> 16);
                }
        assertEquals(256, HeroTilesAccess.farBoundary(10), 0);
        assertEquals(4096, HeroTilesAccess.farBoundary(3000), 0);
        assertEquals(16384, HeroTilesAccess.farBoundary(1e6f), 0);
    }
}
