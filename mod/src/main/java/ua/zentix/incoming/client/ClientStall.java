package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import ua.zentix.incoming.client.fx.CountedJump;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;

/**
 * The time a blocked client thread lost. Vanilla's frame runs at most {@link #CATCH_UP} client ticks however long the frame
 * took ({@code Minecraft.runTick}) and drops the rest, so after the thread was blocked N seconds every clock that counts client
 * ticks ({@link ClientTicks}: blast ages, the smoke grid, crater smoke, trails) resumes half a second past its pre-stall state,
 * N − 0.5 s behind the server, for the rest of its life. The server's time packet ({@code ClientboundSetTimePacket}, every
 * second) tells how far the level's game time fell behind; the conventional effects move by what the server ran of the
 * dropped ticks, through the same jump as a night nobody in the dimension saw ({@link CountedJump}: nobody saw these frames
 * either, so no crossfade). Bounded both ways: never more than vanilla dropped (network jitter in normal play moves nothing),
 * never more than the server ran (a server that skipped ticks under the same stall, {@code MinecraftServer}'s "Can't keep
 * up", is the clock). Short-lived particles keep their own ages (seconds; the ones a stall caught are gone a moment after).
 * The nuclear show follows the server's clocks by itself ({@code ClientClock}).
 */
public final class ClientStall {
    static {
        LeftWorld.session(ClientStall::reset);
    }

    /** Client ticks a frame runs at most ({@code Minecraft.runTick}: {@code Math.min(10, i)}). */
    public static final int CATCH_UP = 10;

    /** The rule, without the game: dropped ticks the server has not yet confirmed. */
    public static final class Lost {
        private long dropped;

        /** A frame asked for {@code asked} client ticks; the ones past {@link #CATCH_UP} are dropped. */
        public void frame(int asked) {
            if (asked > CATCH_UP) dropped += asked - CATCH_UP;
        }

        /**
         * The server's game time {@code server} arrives over the client's own {@code local}: the ticks to move the effects by.
         * The server ahead takes up to what was dropped; the client level, its catch-up ticks already counted, at or past the
         * server leaves nothing dropped to take (a server that skipped ticks too).
         */
        public long server(long local, long server) {
            long ahead = server - local;
            if (ahead <= 0) {
                dropped = 0;
                return 0;
            }
            long jump = Math.min(dropped, ahead);
            dropped -= jump;
            return jump;
        }

        public void clear() {
            dropped = 0;
        }

        /** The level the dropped ticks were lost in: a new one (respawn, dimension change) starts at 0 until the server's time. */
        private Object level;

        /** {@link #frame} in {@code now} (null: no level, nothing counts); another level than the last forgets what was dropped. */
        public void frame(Object now, int asked) {
            if (now != level) {
                clear();
                level = now;
            }
            if (now != null) frame(asked);
        }

        /**
         * {@link #server} in {@code now}: a level made since the last frame (its respawn and time packets handled in one batch)
         * lost nothing yet, so it moves nothing and forgets what the old level dropped.
         */
        public long server(Object now, long local, long server) {
            if (now != level) {
                clear();
                level = now;
                return 0;
            }
            return server(local, server);
        }

        public long dropped() {
            return dropped;
        }
    }

    private static final Lost LOST = new Lost();
    /** Ticks moved since the start (the {@code SCENARIO} lines). */
    private static long moved;

    private ClientStall() {}

    /** {@code DeltaTracker.Timer.advanceTime} returned {@code asked} client ticks for this frame (client thread). */
    public static void frame(int asked) {
        LOST.frame(Minecraft.getInstance().level, asked);
    }

    /** The server's game time {@code server} is about to replace the level's {@code local} (client thread, in packet order). */
    public static void serverTime(long local, long server) {
        Minecraft mc = Minecraft.getInstance();
        long jump = LOST.server(mc.level, local, server);
        if (jump <= 0) return;
        // paused or frozen, the effects stand still with the level; a replay's seek and video export set the position themselves
        if (mc.isPaused() || mc.level == null || !mc.level.tickRateManager().runsNormally()) return;
        if (Replay.active() && (!Replay.steady() || FlashbackReplay.exporting())) return;
        moved += jump;
        CountedJump.apply(jump);
    }

    /** World exit: nothing dropped carries into the next world. */
    public static void reset() {
        LOST.clear();
    }

    public static long moved() {
        return moved;
    }
}
