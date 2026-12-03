package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.fx.layer.HeroTilesAccess;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The screen grid's review (fxgrid): each test reproduced a defect on the reviewed head and guards its fix.
 */
class ScreenGridReviewProbeTest {
    static final int BASE = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;

    /**
     * The composite splits the volumes' matter at a see-through surface (pane, water) by the length of their boxes in front of it
     * ({@code hero_list.glsl heroBoxesTo}). The volumes' ray output holds every grid volume too (heroGridTo), so the split reads the
     * ray's tile lists and the grid's clusters of the pixel's tile: every volume the ray draws is seen by it (with the ray's lists
     * alone, 83 % of a raid's volume-tile pairs were not, and grid clouds in front of a pane were laid behind it).
     */
    @Test
    void theSurfaceSplitSeesEveryVolumeTheRayDraws() {
        // the raid seen from inside (RaidTilesTest's view), and from 2 km off across level ground or water, looking level
        int a = split(new net.minecraft.world.phys.Vec3(0, 100, 0), RaidTilesTest.view(), "inside");
        int b = split(new net.minecraft.world.phys.Vec3(0, 30, -1800), new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f,
                0.05f, 8000f).lookAt(0, 0, 0, 0, -0.03f, 1, 0, 1, 0), "2 km");
        assertEquals(0, a + b, "volumes the ray draws (through the grid) that the surface split does not see");
    }

    private static int split(net.minecraft.world.phys.Vec3 eye, org.joml.Matrix4f view, String name) {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, 150, 7, eye);
        int tiles = HeroTiles.TILES_X * HeroTiles.TILES_Y;
        // every volume's tiles: the ray's lists without the grid
        HeroTilesAccess.reset();
        HeroTilesAccess.bin(table, n, view, 10, false, false);
        Set<Integer>[] all = lists(table, tiles);
        HeroTilesAccess.reset();
        HeroTilesAccess.bin(table, n, view, 10, true, false);
        Set<Integer>[] ray = lists(table, tiles);
        // the grid's clusters of each tile's grid tile (two by two of the ray's), any bin
        for (int t = 0; t < tiles; t++) {
            int gx = (t % HeroTiles.TILES_X) / 2, gy = (t / HeroTiles.TILES_X) / 2;
            for (int bin = 0; bin < HeroTiles.BINS; bin++) {
                int c = (bin * HeroTiles.GRID_TY + gy) * HeroTiles.GRID_TX + gx;
                for (int i = 0; i < HeroTilesAccess.gridCount(table, c); i++) ray[t].add((int) HeroTilesAccess.gridEntry(table, c, i));
            }
        }
        int blind = 0, partial = 0, missing = 0, drawn = 0, covered = 0;
        for (int t = 0; t < tiles; t++) {
            int unseen = 0;
            if (!all[t].isEmpty()) covered++;
            for (int id : all[t]) {
                float w = table[BASE + (id - 1) * HeroShape.TEXELS * 4 + 47];
                drawn++;
                if (w < 1 && !ray[t].contains(id)) unseen++;
            }
            missing += unseen;
            if (!all[t].isEmpty() && ray[t].isEmpty()) blind++;
            else if (unseen > 0) partial++;
        }
        System.out.printf(Locale.ROOT, "%s: %d volumes; tiles with volumes %d, with no box for the surface split %d, split by part of"
                + " their volumes %d; volume-tile pairs drawn by the grid and unseen by heroBoxesTo: %d of %d%n", name, n, covered, blind,
                partial, missing, drawn);
        return missing;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Set<Integer>[] lists(float[] table, int tiles) {
        Set<Integer>[] s = new Set[tiles];
        for (int t = 0; t < tiles; t++) {
            s[t] = new HashSet<>();
            for (int i = 0; i < HeroTilesAccess.count(table, t); i++) s[t].add((int) HeroTilesAccess.entry(table, t, i));
        }
        return s;
    }

    /**
     * Many thin volumes on a ray (an old raid's spread haze, each under GRID_VISIBLE) keep their matter (they were all dropped),
     * alone, behind a found cloud, and past GRID_FOUND found ones ({@link CarveMirror}; the cells hold each volume's matter exactly:
     * no blur, no history).
     */
    @Test
    void theCarveKeepsThinVolumesMatter() throws IOException {
        CarveMirror m = new CarveMirror();
        double[][] cases = {
                {0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025},
                {0.5, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025, 0.025},
                {0.5, 0.4, 0.3, 0.2, 0.025, 0.025},
        };
        StringBuilder bad = new StringBuilder();
        for (double[] taus : cases) {
            List<CarveMirror.Vol> vols = new ArrayList<>();
            for (int i = 0; i < taus.length; i++) vols.add(new CarveMirror.Vol(100 + 30 * i, 120 + 30 * i, taus[i], taus[i], taus[i]));
            double[] r = m.whole(vols, 2000);
            System.out.printf(Locale.ROOT, "%d volumes: transmittance %.3f, carved %.3f%n", taus.length, r[1], r[0]);
            if (Math.abs(r[0] - r[1]) > 0.02) bad.append(String.format(Locale.ROOT, " [%.3f drawn %.3f]", r[1], r[0]));
        }
        assertTrue(bad.isEmpty(), "carved transmittance off the cells' matter:" + bad);
    }

    /**
     * Mirror of the ray/grid crossfade: the ray draws a crossfading volume at its weight w of its depth ({@code heroMarch}: T^w),
     * the grid at 1 − w of its density ({@code heroGridCell}): their product is the volume's whole transmittance (an opacity share
     * in the ray thinned a cloud across the band: τ 3 at w 0.5 let 0.117 through for 0.050).
     */
    @Test
    void theCrossfadeKeepsAVolumeWhole() throws IOException {
        String hero = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/hero.glsl"));
        assertTrue(hero.contains("trn = pow(max(tr, 1e-6), near)"), "heroMarch scales the volume's depth by its ray weight");
        StringBuilder bad = new StringBuilder();
        for (double tau : new double[]{0.3, 1, 3}) {
            double t = Math.exp(-tau);
            for (double w = 0; w <= 1.0001; w += 0.25) {
                double both = Math.pow(t, w) * Math.exp(-(1 - w) * tau);
                if (Math.abs(both - t) > 0.02) bad.append(String.format(Locale.ROOT, " [tau %.1f w %.2f: %.3f for %.3f]", tau, w, both, t));
            }
        }
        assertTrue(bad.isEmpty(), "crossfading volume's transmittance:" + bad);
    }

    /**
     * The binning's client-thread cost with and without the grid's cluster lists (16 depth bins × 144 tiles, two passes) at a raid
     * seen from inside: the lists grow with the strikes' boxes × the bins they reach. Prints only (a timing, not a pass/fail).
     */
    @Test
    void binningCost() {
        for (int strikes : new int[]{40, 150, 300}) {
            float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
            int n = RaidTilesTest.raid(table, strikes, 7);
            double[] ms = new double[2];
            for (int g = 0; g < 2; g++) {
                for (int rep = 0; rep < 30; rep++) HeroTilesAccess.bin(table, n, RaidTilesTest.view(), 10, g == 1, false);
                long t0 = System.nanoTime();
                for (int rep = 0; rep < 50; rep++) HeroTilesAccess.bin(table, n, RaidTilesTest.view(), 10, g == 1, false);
                ms[g] = (System.nanoTime() - t0) * 1e-6 / 50;
            }
            System.out.printf(Locale.ROOT, "%d strikes (%d volumes): binning %.2f ms without the grid, %.2f ms with it%n", strikes, n, ms[0], ms[1]);
        }
    }
}
