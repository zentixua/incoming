package ua.zentix.laws.seam;

import java.util.SortedMap;

/** Gas in rooms and caves: pressure, warmth, what is in it, and how it goes through openings. The open has no state, it is a border. */
public interface Air {
    /** Whether air cannot be there. */
    interface Shut { boolean at(int x, int y, int z); }

    /** Calm air in that box, both corners included, as it is round about. */
    Room room(Shut shut, int x0, int y0, int z0, int x1, int y1, int z1);
    /** One that was written down by {@link Room#save}; null: this version cannot read it, and the room is made anew out of its amounts. */
    Room again(Shut shut, byte[] saved);

    /** One thread at a time. */
    interface Room {
        /** The piece of air that holds this block; -1: the open, or no air. */
        int at(int x, int y, int z);
        /** Pa over the open air's. */
        double over(int piece);
        /** K */
        double warmth(int piece);
        /** kg of a substance in it. */
        double kg(int piece, String substance);
        /** m³ */
        double size(int piece);
        /** Below 0 takes, at most what there is. The J that were really moved. */
        double give(int piece, double joules, SortedMap<String, Double> kg);
        /** Blocks there have come or gone. What is pressed out of a filled place goes to the pieces beside it. */
        void changed(Shut shut, int x, int y, int z);
        void on(double seconds);
        /** Whether nothing moves any more that counts. */
        boolean calm();
        /** What went out into the open since this was last asked. */
        java.util.List<Struck.Out> out();
        byte[] save();
    }
}
