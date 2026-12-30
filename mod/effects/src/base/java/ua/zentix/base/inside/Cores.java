package ua.zentix.base.inside;

/** How the cores of a machine are shared out. */
final class Cores {
    private Cores() {}

    /** Threads for laws: two of four cores, then a third of them. Several large falls at once want one each, and the server's own thread, the game's and other programs keep theirs. */
    static int laws(int cores) {
        return cores < 6 ? Math.clamp(cores / 2, 1, 2) : Math.clamp(cores / 3, 2, 8);
    }

    /**
     * Threads that help a fall with its own laws and physics, for one alone uses a single one of those. {@code draws}: the game is drawn on this machine too, half of the cores are its own; a server
     * of its own needs one for the tick and a little for what else runs there.
     */
    static int help(int cores, boolean draws) {
        return Math.clamp(draws ? cores / 2 : cores * 3 / 4, 1, 8) - 1;
    }

    /** How many threads falls and their helpers may keep busy together; where they would be more, each fall works alone. */
    static int room(int cores, boolean draws) {
        return cores - (draws ? 2 : 1);
    }
}
