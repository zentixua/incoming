package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.DoubleFunction;

/** From what on each thing goes, by the way it is pushed: found by halving. Lost means a tenth of its blocks or more. */
final class Ways {
    static double from(Town t, double lo, double hi, DoubleFunction<Cases.Event> e) {
        int[][] at = Run.blocks(t);
        if (Run.of(t, at, e.apply(hi)).lost().size() * 10 < at[0].length) return Double.POSITIVE_INFINITY;
        for (int k = 0; k < 24; k++) {
            double m = Math.sqrt(lo * hi);
            if (Run.of(t, at, e.apply(m)).lost().size() * 10 >= at[0].length) hi = m;
            else lo = m;
        }
        return hi;
    }

    /** Slants along x alone, three storeys' posts high, in the rows at both sides and one between. */
    static Town braced() {
        Town t = Cases.posts();
        for (int f = 0; f < 5; f++) for (int z : new int[]{0, 5, 15}) for (int x : new int[]{1, 11}) for (int k = 0; k < 3; k++) t.set(x + k, 4 * f + k, z, Stuffs.CONCRETE);
        return t;
    }

    static void say(String what, double v, String unit) { System.out.printf(Locale.ROOT, "%-64s %s%n", what, Double.isInfinite(v) ? "not at all in the range" : String.format(Locale.ROOT, "%.3g %s", v, unit)); }

    public static void main(String[] a) {
        int[] face = {0, 0, 0, 12, 4, 0}, end = {0, 0, 0, 0, 4, 0};
        for (boolean ribs : new boolean[]{false, true}) {
            say("brick wall 13 x 5" + (ribs ? " with ribs" : "") + ", pushed across for 0.1 s", from(Cases.wall(ribs), 100, 1e6, p -> new Cases.Push(face, 4, p, .1)), "Pa");
            say("the same for 0.01 s", from(Cases.wall(ribs), 100, 1e7, p -> new Cases.Push(face, 4, p, .01)), "Pa");
            say("the same for 1 s", from(Cases.wall(ribs), 100, 1e6, p -> new Cases.Push(face, 4, p, 1)), "Pa");
            say("the same, pushed on its end for 1 s", from(Cases.wall(ribs), 100, 1e7, p -> new Cases.Push(end, 0, p, 1)), "Pa");
            say("the same, shaken across", from(Cases.wall(ribs), .01, 20, g -> new Cases.Shake(g, 4)), "g");
            say("the same, shaken along", from(Cases.wall(ribs), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        }
        for (boolean b : new boolean[]{false, true}) say("shed on four posts" + (b ? ", braced" : "") + ", shaken", from(Cases.shed(b), .01, 100, g -> new Cases.Shake(g, 0)), "g");
        say("five storeys on posts, shaken", from(Cases.posts(), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        say("five storeys on posts, a slant in six bays of each storey, shaken", from(braced(), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        say("the same, shaken across the slants", from(braced(), .01, 20, g -> new Cases.Shake(g, 4)), "g");
        say("two storeys wood, shaken", from(Cases.wood(), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        say("two storeys brick, shaken", from(Cases.brick(), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        say("stone tower 38 high, shaken", from(Buildings.tower(), .01, 20, g -> new Cases.Shake(g, 0)), "g");
        for (int w = 1; w <= 4; w++) say("log mast 20 high, " + w + " wide, wind", Math.sqrt(from(Cases.mast(w, 20), 10, 1e6, p -> new Cases.Wind(p, 0)) / .6), "m/s");
        say("stone tower 38 high, wind", Math.sqrt(from(Buildings.tower(), 10, 1e6, p -> new Cases.Wind(p, 0)) / .6), "m/s");
        say("two storeys wood, wind", Math.sqrt(from(Cases.wood(), 10, 1e6, p -> new Cases.Wind(p, 0)) / .6), "m/s");
    }
}
