package ua.zentix.laws.v1;

/** "pressure" Pa over the world's, "warmth" K, "wind" m/s, "load" share of what the block here bears, "weight" m/s2, "matter" the block's substance, "kg/<substance>" in a cubic metre of air. */
public interface Reading {
    /** False: this land is not in memory, or the question is not known here. It is neither empty nor solid. */
    boolean known();
    /** NaN: not known. */
    double get(String what);
    double[] way(String what);
    String text(String what);
}
