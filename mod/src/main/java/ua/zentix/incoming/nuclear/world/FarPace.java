package ua.zentix.incoming.nuclear.world;

/**
 * How many far chunks {@link FarLods} begins in a tick: as many as ever for land nobody looks at, more for land somebody sees, as long as the disk and the pool have time to spare.
 */
final class FarPace {
    /**
     * In a tick at least, and at most: twenty is what is handed on in one ({@code DhUpdates.PER_TICK}).
     */
    static final int AT_LEAST = 8, AT_MOST = 20;
    private double pace = AT_LEAST;

    int now() {
        return (int) pace;
    }

    /**
     * Once a tick.
     *
     * @param seen somebody waits for what comes next
     * @param behind the disk has not come to all that was begun before: others read too, or it is slow
     */
    void tick(boolean seen, boolean behind) {
        if (seen && !behind) pace = Math.min(AT_MOST, pace * 1.25);
        else pace = Math.max(AT_LEAST, pace * .7);
    }
}
