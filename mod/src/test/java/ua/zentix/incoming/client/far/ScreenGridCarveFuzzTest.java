package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The carve's rule ({@link CarveMirror}) on random rays: grid crossings of every kind the walk tells apart (a cloud's margin with no
 * billows on the ray, thin haze, clouds whose billows here are denser or thinner than the cells' blur), split by up to six near
 * (ray-marched) crossings. Each stretch's drawn grid transmittance against the truth (each crossing's own depth even over its span).
 * Four review rounds found hand-built rays where a part of the rule drew a halo or put matter on the wrong side of a near volume;
 * this holds the rule's error over many rays at once. Where a bound stops the walk, the crossings it never saw keep the cells' blur
 * (their own depth is unknown there): those rays are drawn with blur = own past the stop, so the error measured is the rule's.
 */
class ScreenGridCarveFuzzTest {
    @Test
    void theCarveDrawsEachStretchAsItsCrossings() throws IOException {
        CarveMirror m = new CarveMirror();
        Random random = new Random(20261203);
        List<Double> free = new ArrayList<>(), stopped = new ArrayList<>();
        for (int ray = 0; ray < 20000; ray++) {
            int count = 1 + random.nextInt(random.nextBoolean() ? 6 : 40);
            List<CarveMirror.Vol> vols = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                double a = 20 + Math.exp(random.nextDouble() * Math.log(2500)), b = a + 10 + random.nextDouble() * 0.3 * a;
                double blur, own;
                switch (random.nextInt(4)) {
                    case 0 -> { // a margin or gap between billows: envelope, no billows here
                        blur = 0.05 + random.nextDouble() * 0.6;
                        own = 0;
                    }
                    case 1 -> { // thin haze
                        blur = 0.003 + random.nextDouble() * 0.027;
                        own = blur;
                    }
                    default -> { // a cloud: its billows here against the cells' blur
                        blur = 0.05 + random.nextDouble() * 0.8;
                        own = blur * (0.3 + 1.4 * random.nextDouble());
                    }
                }
                double scale = Math.min(1, 4.0 / count);
                vols.add(new CarveMirror.Vol(a, b, blur * scale, own * scale, blur * scale));
            }
            double scene = 4000;
            // up to six near crossings: past the fourth (GRID_CUTS) the stretches share the rest as the cells lay it
            double[] cuts = new double[2 + random.nextInt(7)];
            cuts[0] = 0;
            cuts[cuts.length - 1] = scene;
            for (int k = 1; k < cuts.length - 1; k++) cuts[k] = 20 + random.nextDouble() * 2500;
            Arrays.sort(cuts);
            m.carve(vols, scene, Arrays.copyOfRange(cuts, 1, cuts.length - 1));
            if (!m.on) continue;
            double worst = 0;
            for (int k = 0; k + 1 < cuts.length; k++) {
                double drawn = m.gridTo(cuts[k], cuts[k + 1]), truth = Math.exp(-truthSeen(m, vols, cuts[k], cuts[k + 1]));
                worst = Math.max(worst, Math.abs(drawn - truth));
            }
            (m.stopped ? stopped : free).add(worst);
        }
        double freeP99 = percentile(free, 0.99), freeP90 = percentile(free, 0.90), stopP99 = percentile(stopped, 0.99);
        System.out.printf(Locale.ROOT, "random rays: %d carved whole, worst stretch error p90 %.3f, p99 %.3f, max %.3f; %d stopped, p90 %.3f, p99 %.3f, max %.3f%n",
                free.size(), freeP90, freeP99, percentile(free, 1), stopped.size(), percentile(stopped, 0.9), stopP99, percentile(stopped, 1));
        assertTrue(freeP99 <= 0.06, String.format(Locale.ROOT, "stretch error over rays the walk saw whole: p99 %.3f", freeP99));
        assertTrue(stopped.isEmpty() || stopP99 <= 0.10, String.format(Locale.ROOT, "stretch error over stopped rays: p99 %.3f", stopP99));
    }

    /** The truth on [from, t): each crossing's own depth, those the walk did not see (past a stop) as the cells hold them. */
    static double truthSeen(CarveMirror m, List<CarveMirror.Vol> vols, double from, double t) {
        double tau = 0;
        for (CarveMirror.Vol v : vols)
            tau += (m.walked.contains(v) ? v.own() : v.blur()) * (CarveMirror.overlap(v, t) - CarveMirror.overlap(v, from));
        return tau;
    }

    static double percentile(List<Double> values, double p) {
        if (values.isEmpty()) return 0;
        double[] v = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        return v[Math.min((int) Math.floor(p * v.length), v.length - 1)];
    }
}
