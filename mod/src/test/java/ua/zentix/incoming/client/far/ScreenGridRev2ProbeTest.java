package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.fx.layer.HeroTilesAccess;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Second review round of the screen grid (fxgrid 2d10f719c): probes of what the round-one fixes changed.
 */
class ScreenGridRev2ProbeTest {
    static final String HERO = "src/main/resources/assets/incoming/shaders/include/hero.glsl";
    static final String LIST = "src/main/resources/assets/incoming/shaders/include/hero_list.glsl";

    /**
     * Mirror of {@code hero.glsl heroCarve} + {@code heroGridTo} on one grid stretch at a pixel inside a grid cloud's noise-free
     * envelope (which reaches the billows' extent, gReach: 1.32 cap radii at erosion 0.55) but where its billowed matter is not
     * (the margin past the billows, a gap between them): heroCarveHere gives h = 0. The truth on this ray is clear air; the cells
     * hold their blur of the cloud there (a cell 12-16 px wide straddles the silhouette). The fix of the thin-matter finding counts
     * such a crossing as "kept" (h under GRID_VISIBLE), which turns gCarveAll off, so the stretch keeps the cells' whole depth: every
     * grid cloud gets back the cell-sized halo the carve exists to remove (in the margin ring alone, 43-55 % of its envelope's disc).
     * The reviewed head before the fix ({@code continue}, gCarveAll = !stopped) drew the ray clear.
     */
    @Test
    void theCarveKeepsSilhouettesSharp() throws IOException {
        String hero = Files.readString(Path.of(HERO)), list = Files.readString(Path.of(LIST));
        double visible = constant(list, "GRID_VISIBLE"), trace = constant(list, "GRID_TRACE"), opaqueSeen = constant(list, "GRID_OPAQUE_SEEN");
        // the shader's branch after the billowed check: does a crossing with envelope and no billows here count as kept?
        Matcher m = Pattern.compile("float h = heroCarveHere\\(dir, a, b\\);\\s*if \\(h \\* \\(b - a\\) <= GRID_VISIBLE\\) \\{\\s*kept \\+= 1;")
                .matcher(hero);
        boolean keptOnBillowGap = m.find();
        boolean keepsRestWhenKept = hero.contains("gCarveAll = enveloped == 0 && kept == 0 || !stopped && kept == 0;");
        // one grid cloud on the ray: envelope depth on the ray 0.6 (env, three samples summed × span = 1.8), billowed depth 0;
        // the cells' depth at this pixel (their blur of the cloud's billows in a cell straddling the silhouette) 0.5
        double envSum = 3 * 0.6, h = 0, cells = 0.5;
        double seen = Math.exp(-cells);
        double drawn = seen;
        if (seen <= 0.999 && seen >= opaqueSeen) {
            int kept = 0, enveloped = 0;
            boolean stopped = false;
            double own = 0, blur = 0;
            if (envSum > trace) {
                if (envSum <= visible) kept++;
                else {
                    enveloped++;
                    if (h <= visible) {
                        if (keptOnBillowGap) kept++;
                    }
                }
            }
            boolean all = keepsRestWhenKept ? (enveloped == 0 && kept == 0 || !stopped && kept == 0) : !stopped;
            double rest = all ? 0 : Math.max(cells - blur, 0);
            drawn = Math.exp(-(rest + own));
        }
        System.out.printf(Locale.ROOT, "pixel in a grid cloud's envelope margin, no billows on its ray: cells' transmittance %.3f, drawn %.3f"
                + " (clear air 1.000)%n", seen, drawn);
        assertTrue(drawn > 0.98, String.format(Locale.ROOT, "the cells' blur kept beside the billows: transmittance %.3f for 1.000", drawn));
    }

    /**
     * Mirror of the grid walk {@code hero_list.glsl heroBoxesTo} adds to the composite's surface split (every full-resolution pixel
     * behind a pane or water, or at the dust wave's entry, with volumes on its ray): entries listed again in a later bin are read
     * and skipped without counting toward HERO_LIST_SCAN, so the loop's length is bounded only by the clusters' lists: inside a
     * 150-300 strike raid a pixel reads 450 texels on average, up to 940, against at most 193 for the ray's own lists' part (64
     * entries, three reads each); the GPU cost is unmeasured here. The same cap leaves 41-67 % of a tile's grid volumes out of the
     * split (nearest first, so the share in front leans to the front).
     */
    @Test
    void surfaceSplitGridWalkLength() {
        int most = 0;
        org.joml.Matrix4f far = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 8000f)
                .lookAt(0, 0, 0, 0, -0.03f, 1, 0, 1, 0);
        for (int strikes : new int[]{150, 300}) {
            most = Math.max(most, walk(strikes, new net.minecraft.world.phys.Vec3(0, 100, 0), RaidTilesTest.view(), "inside"));
            most = Math.max(most, walk(strikes, new net.minecraft.world.phys.Vec3(0, 30, -1800), far, "2 km"));
        }
        assertTrue(most <= 3 * 64 + HeroTiles.BINS, "grid walk texel reads a composite pixel, at most " + most);
    }

    private static int walk(int strikes, net.minecraft.world.phys.Vec3 eye, org.joml.Matrix4f view, String name) {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, strikes, 7, eye);
        HeroTilesAccess.reset();
        HeroTilesAccess.bin(table, n, view, 10, true, false);
        int scanMost = 64, perBin = 64 / HeroTiles.BINS, tiles = 0, most = 0, unseen = 0, listed = 0;
        long reads = 0;
        for (int gy = 0; gy < HeroTiles.GRID_TY; gy++)
            for (int gx = 0; gx < HeroTiles.GRID_TX; gx++) {
                int r = 0, scanned = 0;
                outer:
                for (int bin = 0; bin < HeroTiles.BINS; bin++) {
                    int c = (bin * HeroTiles.GRID_TY + gy) * HeroTiles.GRID_TX + gx;
                    r++;
                    for (int j = 0; j < HeroTilesAccess.gridCount(table, c); j++) {
                        if (scanned >= scanMost) break outer;
                        r++;
                        int x = raw(table, c, j);
                        if (((x >> 10) & 63) / perBin != bin) continue;
                        scanned++;
                        r += 2;
                    }
                }
                java.util.Set<Integer> ids = new java.util.HashSet<>();
                for (int bin = 0; bin < HeroTiles.BINS; bin++) {
                    int c = (bin * HeroTiles.GRID_TY + gy) * HeroTiles.GRID_TX + gx;
                    for (int j = 0; j < HeroTilesAccess.gridCount(table, c); j++) ids.add(raw(table, c, j) & 1023);
                }
                if (r <= HeroTiles.BINS) continue;
                tiles++;
                reads += r;
                most = Math.max(most, r);
                unseen += Math.max(ids.size() - scanned, 0);
                listed += ids.size();
            }
        System.out.printf(Locale.ROOT, "%s, %d strikes: grid walk texel reads a pixel, mean %.0f over %d tiles with volumes, most %d; grid volumes past HERO_LIST_SCAN"
                + " %d of %d%n", name,
                strikes, (double) reads / Math.max(tiles, 1), tiles, most, unseen, listed);
        return most;
    }

    /** Grid cluster c's entry j as packed (volume + 1, first and last slice). */
    private static int raw(float[] table, int c, int j) {
        int lists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4;
        return (int) table[lists + HeroTiles.GRID_HEADER * 4 + (int) table[lists + c * 4] + j];
    }

    private static double constant(String source, String name) {
        Matcher m = Pattern.compile("const (?:int|float) " + name + " = ([0-9.]+);").matcher(source);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }
}
