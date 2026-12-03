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
 * Sixth review round of the screen grid's carve ({@code hero.glsl heroCarve}, {@code heroCuts}, {@code heroGridTo}, mirrored by
 * {@link CarveMirror}). Each probe prints its numbers. Two are limits of the stop rule, kept at their measured error: past a stop
 * the cells' blur of what the walk saw is estimated by the pixel's envelope, while the cells hold a cell's average of it (a stop
 * happens on about a tenth of the rays under a raid's base; over random rays with cell-averaged blur its worst stretch stays within
 * the fuzz's 0.10 at the 99th percentile, {@link #stoppedRaysWithCellAveragedBlur}).
 */
class ScreenGridRev6ProbeTest {
    /**
     * Past the fourth near crossing the walk's own depth is laid by the cells' layout ({@code rest = cellsDepth / gRestDepth}). Where
     * the cells hold nothing past the fourth cut ({@code gRestDepth} 0: a volume new to the grid, subsampled cells), every stretch
     * there takes {@code rest} 0 and the crossing the walk saw is not drawn at all. Five near crossings, one grid cloud behind the
     * fourth (own 0.5, cells 0): drawn 1.000 against 0.607.
     */
    @Test
    void ownDepthPastTheFourthCutNeedsCellsThere() throws IOException {
        CarveMirror m = new CarveMirror();
        // a cloud the cells hold in front (so the ray is carved), and one behind the fourth cut the cells do not hold
        List<CarveMirror.Vol> vols = List.of(new CarveMirror.Vol(50, 70, 0.4, 0.4, 0.4), new CarveMirror.Vol(700, 760, 0.5, 0.5, 0.0));
        double[] cuts = {100, 200, 300, 400, 800};
        m.carve(vols, 3000, cuts);
        double from = 0, worst = 0;
        double[] ends = {100, 200, 300, 400, 800, 3000};
        StringBuilder line = new StringBuilder();
        for (double t : ends) {
            double drawn = m.gridTo(from, t), truth = Math.exp(-CarveMirror.truth(vols, from, t));
            line.append(String.format(Locale.ROOT, " [%.0f, %.0f) %.3f/%.3f", from, t, drawn, truth));
            worst = Math.max(worst, Math.abs(drawn - truth));
            from = t;
        }
        System.out.println("rest stretch, no cells past the fourth cut: drawn/true" + line + " (carved " + m.on + ")");
        assertTrue(m.on, "carved");
        assertTrue(worst <= 0.05, String.format(Locale.ROOT, "own depth past the fourth cut kept: worst stretch %.3f", worst));
    }

    /**
     * Past a stop the walk subtracts the cells' blur of what it saw estimated as the noise-free envelope at this pixel
     * ({@code smoothDepth}), but the cells hold it averaged over a cell (12-16 px). A cloud's dense middle: the pixel's envelope
     * (2.0) above the cell's average (1.4), half the span past the stop; behind it in the stop bin a crossing the walk did not see
     * (cells 0.4). Past the stop the clamp {@code max(cells - blur, 0)} takes the unseen crossing's depth with the excess.
     */
    @Test
    void aStopKeepsTheUnseenBehindADenseMiddle() throws IOException {
        CarveMirror m = new CarveMirror();
        int stopBin = 12;
        double start = CarveMirror.boundary(stopBin * CarveMirror.PER_BIN) / CarveMirror.AXIS;
        List<CarveMirror.Vol> vols = new ArrayList<>();
        // fifteen enveloped clouds in front and the dense middle fill GRID_ENVELOPED; the next (in the stop bin) stops the walk
        for (int i = 0; i < 15; i++) vols.add(new CarveMirror.Vol(30 + 2 * i, 31 + 2 * i, 0.04, 0.04, 0.04));
        // the dense middle: begins before the stop bin, half past its start; pixel envelope 2.0, cells 1.4
        vols.add(new CarveMirror.Vol(start - 40, start + 40, 2.0, 2.0, 1.4));
        vols.add(new CarveMirror.Vol(start + 10, start + 60, 0.4, 0.4, 0.4));
        m.carve(vols, 4000);
        double drawn = m.gridTo(0, 4000), truth = Math.exp(-ScreenGridCarveFuzzTest.truthSeen(m, vols, 0, 4000));
        System.out.printf(Locale.ROOT, "stop behind a dense middle (stopped %b at %.0f m): drawn %.4f, true %.4f, depth drawn %.3f, true %.3f%n",
                m.stopped, m.stopZ / CarveMirror.AXIS, drawn, truth, -Math.log(drawn), -Math.log(truth));
        assertTrue(m.stopped, "stopped");
        // limit: the excess of the pixel's envelope over the cells' average comes off the unseen crossing (ΔT 0.017 here)
        assertTrue(Math.abs(drawn - truth) <= 0.03, String.format(Locale.ROOT, "unseen crossing past the stop: drawn %.3f for %.3f", drawn, truth));
    }

