package ua.zentix.incoming.client.far;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.fx.layer.HeroTilesAccess;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Third review round of the screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}, rule "each volume's own depth
 * where the walk saw every crossing, the cells' depth less the found ones' blur past the bin a cap stopped it in (gStopZ)").
 * The mirror below is the shader's algorithm step by step on one pixel's ray: the walk's order (bins front to back, nearest first),
 * its caps and their gStopZ, gHaze's one weighted place, and heroGridTo's stretches between near crossings with its zA/past/pastBlur
 * terms. The cells hold each grid volume's blur on this ray spread evenly over its span; the truth is each volume's own depth spread
 * evenly over its span. The rule's constants are read from the shader sources.
 */
class ScreenGridRev3ProbeTest {
    static final String HERO = "src/main/resources/assets/incoming/shaders/include/hero.glsl";
    static final String LIST = "src/main/resources/assets/incoming/shaders/include/hero_list.glsl";
    /** The grid's slicing (HeroTiles: GRID_NEAR 1, 64 slices, 4 a bin) at a raid's far boundary, and the view axis of the ray. */
    static final double FAR = 2048, AXIS = 0.9;
    static final int SLICES = 64, PER_BIN = SLICES / HeroTiles.BINS;

    static double growth() {
        return Math.log(FAR) / SLICES;
    }

    /** pall.glsl froxelBoundary: view depth of slice boundary k (0 at the eye). */
    static double boundary(int k) {
        return k <= 0 ? 0 : Math.exp(k * growth());
    }

    /** HeroTiles.slice of view depth w. */
    static int slice(double w) {
        return w <= 1 ? 0 : Math.min((int) Math.floor(Math.log(w) / growth()), SLICES - 1);
    }

    /**
     * A grid volume on the ray: its parts' span [a, b] (ray distance), its noise-free envelope's depth there (env), its billowed
     * depth at this pixel (own, the truth) and the cells' blur of it at this pixel (blur: what the cells hold of it on this ray; the
     * found ones' y, heroCarve's five envelope samples, is taken as it).
     */
    record Vol(double a, double b, double env, double own, double blur) {
        int bin() {
            return slice(a * AXIS) / PER_BIN;
        }
    }

    // the carve's state (hero.glsl globals)
    double[][] carve;
    int found;
    double hazeX, hazeY, stopZ;

    void heroCarve(List<Vol> vols, double visible, double trace, int foundMost, int carveMost, int envelopedMost) {
        List<Vol> order = new ArrayList<>(vols);
        order.sort(Comparator.comparingInt(Vol::bin).thenComparingDouble(Vol::a));
        carve = new double[3][];
        found = 0;
        hazeX = -1;
        hazeY = 0;
        stopZ = 1e30;
        int taken = 0, enveloped = 0;
        boolean stopped = false;
        for (Vol v : order) {
            if (taken >= carveMost || found >= foundMost) {
                stopped = true;
                stopZ = v.bin() == 0 ? 0 : boundary(v.bin() * PER_BIN);
                break;
            }
            taken++;
            // env: three envelope samples summed × span = 3 × its depth
            if (3 * v.env <= trace) continue;
            if (3 * v.env <= visible) {
                haze(v.env, 0.5 * (v.a + v.b));
                continue;
            }
            if (enveloped >= envelopedMost) {
                stopped = true;
                stopZ = v.bin() == 0 ? 0 : boundary(v.bin() * PER_BIN);
                break;
            }
            enveloped++;
            if (v.own <= visible) {
                haze(v.own, 0.5 * (v.a + v.b));
                continue;
            }
            carve[found++] = new double[]{0.5 * (v.a + v.b), v.blur, v.own};
        }
        if (!stopped) stopZ = 1e30;
    }

    void haze(double d, double at) {
        hazeX = (Math.max(hazeX, 0) * hazeY + at * d) / Math.max(hazeY + d, 1e-9);
        hazeY += d;
    }

    /** The cells' transmittance from the eye to view depth z (froxelNear's a): each volume's blur spread over its span. */
    static double cells(List<Vol> vols, double z) {
        double tau = 0;
        for (Vol v : vols) tau += v.blur * overlap(v, z / AXIS);
        return Math.exp(-tau);
    }

    static double truth(List<Vol> vols, double from, double t) {
        double tau = 0;
        for (Vol v : vols) tau += v.own * (overlap(v, t) - overlap(v, from));
        return tau;
    }

    /** Share of v's span in front of ray distance t. */
    static double overlap(Vol v, double t) {
        return Math.clamp((t - v.a) / (v.b - v.a), 0, 1);
    }

