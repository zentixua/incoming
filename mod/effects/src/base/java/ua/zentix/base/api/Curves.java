package ua.zentix.base.api;

/** Curves every law draws with. */
public final class Curves {
    private Curves() {}

    /** From 0 at {@code from} to 1 at {@code to} without a corner at either end, 0 before and 1 behind: {@code smoothstep} of the shaders. {@code from} over {@code to} goes down. */
    public static double smooth(double from, double to, double x) {
        double t = Math.clamp((x - from) / (to - from), 0., 1.);
        return t * t * (3 - 2 * t);
    }
}
