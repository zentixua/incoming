package ua.zentix.incoming.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * After a blocked client thread the conventional effects follow the server's clock ({@link ClientStall}): a client and a
 * server played tick by tick, the server's time packet every 20 of its ticks, the client's frames as {@code Minecraft.runTick}
 * runs them (the timer's ticks, the queued packets, then at most ten ticks with their pre and post events).
 */
class ClientStallTest {
    /** A client and a server on one wall clock (ms). */
    private static final class Play {
        final ClientStall.Watch watch = new ClientStall.Watch();
        final ClientStall.Lost lost = watch.lost;
        /** The same rule told of every packet as it comes (what a hook in the packet handler would see): the two must agree. */
        final ClientStall.Lost told = new ClientStall.Lost();
        long toldMoved;
        final Object here = new Object();
        final Random random = new Random(7);
        /** Server game time, the time of its next tick (ms), the client level's game time and the effects' clock. */
        long server, serverNext, level, effects, moved;
        long wall, residual;
        /** Packets in flight: send time + latency (ms) and the game time sent. */
        final java.util.ArrayDeque<long[]> wire = new java.util.ArrayDeque<>();
        int latency = 40, jitter;
        /** The server skips its ticks when this far behind (ms; {@code MinecraftServer}: "Can't keep up"). */
        long skipBehind = Long.MAX_VALUE;

        /** The server runs to wall time {@code t}. */
        void serverTo(long t) {
            if (t - serverNext > skipBehind) serverNext = t;
            while (serverNext <= t) {
                server++;
                if (server % 20 == 0) wire.add(new long[] {serverNext + latency + (jitter > 0 ? random.nextInt(2 * jitter + 1) - jitter : 0), server});
                serverNext += 50;
            }
        }

        /** One client frame that took {@code ms} of wall time before it ran. */
        void frame(long ms) {
            wall += ms;
            serverTo(wall);
            residual += ms;
            int asked = (int) (residual / 50);
            residual -= asked * 50L;
            assertEquals(asked, ClientStall.asked(ms / 50f, residual / 50f), "ticks read back from the timer");
            told.frame(asked);
            // the queued packets, in order, before the frame's ticks
            while (!wire.isEmpty() && wire.peek()[0] <= wall) {
                long[] p = wire.poll();
                toldMoved += told.server(level, p[1]);
                level = p[1];
            }
            for (int k = 0; k < Math.min(ClientStall.CATCH_UP, asked); k++) {
                long jump = watch.pre(here, level, k == 0 ? asked : -1);
                effects += jump;
                moved += jump;
                level++;
                effects++;
                watch.post(here, level);
            }
        }

        void play(long seconds, long frameMs) {
            for (long t = 0; t < seconds * 1000; t += frameMs) frame(frameMs);
        }
    }

    @Test
    void afterAStallTheEffectsAreAtTheServersTime() {
        for (int stall : new int[] {1, 10, 30, 120}) {
            Play p = new Play();
            p.play(5, 16);
            assertEquals(0, p.moved, "nothing moves in steady play");
            p.frame(stall * 1000L);
            // the first frame after the stall already draws the server's time (less the packets' age): vanilla alone left the
            // effects stall − 0.5 s behind
            long behind = p.server - p.effects;
            assertTrue(behind >= 0 && behind <= 20, "stall " + stall + " s: effects " + behind + " ticks behind the server");
            p.play(3, 16);
            assertTrue(Math.abs(p.server - p.effects) <= 2, "stall " + stall + " s, 3 s on: " + (p.server - p.effects) + " ticks off");
        }
    }

    @Test
    void networkJitterMovesNothing() {
        Play p = new Play();
        p.jitter = 30;
        p.latency = 120;
        p.play(120, 16);
        assertEquals(0, p.moved);
    }

    @Test
    void aClientAtOneFrameASecondKeepsTheServersPace() {
        Play p = new Play();
        p.play(2, 16);
        // a frame a second asks 20 ticks and runs 10: the level fell behind at half pace without the rule
        p.play(60, 1000);
        assertTrue(Math.abs(p.server - p.effects) <= 20, (p.server - p.effects) + " ticks off");
    }

    @Test
    void aServerThatSkippedTicksIsTheClock() {
        Play p = new Play();
        p.skipBehind = 2000;
        p.play(5, 16);
        // the whole process stalled: the server skipped its 28 s too
        p.wall += 30_000;
        p.serverNext = p.wall;
        p.frame(16);
        p.play(3, 16);
        // never past the server by more than the ten ticks vanilla caught up
        assertTrue(p.effects - p.server <= ClientStall.CATCH_UP, (p.effects - p.server) + " ticks ahead of the server");
        assertEquals(0, p.lost.dropped(), "what the server did not run is forgotten");
    }

    /**
     * Random play: steady frames, stalls of any length, jitter, a server that skips or not. The effects end no farther behind the
     * server than a rule told of every packet would leave them, often nearer: that one forgot the dropped ticks when the first packet of
     * the queue was older than the level, though the next ones confirmed them. Ahead of it they are by the ticks vanilla catches up after
     * each stall at most, as before.
     */
    @Test
    void theLevelsTimeTellsWhatThePacketsWould() {
        int nearer = 0;
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            Play p = new Play();
            p.latency = 20 + r.nextInt(150);
            p.jitter = r.nextInt(20);
            if (r.nextBoolean()) p.skipBehind = 2000;
            int stalls = 0;
            for (int n = 0; n < 12; n++) {
                p.play(1 + r.nextInt(4), 8 + r.nextInt(60));
                if (r.nextInt(3) == 0) {
                    p.frame(200 + r.nextInt(20_000));
                    stalls++;
                }
                long off = p.server - p.effects, toldOff = off + p.moved - p.toldMoved;
                String how = "seed " + seed + ": " + off + " ticks behind, by the packets " + toldOff;
                assertTrue(off <= Math.max(toldOff, 0) + 3, how);
                assertTrue(off >= -(ClientStall.CATCH_UP * stalls + 3), how);
                if (off + 3 < toldOff) nearer++;
            }
        }
        assertTrue(nearer > 0);
    }

    /** Dropped ticks that no packet ever confirmed do not wait for a later jitter of the server's time. */
    @Test
    void unconfirmedTicksAreForgotten() {
        var watch = new ClientStall.Watch();
        Object level = new Object();
        watch.post(level, 1000);
        assertEquals(0, watch.pre(level, 1000, 60));
        assertEquals(50, watch.lost.dropped());
        for (int i = 0; i < ClientStall.Watch.FORGET; i++) watch.pre(level, 1000, -1);
        assertEquals(0, watch.lost.dropped());
    }

    /**
     * Review of #926: the dimension-change guard. Ticks dropped in one level never move the next one's effects: a new
     * level (respawn, dimension change) seen first by a frame or first by the server's time starts from nothing.
     */
    @Test
    void anotherLevelForgetsWhatTheOldOneDropped() {
        Object overworld = new Object(), nether = new Object();
        var lost = new ClientStall.Lost();
        lost.frame(overworld, 40);
        assertEquals(30, lost.dropped());
        lost.frame(nether, 1);
        assertEquals(0, lost.dropped(), "a frame in a new level");
        assertEquals(0, lost.server(nether, 100, 200), "nothing dropped there yet");

        lost.frame(overworld, 40);
        assertEquals(0, lost.server(nether, 100, 200), "the server's time first in a new level");
        assertEquals(0, lost.dropped());
        lost.frame(nether, 15);
        assertEquals(5, lost.server(nether, 100, 200), "the new level's own drop still moves it");

        lost.frame(overworld, 40);
        lost.frame(null, 40);
        assertEquals(0, lost.dropped(), "no level counts nothing");
    }
}
