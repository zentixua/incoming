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
 * The screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}) step by step on one pixel's ray, for the review probes
 * and the random rays: the near crossings' entries that cut the ray into stretches, the walk's order (bins front to back, nearest
 * first), its bounds and the bin it stopped in, each crossing's own depth into the stretches by its span's share, the blur the walk
 * saw past a stop, and the stretches as {@code heroSetup} reads them. The cells hold each grid volume's blur on this ray spread
 * evenly over its span; the truth is each volume's own depth spread evenly over its span. The rule's constants are read from the
 * shader sources, and the sources are checked to hold the rule as mirrored.
 */
final class CarveMirror {
    static final String HERO = "src/main/resources/assets/incoming/shaders/include/hero.glsl";
    static final String LIST = "src/main/resources/assets/incoming/shaders/include/hero_list.glsl";
    /** The grid's slicing (HeroTiles: 64 slices, 4 a bin) at a raid's far boundary, and the view axis of the ray. */
    static final double FAR = 2048, AXIS = 0.9;
    static final int SLICES = 64, PER_BIN = SLICES / HeroTiles.BINS;
    /** No cut (hero.glsl: 1e30). */
    static final double NONE = 1e30;

    /**
     * A grid volume on the ray: its parts' span [a, b] (ray distance), its noise-free envelope's depth there (env, with its grid
     * weight), its billowed depth at this pixel (own, the truth) and the cells' blur of it at this pixel (blur).
     */
    record Vol(double a, double b, double env, double own, double blur) {
        int bin() {
            return slice(a * AXIS) / PER_BIN;
        }
    }

    final double visible, trace, clear, opaqueSeen;
    final int carveMost, envelopedMost, readsMost, cutsMost;

    CarveMirror() throws IOException {
        String list = Files.readString(Path.of(LIST)), hero = Files.readString(Path.of(HERO));
        for (String line : SHADER)
            assertTrue(hero.contains(line), "the carve's rule as mirrored: " + line);
        visible = constant(list, "GRID_VISIBLE");
        trace = constant(list, "GRID_TRACE");
        clear = constant(list, "GRID_CLEAR");
        opaqueSeen = constant(list, "GRID_OPAQUE_SEEN");
        carveMost = (int) constant(list, "GRID_CARVE");
        envelopedMost = (int) constant(list, "GRID_ENVELOPED");
        readsMost = (int) constant(list, "GRID_CARVE_READS");
        cutsMost = (int) constant(list, "GRID_CUTS");
    }

    /** The shader's lines this mirror follows step by step. */
    static final String[] SHADER = {
            "if (t > last && cuts < GRID_CUTS) {",
            "if (reads >= GRID_CARVE_READS || taken >= GRID_CARVE) {",
            "if (enveloped >= GRID_ENVELOPED) {",
            "float own = smoothDepth;\n        if (smoothDepth > GRID_VISIBLE) {",
            "vec4 s = heroCutShares(a, b);\n        float r = heroCutRest(a, b);\n        gOwnA += own * s;\n        if (r > 0.0) gOwnRestM = heroMoments(gOwnRestM, own * r, max(a, gCutA.w), b);\n        blurBin += smoothDepth * s;\n        blurBinRest += smoothDepth * r;",
            "if (stopped) gStopZ = bin == 0 ? 0.0 : froxelBoundary(HeroGridF, float(bin * perBin));",
            "blurBefore += blurMoments;\n    blurMoments = vec3(0.0);\n    blurBin = carryA;\n    blurBinRest = carryRest;\n    carryA = vec4(0.0);\n    carryRest = 0.0;",
            "if (hi > lo) {\n            float w = smoothDepth * (hi - lo) / max(b - a, 1e-3);\n            carryA += w * heroCutShares(lo, hi);\n            carryRest += w * heroCutRest(lo, hi);\n        }\n        if (b > after) blurMoments = heroMoments(blurMoments, smoothDepth * (b - after) / max(b - a, 1e-3), max(a, after), b);",
            "if (mean + reach > cut) gPastBefore = heroMoments(vec3(0.0), blurBefore.x * heroMomentShare(blurBefore, cut, mean + reach),\n                max(mean - reach, cut), mean + reach);",
            "if (k >= GRID_CUTS) {\n            // by the own depth's moments (the cells' layout drew none where they held nothing, a volume new to the grid)\n            rest = heroMomentShare(gOwnRestM, from, t);\n            ownHere = gOwnRestM.x;",
            "depth += max(-log(max(pastSeen, 1e-6)) - blur, 0.0);",
            "float mean = m.y / m.x, reach = sqrt(3.0 * max(m.z / m.x - mean * mean, 0.0)) + 0.5;"};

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
    /** gCutA: the near crossings' entries cutting the ray (NONE past the last). */
    double[] cuts = new double[0];
    /** gOwnA/gOwnRest: own depth a stretch, the last from the last cut on; gBinA/gBinRest: blur seen past the stop bin's start a stretch. */
    double[] own = new double[0], pastBin = new double[0];
    /** gPastBefore: the blur seen two bins or more before the stop's that runs past it, as moments. */
    double[] pastBefore = new double[3];
    double stopZ = NONE, gridT;
    /** gOwnRestM: the own depth from the last cut on as moments. */
    double[] ownRestM = new double[3];
    int stretch;
    boolean on, stopped;
    List<Vol> vols;
    /** The crossings the walk took (the probes' truth for the rest past a stop is the cells' blur). */
    final List<Vol> walked = new ArrayList<>();