    /** heroGridTo on stretch [from, t): the carved transmittance of the grid there. */
    double heroGridTo(List<Vol> vols, double from, double t) {
        double before = cells(vols, from * AXIS), g = cells(vols, t * AXIS);
        double seen = Math.clamp(g / before, 0, 1), own = 0;
        for (int i = 0; i < found; i++) if (carve[i][0] >= from && carve[i][0] < t) own += carve[i][2];
        double zA = Math.max(from * AXIS, stopZ), rest = 0;
        if (zA < t * AXIS) {
            double past = seen;
            if (zA > from * AXIS) past = Math.clamp(g / Math.max(cells(vols, zA), 1e-6), 0, 1);
            double pastBlur = 0;
            for (int i = 0; i < found; i++)
                if (carve[i][0] >= from && carve[i][0] < t && carve[i][0] * AXIS >= stopZ) pastBlur += carve[i][1];
            rest = Math.max(-Math.log(Math.max(past, 1e-6)) - pastBlur, 0);
        }
        if (hazeX >= from && hazeX < t && hazeX * AXIS < stopZ) own += hazeY;
        return Math.exp(-Math.min(rest + own, 30));
    }

    double visible, trace;
    int foundMost, carveMost, envelopedMost;

    void constants() throws IOException {
        String list = Files.readString(Path.of(LIST)), hero = Files.readString(Path.of(HERO));
        // the shader's rule as mirrored: a stop keeps the cells from the bin it stopped in, gHaze one place, zA/past/pastBlur
        assertTrue(hero.contains("gStopZ = bin == 0 ? 0.0 : froxelBoundary(HeroGridF, float(bin * perBin));")
                && hero.contains("gHaze = vec2((max(gHaze.x, 0.0) * gHaze.y + at * d) / max(gHaze.y + d, 1e-9), gHaze.y + d);")
                && hero.contains("gCarve0.x * axis >= gStopZ) pastBlur += gCarve0.y;")
                && hero.contains("if (gHaze.x >= from && gHaze.x < t && gHaze.x * axis < gStopZ) own += gHaze.y;"), "the carve as mirrored here");
        visible = constant(list, "GRID_VISIBLE");
        trace = constant(list, "GRID_TRACE");
        foundMost = (int) constant(list, "GRID_FOUND");
        carveMost = (int) constant(list, "GRID_CARVE");
        envelopedMost = (int) constant(list, "GRID_ENVELOPED");
    }

    /** Grid transmittance on the whole ray (one stretch, no near crossing), drawn and true. */
    double[] whole(List<Vol> vols, double scene) {
        heroCarve(vols, visible, trace, foundMost, carveMost, envelopedMost);
        return new double[]{heroGridTo(vols, 0, scene), Math.exp(-truth(vols, 0, scene))};
    }

    /**
     * A cap's stop keeps the cells' depth from the start of the bin it stopped in: every grid cloud there and behind keeps its cells'
     * blur, the halo the rule removes where nothing stopped. The walk stops at the first box after GRID_FOUND volumes with billowed
     * depth over GRID_VISIBLE (0.03), so three plume edges a few per cent deep stop it and hide nothing. Ray: thin plume edges found
     * (billowed depth 0.05 each), the margin of a cloud (envelope on the ray, no billows: cells' blur 0.5, the rev-2 probe's halo)
     * and one more box. (a) the margin seen before the stop in the bin it stopped in (it is known to be a gap); (b) the margin right
     * behind the third edge. Truth 0.861 both; the margin alone, no stop: 1.000.
     */
    @Test
    void aStopKeepsNoHaloBehindThinFoundOnes() throws IOException {
        constants();
        double s12 = boundary(12 * PER_BIN) / AXIS;
        List<List<Vol>> rays = List.of(
                List.of(new Vol(120, 140, 0.05, 0.05, 0.05), new Vol(150, 170, 0.05, 0.05, 0.05), new Vol(s12 + 20, s12 + 80, 0.6, 0, 0.5),
                        new Vol(s12 + 25, s12 + 45, 0.05, 0.05, 0.05), new Vol(s12 + 30, s12 + 90, 0.0, 0, 0)),
                List.of(new Vol(120, 140, 0.05, 0.05, 0.05), new Vol(150, 170, 0.05, 0.05, 0.05), new Vol(180, 200, 0.05, 0.05, 0.05),
                        new Vol(s12 + 20, s12 + 80, 0.6, 0, 0.5), new Vol(s12 + 30, s12 + 90, 0.0, 0, 0)));
        StringBuilder bad = new StringBuilder();
        String[] names = {"(a) margin seen in the stop's bin", "(b) margin behind three thin edges"};
        for (int i = 0; i < rays.size(); i++) {
            double[] r = whole(rays.get(i), 2000);
            System.out.printf(Locale.ROOT, "%s: grid transmittance drawn %.3f, true %.3f%n", names[i], r[0], r[1]);
            if (Math.abs(r[0] - r[1]) > 0.05) bad.append(String.format(Locale.ROOT, " [%s: %.3f for %.3f]", names[i], r[0], r[1]));
        }
        assertTrue(bad.isEmpty(), "halo kept past a stop:" + bad);
    }

