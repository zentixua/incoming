package ua.zentix.laws.v1;

/** "pressure" Pa over that of the open air at this place, standing water's by its depth included, "warmth" K of the block that is there, else of the air, "wind" m/s, "weight" m/s2, "bears" Pa of the way it is loaded now, else the least of pull, crush and shear, "load" share of that in use, "matter" the block's substance, "kg/<substance>" in a cubic metre of air, "lies/<substance>" kg on the block. */
public interface Reading {
    /** False: nobody can say now; {@code text("why")}: "not in memory", or "gone" for a frame that is no more. It is neither empty nor solid. */
    boolean known();
    /** NaN: not known, or no such word: an answer never throws. */
    double get(String what);
    /** Three numbers along the axes of the frame; three NaN: not known. */
    double[] way(String what);
    String text(String what);
}