    /** heroCarve on a ray crossing these grid volumes, the world at ray distance scene, the near crossings entered at entries. */
    void carve(List<Vol> vols, double scene, double... entries) {
        this.vols = vols;
        walked.clear();
        stopZ = NONE;
        pastBefore = new double[3];
        stopped = false;
        gridT = 0;
        stretch = 0;
        // heroCuts: the entries as heroSetup reaches them (each past the last), the first GRID_CUTS
        cuts = new double[cutsMost];
        java.util.Arrays.fill(cuts, NONE);
        int n = 0;
        double last = 0;
        for (double t : entries) {
            if (t > last && n < cutsMost) cuts[n++] = t;
            last = Math.max(last, t);
        }
        own = new double[cutsMost + 1];
        pastBin = new double[cutsMost + 1];
        double seenAll = cells(scene * AXIS);
        on = seenAll <= clear && seenAll >= opaqueSeen;
        if (!on) return;
        ownRestM = new double[3];
        List<Vol> order = new ArrayList<>(vols);
        order.sort(Comparator.comparingInt(Vol::bin).thenComparingDouble(Vol::a));
        int taken = 0, enveloped = 0, reads = 0, bin = 0;
        // the blur seen: in the current bin by stretch (with the previous bin's carried past its start), the current bin's carried
        // into the next, and past that as moments (the current bin's apart until the next)
        double[] blurBefore = new double[3], blurMoments = new double[3], carry = new double[cutsMost + 1];
        pastBin = new double[cutsMost + 1];
        for (Vol v : order) {
            while (bin < v.bin()) {
                bin++;
                for (int k = 0; k < 3; k++) blurBefore[k] += blurMoments[k];
                blurMoments = new double[3];
                pastBin = carry;
                carry = new double[cutsMost + 1];
            }
            if (reads >= readsMost || taken >= carveMost) {
                stopped = true;
                break;
            }
            reads++;
            taken++;
            walked.add(v);
            if (v.env <= trace) continue;
            double o = v.env;
            if (v.env > visible) {
                if (enveloped >= envelopedMost) {
                    stopped = true;
                    break;
                }
                enveloped++;
                o = v.own;
            }
            double[] s = shares(v.a, v.b);
            double next = boundary((bin + 1) * PER_BIN) / AXIS, after = boundary((bin + 2) * PER_BIN) / AXIS, len = Math.max(v.b - v.a, 1e-3);
            double lo = Math.max(v.a, next), hi = Math.min(v.b, after);
            double[] c = hi > lo ? shares(lo, hi) : new double[cutsMost + 1];
            double w = hi > lo ? v.env * (hi - lo) / len : 0;
            if (s[cutsMost] > 0) moments(ownRestM, o * s[cutsMost], Math.max(v.a, cuts[cutsMost - 1]), v.b);
            for (int k = 0; k <= cutsMost; k++) {
                own[k] += o * s[k];
                pastBin[k] += v.env * s[k];
                carry[k] += w * c[k];
            }
            if (v.b > after) moments(blurMoments, v.env * (v.b - after) / len, Math.max(v.a, after), v.b);
        }
        if (!stopped) return;
        stopZ = bin == 0 ? 0 : boundary(bin * PER_BIN);
        double cut = stopZ / AXIS;
        if (blurBefore[0] > 1e-6) {
            double mean = blurBefore[1] / blurBefore[0], reach = Math.sqrt(3 * Math.max(blurBefore[2] / blurBefore[0] - mean * mean, 0)) + 0.5;
            if (mean + reach > cut) moments(pastBefore, blurBefore[0] * momentShare(blurBefore, cut, mean + reach), Math.max(mean - reach, cut),
                    mean + reach);
        }
    }

    /** heroCutShares: shares of span [a, b] in each stretch between the cuts (the last from the last cut on). */
    double[] shares(double a, double b) {
        double[] s = new double[cutsMost + 1];
        double lo = 0, len = Math.max(b - a, 1e-3);
        for (int k = 0; k <= cutsMost; k++) {
            double hi = k < cutsMost ? cuts[k] : NONE;
            s[k] = Math.max(Math.min(b, hi) - Math.max(a, lo), 0) / len;
            lo = hi;
        }
        return s;
    }

    /** heroGridTo on the next stretch [gridT, t): the grid's drawn transmittance there. */
    double gridTo(double from, double t) {
        assertTrue(Math.abs(from - gridT) < 1e-9, "stretches in order");
        if (t <= gridT) return 1;
        gridT = t;
        double before = cells(from * AXIS), g = cells(t * AXIS), seen = Math.clamp(g / before, 0, 1);
        if (!on) return seen;
        int k = Math.min(stretch, cutsMost);
        double rest = stretch < cutsMost ? 1 : momentShare(ownRestM, from, t);
        stretch++;
        double depth = own[k] * rest;
        double cut = Math.clamp(stopZ / AXIS, from, t);
        if (cut < t) {
            double pastSeen = cut > from ? Math.clamp(g / Math.max(cells(cut * AXIS), 1e-6), 0, 1) : seen;
            double blur = pastBin[k] * rest + pastBefore[0] * momentShare(pastBefore, cut, t);
            depth += Math.max(-Math.log(Math.max(pastSeen, 1e-6)) - blur, 0);
        }
        return Math.exp(-Math.min(depth, 30));
    }

    /** The grid's drawn transmittance on the whole ray (no near crossing), and the truth. */
    double[] whole(List<Vol> vols, double scene) {
        carve(vols, scene);
        return new double[]{gridTo(0, scene), Math.exp(-truth(vols, 0, scene))};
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