    /**
     * A found volume whose span crosses the start of the bin the walk stopped in: its blur there is subtracted whole when its span's
     * middle is past gStopZ and not at all when in front, so across the cloud a seam follows the line where its middle crosses the
     * bin boundary. Ray: two thin found in front, a cloud (own depth 1.0, cells' blur 1.0) a quarter or three quarters across the
     * boundary, then a box beginning in that bin (stop).
     */
    @Test
    void aFoundVolumeAcrossTheStopBinHasNoSeam() throws IOException {
        constants();
        double s = boundary(13 * PER_BIN) / AXIS;
        StringBuilder bad = new StringBuilder();
        for (double share : new double[]{0.25, 0.45, 0.55, 0.75}) {
            // the cloud's span 60 m, `share` of it past the bin boundary
            double a = s - 60 * (1 - share), b = s + 60 * share;
            List<Vol> vols = List.of(new Vol(100, 120, 0.1, 0.1, 0.1), new Vol(130, 150, 0.1, 0.1, 0.1),
                    new Vol(a, b, 1.0, 1.0, 1.0), new Vol(s + 5, s + 40, 0.0, 0, 0));
            double[] r = whole(vols, 4000);
            System.out.printf(Locale.ROOT, "found cloud %.0f %% past the stop bin's start: drawn %.3f, true %.3f%n", 100 * share, r[0], r[1]);
            if (Math.abs(r[0] - r[1]) > 0.05) bad.append(String.format(Locale.ROOT, " [%.0f %%: %.3f for %.3f]", 100 * share, r[0], r[1]));
        }
        assertTrue(bad.isEmpty(), "found cloud across the stop bin's boundary:" + bad);
    }

    /**
     * gHaze draws every thin crossing at one depth-weighted place: with a near volume (ray-marched, opaque) between them, the haze in
     * front of it is drawn behind it, or the haze behind in front. Ray: twelve thin crossings of depth 0.025 (an old raid's spread
     * haze, the round-one case), five in front of a near cloud of optical depth 3 and seven behind; the grid's transmittance in front
     * of the near cloud (what veils it) against the truth.
     */
    @Test
    void thinMatterKeepsItsSideOfANearVolume() throws IOException {
        constants();
        List<Vol> vols = new ArrayList<>();
        for (int i = 0; i < 5; i++) vols.add(new Vol(200 + 40 * i, 230 + 40 * i, 0.025, 0.025, 0.025));
        for (int i = 0; i < 7; i++) vols.add(new Vol(700 + 40 * i, 730 + 40 * i, 0.025, 0.025, 0.025));
        double entry = 500;
        heroCarve(vols, visible, trace, foundMost, carveMost, envelopedMost);
        double front = heroGridTo(vols, 0, entry), frontTrue = Math.exp(-truth(vols, 0, entry));
        System.out.printf(Locale.ROOT, "haze in front of a near cloud: grid transmittance drawn %.3f, true %.3f (gHaze at %.0f m, near cloud at %.0f m)%n",
                front, frontTrue, hazeX, entry);
        assertTrue(Math.abs(front - frontTrue) <= 0.05, String.format(Locale.ROOT, "thin matter on the wrong side of a near volume: %.3f for %.3f",
                front, frontTrue));
    }

