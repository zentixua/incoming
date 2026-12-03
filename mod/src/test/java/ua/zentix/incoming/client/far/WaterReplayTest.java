package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.PreparationAccess;
import ua.zentix.incoming.client.fx.smoke.SmokeBounds;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A water strike's matter rows as the game draws them: the preparation refreshes a raid's clouds a few at a time and replays
 * each snapshot moved on at its entries' rates, matched by identity, between refreshes. Seen from the rig's street camera
 * inside the mist ring, when the jets land the replay must keep drawing the law's matter: the ring numbered after the jets
 * was moved on at the rates of the landed jets that had held its numbers, so in the frames after the refresh the mist flew
 * across its ring (a street ray clearer, then over-veiled, its drawn extinction +75 %) and snapped back at the next refresh
 * (the 150-strike beach export: a near haze gone for a frame, the next frames veiled more).
 */
class WaterReplayTest {
    /** Bounded clouds sharing the refreshes with it: the raid's ~85 (167 selected, 98 refreshed a frame, 16 of them clouds). */
    static final int OTHERS = 84;
    static final double FPS = 30;

    /** The water part of a cloud source's emission ({@code FarBlasts.Event.emit}) for burst w at the origin. */
    static SmokeGrid.Source water(WaterBlast w) {
        return new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) {
                out.hero(false);
                out.look(SmokeGrid.Look.SMOKE, 0);
                out.slot(FarBlasts.SLOT_CONDENSATION);
                w.blobs(seconds, out, 0, 0, 0, FarBlasts.SLOT_WATER);
                return true;
            }
            @Override public boolean bounds(double seconds, SmokeBounds out) { w.bounds(seconds, out, 0, 0, 0); out.box(-1, -1, -1, 1, 1, 1); return true; }
            @Override public double age(double seconds) { return seconds; }
            @Override public boolean budgeted() { return true; }
        };
    }

    /** Worst |replayed − law| transmittance over the street rays and frames from 1 s to {@code end} s of a {@code kg} burst. */
    static double[] worst(double kg, double end) {
        WaterBlast w = new WaterBlast(kg, 0, Double.POSITIVE_INFINITY, CloudModel.Air.STANDARD);
        SmokeGrid.Source water = water(w);
        List<SmokeGrid.Source> sources = new ArrayList<>();
        sources.add(water);
        for (int i = 0; i < OTHERS; i++) {
            int k = i;
            sources.add(new SmokeGrid.Source() {
                @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
                @Override public boolean bounds(double seconds, SmokeBounds out) { out.box(100 + k, 0, 100, 110 + k, 10, 110); return true; }
                @Override public double age(double seconds) { return 10; }
                @Override public boolean budgeted() { return true; }
            });
        }
        SmokeGrid.Sink none = new SmokeGrid.Sink() {
            @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                          double drops, float dustR, float dustG, float dustB, double kelvin, double rise) {}
        };
        SmokePreparation p = new SmokePreparation();
        long[] clock = {0};
        MatterRows.Capture drawn = new MatterRows.Capture(water), law = new MatterRows.Capture(water);
        int nb = MatterRows.ROWS_PER_SOURCE * MatterRows.PER_ROW;
        double[] bins = new double[nb * 12], lawBins = new double[nb * 12], eye = {25, 7.8, 0};
        double worst = 0, at = 0;
        for (int f = (int) FPS; f < FPS * end; f++) {
            double t = f / FPS;
            drawn.begin();
            PreparationAccess.draw(p, new ArrayList<>(sources), t, eye[0], eye[1], eye[2], b -> true, (s, sampledAt) -> {
                if (s != water) return none;
                drawn.begin();
                return drawn;
            }, () -> clock[0] += 1000);
            law.begin();
            water.emit(t, law);
            MatterRows.bin(drawn, nb, bins, 0);
            MatterRows.bin(law, nb, lawBins, 0);
            for (double[] d : WaterMatterSwitchTest.RAYS) {
                double l = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                double[] u = {d[0] / l, d[1] / l, d[2] / l};
                double off = Math.abs(Math.exp(-WaterMatterSwitchTest.tau(bins, nb, eye, u)) - Math.exp(-WaterMatterSwitchTest.tau(lawBins, nb, eye, u)));
                if (off > worst) {
                    worst = off;
                    at = t;
                }
            }
        }
        return new double[]{worst, at};
    }

    @Test
    void landingJetsKeepTheMistInPlace() {
        // a Grad rocket (6.4 kg, jets land at 5.2 s) and a Shahed-136 (50 kg, 7.4 s) in the sea before the beach
        for (double[] strike : new double[][]{{6.4, 7}, {50, 9}}) {
            double[] w = worst(strike[0], strike[1]);
            System.out.printf(Locale.ROOT, "water replay %.1f kg: worst transmittance off the law %.3f at %.2f s%n", strike[0], w[0], w[1]);
            // the ring numbered after the jets: 0.27 at 5.47 s (Grad), 0.29 at 7.53 s (Shahed-136); the replay's own error (rates
            // held over a ~5-frame round while the jets climb and thin) is 0.06 (Grad, 2 s) and 0.01
            assertTrue(w[0] < 0.1, String.format(Locale.ROOT, "%.1f kg: drawn transmittance %.3f off the law at %.2f s", strike[0], w[0], w[1]));
        }
    }
}
