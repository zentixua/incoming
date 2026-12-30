package ua.zentix.base.inside;

/** How the cores of a machine are shared out. */
final class Cores {
    private Cores() {}

    /**
     * Threads for laws, one for each of several large falls at once. {@code draws}: the game is drawn on this machine too: two of four cores then, later a third of them, so that the server's own thread,
     * the game's and other programs keep theirs. A server of its own has nothing to draw: two thirds. Three of four let five towers fall a seventh sooner, and the tick took a third longer.
     */
    static int laws(int cores, boolean draws) {
        if (!draws) return Math.clamp(cores * 2 / 3, 1, 8);
        return cores < 6 ? Math.clamp(cores / 2, 1, 2) : Math.clamp(cores / 3, 2, 8);
    }

    /** Threads that help a fall with its own laws and physics, for one alone uses a single one of those. */
    static int help(int cores, boolean draws) {
        return Math.clamp(draws ? cores / 2 - 1 : cores / 2, 0, 7);
    }

    /** How many threads falls and their helpers may keep busy together; where they would be more, each fall works alone: many falls share out the cores by themselves. */
    static int room(int cores, boolean draws) {
        return cores - (draws ? 2 : 1);
    }
}
