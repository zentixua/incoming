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

    final double visible, trace, thinGain, clear, opaqueSeen;
    final int foundMost, carveMost, envelopedMost, readsMost;

    CarveMirror() throws IOException {
        String list = Files.readString(Path.of(LIST)), hero = Files.readString(Path.of(HERO));
        for (String line : new String[]{
                "if (reads >= GRID_CARVE_READS || taken >= GRID_CARVE) {",
                "if (smoothDepth <= GRID_VISIBLE) {\n            thinBin += smoothDepth;\n            blurBin += smoothDepth;",
                "if (enveloped >= GRID_ENVELOPED) {",
                "if (own <= GRID_VISIBLE || found >= GRID_FOUND) {\n            thinBin += own;\n            blurBin += smoothDepth;",
                "if (stopped) gStopZ = bin == 0 ? 0.0 : froxelBoundary(HeroGridF, float(bin * perBin));",
                "gThinGain = vec2(min(thin / max(restFront, 1e-4), GRID_THIN_GAIN),\n            clamp(1.0 - (blurBin - thinBin) / max(restPast, 1e-4), 0.0, GRID_THIN_GAIN));",
                "float depth = own + gThinGain.x * max(front - blurFront, 0.0) + gThinGain.y * max(whole - front - blurPast, 0.0);"})
            assertTrue(hero.contains(line), "the carve's rule as mirrored: " + line);
        visible = constant(list, "GRID_VISIBLE");
        trace = constant(list, "GRID_TRACE");
        thinGain = constant(list, "GRID_THIN_GAIN");
        clear = constant(list, "GRID_CLEAR");
        opaqueSeen = constant(list, "GRID_OPAQUE_SEEN");
        foundMost = (int) constant(list, "GRID_FOUND");
        carveMost = (int) constant(list, "GRID_CARVE");
        envelopedMost = (int) constant(list, "GRID_ENVELOPED");
        readsMost = (int) constant(list, "GRID_CARVE_READS");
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
    double stopZ = 1e30, gainFront, gainPast = 1;
    boolean on, stopped;
    List<Vol> vols;

    /** heroCarve on a ray crossing these grid volumes, the world at ray distance scene. */
    void carve(List<Vol> vols, double scene) {
        this.vols = vols;
        carve.clear();
        stopZ = 1e30;
        gainFront = 0;
        gainPast = 1;
        stopped = false;
        double seenAll = cells(scene * AXIS);
        on = seenAll <= clear && seenAll >= opaqueSeen;
        if (!on) return;
        List<Vol> order = new ArrayList<>(vols);
        order.sort(Comparator.comparingInt(Vol::bin).thenComparingDouble(Vol::a));
        int taken = 0, enveloped = 0, reads = 0, bin = -1;
        double thin = 0, thinBin = 0, blurBin = 0;
        for (Vol v : order) {
            if (v.bin() != bin) {
                bin = v.bin();
                thin += thinBin;
                thinBin = 0;
                blurBin = 0;
            }
            if (reads >= readsMost || taken >= carveMost) {
                stopped = true;
                break;
            }
            reads++;
            taken++;
            if (v.env <= trace) continue;
            if (v.env <= visible) {
                thinBin += v.env;
                blurBin += v.env;
                continue;
            }
            if (enveloped >= envelopedMost) {
                stopped = true;
                break;
            }
            enveloped++;
            if (v.own <= visible || carve.size() >= foundMost) {
                thinBin += v.own;
                blurBin += v.env;
                continue;
            }
            carve.add(new double[]{v.a, v.b, v.blur, v.own});
        }
        if (stopped) stopZ = bin == 0 ? 0 : boundary(bin * PER_BIN);
        else {
            thin += thinBin;
            thinBin = 0;
            blurBin = 0;
        }
        double stopT = stopZ / AXIS, whole = -Math.log(Math.max(seenAll, 1e-6)), front = whole;
        if (stopped) front = -Math.log(Math.clamp(cells(Math.min(stopZ, scene * AXIS)), 1e-6, 1));
        double blurFront = 0, blurAll = 0;
        for (double[] c : carve) {
            blurFront += c[2] * share(c, 0, stopT);
            blurAll += c[2];
        }
        double restFront = Math.max(front - blurFront, 0), restPast = Math.max(whole - front - (blurAll - blurFront), 0);
        gainFront = Math.min(thin / Math.max(restFront, 1e-4), thinGain);
        gainPast = Math.clamp(1 - (blurBin - thinBin) / Math.max(restPast, 1e-4), 0, thinGain);
    }

    /** heroGridTo on stretch [from, t): the grid's drawn transmittance there. */
    double gridTo(double from, double t) {
        double before = cells(from * AXIS), g = cells(t * AXIS), seen = Math.clamp(g / before, 0, 1);
        if (!on) return seen;
        double cut = Math.clamp(stopZ / AXIS, from, t), whole = -Math.log(Math.max(seen, 1e-6)), front = whole;
        if (cut < t) front = cut > from ? -Math.log(Math.clamp(cells(cut * AXIS) / before, 1e-6, 1)) : 0;
        double own = 0, blurFront = 0, blurPast = 0;
        for (double[] c : carve) {
            double s = share(c, from, t), f = share(c, from, cut);
            own += c[3] * s;
            blurFront += c[2] * f;
            blurPast += c[2] * (s - f);
        }
        double depth = own + gainFront * Math.max(front - blurFront, 0) + gainPast * Math.max(whole - front - blurPast, 0);
        return Math.exp(-Math.min(depth, 30));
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
