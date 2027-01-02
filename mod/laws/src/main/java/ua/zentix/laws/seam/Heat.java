package ua.zentix.laws.seam;

import ua.zentix.destruction.law.Cells;

import java.util.List;
import java.util.SortedMap;

/**
 * Warmth and turning: what is hot warms what is beside it, and what is warm enough and has what it needs becomes something else. A slow law: it goes in steps whose length follows from the age of the fire alone, and can be asked at any
 * moment within a step, for somebody may come to it then. Working to a moment and from there on is the same as working through.
 */
public interface Heat {
    /**
     * A block that differs from its surroundings.
     *
     * @param joules over what it has at the warmth of the place
     * @param lost   mg that are gone of it already, by substance
     * @param since  s since it took fire, or below 0: it does not burn
     */
    record Warm(int x, int y, int z, int code, double joules, SortedMap<String, Long> lost, double since) {}

    /** The place of a fire. */
    interface Place {
        int code(int x, int y, int z);
        Cells cells();
        /** kg of oxygen a cubic metre of the air there. */
        double oxygen(int x, int y, int z);
        /** K of the air there. */
        double warmth(int x, int y, int z);
        /** m/s */
        double wind(int axis);
    }

    /** Seconds from now at which it wants to be looked at again, by its own law; at least one tick. */
    double looks(Warm w, Facts facts);

    Answer on(List<Warm> found, Place place, Facts facts, double seconds);

    /**
     * @param now    all that differs still, new ones among them
     * @param turned blocks that are others now
     * @param gives  what went into the air
     */
    record Answer(List<Warm> now, List<Turned> turned, List<Gives> gives) {}
    record Turned(int x, int y, int z, int was, int now) {}
    /** Into the air over or beside that block, kg by substance, oxygen that was used below 0. {@code speed}: m/s upward, of the flame's top. */
    record Gives(int x, int y, int z, double joules, SortedMap<String, Double> kg, double speed) {}
}
