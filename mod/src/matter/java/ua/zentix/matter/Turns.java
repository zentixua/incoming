package ua.zentix.matter;

/**
 * The clock of the detail's two phases (docs/design/matter/picture.md). In turn one leaves and the other takes its place, lump by lump, and then what left begins
 * again unseen. How far the turn is goes on evenly in the time that is shown: a new solution leaps nowhere, and another pace
 * comes by and by.
 * What begins again does so with a solution, and frames show that up to a whole step later, the parts of a cut step too, so the next turn waits as long.
 */
final class Turns {
    /** Turns that ended. While the count is even the second phase leaves. */
    int ended;
    /** How far the turn is at the last solution's time: under 0 it has not begun, over 1 it is over. */
    double gone;
    /** Turns a second. */
    double rate;

    /** The cloud is gone: the next one has its own pace at once. */
    void clear() { rate = 0; }

    /** Goes on by {@code dt} seconds, a part of a step of {@code whole}, towards phases that live {@code life} seconds. True: a turn is over, and the phase that left begins again with this step. */
    boolean step(double dt, double whole, double life) {
        gone += rate * dt; boolean over = gone >= 1 - 1e-6;
        double want = 1 / Math.max(.5 * life - whole, 2 * whole);
        // a strike beside a calm cloud makes it turn faster by and by, not at once
        rate = Math.min(rate == 0 ? want : Math.clamp(want, rate * Math.exp(-dt / .3), rate * Math.exp(dt / .15)), 1 / (2 * whole));
        if (over) { ended = (ended + 1) % 2600; gone = -rate * whole; }        // after so many the seeds are whole again
        return over;
    }

    /** How much of the second phase shows at the last solution's time; under 0 and over 1 count: every lump has a moment of its own. */
    double second() { return ended % 2 == 0 ? 1 - gone : gone; }

    /** What {@code seconds} after the solution add to that. */
    double since(double seconds) { return (ended % 2 == 0 ? -1 : 1) * rate * seconds; }
}
