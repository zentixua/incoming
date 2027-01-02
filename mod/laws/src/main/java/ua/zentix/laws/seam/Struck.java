package ua.zentix.laws.seam;

import java.util.List;

/**
 * What becomes of one building by all that comes to it: front, the gas behind it and the solid together, for a wall that goes lets the gas out and only then is the rest asked. The one law that is worked along its own time.
 * <p><b>The past never changes:</b> what has gone before a moment hangs only on what came before that moment. So whoever adds something later may work it all again from the beginning and finds the same past; that is how it is gone on with after a start,
 * and what {@link Work} holds need not be saved.
 */
public interface Struck {
    /** The gas of a charge is the affair of the building nearest to it and of every one within so many of its own sizes, m / kg^(1/3); to all others it sends its front alone. The rule of laws-two for a village ({@code Village.LINK}). */
    double LINK = 4;

    /** Something that comes to the building, {@code when} seconds after it was found. */
    sealed interface Came { double when(); }
    /** From the very first on each of its blocks is made of this, the same kind of thing with other numbers; how it was found stays what {@link Building#found} says. What bears too little then falls by itself. */
    record Becomes(List<ua.zentix.destruction.law.Stuff> now) implements Came { public double when() { return 0; } }
    /**
     * A burst, near or far; with no {@code joules} it sends its front alone: where its charge is, in the building's numbers. {@code when}: of the burst itself. {@code burns}: J that come after it as its gas finds air. {@code field}: asked in the building's numbers too, and only what it
     * {@code brings} to faces of the building's own blocks that were open when the front ran: that is kept with the building and saved, the field itself is not.
     */
    record Burst(double when, int x, int y, int z, double joules, double burns, double kg, Front.Curve curve, Front.Field field) implements Came {}
    /** A blow by something that flew. */
    record Hit(double when, int block, int face, double peak, double push) implements Came {}
    /**
     * The ground goes to and fro along x ({@code way} 0) or z (4): its strongest push as a share of weight, how often a second, for how long. {@code when}: it began, or begins; below 0 it goes on. What is asked while it goes on is asked with it, and nobody adds it up: what has borne it bears it again. {@code on}: the blocks it comes to, all that hangs together of what is asked; null: to all there are. Houses that are asked together for the gas between them each stand on a ground of their own.
     */
    record Shake(double when, double g, int way, double beat, double seconds, List<Integer> on) implements Came { public Shake(double when, double g, int way, double beat, double seconds) { this(when, g, way, beat, seconds, null); } }
    /** The open air goes by along (wx, wz), a unit: half its density times its speed squared at the strongest, Pa, and for how long; {@link #STAYS}: till somebody says otherwise. Else as with a shake. */
    record Wind(double when, double pa, double wx, double wz, double seconds, List<Integer> on) implements Came { public Wind(double when, double pa, double wx, double wz, double seconds) { this(when, pa, wx, wz, seconds, null); } }
    double STAYS = 1e6;
    /** Another law has taken that block. */
    record Taken(double when, int block) implements Came {}

    /**
     * @param gone what is lost already by all that came before these; whoever calls this knows when each of it goes
     * @param came by their time; of two at one time the order means nothing
     */
    Work begin(Building b, boolean[] gone, List<Came> came);

    /** One thread at a time. Left lying, it costs nothing. */
    interface Work {
        /** Goes on to that moment. True: nothing presses any more and nothing will come of itself; then {@link #rests} says since when. */
        boolean on(double until);
        /** All that has gone before the moment it was worked to, by time and then by block. */
        List<Gone> gone();
        /** What has come out through the building's openings into the open by then: for the picture and for whoever stands there. */
        List<Out> out();
        double rests();
        /** What has been pressed by then, still stands and will not be what it was ({@link #SEEN}), each block once: for the picture and for whoever keeps it. This law has no use for it. */
        default List<Bent> bent() { return List.of(); }
    }
    /** A block that has used up less of its bending than this shows nothing and is as good as whole. */
    double SEEN = .2;
    /** {@code share}: of all it can bend before it is lost, by what came now, {@link #SEEN} to 1; {@code when}: the last push on it was over. */
    record Bent(int block, double when, double share) {}

    /** {@code fell}: it lost its hold; else a push took it with this speed, m/s. */
    /** {@code by}: the shake or the wind that took it; null: whatever else came. */
    record Gone(int block, double when, boolean fell, double vx, double vy, double vz, Came by) { public Gone(int block, double when, boolean fell, double vx, double vy, double vz) { this(block, when, fell, vx, vy, vz, null); } }
    /** By one face of one place of the air, between two moments. */
    record Out(int x, int y, int z, int face, double from, double to, double joules, double kg, double soot) {}
}