    /**
     * The same past a stop at a cloud's silhouette: the pixel's envelope is under GRID_TRACE (the walk skips it), the cells hold a
     * cell's average of its margin (0.3). Its span runs past the stop: the halo stays drawn there (T 0.74 for 1.00).
     */
    @Test
    void aStopDrawsTheHaloOfASkippedMargin() throws IOException {
        CarveMirror m = new CarveMirror();
        int stopBin = 12;
        double start = CarveMirror.boundary(stopBin * CarveMirror.PER_BIN) / CarveMirror.AXIS;
        List<CarveMirror.Vol> vols = new ArrayList<>();
        for (int i = 0; i < 16; i++) vols.add(new CarveMirror.Vol(30 + 2 * i, 31 + 2 * i, 0.04, 0.04, 0.04));
        vols.add(new CarveMirror.Vol(start - 40, start + 60, 0.001, 0.0, 0.3));
        vols.add(new CarveMirror.Vol(start + 70, start + 90, 0.2, 0.2, 0.2));
        m.carve(vols, 4000);
        double drawn = m.gridTo(0, 4000), truth = Math.exp(-ScreenGridCarveFuzzTest.truthSeen(m, vols, 0, 4000));
        System.out.printf(Locale.ROOT, "stop past a skipped margin (stopped %b): drawn %.4f, true %.4f%n", m.stopped, drawn, truth);
        assertTrue(m.stopped, "stopped");
        // limit: a margin the walk skips (its envelope here under GRID_TRACE) keeps its cells' blur past the stop (ΔT 0.071 here)
        assertTrue(Math.abs(drawn - truth) <= 0.08, String.format(Locale.ROOT, "halo past the stop: drawn %.3f for %.3f", drawn, truth));
    }

    /**
     * The random rays of {@link ScreenGridCarveFuzzTest} with the cells' blur of each crossing a cell's average, not the pixel's
     * envelope: ×0.7-1.3 of it, and margins (own 0) whose pixel envelope is under GRID_TRACE half the time. Rays the walk saw whole
     * read no cells (unchanged); stopped rays show the stop rule's error under the blur the cells really hold.
     */
    @Test
    void stoppedRaysWithCellAveragedBlur() throws IOException {
        CarveMirror m = new CarveMirror();
        Random random = new Random(20261203);
        List<Double> stopped = new ArrayList<>(), free = new ArrayList<>();
        for (int ray = 0; ray < 20000; ray++) {
            int count = 1 + random.nextInt(random.nextBoolean() ? 6 : 40);
            List<CarveMirror.Vol> vols = new ArrayList<>();
            double scale = Math.min(1, 4.0 / count);
            for (int i = 0; i < count; i++) {
                double a = 20 + Math.exp(random.nextDouble() * Math.log(2500)), b = a + 10 + random.nextDouble() * 0.3 * a;
                double env, own, blur;
                switch (random.nextInt(4)) {
                    case 0 -> {
                        blur = 0.05 + random.nextDouble() * 0.6;
                        env = random.nextBoolean() ? 0.001 : blur * (0.3 + 0.7 * random.nextDouble());
                        own = 0;
                    }
                    case 1 -> {
                        env = 0.003 + random.nextDouble() * 0.027;
                        own = env;
                        blur = env * (0.7 + 0.6 * random.nextDouble());
                    }
                    default -> {
                        env = 0.05 + random.nextDouble() * 0.8;
                        own = env * (0.3 + 1.4 * random.nextDouble());
                        blur = env * (0.7 + 0.6 * random.nextDouble());
                    }
                }
                vols.add(new CarveMirror.Vol(a, b, env * scale, own * scale, blur * scale));
            }
            double scene = 4000;
            double[] cuts = new double[2 + random.nextInt(7)];
            cuts[cuts.length - 1] = scene;
            for (int k = 1; k < cuts.length - 1; k++) cuts[k] = 20 + random.nextDouble() * 2500;
            Arrays.sort(cuts);
            m.carve(vols, scene, Arrays.copyOfRange(cuts, 1, cuts.length - 1));
            if (!m.on) continue;
            double worst = 0;
            for (int k = 0; k + 1 < cuts.length; k++) {
                double drawn = m.gridTo(cuts[k], cuts[k + 1]);
                double truth = Math.exp(-ScreenGridCarveFuzzTest.truthSeen(m, vols, cuts[k], cuts[k + 1]));
                worst = Math.max(worst, Math.abs(drawn - truth));
            }
            (m.stopped ? stopped : free).add(worst);
        }
        System.out.printf(Locale.ROOT, "cell-averaged blur: %d whole p99 %.3f; %d stopped p90 %.3f p99 %.3f max %.3f%n", free.size(),
                ScreenGridCarveFuzzTest.percentile(free, 0.99), stopped.size(), ScreenGridCarveFuzzTest.percentile(stopped, 0.9),
                ScreenGridCarveFuzzTest.percentile(stopped, 0.99), ScreenGridCarveFuzzTest.percentile(stopped, 1));
        assertTrue(ScreenGridCarveFuzzTest.percentile(stopped, 0.99) <= 0.10, "stopped rays p99 within the fuzz's bound");
    }
}
