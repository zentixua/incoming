package ua.zentix.laws.seam;

import java.util.List;

/** What stands: whether it carries itself and what presses on it. It has no time in it: asked once, answered whole. */
public interface Solid {
    /** What presses on a face of a block: Pa and Pa s. */
    record Press(int block, int face, double peak, double push) {}

    /** How a block goes. */
    enum Goes { STANDS, /** by a push */ BREAKS, /** it has lost its hold */ FALLS }

    /** By block; speeds in m/s of what breaks. {@code bent}: of all it can bear, what a block that stands has to pass on now that others are gone, 0 if that is no more than it was: to be told of, nothing goes by it. */
    record Answer(Goes[] goes, double[] vx, double[] vy, double[] vz, double[] bent) {
        public Answer(Goes[] goes, double[] vx, double[] vy, double[] vz) { this(goes, vx, vy, vz, new double[goes.length]); }
    }

    /**
     * @param gone  what has gone since it was found
     * @param taken what goes now by another law: burnt through, gone off
     */
    Answer ask(Building b, boolean[] gone, boolean[] taken, List<Press> presses);
}
