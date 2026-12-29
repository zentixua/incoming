package ua.zentix.matter;

import org.lwjgl.opengl.GL32C;

import java.util.function.LongSupplier;

/**
 * How much the card is given in a frame, whatever asks for it: the unseen past of who has just come, a leap of the clock, a hidden window's ticks. Its own answers decide, never a guess by the frames before: a card
 * that was quick a moment ago may be another program's now, and ten steps sent on its old times are one frame of seconds, near the driver's reset. So another step follows into the same frame only once
 * the card is done with the last, and none at all is sent after work it has not come to the end of.
 */
final class Load {
    /** The card's time for a frame of many steps, ms: one that is done later than that is the frame's last. */
    static final double FULL = 80;
    /** What was sent longer ago, ms, or so many frames, and is not done holds the next steps back: in a slow game a few frames always queue behind each other, and that is no stall. */
    static final double HELD = 250, QUEUED = 4;

    /** Marks among the card's work. */
    interface Card {
        long mark();
        /** Whether all before the mark is done, waited for {@code ns} at most. */
        boolean done(long mark, long ns);
        void drop(long mark);
    }

    static final Card FENCES = new Card() {
        @Override public long mark() { return GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); }
        // sent off here: where no frame is drawn nothing else does it, and the mark would never be reached
        @Override public boolean done(long mark, long ns) { int s = GL32C.glClientWaitSync(mark, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, ns); return s == GL32C.GL_ALREADY_SIGNALED || s == GL32C.GL_CONDITION_SATISFIED; }
        @Override public void drop(long mark) { GL32C.glDeleteSync(mark); }
    };

    private final Card card; private final LongSupplier clock;
    /** The oldest mark the card has not reached, 0: none, and when it was set. */
    private long mark, since;
    /** Checks: every step is taken, for the time of a card done in software says nothing. */
    boolean free;

    Load(Card card, LongSupplier clock) { this.card = card; this.clock = clock; }

    /** A step was sent in a frame that began at {@code began}: whether another may follow it there. */
    boolean more(long began) {
        if (free) return true;
        long left = (long) (FULL * 1e6) - (clock.getAsLong() - began), m = card.mark(); boolean done = card.done(m, Math.max(left, 0)); card.drop(m); return done && clock.getAsLong() - began < FULL * 1e6;
    }

    /** Whether a frame may send anything; one that nobody sees ({@code seen}) only when all before it is done, for there nothing else holds the thread back and it would pile up. {@code pace}: what a frame takes of late, s. */
    boolean takes(boolean seen, double pace) {
        if (free || mark == 0) return true;
        if (card.done(mark, 0)) { close(); return true; }
        return seen && clock.getAsLong() - since < Math.max(HELD, QUEUED * pace * 1000) * 1e6;
    }

    /** The frame has sent what it had. */
    void sent() { if (!free && mark == 0) { mark = card.mark(); since = clock.getAsLong(); } }

    void close() { if (mark != 0) card.drop(mark); mark = 0; }
}
