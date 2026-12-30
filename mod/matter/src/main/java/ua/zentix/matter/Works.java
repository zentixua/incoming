package ua.zentix.matter;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** The works of the step begun last, in their order: what prepares it, or a part of it, on the render thread, and its passes on the card. Frames share them out. */
final class Works {
    /** A work and what it takes on the card by {@link Costs}; {@code kind} -1: of the render thread; {@code alone}: it prepares. */
    record Work(int kind, double share, Runnable run, boolean alone) {}

    private final ArrayDeque<Work> left = new ArrayDeque<>();
    private final LongSupplier clock;
    private long until, thread, prepared;
    /** Shares of the works taken and of all; the share of the step's time gone at the last frame. */
    private double taken, planned, before;
    /** Whether a pass was taken. */
    private boolean passes;
    private final MatterEngine.Pace pace = new MatterEngine.Pace();

    Works(LongSupplier clock) { this.clock = clock; }

    void add(Work w) { left.add(w); }

    void prepare(Runnable run) { left.add(new Work(-1, 0, run, true)); }

    /** The rest of a work that prepares: the first of the next frame. */
    void later(Runnable rest) { left.addFirst(new Work(-1, 0, rest, true)); }

    /** What is left is not to be done. */
    void drop() { left.clear(); thread = 0; }

    /** All of a step is there; {@code more}: the share of what comes in its frames besides. */
    void begun(double more) { taken = before = 0; passes = false; planned = more; for (Work w : left) planned += w.share; }

    /** A step, or a later part of one, is still to be prepared. */
    boolean preparing() { for (Work w : left) if (w.alone) return true; return false; }

    boolean busy() { return !left.isEmpty(); }

    /** The frame's time to prepare is up. */
    /** What is left of the frame's time, ns. */
    long left() { return Math.max(until - clock.getAsLong(), 0); }
    boolean enough() { return clock.getAsLong() > until; }

    /** What the render thread took to prepare the last step that is done, ns. */
    long prepared() { return prepared; }

    /**
     * Takes the works whose middle lies before {@code share} of the step, 0..1, the first pass at once; what prepares only while the frame has time, {@code slice} ns (0: no limit).
     * The passes of a step prepared late are still spread, unless {@code whole}: then each comes as soon as it may, or in frames that all have the share 1 none ever would.
     */
    void go(double share, long slice, boolean whole, Consumer<Work> take) { go(share, slice, whole, take, () -> true); }

    /** The same, asked between two parts of the step whether the next may come too, {@code on}. */
    void go(double share, long slice, boolean whole, Consumer<Work> take, java.util.function.BooleanSupplier on) {
        until = slice > 0 ? clock.getAsLong() + slice : Long.MAX_VALUE; boolean one = false;
        while (!left.isEmpty()) {
            Work w = left.peek();
            if (w.alone) {
                if (one && enough()) { MatterCalls.stopped(clock.getAsLong() - until); break; }
                long from = clock.getAsLong(); left.poll(); taken += w.share; take.accept(w); thread += clock.getAsLong() - from; one = true; if (!passes) pace.ready(before);
            } else {
                double at = share >= 1 && (whole || slice == 0) ? 1 : pace.at(share);
                if (!MatterEngine.Pace.takes(at, taken, w.share, planned, !passes)) break;
                passes = true; left.poll(); taken += w.share; take.accept(w);
            }
            if (left.isEmpty()) { prepared = thread; thread = 0; } else if (w.kind == Costs.AVERAGE && !on.getAsBoolean()) break;
        }
        before = share;
    }
}
