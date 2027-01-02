package ua.zentix.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A game that goes a tick a frame at most ({@link FrameClock#held}), by the order the game itself has: count the time since the last frame, draw, wait for the frame limit. */
class FrameClockTest {
    /** Ticks in {@code seconds} of the clock where a frame takes {@code draws} ms and the limit is {@code limit} frames a second. */
    private static double ticks(int seconds, long draws, int limit) {
        long now = 0, last = 0, next = 0; double ticks = 0;
        while (now < seconds * 1000L) {
            ticks += (now - last) / 50.; last = now;
            now += draws; last = FrameClock.held(last, now, 50);
            next = Math.max(next + 1000 / limit, now); now = next;
        }
        return ticks;
    }

    /** A take of sound is real time: 12 s of it must not hold 20 s of the effect. */
    @Test
    void quickFramesGoByTheClock() {
        for (long draws : new long[] {2, 15, 40}) assertEquals(240, ticks(12, draws, 20), 2, draws + " ms a frame");
        assertEquals(240, ticks(12, 5, 120), 2);
    }

    /** What takes every step waits for its frames: a slow one is a tick, not all it took. */
    @Test
    void aSlowFrameIsOneTick() {
        assertEquals(12, ticks(12, 1000, 20), 1);
    }
}
