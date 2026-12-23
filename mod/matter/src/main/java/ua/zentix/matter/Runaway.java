package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Tells from the engine's readings that the flow has run away: it holds more soot than its sources gave, its air stays faster than any source drives it, or
 * cells hold no number. Dust is not compared, for waves lift it from the ground by no account; nor is what thinned away known, so soot made late in a long raid is seen late. Told at once and then every {@link #AGAIN} seconds, for each is a fault of the solver.
 */
final class Runaway {
    /** Soot over what was given, of it and m², that rounding and a late reading do not explain. */
    static final double MORE = 1.1, SOME = 20;
    /** Air this fast, m/s, is a source's for hundredths of a second: longer than {@link #LONG}, s, after the last violent one it is nobody's. */
    static final double FAST = 250, LONG = .4;
    static final double AGAIN = 10;
    private double since = Double.NaN, told = Double.NEGATIVE_INFINITY;
    /** How many times it was told. */
    int times;

    /**
     * @param time  the reading's, s
     * @param driven a violent source gives, or gave just now
     * @param held  soot in the air, m²
     * @param given soot the sources gave, m²; 0: not known
     * @return what to log, or null
     */
    @Nullable String of(double time, boolean driven, double held, double given, double speed, double divergence, long broken) {
        if (time < told) told = Double.NEGATIVE_INFINITY;
        if (driven || !(speed > FAST)) since = Double.NaN; else if (!(since <= time)) since = time;
        boolean made = given > 0 && held > MORE * given + SOME, fast = time - since > LONG;
        if (!made && !fast && broken == 0 || time - told < AGAIN) return null;
        told = time; times++;
        return String.format(Locale.ROOT, "[matter] RUNAWAY at t=%.2f:%s%s%s; soot held %.0f of %.0f m2 given, speed %.0f m/s, divergence %.1f 1/s, broken cells %d", time, made ? " matter is made" : "",
                fast ? " air stays fast" : "", broken > 0 ? " cells hold no number" : "", held, given, speed, divergence, broken);
    }
}
