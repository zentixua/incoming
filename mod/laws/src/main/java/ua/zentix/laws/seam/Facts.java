package ua.zentix.laws.seam;

import ua.zentix.destruction.law.Stuff;

import java.util.SortedMap;

/** What blocks and substances are: the data of the language, filled by the outer layer from the game's. A block is a number here, its code; 0 is nothing. A code means the same block for the life of a save, for the log and the record are written in codes: never the game's own numbers, which change with the mods. */
public interface Facts {
    /** How it bears, breaks and weighs, with one strength everywhere ({@link Stuff#even}). Never null. */
    Stuff stuff(int code);
    /** kg of a whole block by substance. */
    SortedMap<String, Double> holds(int code);
    /** The block this one is when that has been done to it: "burnt", "melted", "frozen", "dried"; 0: nothing is left; itself: it does not turn. */
    int turned(int code, String how);
    /** Loose matter: how steep it lies, rise over run (sand some 0.7); NaN: it holds together and stands as steep as it is cut. */
    default double slope(int code) { return Double.NaN; }
    /** How much larger than the law's a charge on the ground digs; 1: as in life. */
    default double digs() { return 1; }
    /** Wood as it grows: a trunk of it goes on into the ground. */
    default boolean grows(int code) { return stuff(code).name().equals("log"); }
    /** What goes off in it, or null. */
    Store store(int code);
    /** Null: nobody knows it. */
    Substance substance(String name);

    String name(int code);
    /** 0 for a block that is no more. */
    int code(String name);

    /** @param feels the push that sets it off, N·s; @param lights K */
    record Store(String substance, double kg, double feels, double lights) {}

    /** NaN: it has no such number. Words as in the language: "density", "burns" J/kg, "air" kg of oxygen a kg, "lights" K, "speed", "soot", "melts", "boils", "soaks", "kept", "bursts" J/kg, "warms" J/(kg K). */
    interface Substance {
        String name();
        double get(String what);
        /** How its burst goes out, or null: it has none. */
        Front.Curve curve(double kg);
    }
}
