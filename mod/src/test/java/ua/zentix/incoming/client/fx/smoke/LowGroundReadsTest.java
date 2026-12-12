package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The clouds' ground grids are read for every cloud ({@link LowGround.Reads}): a flat stand-in drawn while a cloud waits for its
 * read never counts as read, and a salvo's clouds all get theirs within the frame budget. A stand-in that served (its read tick
 * at {@code Long.MIN_VALUE}, so {@code tick - built} overflowed) was never replaced: every cloud after the first of a frame, and a
 * large cloud whose read outlasted the budget, lay as a flat slab for its whole life.
 */
class LowGroundReadsTest {
    /** A meadow 6 m below the burst's ground, read at 250 ns a column on {@code clock}. */
    private static LowGround.Surface meadow(long[] clock) {
        return (x, z) -> {
            clock[0] += 250;
            return 58;
        };
    }

    @Test
    void aFlatStandInIsNeverRead() {
        LowGround g = new LowGround();
        g.flat(-20, -20, 20, 20, 64);
        assertTrue(g.ready());
        assertFalse(g.read());
        for (long tick : new long[]{0, 1, 19, 20, 1000, Long.MAX_VALUE / 2})
            assertFalse(g.serves(-20, -20, 20, 20, tick), "a stand-in at tick " + tick + " waits for its read");
        // the same stand-in again keeps its crater; a read replaces it
        g.lower(0, 0, 4, 60);
        g.flat(-20, -20, 20, 20, 64);
        assertEquals(60, g.floorAt(0, 0), 1e-6, "the crater stays in the same stand-in");
        long[] clock = {0};
        LowGround.Reads reads = new LowGround.Reads(500_000, () -> clock[0]);
        long tick = 0;
        for (int frame = 0; frame < 100 && !g.read(); frame++) {
            tick = frame / 3;
            reads.frame();
            reads.serve(g, meadow(clock), -20, -20, 20, 20, 64, tick);
        }
        assertTrue(g.read(), "the stand-in was read");
        assertEquals(58, g.at(5, 5), 1e-6, "the grid holds the meadow");
        assertTrue(g.serves(-20, -20, 20, 20, tick), "the read grid serves");
    }

    /**
     * A Grad salvo's forty clouds, each needing a grid of 112² columns (2.8 ms of reads, six frames of the 0.5 ms budget): every
     * cloud has a grid read from the world within the frames their reads take together, each frame within its budget and a row,
     * and from then on no grid is older than the time all forty reads take plus its refresh.
     */
    @Test
    void aSalvoGetsEveryGrid() {
        int clouds = 40;
        long budget = 500_000;
        LowGround[] g = new LowGround[clouds];
        for (int k = 0; k < clouds; k++) g[k] = new LowGround();
        long[] clock = {0};
        LowGround.Surface surface = meadow(clock);
        LowGround.Reads reads = new LowGround.Reads(budget, () -> clock[0]);
        int allRead = -1, frames = 60 * 30;
        long worstFrame = 0, worstAge = 0;
        for (int frame = 0; frame < frames; frame++) {
            long tick = frame / 3, before = clock[0];
            reads.frame();
            boolean all = true;
            for (int k = 0; k < clouds; k++) {
                // discs 30 m across around each impact, 50 m apart along the salvo's ellipse
                double x = 50 * k, z = 0, r = 30;
                reads.serve(g[k], surface, x - r, z - r, x + r, z + r, 64, tick);
                assertTrue(g[k].covers(x - r, z - r, x + r, z + r), "cloud " + k + " drawn over its discs");
                all &= g[k].read();
                if (allRead >= 0) worstAge = Math.max(worstAge, tick - g[k].built());
            }
            worstFrame = Math.max(worstFrame, clock[0] - before);
            if (all && allRead < 0) allRead = frame;
        }
        // one read: the lattice of a 60 m half-size grid at 1.25 m, 112 columns a side
        long columns = 112L * 112, perRead = (columns * 250 + budget - 1) / budget + 1;
        System.out.printf("salvo of %d: every grid read by frame %d (%d frames a read), worst frame %.2f ms, oldest grid %d ticks%n",
                clouds, allRead, perRead, worstFrame * 1e-6, worstAge);
        assertTrue(allRead >= 0 && allRead <= clouds * perRead, "every cloud's grid read by frame " + allRead);
        assertTrue(worstFrame <= budget + 112 * 250, "a frame's reads " + worstFrame + " ns");
        assertTrue(worstAge <= clouds * perRead / 3 + LowGround.REFRESH_TICKS + 2, "oldest grid " + worstAge + " ticks");
    }

    /**
     * The crater goes into the grid when it changes, not every frame, and into every new read (each read gives the relief from
     * before it was dug back).
     */
    @Test
    void theCraterGoesIntoEveryRead() {
        LowGround g = new LowGround();
        g.build((x, z) -> 64, -20, -20, 20, 20, 64, 0);
        g.lower(0, 0, 4, 58);
        assertEquals(58, g.floorAt(0, 0), 1e-6);
        // the same crater again: nothing to walk, the grid stands
        g.lower(0, 0, 4, 58);
        assertEquals(58, g.floorAt(0, 0), 1e-6);
        // a deeper crater goes in
        g.lower(0, 0, 4, 55);
        assertEquals(55, g.floorAt(0, 0), 1e-6);
        // a new read takes the relief back, and the same crater goes into it again
        g.build((x, z) -> 64, -20, -20, 20, 20, 64, 30);
        assertEquals(64, g.floorAt(0, 0), 1e-6);
        g.lower(0, 0, 4, 55);
        assertEquals(55, g.floorAt(0, 0), 1e-6, "the crater in the new read");
    }

