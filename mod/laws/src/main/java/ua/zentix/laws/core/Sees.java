package ua.zentix.laws.core;

/** The land as it stood just before a step's tick. */
public interface Sees {
    int at(int x, int y, int z);
    default int at(long at) { return at(At.x(at), At.y(at), At.z(at)); }
    /** Whether what stands there is rubble: laid by an earlier step, and nobody has built on it yet. */
    boolean loose(long at);
    /** What holds at this tick beside the world's own, in an order that hangs on the deeds alone. */
    java.util.List<Laws.Mail> rules();
}
