package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class VolumeSnapshotsTest {
    /** Collects masses and the mass-weighted centre of what the grid receives. */
    private static final class Sum implements SmokeGrid.Sink {
        double mass, mx, my, mz, m2x;
        int clumps;

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dr, float dg, float db, double kelvin, double rise) {
            double m = soot + dust + water;
            mass += m;
            mx += m * x;
            my += m * y;
            mz += m * z;
            m2x += m * (sh * sh + x * x);
            clumps++;
        }
    }

    @AfterEach
    void clock() {
        VolumeSnapshots.clock(System::nanoTime);
    }

    /** A ring of small clumps 900 m away: the grid's 32 m cells hold it in a few rows with the same mass, centre and spread. */
    @Test
    void farRingMergesIntoFewClumpsWithTheSameMoments() {
        VolumeSnapshots v = new VolumeSnapshots();
        VolumeSnapshots.Producer ring = (s, out) -> {
            for (int i = 0; i < 120; i++) {
                double a = 2 * Math.PI * i / 120;
                out.blob(900 + 40 * Math.cos(a), 2, 40 * Math.sin(a), 3, 1, 0, 1, 0, 0.8f, 0.7f, 0.6f, 288, 0);
            }
            return true;
        };
        Sum direct = new Sum(), merged = new Sum();
        ring.emit(0, direct);
        VolumeSnapshots.beginFrame();
        assertTrue(v.emit(0, 100, 0, 0, 0, ring, merged));
        assertTrue(merged.clumps <= 16, merged.clumps + " clumps");
        assertEquals(direct.mass, merged.mass, 1e-9);
        assertEquals(direct.mx / direct.mass, merged.mx / merged.mass, 1e-6);
        assertEquals(direct.mz / direct.mass, merged.mz / merged.mass, 1e-6);
        // second moment along x (σ² plus spread of centres) is kept
        assertEquals(direct.m2x / direct.mass, merged.m2x / merged.mass, 1e-3 * direct.m2x / direct.mass);
    }

    /** Near the eye the 2 m cells resolve the ring: nothing merges. */
    @Test
    void nearRingKeepsItsClumps() {
        VolumeSnapshots v = new VolumeSnapshots();
        Sum got = new Sum();
        VolumeSnapshots.beginFrame();
        v.emit(0, 100, 0, 0, 0, (s, out) -> {
            for (int i = 0; i < 24; i++) {
                double a = 2 * Math.PI * i / 24;
                out.blob(10 + 15 * Math.cos(a), 0, 15 * Math.sin(a), 1, 1, 0, 1, 0, 0.8f, 0.7f, 0.6f, 288, 0);
            }
            return true;
        }, got);
        assertEquals(24, got.clumps);
    }

    /**
     * Between two refreshes the grid gets both samples by mass shares that sum to one: a moving cloud's mass never steps, and the
     * older sample is gone by the time a new one is due.
     */
    @Test
    void crossfadeKeepsMassAndEndsOnTheNewSample() {
        VolumeSnapshots v = new VolumeSnapshots();
        double[] centre = {0};
        VolumeSnapshots.Producer moving = (s, out) -> {
            centre[0] = 500 + 10 * s;
            out.blob(centre[0], 50, 0, 30, 10, 2, 0, 0, 0.5f, 0.5f, 0.5f, 288, 0);
            return true;
        };
        double age = 100, period = VolumeSnapshots.period(age);
        for (double s = 0; s < 10; s += 0.05) {
            VolumeSnapshots.beginFrame();
            Sum got = new Sum();
            v.emit(s, age + s, 0, 0, 0, moving, got);
            assertEquals(2, got.mass, 1e-9, "at " + s);
            // the drawn centre lags the law by at most two refresh periods of motion
            assertTrue(Math.abs(got.mx / got.mass - (500 + 10 * s)) <= 10 * 2 * (period + 0.05) + 1e-6, "at " + s);
        }
    }

    /** Refreshes stop for the frame once the budget is spent; a source with no sample still gets one. */
    @Test
    void budgetLimitsRefreshesButNeverLeavesASourceEmpty() {
        long[] now = {0};
        VolumeSnapshots.clock(() -> now[0]);
        VolumeSnapshots.Producer slow = (s, out) -> {
            now[0] += 1_000_000;
            out.blob(0, 0, 0, 5, 5, 1, 0, 0, 0.5f, 0.5f, 0.5f, 288, 0);
            return true;
        };
        VolumeSnapshots[] sources = new VolumeSnapshots[10];
        for (int i = 0; i < sources.length; i++) sources[i] = new VolumeSnapshots();
        VolumeSnapshots.beginFrame();
        for (VolumeSnapshots v : sources) assertEquals(1, emitted(v, 0, slow));
        long before = now[0];
        VolumeSnapshots.beginFrame();
        for (VolumeSnapshots v : sources) emitted(v, 10, slow);
        // 1.5 ms budget, 1 ms a refresh: two refreshes this frame, the rest replay
        assertEquals(2_000_000, now[0] - before);
    }

    private static int emitted(VolumeSnapshots v, double s, VolumeSnapshots.Producer p) {
        Sum got = new Sum();
        v.emit(s, 100 + s, 0, 0, 0, p, got);
        return (int) Math.round(got.mass);
    }
}
