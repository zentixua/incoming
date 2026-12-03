package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.layer.HeroTiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}) step by step on one pixel's ray, for the review probes:
 * the walk's order (bins front to back, nearest first), its bounds and the bin it stopped in, the found volumes' records, the other
 * crossings' own depth and blur, the gains on the residual, and the stretches between near crossings. The cells hold each grid
 * volume's blur on this ray spread evenly over its span; the truth is each volume's own depth spread evenly over its span. The
 * rule's constants are read from the shader sources, and the sources are checked to hold the rule as mirrored.
 */
final class CarveMirror {
    static final String HERO = "src/main/resources/assets/incoming/shaders/include/hero.glsl";
    static final String LIST = "src/main/resources/assets/incoming/shaders/include/hero_list.glsl";
    /** The grid's slicing (HeroTiles: 64 slices, 4 a bin) at a raid's far boundary, and the view axis of the ray. */
    static final double FAR = 2048, AXIS = 0.9;
    static final int SLICES = 64, PER_BIN = SLICES / HeroTiles.BINS;

    /**
     * A grid volume on the ray: its parts' span [a, b] (ray distance), its noise-free envelope's depth there (env, with its grid
     * weight), its billowed depth at this pixel (own, the truth) and the cells' blur of it at this pixel (blur; the found ones'
     * record of it, heroCarve's five envelope samples, is taken as it).
     */
    record Vol(double a, double b, double env, double own, double blur) {
        int bin() {
            return slice(a * AXIS) / PER_BIN;
        }
    }

    final double visible, trace, clear, opaqueSeen;
    final int foundMost, carveMost, envelopedMost, readsMost, groups;

    CarveMirror() throws IOException {
        String list = Files.readString(Path.of(LIST)), hero = Files.readString(Path.of(HERO));
        for (String line : new String[]{
                "if (reads >= GRID_CARVE_READS || taken >= GRID_CARVE) {",
                "if (smoothDepth <= GRID_VISIBLE) {\n            heroThin(bin, smoothDepth, a, b);\n            blurBin = heroMoments(blurBin, smoothDepth, a, b);",
                "if (enveloped >= GRID_ENVELOPED) {",
                "if (own <= GRID_VISIBLE) {\n            heroThin(bin, own, a, b);\n            blurBin = heroMoments(blurBin, smoothDepth, a, b);",
                "if (found < GRID_FOUND || own > least) {",
                "if (vBin < bin) blurBefore = heroMoments(blurBefore, v.z, v.x, v.y);\n            else blurBin = heroMoments(blurBin, v.z, v.x, v.y);",
                "int group = bin * GRID_THIN_GROUPS / GRID_BINS;",
                "if (stopped) gStopZ = bin == 0 ? 0.0 : froxelBoundary(HeroGridF, float(bin * perBin));",
                "blurBefore += blurBin;\n    blurBin = vec3(0.0);",
                "if (mean + reach > cut) gPastBlur = heroMoments(gPastBlur, blurBefore.x * heroMomentShare(blurBefore, cut, mean + reach),\n                max(mean - reach, cut), mean + reach);",
                "+ gCarve2.w * heroCarveShare(gCarve2, from, t) + gThin0.x * heroMomentShare(gThin0, from, t)",
                "+ gCarve2.z * heroCarveShare(gCarve2, cut, t) + gPastBlur.x * heroMomentShare(gPastBlur, cut, t);\n            depth += max(-log(max(pastSeen, 1e-6)) - blur, 0.0);",
                "float mean = m.y / m.x, reach = sqrt(3.0 * max(m.z / m.x - mean * mean, 0.0)) + 0.5;"})
            assertTrue(hero.contains(line), "the carve's rule as mirrored: " + line);
        visible = constant(list, "GRID_VISIBLE");
        trace = constant(list, "GRID_TRACE");
        clear = constant(list, "GRID_CLEAR");
        opaqueSeen = constant(list, "GRID_OPAQUE_SEEN");
        foundMost = (int) constant(list, "GRID_FOUND");
        carveMost = (int) constant(list, "GRID_CARVE");
        envelopedMost = (int) constant(list, "GRID_ENVELOPED");
        readsMost = (int) constant(list, "GRID_CARVE_READS");
        groups = (int) constant(list, "GRID_THIN_GROUPS");
    }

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

    // the carve's state (hero.glsl globals)
    List<double[]> carve = new ArrayList<>();
    double stopZ = 1e30;
    /** gThin0..3 (by group) and gPastBlur: depth, first and second moments in ray distance. */
    double[] pastBlur = new double[3];
    double[][] thinOwn = new double[0][];
    boolean on, stopped;
    List<Vol> vols;
    /** The crossings the walk took (the probes' truth for the rest past a stop is the cells' blur). */
    final List<Vol> walked = new ArrayList<>();

