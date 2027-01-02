package ua.zentix.laws.core;

import java.util.*;
import java.util.function.Supplier;

/**
 * The dear questions of steps, worked by whoever is free: a step that asks some is dropped and begun anew with the answers, so nobody waits for another's and all that can be asked is in one line. In which order they are taken says when something is
 * known and never what. Under the engine's lock.
 */
final class Parts {
    /** The step has gone into the line. */
    static final class Later extends RuntimeException {
        static final Later IT = new Later();
        private Later() { super(null, null, false, false); }
    }

    /** All a step asked at once. {@code end}: puts the answers where the step finds them, and says what went wrong, or null. */
    static final class Batch {
        final Step step;
        final Supplier<Throwable> end;
        private final int ring;
        private int left;
        private double weight;
        private Batch(Step step, int left, Supplier<Throwable> end, int ring) { this.step = step; this.left = left; this.end = end; this.ring = ring; }
    }
    static final class Part {
        final Runnable run;
        final Batch of;
        private final double weight;
        private long began;
        private Part(Batch of, Runnable run, double weight) { this.of = of; this.run = run; this.weight = weight; }
    }

    private final List<Part> open = new ArrayList<>();
    private final Set<Part> busy = new HashSet<>();
    /** As many as have been seen at it at once. */
    private int hands = 1;
    /** ns of a weight of 1, by what the last ones took. */
    private double pace = 1e6;
    /** Who looks on: x and z of each. */
    volatile int[] eyes = {};

    boolean isEmpty() { return open.isEmpty(); }

    void add(Step s, List<Runnable> work, double[] weight, Supplier<Throwable> end) {
        Batch b = new Batch(s, work.size(), end, ring(s));
        for (int k = 0; k < weight.length; k++) { open.add(new Part(b, work.get(k), weight[k])); b.weight += weight[k]; }
    }

    /** What is before somebody's eyes, what he can see from where he stands, and the rest. */
    private int ring(Step s) {
        int[] e = eyes;
        double d = e.length == 0 ? 0 : Double.MAX_VALUE;
        for (long c : s.own) for (int k = 0; k < e.length; k += 2) d = Math.min(d, Math.hypot((At.cx(c) << 4) + 8 - e[k], (At.cz(c) << 4) + 8 - e[k + 1]));
        return d < 64 ? 0 : d < 160 ? 1 : 2;
    }

    /** The nearest and of those the step that is soonest over, for most is then known early; but the longest question as soon as all as near would wait for it in the end. Or null. */
    Part next() {
        if (open.isEmpty()) return null;
        long now = System.nanoTime();
        double all = 0, last = 0;
        for (Part p : busy) { double r = Math.max(0, p.weight * pace - (now - p.began)); all += r; last = Math.max(last, r); }
        Part longest = null, best = null;
        // who is further off has no say in it: a long question of his would take a worker from who looks on
        int near = Integer.MAX_VALUE;
        for (Part p : open) near = Math.min(near, p.of.ring);
        for (Part p : open) {
            if (p.of.ring != near) continue;
            all += p.weight * pace;
            if (longest == null || p.weight > longest.weight) longest = p;
            if (best == null || (p.of == best.of ? p.weight > best.weight : p.of.weight < best.of.weight)) best = p;
        }
        hands = Math.max(hands, busy.size() + 1);
        double end = Math.max(last, Math.max(longest.weight * pace, all / hands));
        if (longest.weight * pace >= end) best = longest;
        open.remove(best);
        busy.add(best);
        best.began = now;
        return best;
    }

    /** @return whether that was the last its step has asked */
    boolean done(Part p) {
        busy.remove(p);
        // a second of the last ones' weight or so is what the pace is taken from
        double took = System.nanoTime() - p.began, share = Math.min(.5, took / 1e9);
        if (p.weight > 0) pace += share * (took / p.weight - pace);
        p.of.weight -= p.weight;
        return --p.of.left == 0;
    }
}
