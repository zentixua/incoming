package ua.zentix.destruction.api;

import net.minecraft.util.Mth;

/** Classes of distance from an eye, two to an octave: how much is to fall where, told in a few numbers. Both sides. */
public final class Distances {
    public static final int CLASSES = 16;
    /** Where the second one begins, blocks. */
    public static final double NEAREST = 64;

    private Distances() {}

    public static int of(double away) {
        return Mth.clamp((int) Math.floor(2 * Math.log(Math.max(1, away) / NEAREST) / Math.log(2)), 0, CLASSES - 1);
    }

    public static double middle(int c) {
        return NEAREST * Math.pow(2, (c + .5) / 2);
    }
}
