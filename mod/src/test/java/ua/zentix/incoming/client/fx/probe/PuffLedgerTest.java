package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PuffLedgerTest {
    /** A wind that turns and grows with height and game time, like the world law. */
    static final PuffLedger.Air AIR = (game, y, out) -> {
        double dir = 0.3 + game * 1e-4, speed = 4 + 0.01 * Math.max(0, y - 63);
        out[0] = speed * Math.cos(dir);
        out[1] = speed * Math.sin(dir);
    };

    static PuffLedger.Seed seed(long id, long born) {
        return PuffLedger.conventional(id, born, 6000 + born, 64, 100 * id, 80, -50 * id, 6, 4, 3, 400, 900, 300, 1500, 10);
    }

    @Test
    void reintegrationIsBitIdentical() {
        PuffLedger live = new PuffLedger(AIR), late = new PuffLedger(AIR);
        live.add(seed(1, 0));
        live.add(seed(2, 37));
        Random r = new Random(7);
        long t = 0;
        while (t < 6000) {
            t += 1 + r.nextInt(40);
            live.advanceTo(t);
        }
        late.add(seed(2, 37));
        late.add(seed(1, 0));
        late.advanceTo(t);
        for (long id : new long[] {1, 2}) {
            assertArrayEquals(live.rows(id), late.rows(id), "strike " + id + " differs after a late join");
            assertEquals(live.step(id), late.step(id));
        }
    }

    @Test
    void seekBackFromAKeyframeEqualsGoingForward() {
        PuffLedger a = new PuffLedger(AIR), b = new PuffLedger(AIR);
        a.add(seed(1, 0));
        b.add(seed(1, 0));
        a.advanceTo(4000);
        a.advanceTo(1234);
        b.advanceTo(1234);
        assertArrayEquals(b.rows(1), a.rows(1));
        a.advanceTo(4000);
        b.advanceTo(4000);
        assertArrayEquals(b.rows(1), a.rows(1));
    }

    @Test
    void anotherStrikeNeverChangesAStrike() {
        PuffLedger alone = new PuffLedger(AIR), both = new PuffLedger(AIR);
        alone.add(seed(1, 0));
        both.add(seed(1, 0));
        // the second strike right on top of the first
        both.add(PuffLedger.conventional(9, 0, 6000, 64, 100, 80, -50, 6, 4, 3, 400, 900, 300, 1500, 10));
        alone.advanceTo(3000);
        both.advanceTo(3000);
        assertArrayEquals(alone.rows(1), both.rows(1));
    }

    @Test
    void splitAndMergeConserveExtinctionAloft() {
        // soot only, high above its floor: no deposition, so only split and merge act on it
        double[] rows = PuffLedger.row(0, 2000, 0, 20, 10, 1000, 0, 0, 0, false);
        PuffLedger l = new PuffLedger(AIR);
        l.add(new PuffLedger.Seed(1, 0, 0, 0, rows));
        l.advanceTo(PuffLedger.STEP_TICKS * 800);
        assertTrue(l.puffs() > 4, "the puff split: " + l.puffs());
        assertTrue(l.puffs() <= PuffLedger.BUDGET);
        assertEquals(1000, l.extinction(1)[0], 1e-9);
    }

    @Test
    void splitConservesSecondMoments() {
        double[] rows = PuffLedger.row(0, 2000, 0, 24.4, 10, 1000, 0, 0, 0, false);
        PuffLedger l = new PuffLedger((g, y, o) -> { o[0] = 0; o[1] = 0; });
        l.add(new PuffLedger.Seed(1, 0, 0, 0, rows));
        l.advanceTo(PuffLedger.STEP_TICKS);
        double[] r = l.rows(1);
        assertEquals(4, r.length / PuffLedger.STRIDE);
        // about the children's centre: the parent moved by its meander before it split
        double sh = 24.4 + PuffLedger.GROW_H * PuffLedger.STEP, m2 = 0, cx = 0;
        for (int i = 0; i < 4; i++) cx += r[i * PuffLedger.STRIDE + PuffLedger.X] / 4;
        for (int i = 0; i < 4; i++) {
            double c = r[i * PuffLedger.STRIDE + PuffLedger.SH], x = r[i * PuffLedger.STRIDE + PuffLedger.X] - cx;
            m2 += (c * c + x * x) / 4;
        }
        assertEquals(sh * sh, m2, 1e-6);
    }

    @Test
    void mergeConservesExtinctionAndMoments() {
        // two thin old puffs 1 m apart (too thin to split): they merge on the step both reach the merge age; each alone
        // in its own ledger gives the rows they had on that step
        PuffLedger.Air still = (g, y, o) -> { o[0] = 0; o[1] = 0; };
        double[] p1 = PuffLedger.row(0, 2000, 0, 3, 3, 4, 0, 0, 0, false), p2 = PuffLedger.row(1, 2000.5, 0, 3, 3, 2, 0, 0, 0, false);
        // not growing: they stay under the split floor until the merge age
        p1[PuffLedger.GH] = 0;
        p2[PuffLedger.GH] = 0;
        double[] both = new double[2 * PuffLedger.STRIDE];
        System.arraycopy(p1, 0, both, 0, PuffLedger.STRIDE);
        System.arraycopy(p2, 0, both, PuffLedger.STRIDE, PuffLedger.STRIDE);
        PuffLedger a = new PuffLedger(still), b = new PuffLedger(still), c = new PuffLedger(still);
        a.add(new PuffLedger.Seed(1, 0, 0, 0, p1));
        b.add(new PuffLedger.Seed(1, 0, 0, 0, p2));
        c.add(new PuffLedger.Seed(1, 0, 0, 0, both));
        long t = Math.round(PuffLedger.MERGE_AGE / PuffLedger.STEP) * PuffLedger.STEP_TICKS;
        a.advanceTo(t - PuffLedger.STEP_TICKS);
        c.advanceTo(t - PuffLedger.STEP_TICKS);
        assertEquals(2, c.puffs(), "no merge before the merge age");
        a.advanceTo(t);
        b.advanceTo(t);
        c.advanceTo(t);
        assertEquals(1, c.puffs(), "merged at the merge age");
        double[] ra = a.rows(1), rb = b.rows(1), rc = c.rows(1);
        double ea = ra[PuffLedger.SOOT], eb = rb[PuffLedger.SOOT];
        assertEquals(ea + eb, rc[PuffLedger.SOOT], 1e-12);
        double wa = ea / (ea + eb), wb = 1 - wa;
        double cx = wa * ra[PuffLedger.X] + wb * rb[PuffLedger.X], cy = wa * ra[PuffLedger.Y] + wb * rb[PuffLedger.Y];
        assertEquals(cx, rc[PuffLedger.X], 1e-9);
        assertEquals(cy, rc[PuffLedger.Y], 1e-9);
        // horizontal second moment per axis and vertical second moment about the merged centre
        double h2 = wa * (sq(ra[PuffLedger.SH]) + 0.5 * sq(ra[PuffLedger.X] - cx)) + wb * (sq(rb[PuffLedger.SH]) + 0.5 * sq(rb[PuffLedger.X] - cx));
        double v2 = wa * (sq(ra[PuffLedger.SV]) + sq(ra[PuffLedger.Y] - cy)) + wb * (sq(rb[PuffLedger.SV]) + sq(rb[PuffLedger.Y] - cy));
        assertEquals(h2, sq(rc[PuffLedger.SH]), 1e-9);
        assertEquals(v2, sq(rc[PuffLedger.SV]), 1e-9);
    }

    private static double sq(double v) {
        return v * v;
    }

    @Test
    void coarseDustSettlesInAboutTwoMinutesFineStays() {
        PuffLedger l = new PuffLedger(AIR);
        l.add(PuffLedger.conventional(1, 0, 0, 64, 0, 64, 0, 6, 4, 0, 0, 0, 1000, 1000, 10));
        l.advanceTo(20 * 120);
        double[] e = l.extinction(1);
        assertTrue(e[2] < 0.25 * 1000, "coarse left after 2 min: " + e[2]);
        assertTrue(e[1] > 0.9 * 1000, "fine left after 2 min: " + e[1]);
    }

    @Test
    void capSeedKeepsTheCapsSecondMoment() {
        PuffLedger.Seed s = PuffLedger.conventional(1, 0, 0, 64, 0, 100, 0, 10, 6, 0, 700, 0, 0, 0, 10);
        double m = 0, m2 = 0;
        for (int i = 0; i < s.count(); i++) {
            int o = i * PuffLedger.STRIDE;
            double e = s.rows()[o + PuffLedger.SOOT], c = s.rows()[o + PuffLedger.SH], x = s.rows()[o + PuffLedger.X];
            m += e;
            m2 += e * (c * c + x * x);
        }
        assertEquals(700, m, 1e-9);
        assertEquals(100, m2 / m, 1e-9);
    }

    @Test
    void densityHistoryFollowsKeyframes() {
        PuffLedger l = new PuffLedger(AIR);
        l.add(seed(1, 0));
        l.advanceTo(2000);
        PuffLedger fresh = new PuffLedger(AIR);
        fresh.add(seed(1, 0));
        fresh.advanceTo(800);
        double[] r = fresh.rows(1);
        double x = r[PuffLedger.X], y = r[PuffLedger.Y], z = r[PuffLedger.Z];
        // tick 800 is a keyframe (step 160): history equals the state then
        assertEquals(fresh.density(x, y, z, 800), l.density(x, y, z, 800), 1e-12);
    }
}
