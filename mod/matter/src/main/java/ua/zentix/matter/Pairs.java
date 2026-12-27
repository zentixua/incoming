package ua.zentix.matter;

/**
 * The clock of the two solutions the picture shows the time between (docs/design/matter/picture.md): when a step is begun, how fast it is worked through, and what share of the
 * picture the later solution has. The later one has to be there before its time, so the solver runs ahead of the time shown; a solution made waits for its turn.
 */
final class Pairs {
    /** Time, s, that the works of a step have at least where the frames share them: three frames at 60. A step of a tenth has no more there, or a burst in standing smoke would wait for one begun long before it. */
    static final double WORK = .05;

    private Pairs() {}

    /**
     * Seconds by which the solver's last step may begin after the time shown. Where every frame takes whole steps, {@code single} false, its last ends just after that time. Where
     * frames of {@code frame} s are longer than at 60 the works have three of them too, up to all the time of a step of {@code step}: at 30 a second one frame of three took a whole step, and was twice as long as the others.
     */
    static double lead(boolean single, double frame, double step) { return single ? Math.clamp(3 * frame, WORK, Math.max(step, WORK)) : 0; }

    /** Frames longer than this, s, have no time to spare on the card. What a burst's first moments left undone is then made up by {@link #GAIN} more than the time that goes: all at once it makes those frames longer still. */
    static final double FULL = 1 / 40., GAIN = 1.15;

    /** Whether the solver, {@code late} s behind where it would now begin, makes that up little by little in frames of {@code frame} s. Much later than that it would show. */
    static boolean eases(boolean single, double frame, double late) { return single && frame > FULL && late > 3 * WORK + frame && late < 1; }

    /** Seconds the solver may go on by after a frame of {@code frame} s, with {@code had} left; a step begun takes its own. */
    static double credit(double had, double frame) { return Math.min(had + GAIN * frame, GAIN * frame + 2 * WORK); }

    /** Whether there is enough {@code credit} for a step of {@code step} s, or will be within half a frame. */
    static boolean affords(double credit, double frame, double step) { return credit + GAIN * frame / 2 >= step; }

    /** Share of the works of a step of {@code step} s begun at {@code begun} to be done by the end of a frame that shows {@code t}, where it is made up little by little, in whole frames and rather one less, for the credit holds the next back. */
    static double eased(double t, double frame, double begun, double step) { return !(frame > 0) ? 0 : (t + frame - begun) / Math.max(Math.floor(step / GAIN / frame + .15), 1) / frame; }

    /**
     * The moment shown while the solver makes up slowly: it goes on from the last one, {@code was}, with every frame, a little faster than time until it is the present one, {@code real}, again.
     * The present one is further ahead of the last solution, {@code to}, than its velocity may carry it, {@code most}: the picture stood there and leapt with every solution. Ahead of that solution it only keeps time.
     */
    static double shown(double was, double real, double to, double most, double frame) {
        double from = Double.isNaN(to) ? was : Math.min(was, to + most); return Math.min(real, from + (from > to ? 1 : GAIN) * frame);
    }

    /** Whether at {@code t} the step of {@code step} seconds from {@code end} on is due. */
    static boolean begins(double t, double end, double lead) { return end <= t + lead + 1e-6; }

    /**
     * Whether a step may begin at all. Where the frames share the works one that begins finishes the one before and takes the volumes of its solution: under load, where every
     * frame begins one, none would ever be shown. So the last has to be done, {@code busy}, and to have had its time in the picture, {@code unshown}.
     */
    static boolean free(boolean single, boolean busy, boolean unshown) { return !single || !busy && !unshown; }

    /**
     * Whether a slow frame, which takes steps whole, may begin one more. After one it has done, {@code made}, only if the next is likely done in it too: it has {@code left} for that and the last took
     * {@code needs}, ns. One left half way has the volumes of the solution just made, and where every frame leaves one none would ever be shown.
     */
    static boolean another(boolean made, long left, long needs) { return !made || needs <= left; }

    /** Whether what is left of a prepared step comes at once in this frame: the solver, {@code late} s behind where a step of {@code step} would now begin, would else lose more and more. */
    static boolean hurries(double late, double step) { return late >= 2 * step; }

    /**
     * Share of a step's works to be done by the end of a frame that shows {@code t} and lasts {@code frame}: all in the first frame whose time has reached the step's beginning
     * {@code from}, where its solution is first asked for. A step begun too late for that, as the first of a cloud, takes two frames' time however long it is: all in one frame would hold that up.
     */
    static double worked(double t, double frame, double begun, double from) { double left = from - begun; return (t + frame - begun) / (left > .0125 ? left + frame : .03); }

    /** Whether the solution of {@code next} takes over at {@code t}: the time of the later one shown, {@code to}, has come; NaN: none is shown yet. */
    static boolean due(double t, double to, double next) { return Double.isNaN(to) || next != to && t >= to - 1e-6; }

    /** The later solution's share of the picture at {@code t}; {@code from} NaN: it is alone. */
    static double share(double from, double to, double t) { return Double.isNaN(from) || !(to > from) || t >= to ? 1 : Math.clamp((t - from) / (to - from), 0, 1); }
}
