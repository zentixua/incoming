package ua.zentix.base.inside;

/** How the cores of a machine are shared out. */
final class Cores {
    private Cores() {}

    /** Threads for laws: two of four cores, then a third of them. Several large falls at once want one each, and the server's own thread, the game's and other programs keep theirs. */
    static int laws(int cores) {
        return cores < 6 ? Math.clamp(cores / 2, 1, 2) : Math.clamp(cores / 3, 2, 8);
    }
}
