package ua.zentix.incoming.client.map;

/**
 * Whether the binoculars rest, so that the ground under them is worth reading off the thread, and whether the one who reads it answers. A tick at a time; knows nothing of the game.
 */
final class SightRest {
    /** A sight that goes no faster than this over the land, blocks a tick, for so many ticks on end rests or is led by hand; a quick sweep reads nothing. */
    static final double SLOW = 16;
    static final int RESTS = 3;
    /** A source that holds a read back for so many ticks is waited for no longer, until all it was asked for is there (one answer now and then would make the zone blink): Distant Horizons may take as long as it likes. */
    static final int PATIENCE = 60;

    private double x, z;
    private boolean up;
    private int slow, silence;

    /**
     * @param up the binoculars are up, on the place ({@code x}, {@code z})
     * @param asked reads the source has not answered yet
     * @param answered it has answered one since the last tick
     */
    void tick(boolean up, double x, double z, int asked, boolean answered) {
        slow = up && this.up && Math.hypot(x - this.x, z - this.z) <= SLOW ? slow + 1 : 0;
        this.up = up;
        this.x = x;
        this.z = z;
        if (asked == 0 || answered && !silent()) silence = 0;
        else if (!answered) silence++;
    }

    boolean resting() {
        return slow >= RESTS;
    }

    boolean silent() {
        return silence > PATIENCE;
    }
}
