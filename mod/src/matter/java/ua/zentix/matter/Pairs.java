package ua.zentix.matter;

/**
 * The clock of the two solutions the picture shows the time between (docs/design/matter/picture.md): when a step is begun, how fast it is worked through, and what share of the
 * picture the later solution has. The later one has to be there before its time, so the solver runs ahead of the time shown; a solution made waits for its turn.
 */
final class Pairs {
    /** Steps before its end at which a step is begun whose works the frames share: the one that is shown meanwhile, and what the works take of the one before. */
    static final double LEAD = 1.7;

    private Pairs() {}

    /** Steps the solver runs ahead. Where every frame takes whole steps, {@code single} false, the last of them ends just after the time shown. */
    static double lead(boolean single) { return single ? LEAD : 1; }

    /** Whether at {@code t} the step of {@code step} seconds from {@code end} on is due. */
    static boolean begins(double t, double end, double step, boolean single) { return end + step <= t + lead(single) * step + 1e-6; }

    /**
     * Share of a step's works to be done by the end of a frame that shows {@code t} and lasts {@code frame}: all before the time shown reaches the step's beginning {@code from}, where
     * its solution is first asked for. A step begun late, as the first of a cloud, still takes {@code .6} of its length: in one frame it would hold it up.
     */
    static double worked(double t, double frame, double begun, double from, double step) { return (t + frame - begun) / Math.max(from - begun, .6 * step); }

    /** Whether the solution of {@code next} takes over at {@code t}: the time of the later one shown, {@code to}, has come; NaN: none is shown yet. */
    static boolean due(double t, double to, double next) { return Double.isNaN(to) || next != to && t >= to - 1e-6; }

    /** The later solution's share of the picture at {@code t}; {@code from} NaN: it is alone. */
    static double share(double from, double to, double t) { return Double.isNaN(from) || !(to > from) || t >= to ? 1 : Math.clamp((t - from) / (to - from), 0, 1); }
}
