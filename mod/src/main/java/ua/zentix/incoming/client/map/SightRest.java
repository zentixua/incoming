package ua.zentix.incoming.client.map;

/**
 * Whether the binoculars rest, so that the ground under them is worth reading off the thread, and whether it has been waited for long enough. A tick at a time; knows nothing of the game.
 */
final class SightRest {
    /** A sight that goes no faster than this over the land, blocks a tick, for so many ticks on end rests or is led by hand; a quick sweep reads nothing. */
    static final double SLOW = 16;
    static final int RESTS = 3;
    /** Ground a resting sight has lacked for so many ticks is waited for no longer, until all of it is there: Distant Horizons may take as long as it likes, or not open at all. */
    static final int PATIENCE = 60;

    private double x, z;
    private boolean up;
    private int slow, waited;

    /**
     * @param up the binoculars are up, on the place ({@code x}, {@code z})
     * @param lacks some of the ground there is not read
     */
    void tick(boolean up, double x, double z, boolean lacks) {
        slow = up && this.up && Math.hypot(x - this.x, z - this.z) <= SLOW ? slow + 1 : 0;
        this.up = up;
        this.x = x;
        this.z = z;
        if (!lacks) waited = 0;
        else if (resting()) waited++;
    }

    boolean resting() {
        return slow >= RESTS;
    }

    boolean givenUp() {
        return waited > PATIENCE;
    }
}
