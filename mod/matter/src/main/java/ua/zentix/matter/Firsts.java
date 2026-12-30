package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Locale;

/**
 * First runs of the programs. A driver finishes a program only when it runs for the first time, and holds the frame for it: all of them in one frame
 * took seconds on a cold cache, and once the driver gave the frame up. So the rehearsal ({@link MatterWarm}) lets a few new ones run a frame.
 */
final class Firsts {
    /** Programs a frame of the rehearsal may meet. */
    static final int FEW = 2;

    private final Set<String> met = new HashSet<>();
    private final List<String> now = new ArrayList<>();
    private int most = Integer.MAX_VALUE, frames, high, all;
    private double longest, game; private String of = "", ofGame = ""; private @Nullable String before;

    /** Whether {@code program} runs now; one that is new to a frame that has met its share waits for another. */
    boolean may(String program) {
        if (met.contains(program)) return true;
        if (now.size() >= most) return false;
        met.add(program); now.add(program); MatterCalls.first(program); return true;
    }

    /** Frames of the rehearsal without a new program after which none is waited for: one that some state of the world never asks for may hold no event. */
    private static final int STUCK = 200;

    /** Another rehearsal, which may meet what this one could not. */
    void again() { all = frames; }

    boolean stuck() { return frames - all > STUCK; }

    /** This program will not run here: nothing waits for it. */
    void without(String program) { met.add(program); }

    boolean met(String program) { return met.contains(program); }

    /** A frame of the rehearsal begins; {@code last}: how long the game's frame before it was, ms. */
    void begin(double last) {
        if (before != null && last > game) { game = last; ofGame = before; }
        before = null; now.clear(); most = FEW;
    }

    /** New programs of one frame while an event waits: a driver that finishes them behind the clock's back must not get all in one. */
    private static final int WAITED = 4 * FEW;

    /** Lets as many again into this frame; false: it has met enough. */
    boolean more() { most = Math.min(now.size() + FEW, WAITED); return now.size() < WAITED; }

    /** It ends after {@code ms}; from here on nothing waits. */
    void end(double ms) {
        frames++; high = Math.max(high, now.size()); if (!now.isEmpty()) all = frames; before = now.isEmpty() ? "none new" : String.join(" ", now);
        if (ms > longest) { longest = ms; of = before; }
        now.clear(); most = Integer.MAX_VALUE;
    }

    /** For the log. */
    String words() {
        return String.format(Locale.ROOT, "%d programs met in %d frames, at most %d new in one; longest %.1f ms of the engine's (%s), %.1f ms of the game's (%s)", met.size(), all, high, longest, of, game, ofGame);
    }

    /** The programs are gone; the next ones are new to the driver. */
    void forget() { met.clear(); now.clear(); frames = high = all = 0; longest = game = 0; before = null; most = Integer.MAX_VALUE; }
}
