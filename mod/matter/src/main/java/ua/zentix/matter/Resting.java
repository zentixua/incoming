package ua.zentix.matter;

/**
 * When pictures of the frame's size are made anew after it changed. A window drawn larger by hand, or grown by its desktop in a glide, has another size in every frame, and each of them would cost what
 * the last one does: hundreds of megabytes freed and taken again, dozens of times a second, on a card that may have none to spare. So the first size after a quiet time is taken at once, as nothing is
 * known to follow it, and in a run of them only the one that stands.
 */
public final class Resting {
    /** Frames of one size that end a run, no sooner than LEAST (a fast game draws several between two sizes of a glide), and STANDS where frames are slow, ns; a change QUIET after the last begins one. */
    static final int FRAMES = 4; static final long LEAST = 100_000_000L, STANDS = 250_000_000L, QUIET = 1_000_000_000L;
    /** How much wider or narrower for its height a frame may be than the picture laid over it: the world keeps its height of view, so what is stretched to another shape stands beside its place. */
    private static final double SHAPE = .05;

    private int width, height, still;
    private long changed;
    private boolean run;

    /** Asked once a frame with its size, the clock in ns: whether pictures may be made at this size now. */
    public boolean takes(int width, int height, long now) {
        if (width != this.width || height != this.height) {
            run = this.width != 0 && now - changed < QUIET; still = 0; changed = now; this.width = width; this.height = height;
        } else if (++still >= FRAMES && now - changed >= LEAST || now - changed >= STANDS) run = false;
        return !run;
    }

    /** Whether a picture of one size may stand for a frame of another till the run ends. */
    static boolean alike(int width, int height, int ofWidth, int ofHeight) { return Math.abs((double) width * ofHeight / ((double) height * ofWidth) - 1) <= SHAPE; }

    /** How long the size last asked with has stood, ns: what nobody sees yet can wait for longer. */
    public long stood(long now) { return now - changed; }
}
