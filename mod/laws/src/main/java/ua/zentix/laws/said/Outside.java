package ua.zentix.laws.said;

import ua.zentix.laws.core.Line;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Place;

import java.util.List;

/** What the language needs of the world it is spoken in. */
public interface Outside {
    /** The world's name, as places have it. */
    String world();
    /** On the thread that owns the world, before its tick is over; at once if that is the caller's. In the order of the calls of one thread. */
    void soon(Runnable r);
    /** The engine hears it. On the world's thread. */
    void hear(Line l);

    /**
     * Writes down whose deed this is and what it was given with, for as long as anything of it goes on. Any thread.
     *
     * @param said null: as it was
     * @return false: there is another of that number, and nothing is changed
     */
    boolean keep(long deed, Cause by, byte[] said);
    /** It is another gift from now on. */
    void change(long deed, byte[] said);
    /** Whose it is; never null. */
    Cause cause(long deed);

    /** Where in the world that place of a frame is now, blocks; null: it is not here now, and may come back; of one that is no more {@link Voice#gone} is told. On the world's thread. */
    double[] where(Place of);
    /** Bodies that reach into that ball, or into the block its middle is in, each as a place in its own frame. On the world's thread. */
    List<Place> bodies(Place middle, double radius);
    /** That body is pushed so much, N·s, on top of how it moves. On the world's thread. */
    void push(Place body, Cause by, double x, double y, double z);
    /** All chunks that are in memory, by the engine's number. On the world's thread. */
    Iterable<Long> land();
    /** The code of what stands there now, or -1: that is not in memory. Any thread. */
    int at(long at);
    /** What the world itself knows of a place by a word the engine has no answer to; NaN: nothing. Any thread. */
    double get(Place at, String word);
    /** The same with a direction, or null. */
    double[] way(Place at, String word);

    /**
     * That charge goes off in this tick: what of a burst the engine has no law for yet, its light and sound among it, is the world's to do.
     *
     * @param given by a mod; else it stood in the world, and was struck: of those it may be told later than it was
     */
    default void burst(long deed, Cause by, long at, String substance, double kg, boolean given) {}

    /** A mod's ear or guard has failed: it is told to whoever reads the log, and all else goes on. */
    void failed(String what, Throwable t);
}
