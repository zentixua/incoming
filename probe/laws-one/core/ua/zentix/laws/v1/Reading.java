package ua.zentix.laws.v1;

/** "pressure" Pa over the world's, "warmth" K, "wind" m/s, "load" share of what the block here bears, "weight" m/s2, "matter" the block's substance, "kg/<substance>" in a cubic metre of air. */
public interface Reading {
    /** False: nobody can say now; {@code text("why")}: "not in memory", or "gone" for a frame that is no more. It is neither empty nor solid. */
    boolean known();
    /** NaN: not known, or no such word. */
    double get(String what);
    double[] way(String what);
    String text(String what);
}
