package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Tells from the engine's readings that the flow has run away: it holds more soot than its sources gave or gains some back, its air stays faster than any source drives it, or
 * cells hold no number. Dust is not compared, for waves lift it from the ground by no account; what walls and the wind took of the soot is not known, so late in a long raid only what comes back tells. Told at once and then every {@link #AGAIN} seconds, for each is a fault of the solver.
 */
final class Runaway {
    /** Soot over what was given, of it and m², that rounding and a late reading do not explain. */
    static final double MORE = 1.1, SOME = 20;
    /** Air this fast, m/s, is a source's for hundredths of a second: longer than {@link #LONG}, s, after the last violent one it is nobody's. */
    static final double FAST = 250, LONG = .4;
    /** A cloud kilometres high drives its ring faster than that for seconds by its own lift: as fast as sound, m/s, or as its law asks ({@link MatterEngine#asks}). */
    static final double SOUND = 340;
    static final double AGAIN = 10;
    /** What was given and is not held any more never comes back: so much of what was given, over {@link #SOME}, less missing than at any reading in the {@link #WINDOW} seconds before was made. */
    static final double GAIN = .01, WINDOW = 10;
    /** Time and soot missing of the readings in the window, those that a later one with less missing does not make idle. */
    private final java.util.ArrayDeque<double[]> missing = new java.util.ArrayDeque<>();
    private double since = Double.NaN, told = Double.NEGATIVE_INFINITY;
    /** How many times it was told. */
    int times;

    /**
     * @param time  the reading's, s
     * @param driven a violent source gives, or gave just now, or the event's own size does
     * @param held  soot in the air and what the account says has left it, m²
     * @param given soot the sources had given then, m²; 0: not known
     * @param room  the most that all cells there are can hold, m²: more was never in the air, so the account itself is torn, its words on the card written over; infinite: not known
     * @return what to log, or null
     */
    @Nullable String of(double time, boolean driven, double held, double given, double room, double speed, double divergence, long broken) {
        if (time < told) told = Double.NEGATIVE_INFINITY;
        if (!missing.isEmpty() && time < missing.peekLast()[0]) missing.clear();
        double gained = gained(time, given - held);
        if (driven || !(speed > FAST)) since = Double.NaN; else if (!(since <= time)) since = time;
        boolean made = given > 0 && (held > MORE * given + SOME || gained > GAIN * given + SOME), fast = time - since > LONG;
        if (!made && !fast && broken == 0 || time - told < AGAIN) return null;
        told = time; times++;
        return String.format(Locale.ROOT, "[matter] RUNAWAY at t=%.2f:%s%s%s; soot held %.0f of %.0f m2 given, %.0f of it gained in %.0f s, speed %.0f m/s, divergence %.1f 1/s, broken cells %d", time, !made ? "" : held > room ? TORN : " matter is made",
                fast ? " air stays fast" : "", broken > 0 ? " cells hold no number" : "", held, given, Math.max(gained, 0), WINDOW, speed, divergence, broken);
    }

    @Nullable String of(double time, boolean driven, double held, double given, double speed, double divergence, long broken) { return of(time, driven, held, given, Double.POSITIVE_INFINITY, speed, divergence, broken); }

    /** What the line says where so much is held as never was in the air. */
    static final String TORN = " the account of matter is torn";

    /** The air was clean since the last reading: nothing of what was missing counts any more. */
    void anew() { missing.clear(); }

    /** How much less is missing now than at most in the window. */
    private double gained(double time, double now) {
        while (!missing.isEmpty() && missing.peekFirst()[0] < time - WINDOW) missing.removeFirst();
        while (!missing.isEmpty() && missing.peekLast()[1] <= now) missing.removeLast();
        missing.addLast(new double[] {time, now}); return missing.peekFirst()[1] - now;
    }
}