    /** heroCarve on a ray crossing these grid volumes, the world at ray distance scene. */
    void carve(List<Vol> vols, double scene) {
        this.vols = vols;
        carve.clear();
        walked.clear();
        stopZ = 1e30;
        thinOwn = new double[groups][3];
        pastBlur = new double[3];
        stopped = false;
        double seenAll = cells(scene * AXIS);
        on = seenAll <= clear && seenAll >= opaqueSeen;
        if (!on) return;
        List<Vol> order = new ArrayList<>(vols);
        order.sort(Comparator.comparingInt(Vol::bin).thenComparingDouble(Vol::a));
        int taken = 0, enveloped = 0, reads = 0, bin = -1;
        double[] blurBefore = new double[3], blurBin = new double[3];
        for (Vol v : order) {
            if (v.bin() != bin) {
                bin = v.bin();
                for (int k = 0; k < 3; k++) blurBefore[k] += blurBin[k];
                blurBin = new double[3];
            }
            if (reads >= readsMost || taken >= carveMost) {
                stopped = true;
                break;
            }
            reads++;
            taken++;
            walked.add(v);
            if (v.env <= trace) continue;
            if (v.env <= visible) {
                moments(thinOwn[v.bin() * groups / HeroTiles.BINS], v.env, v.a, v.b);
                moments(blurBin, v.env, v.a, v.b);
                continue;
            }
            if (enveloped >= envelopedMost) {
                stopped = true;
                break;
            }
            enveloped++;
            if (v.own <= visible) {
                moments(thinOwn[v.bin() * groups / HeroTiles.BINS], v.own, v.a, v.b);
                moments(blurBin, v.env, v.a, v.b);
                continue;
            }
            if (carve.size() < foundMost) {
                carve.add(new double[]{v.a, v.b, v.blur, v.own});
                continue;
            }
            // the records keep the largest own: the least of them and the new one goes to the moments (the new one with its
            // envelope's blur: its cells' blur is taken only for a record)
            double[] out = {v.a, v.b, v.env, v.own};
            int least = 0;
            for (int k = 1; k < carve.size(); k++) if (carve.get(k)[3] < carve.get(least)[3]) least = k;
            if (carve.get(least)[3] < v.own) out = carve.set(least, new double[]{v.a, v.b, v.blur, v.own});
            int outBin = Math.min(slice(out[0] * AXIS) / PER_BIN, HeroTiles.BINS - 1);
            moments(thinOwn[outBin * groups / HeroTiles.BINS], out[3], out[0], out[1]);
            moments(outBin < bin ? blurBefore : blurBin, out[2], out[0], out[1]);
        }
        if (!stopped) return;
        stopZ = bin == 0 ? 0 : boundary(bin * PER_BIN);
        double cut = stopZ / AXIS;
        pastBlur = blurBin.clone();
        if (blurBefore[0] > 1e-6) {
            double mean = blurBefore[1] / blurBefore[0], reach = Math.sqrt(3 * Math.max(blurBefore[2] / blurBefore[0] - mean * mean, 0)) + 0.5;
            if (mean + reach > cut) moments(pastBlur, blurBefore[0] * momentShare(blurBefore, cut, mean + reach), Math.max(mean - reach, cut),
                    mean + reach);
        }
    }

    /** heroGridTo on stretch [from, t): the grid's drawn transmittance there. */
    double gridTo(double from, double t) {
        double before = cells(from * AXIS), g = cells(t * AXIS), seen = Math.clamp(g / before, 0, 1);
        if (!on) return seen;
        double depth = 0;
        for (double[] g0 : thinOwn) depth += g0[0] * momentShare(g0, from, t);
        for (double[] c : carve) depth += c[3] * share(c, from, t);
        double cut = Math.clamp(stopZ / AXIS, from, t);
        if (cut < t) {
            double pastSeen = cut > from ? Math.clamp(g / Math.max(cells(cut * AXIS), 1e-6), 0, 1) : seen;
            double blur = pastBlur[0] * momentShare(pastBlur, cut, t);
            for (double[] c : carve) blur += c[2] * share(c, cut, t);
            depth += Math.max(-Math.log(Math.max(pastSeen, 1e-6)) - blur, 0);
        }
        return Math.exp(-Math.min(depth, 30));
    }

    /** heroMoments: matter of depth d even over [a, b] added to moments m. */
    static void moments(double[] m, double d, double a, double b) {
        double c = 0.5 * (a + b), h = b - a;
        m[0] += d;
        m[1] += d * c;
        m[2] += d * (c * c + h * h / 12);
    }

    /** heroMomentShare: share of the matter in moments m between from and t. */
    static double momentShare(double[] m, double from, double t) {
        if (m[0] <= 1e-6) return 0;
        double mean = m[1] / m[0], reach = Math.sqrt(3 * Math.max(m[2] / m[0] - mean * mean, 0)) + 0.5;
        return Math.clamp((t - mean + reach) / (2 * reach), 0, 1) - Math.clamp((from - mean + reach) / (2 * reach), 0, 1);
    }

    /** The grid's drawn transmittance on the whole ray (no near crossing), and the truth. */
    double[] whole(List<Vol> vols, double scene) {
        carve(vols, scene);
        return new double[]{gridTo(0, scene), Math.exp(-truth(vols, 0, scene))};
    }

    /** heroCarveShare: share of a record's span between ray distances from and t. */
    static double share(double[] c, double from, double t) {
        double len = Math.max(c[1] - c[0], 1e-3);
        return Math.clamp((t - c[0]) / len, 0, 1) - Math.clamp((from - c[0]) / len, 0, 1);
    }

    /** The cells' transmittance from the eye to view depth z (froxelNear's a): each volume's blur spread over its span. */
    double cells(double z) {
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

    static double constant(String source, String name) {
        Matcher m = Pattern.compile("const (?:int|float) " + name + " = ([0-9.]+);").matcher(source);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }
}
