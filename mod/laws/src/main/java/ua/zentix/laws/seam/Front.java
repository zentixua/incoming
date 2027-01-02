package ua.zentix.laws.seam;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/** The first instant of a burst: how far it gets, what it brings to each face and when. It has no energy of its own: that is the air's ({@link Struck}). */
public interface Front {
    /** In the open, by the distance in metres. */
    interface Curve { /** Pa */ double peak(double r); /** Pa s */ double push(double r); }

    /** The land it runs over. */
    interface Land extends Cells {
        /** The highest block that is not nothing in that column, below {@link #low} if there is none. */
        int top(int x, int z);
        int low();
        int high();
        /** So many blocks from the charge to each side: nobody will ask about anything beyond. */
        default int far() { return Integer.MAX_VALUE; }
    }

    /** Blocks beyond which it breaks nothing, a pane neither. */
    int reach(Curve curve);

    /** Seconds after the burst at which it is that far off in the open. It never comes sooner, whatever stands there. */
    double arrives(Curve curve, double r);

    /** The land is read in this call alone. */
    Field run(Land land, int x, int y, int z, Curve curve);

    /** What one front has done. Any thread. */
    interface Field {
        /** Blocks it would break on its way with nobody refusing: what the guards are asked about. */
        void breaks(Each each);
        /** What comes to this face of that block; null: nothing at all. */
        Brings brings(int x, int y, int z, int face);
    }
    interface Each { void at(int x, int y, int z, Stuff stuff); }

    /**
     * @param peak  Pa on the face, 0 where it is too little to count
     * @param push  Pa s on the face
     * @param lasts s from the peak to nought
     * @param after s from the burst to the peak
     * @param share how much of the open's push has come here, 0..1: so much of the open's gas came with it
     */
    record Brings(double peak, double push, double lasts, double after, double share) {}
}
