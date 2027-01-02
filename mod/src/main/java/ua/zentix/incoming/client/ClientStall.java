package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import ua.zentix.incoming.client.fx.CountedJump;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;

/**
 * The time a blocked client thread lost. Vanilla's frame runs at most {@link #CATCH_UP} client ticks however long the frame
 * took ({@code Minecraft.runTick}) and drops the rest, so after the thread was blocked N seconds every clock that counts client
 * ticks ({@link ClientTicks}: blast ages, the smoke grid, crater smoke, trails) resumes half a second past its pre-stall state,
 * N − 0.5 s behind the server, for the rest of its life. The server's time packet, every second, sets the level's game time:
 * what it moved by between two client ticks is how far the level fell behind ({@link Watch}); the conventional effects move by what the server ran of the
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

    /**
     * What a frame asked for and what the server's time moved, read from the game's own values around its ticks: vanilla sets the
     * level's time only by the server's packet or in the level's own tick, so a level time that differs in the next pre-tick from
     * the last post-tick is a packet's, and the difference is how far the level was off.
     */
    public static final class Watch {
        /** Client ticks after which dropped ticks no packet confirmed are forgotten: five of the server's time packets. */
        static final int FORGET = 100;
        final Lost lost = new Lost();
        private Object level;
        private long shown;
        private int age;

        /**
         * A client tick begins in level {@code now} at game time {@code time}; {@code asked} — the client ticks this frame asked for, in
         * its first tick, otherwise −1. Returns the ticks to move the effects by.
         */
        public long pre(Object now, long time, int asked) {
            if (asked >= 0) {
                long before = lost.dropped();
                lost.frame(now, asked);
                if (lost.dropped() > before) age = 0;
            }
            long jump = now != null && now == level && time != shown ? lost.server(now, shown, time) : 0;
            if (lost.dropped() > 0 && ++age > FORGET) lost.clear();
            return jump;
        }

        /** The client tick is over. */
        public void post(Object now, long time) {
            level = now;
            shown = time;
        }

        public void clear() {
            lost.clear();
            level = null;
        }
    }

    /**
     * Client ticks the frame's timer gave ({@code DeltaTracker.Timer.advanceTime}), from what it still shows: {@code delta} ticks passed
     * and {@code rest} of a tick is left over, so the whole ones are {@code delta − rest} plus the last frame's rest, under one.
     */
    static int asked(float delta, float rest) {
        return (int) Math.ceil(delta - rest - 0.01);
    }

    private static final Watch WATCH = new Watch();
    /** The next client tick is its frame's first. */
    private static boolean frameStarts = true;
    /** Ticks moved since the start (the {@code SCENARIO} lines). */
    private static long moved;

    private ClientStall() {}

    /** A frame is about to be drawn: its client ticks are over. */
    public static void frame() {
        frameStarts = true;
    }

    /** Client pre-tick, before any effect's clock. */
    public static void pre(Minecraft mc) {
        int asked = -1;
        if (frameStarts) {
            frameStarts = false;
            asked = asked(mc.getTimer().getGameTimeDeltaTicks(), mc.getTimer().getGameTimeDeltaPartialTick(true));
        }
        long jump = WATCH.pre(mc.level, mc.level == null ? 0 : mc.level.getGameTime(), asked);
        if (jump > 0) move(mc, jump);
    }

    /** Client post-tick. */
    public static void post(Minecraft mc) {
        WATCH.post(mc.level, mc.level == null ? 0 : mc.level.getGameTime());
    }

    private static void move(Minecraft mc, long jump) {
        // paused or frozen, the effects stand still with the level; a replay's seek and video export set the position themselves
        if (mc.isPaused() || mc.level == null || !mc.level.tickRateManager().runsNormally()) return;
        if (Replay.active() && (!Replay.steady() || FlashbackReplay.exporting())) return;
        moved += jump;
        CountedJump.apply(jump);
    }

    /** World exit: nothing dropped carries into the next world. */
    public static void reset() {
        WATCH.clear();
    }

    public static long moved() {
        return moved;
    }
}
