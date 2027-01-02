package ua.zentix.laws.seam;

import java.util.List;
import java.util.SortedMap;

/**
 * Warmth and turning, with the air of rooms the fire breathes: what is hot warms what is beside it, and what is warm enough and has what it needs becomes something else. A slow law, and one that remembers: each fire of a place is a {@link Hearth},
 * which goes on by steps of its own length whatever it is asked for, so working to a moment and from there on is the same as working through.
 */
public interface Heat {
    /** The place of a fire. What it has read it keeps until {@link Hearth#changed}. */
    interface Place {
        /** Below 0: not known now; the fire waits there. */
        int code(int x, int y, int z);
        /** m/s */
        double wind(int axis);
        /** How many times quicker than a fire's own pace the world's day takes fuel once its show is over; 1: it does not. */
        double day();
    }

    /** Cold and empty. {@code seed}: chance comes from it and the place alone. */
    Hearth hearth(Place place, Facts facts, long seed);
    /** One that was written down by {@link Hearth#save}; null: this version cannot read it. */
    Hearth again(Place place, Facts facts, long seed, byte[] saved);

    /** One thread at a time. {@code deed}: whose doing, handed on to all that comes of it. */
    interface Hearth {
        /** It burns there from now on, if it can. */
        void light(int x, int y, int z, long deed);
        /** J on the face of a block, at once. */
        void heat(int x, int y, int z, double joules, long deed);
        /** Into the air of a place, J and kg by substance; oxygen below 0 is what the gas still burns with, if the room has it. Nobody's here where no fire breathes that air: the J that were taken. */
        void gas(int x, int y, int z, double joules, SortedMap<String, Double> kg, long deed);
        /** A front goes over that block, Pa. */
        void front(int x, int y, int z, double peak);
        /** kg of water on a block. */
        void water(int x, int y, int z, double kg);
        /** Another block stands there than did. What it turned itself it knows. */
        void changed(int x, int y, int z);
        /** Seconds from now at which it wants to be gone on with; infinite: nothing happens by itself any more. */
        double looks();
        Did on(double seconds);
        /** Whether that block burns. */
        boolean burns(int x, int y, int z);
        /** Of the strength of a whole block what is left of that one. */
        double left(int x, int y, int z);
        /** K of the air there, and its kg of a substance a cubic metre: as the open air has it where no fire knows better. */
        double warmth(int x, int y, int z);
        double holds(int x, int y, int z, String substance);
        byte[] save();
    }

    /**
     * What came of it.
     *
     * @param turned blocks that are others now: whoever bears what stood on them is told
     * @param weaker blocks that stand, and bear less than they did
     * @param burnt  J that were given by what burnt, all of it
     */
    record Did(List<Turned> turned, List<Weaker> weaker, double burnt) {}
    record Turned(int x, int y, int z, int was, int now, long deed) {}
    /** @param left share of the strength it had whole */
    record Weaker(int x, int y, int z, double left, long deed) {}
}
