package ua.zentix.laws.seam;

import ua.zentix.destruction.law.Stuff;

import java.util.List;

/** What has come loose: it flies and falls by the weight of its place, meets what is in its way, lies down. One tick at a time. */
public interface Motion {
    /**
     * Blocks that go together.
     *
     * @param id      its own, and the order in which bodies that meet are taken
     * @param blocks  places within it, and their codes and mg
     * @param at      where its own 0, 0, 0 corner is; {@code v} m/s
     * @param turn    its turning, a quaternion x y z w; {@code spin} rad/s about its middle
     */
    record Body(long id, int[] x, int[] y, int[] z, int[] code, long[] mg, double[] at, double[] v, double[] turn, double[] spin) {}

    /** The land, without the bodies. Counted from wherever the asker likes. */
    interface Land { int code(int x, int y, int z); Stuff stuff(int code); int high(); }

    /** All that may meet each other in this tick, together. {@code weight} m/s² along the axes. */
    List<Went> on(List<Body> bodies, Land land, double[] weight, double seconds);

    /**
     * @param now   as it goes on; null: it is over
     * @param hits  what it struck on its way
     * @param lays  blocks of it that come to rest, in the order in which they want their places; the account asks the guards and finds the next free place where one is taken
     */
    record Went(long id, Body now, List<Hit> hits, List<Lays> lays) {}
    /** Pa and Pa s on that face, {@code when} seconds into the tick. */
    record Hit(double when, int x, int y, int z, int face, double peak, double push) {}
    record Lays(int block, int x, int y, int z) {}
}