    /**
     * The carve's per-pixel walk on a raid's grid lists (RaidTilesTest raids, the shader's bins, box tests and weights; no densities,
     * so "taken" counts box crossings, each a heroLoad, heroChord and three envelope samples in the shader): list entries read and
     * boxes taken a ray, against GRID_CARVE 64 and 160. Prints only; the walk's reads have no bound of their own.
     */
    @Test
    void carveWalkCost() throws IOException {
        constants();
        Matrix4f far = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 8000f).lookAt(0, 0, 0, 0, -0.03f, 1, 0, 1, 0);
        for (int strikes : new int[]{150, 300}) {
            walk(strikes, new net.minecraft.world.phys.Vec3(0, 100, 0), RaidTilesTest.view(), "inside");
            walk(strikes, new net.minecraft.world.phys.Vec3(0, 30, -1800), far, "2 km");
            walk(strikes, new net.minecraft.world.phys.Vec3(0, 2, -400), new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f,
                    8000f).lookAt(0, 0, 0, 0, 0.25f, 1, 0, 1, 0), "under the base, 400 m");
        }
    }

    private void walk(int strikes, net.minecraft.world.phys.Vec3 eye, Matrix4f view, String name) {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = RaidTilesTest.raid(table, strikes, 7, eye);
        HeroTilesAccess.reset();
        HeroTilesAccess.bin(table, n, view, 10, true, false);
        double gridFar = HeroTilesAccess.gridFar();
        if (gridFar <= 0) return;
        double growth = Math.log(gridFar) / SLICES;
        Matrix4f inv = new Matrix4f(view).invert();
        Vector3f forward = new Vector3f();
        {
            Vector4f p = new Vector4f(0, 0, 1, 1);
            inv.transform(p);
            forward.set(p.x / p.w, p.y / p.w, p.z / p.w).normalize();
        }
        int base = MushroomField.HERO_ROW * MushroomField.WIDTH * 4, lists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4;
        long rays = 0, reads = 0, taken64 = 0, taken160 = 0, over64 = 0, over160 = 0, withAny = 0;
        int mostReads = 0, mostTaken = 0;
        for (int py = 0; py < 180; py++)
            for (int px = 0; px < 320; px++) {
                float nx = (px + 0.5f) / 320 * 2 - 1, ny = (py + 0.5f) / 180 * 2 - 1;
                Vector4f p = new Vector4f(nx, ny, 1, 1);
                inv.transform(p);
                Vector3f dir = new Vector3f(p.x / p.w, p.y / p.w, p.z / p.w).normalize();
                double axis = Math.max(dir.dot(forward), 1e-3);
                // the ground at y 0 (eye-relative −eye.y), else the world's far end
                double scene = dir.y < -1e-4 ? -eye.y / dir.y : 1e9;
                double farZ = Math.min(scene * axis, gridFar);
                int last = farZ < Math.exp(growth) ? 0 : Math.min((int) Math.floor(Math.log(farZ) / growth), SLICES - 1);
                int gx = Math.clamp((int) Math.floor((nx * 0.5 + 0.5) * HeroTiles.GRID_TX), 0, HeroTiles.GRID_TX - 1);
                int gy = Math.clamp((int) Math.floor((ny * 0.5 + 0.5) * HeroTiles.GRID_TY), 0, HeroTiles.GRID_TY - 1);
                int r = 0, taken = 0;
                for (int bin = 0; bin <= last / PER_BIN; bin++) {
                    int c = (bin * HeroTiles.GRID_TY + gy) * HeroTiles.GRID_TX + gx;
                    r++;
                    int first = (int) table[lists + c * 4], count = (int) table[lists + c * 4 + 1];
                    for (int i = 0; i < count; i++) {
                        r++;
                        int x = (int) table[lists + HeroTiles.GRID_HEADER * 4 + first + i];
                        int e = (x & 1023) - 1, s0 = (x >> 10) & 63;
                        if (e < 0 || e >= n || s0 > last || s0 / PER_BIN != bin) continue;
                        int at = base + e * HeroShape.TEXELS * 4;
                        double[] sp = box(dir, table, at);
                        double a = Math.max(sp[0], 0), b = Math.min(sp[1], scene);
                        if (b <= a) continue;
                        if (table[at + 31] * (1 - table[at + 47]) <= 0) continue;
                        taken++;
                    }
                }
                rays++;
                if (r > HeroTiles.BINS) withAny++;
                reads += r;
                mostReads = Math.max(mostReads, r);
                mostTaken = Math.max(mostTaken, taken);
                taken64 += Math.min(taken, 64);
                taken160 += Math.min(taken, 160);
                if (taken > 64) over64++;
                if (taken > 160) over160++;
            }
        System.out.printf(Locale.ROOT, "%s, %d strikes: rays %d (%d with grid lists); entries read a ray mean %.0f, most %d; boxes taken a ray mean"
                        + " %.1f (cap 64) / %.1f (cap 160), most %d; rays past 64 boxes %.1f %%, past 160 %.1f %%%n", name, strikes, rays, withAny,
                (double) reads / rays, mostReads, (double) taken64 / rays, (double) taken160 / rays, mostTaken, 100.0 * over64 / rays,
                100.0 * over160 / rays);
    }

    /** pall.glsl pallBox on texels 10 (lo) and 11 (hi) of the row at {@code at}. */
    private static double[] box(Vector3f dir, float[] t, int at) {
        double[] d = {dir.x, dir.y, dir.z}, lo = {t[at + 40], t[at + 41], t[at + 42]}, hi = {t[at + 44], t[at + 45], t[at + 46]};
        double t0 = 0, t1 = Double.MAX_VALUE;
        for (int k = 0; k < 3; k++) {
            double inv = 1.0 / (d[k] == 0 ? 1e-6 : d[k]), a = lo[k] * inv, b = hi[k] * inv;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
        }
        return new double[]{t0, t1};
    }

    private static double constant(String source, String name) {
        Matcher m = Pattern.compile("const (?:int|float) " + name + " = ([0-9.]+);").matcher(source);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }
}
