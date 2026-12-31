package ua.zentix.laws.v1;

/** "pressure" Pa over the world's, "warmth" K, "wind" m/s, "weight" m/s2, "bears" Pa, "load" share of that in use, "matter" the block's substance, "kg/<substance>" in a cubic metre of air, "lies/<substance>" kg on the block. */
public interface Reading {
    /** False: nobody can say now; {@code text("why")}: "not in memory", or "gone" for a frame that is no more. It is neither empty nor solid. */
    boolean known();
    /** NaN: not known, or no such word. */
    double get(String what);
    /** Three numbers along the axes of the frame; three NaN: not known. */
    double[] way(String what);
    String text(String what);
}
