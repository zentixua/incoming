package ua.zentix.fire.client;

/** The flames' own time: solved in equal steps, shown in every frame as far on as the frame is. */
final class Pace {
    static final double STEP = 1 / 30.;
    private double solved, owed, last;

    /** Seconds; the sum of a long and a float is a float, which in a world of some days holds no part of a tick: the flames then stood still for most frames. */
    static double at(long ticks, float partial) {
        return (ticks + (double) partial) / 20;
    }

    /**
     * To the time of this frame, s; a frame of over a step may let go of what two steps cannot catch up with.
     *
     * @return how many steps are to be solved before it is drawn, each begins with {@link #step}
     */
    int go(double now) {
        owed = Math.clamp(owed + now - last, 0, 2 * STEP + 1e-6);
        last = now;
        // a hair before its time, or frames of just a step would by turns get none and two
        return (int) ((owed + 1e-4) / STEP);
    }

    /** @return the time the step ends at */
    double step() {
        owed = Math.max(0, owed - STEP);
        return solved = (solved + STEP) % 3600;
    }

    /** The step before the last, s: the picture is a step behind what is solved, for it lies between the two. */
    double before() {
        return solved - STEP;
    }

    /** How far the picture is past {@link #before}, s. */
    double since() {
        return owed;
    }

    /** How far the last step is past the picture, s. */
    double left() {
        return STEP - owed;
    }
}
