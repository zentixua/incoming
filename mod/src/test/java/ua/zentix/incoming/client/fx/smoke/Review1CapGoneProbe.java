package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Review1: a contact strike whose cap ends before its ground dust (capLife < groundLife) loses the ground clumps' identity at
 * the cap's end (CloudModel.blobs cap-gone branch emits no slot()). In a raid (more than SmokePreparation.UPDATES clouds, so
 * snapshots are extrapolated between refreshes) the replayed low dust is matched by emission order to the cap's layers of the
 * sample before, and is drawn moved toward the cap. Measures the highest ground-dust clump drawn per frame across the end.
 * REVIEW1_STRICT=1 asserts it stays near the ground.
 */
class Review1CapGoneProbe {
    /** The source as FarBlasts emits it: slots forwarded, cap and ground dust both SMOKE look, skirt CRUSH. */
    static final class Cloud implements SmokeGrid.Source {
        final CloudModel m;
        final double born, x;

        Cloud(CloudModel m, double born, double x) { this.m = m; this.born = born; this.x = x; }

        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            double t = seconds - born;
            if (t >= m.life) return false;
            m.blobs(t, new CloudModel.Blobs() {
                @Override public void slot(int id) { out.slot(id); }

                @Override
                public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                    out.look(SmokeGrid.Look.SMOKE, 0);
                    out.blob(x + bx, by, bz, sh, sv, soot, dust, water, 0.5f, 0.5f, 0.5f, k, rise);
                }

                @Override
                public void ground(double bx, double by, double bz, double sh, double sv, double dust, double k) {
                    out.look(SmokeGrid.Look.SMOKE, 0);
                    out.blob(x + bx, by, bz, sh, sv, 0, dust, 0, 0.6f, 0.5f, 0.4f, k, 0);
                }

                @Override
                public void crushed(double bx, double by, double bz, double sh, double sv, double dust, double k) {
                    out.look(SmokeGrid.Look.CRUSH, 0);
                    out.blob(x + bx, by, bz, sh, sv, 0, dust, 0, 0.6f, 0.5f, 0.4f, k, 0);
                }
            });
            return true;
        }

        @Override
        public boolean bounds(double seconds, SmokeBounds out) {
            m.bounds(seconds - born, -64, 320, out);
            out.move(x, 0, 0);
            return true;
        }

        @Override public double age(double seconds) { return seconds - born; }
        @Override public boolean budgeted() { return true; }
        @Override public long seed() { return (long) x; }
    }

    @Test
    void lowDustStaysLowWhenTheCapEnds() {
        // unstable windy day (Pasquill A, 8 m/s), Shahed-136 charge on soil: cap 76.7 s, ground dust 86.6 s in the sweep
        CloudModel.Air air = new CloudModel.Air(Stability.brunt(0), 8, 0, Stability.alpha(0), 0, 0.2);
        CloudModel probe = new CloudModel(BlastSource.of(WeaponType.DRONE, false), air);
        System.out.printf(Locale.ROOT, "CAPEND drone capLife %.2f groundLife %.2f%n", probe.capLife, probe.groundLife);
        if (!(probe.capLife < probe.groundLife)) return;
        // 40 such clouds, born 0.05 s apart (a salvo), 300 m apart; the first is watched
        List<SmokeGrid.Source> sources = new ArrayList<>();
        List<Cloud> clouds = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            Cloud c = new Cloud(new CloudModel(BlastSource.of(WeaponType.DRONE, false), air), 0.05 * i, 300 * i);
            clouds.add(c);
            sources.add(c);
        }
        Cloud watched = clouds.get(0);
        SmokePreparation prep = new SmokePreparation();
        long[] clock = {0};
        double worst = 0, worstAt = 0, groundBefore = 0;
        double end = watched.m.capLife;
        for (double s = end - 3; s < end + 3; s += 1 / 60.0) {
            double[] high = {Double.NEGATIVE_INFINITY};
            boolean after = s - watched.born >= end;
            prep.draw(new ArrayList<>(sources), Set.of(), s, 0, 100, -500, b -> true, (src, at) -> new SmokeGrid.Sink() {
                @Override
                public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                    double water, float r, float g, float b, double kelvin, double rise) {
                    // ground-dust clumps: no soot (the cap and stem carry soot)
                    if (src == watched && soot == 0 && dust > 0) high[0] = Math.max(high[0], y);
                }
            }, () -> clock[0] += 1000);
            if (!after) groundBefore = Math.max(groundBefore, high[0]);
            else if (high[0] > worst) { worst = high[0]; worstAt = s; }
        }
        System.out.printf(Locale.ROOT, "CAPEND highest ground clump before the cap's end %.1f m, after %.1f m (at %.2f s, cap end %.2f s)%n",
                groundBefore, worst, worstAt, end);
        if (System.getenv("REVIEW1_STRICT") != null)
            org.junit.jupiter.api.Assertions.assertTrue(worst < groundBefore + 10, "ground dust drawn at " + worst + " m after the cap ended");
    }
}