    /**
     * A salvo's clouds growing past their grids while forty share the reads: an outgrown or drifted grid keeps the relief it read
     * (the meadow 6 m below the burst's ground) until its next read, never a flat stand-in at the burst's ground. The stand-in in
     * its place laid 6.4 % of the cloud-frames' dust on the base, up to 1.75 s at a time.
     */
    @Test
    void anOutgrownGridKeepsItsReliefWhileItWaits() {
        int clouds = 40;
        LowGround[] g = new LowGround[clouds];
        for (int k = 0; k < clouds; k++) g[k] = new LowGround();
        long[] clock = {0};
        LowGround.Surface surface = meadow(clock);
        LowGround.Reads reads = new LowGround.Reads(500_000, () -> clock[0]);
        long flat = 0, frames = 0, outgrown = 0;
        for (int frame = 0; frame < 60 * 40; frame++) {
            long tick = frame / 3;
            reads.frame();
            for (int k = 0; k < clouds; k++) {
                // discs growing from 10 m to 160 m across over 40 s and drifting 2 m/s downwind
                double r = 10 + 75 * tick / 800.0, x = 500 * k + 0.1 * tick, z = 0;
                boolean wasRead = g[k].read();
                reads.serve(g[k], surface, x - r, z - r, x + r, z + r, 64, tick);
                if (!wasRead) continue;
                frames++;
                if (!g[k].covers(x - r, z - r, x + r, z + r)) outgrown++;
                if (!g[k].read() || Math.abs(g[k].at(x + r, z + r) - 58) > 1e-6 || Math.abs(g[k].floorAt(x - r, z) - 58) > 1e-6) flat++;
            }
        }
        System.out.printf("salvo of %d growing: %d cloud-frames after a read, %d outgrown, %d on a stand-in%n", clouds, frames, outgrown, flat);
        assertTrue(outgrown > 0, "the probe outgrows its grids");
        assertEquals(0, flat, "cloud-frames on a flat stand-in after their grid was read");
    }

    /**
     * Grids their clouds have left take turns by staleness: in a strong wind (10 m/s) every cloud of a salvo of 40 outruns its
     * grid between reads; in asking order the last one waited 61 ticks outside it, by staleness 9.
     */
    @Test
    void cloudsLeavingTheirGridsTakeTurns() {
        int clouds = 40;
        LowGround[] g = new LowGround[clouds];
        for (int k = 0; k < clouds; k++) g[k] = new LowGround();
        long[] clock = {0};
        LowGround.Surface surface = meadow(clock);
        LowGround.Reads reads = new LowGround.Reads(500_000, () -> clock[0]);
        long[] last = new long[clouds];
        long worst = 0;
        for (int frame = 0; frame < 60 * 60; frame++) {
            long tick = frame / 3;
            reads.frame();
            for (int k = 0; k < clouds; k++) {
                double r = 10, x = 500 * k + 0.5 * tick, z = 0;
                boolean covered = g[k].read() && g[k].covers(x - r, z - r, x + r, z + r);
                reads.serve(g[k], surface, x - r, z - r, x + r, z + r, 64, tick);
                if (covered || !g[k].read()) last[k] = tick;
                worst = Math.max(worst, tick - last[k]);
            }
        }
        System.out.printf("salvo of %d in a 10 m/s wind: longest wait outside its grid %d ticks%n", clouds, worst);
        assertTrue(worst < 30, "a cloud waits outside its grid at most 1.5 s: " + worst + " ticks");
    }

    /**
     * Review of #926: clouds never read tied in asking order. Forty clouds arriving one every 2 ticks (a read every 2 ticks
     * at the frame budget), asked newest first: in asking order the first waited for its grid until the last arrived; by its
     * wait each cloud goes in turn.
     */
    @Test
    void cloudsNeverReadGoInTheOrderTheyCame() {
        int clouds = 40;
        LowGround[] g = new LowGround[clouds];
        for (int k = 0; k < clouds; k++) g[k] = new LowGround();
        long[] clock = {0};
        LowGround.Surface surface = meadow(clock);
        LowGround.Reads reads = new LowGround.Reads(500_000, () -> clock[0]);
        long[] born = new long[clouds];
        long worst = 0;
        for (int frame = 0; frame < 60 * 30; frame++) {
            long tick = frame / 3;
            reads.frame();
            for (int k = clouds - 1; k >= 0; k--) {
                if (tick < 2L * k) continue;
                if (tick == 2L * k && frame % 3 == 0) born[k] = tick;
                double x = 200 * k, z = 0, r = 30;
                boolean before = g[k].read();
                reads.serve(g[k], surface, x - r, z - r, x + r, z + r, 64, tick);
                if (!before && g[k].read()) worst = Math.max(worst, tick - born[k]);
            }
        }
        for (int k = 0; k < clouds; k++) assertTrue(g[k].read(), "cloud " + k + " read");
        System.out.printf("%d clouds arriving every 2 ticks, newest asked first: longest wait for a first read %d ticks%n", clouds, worst);
        assertTrue(worst < 30, "a new cloud waits for its first read at most 1.5 s: " + worst + " ticks");
    }
}
