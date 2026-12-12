package ua.zentix.incoming.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * After a blocked client thread the conventional effects follow the server's clock ({@link ClientStall}): a client and a
 * server played tick by tick, the server's time packet every 20 of its ticks, the client's frames as {@code Minecraft.runTick}
 * runs them (the timer's ticks, the queued packets, then at most ten ticks).
 */
class ClientStallTest {
    /** A client and a server on one wall clock (ms). */
    private static final class Play {
        final ClientStall.Lost lost = new ClientStall.Lost();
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
            lost.frame(asked);
            // the queued packets, in order, before the frame's ticks
            while (!wire.isEmpty() && wire.peek()[0] <= wall) {
                long[] p = wire.poll();
                long jump = lost.server(level, p[1]);
                effects += jump;
                moved += jump;
                level = p[1];
            }
            for (int k = 0; k < Math.min(ClientStall.CATCH_UP, asked); k++) {
                level++;
                effects++;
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

    @Test
    void vanillaStillCallsWhatTheMixinsWatch() throws Exception {
        ClassLoader l = getClass().getClassLoader();
        Class<?> timer = Class.forName("net.minecraft.client.DeltaTracker$Timer", false, l);
        assertEquals(int.class, timer.getMethod("advanceTime", long.class, boolean.class).getReturnType());
        Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetTimePacket", false, l);
        Class.forName("net.minecraft.client.multiplayer.ClientPacketListener", false, l).getMethod("handleSetTime", packet);
        Class.forName("net.minecraft.client.multiplayer.ClientLevel", false, l).getMethod("setGameTime", long.class);
        // a NeoForge server sends its own payload in place of vanilla's packet to a client with its channel (every client here)
        Class<?> neo = Class.forName("net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload", false, l);
        Class<?> context = Class.forName("net.neoforged.neoforge.network.handling.IPayloadContext", false, l);
        Class.forName("net.neoforged.neoforge.network.handlers.ClientPayloadHandler", false, l).getMethod("handle", neo, context);
        assertEquals(long.class, neo.getMethod("gameTime").getReturnType());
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
