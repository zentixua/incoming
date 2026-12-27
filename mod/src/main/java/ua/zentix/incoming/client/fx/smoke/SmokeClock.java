package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.TickTime;

/**
 * The motion age of smoke in this dimension (M, {@code util/StrikeClock}): unpaused client ticks plus the jumps nobody here saw
 * ({@link #jump}).
 */
public final class SmokeClock {
    private static long ticks;

    private SmokeClock() {}

    /** Seconds of the clock at a tick fraction. */
    public static double seconds(float partial) {
        return TickTime.at(ticks, partial) / 20.0;
    }

    /** A jump nobody in this dimension saw ({@code CountedJump}): everything in the air is {@code by} ticks older. */
    public static void jump(long by) {
        ticks += Math.max(0, by);
    }

    /** Client tick (unpaused). */
    public static void tick() {
        ticks++;
    }
}
