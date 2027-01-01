package ua.zentix.laws.core;

import java.util.*;

/**
 * When land may go on. For each chunk: the earliest tick at which anything that is not done yet could still come to it. What is below that is settled for ever, for this tick only ever moves on; so an old look is only too careful, and a new one is
 * taken when there is nothing else to do.
 * <p>Nothing goes faster than {@link #SPEED} over open ground. Through a chunk with something at its edge, and through land nobody has read, it may go at once. And nothing comes farther than what set it off can send it, unless it meets a store or
 * land nobody has read on its way.
 */
public final class Wait {
    /** Blocks a tick, 400 m/s. */
    static final double SPEED = 20;
    /** For the controls of the trial: what happens without a part of the rule. */
    public enum Rule { ALL, NONE, STRAIGHT, UNREAD_IS_HARMLESS, SLOW_IS_DONE, NO_LEAVE }

    /** What is not done: where, when at the earliest, how far what it sets off can go, how far ahead of SPEED. */
    record Undone(long chunk, long tick, double range, double head) {}

    private final Laws laws;
    private final Rule rule;
    private volatile Map<Long, Long> soonest = Map.of();
    private volatile long others = Long.MIN_VALUE;

    Wait(Laws laws, Rule rule) { this.laws = laws; this.rule = rule; }

    /** Whether all that could come to this chunk by that tick has come. */
    boolean settled(long chunk, long tick) { return rule == Rule.NONE || soonest.getOrDefault(chunk, others) > tick; }

    private record Way(long chunk, double cost) {}
    /** All the land nobody has read is one place, for nobody knows how it hangs together. */
    private static final long AWAY = Long.MIN_VALUE;

    /** @param bound chunks held together by something that is answered as one */
    void look(Collection<Undone> undone, Map<Long, Page> pages, Set<Long> bound) {
        if (rule == Rule.NONE) return;
        if (rule == Rule.SLOW_IS_DONE) undone.removeIf(u -> u.range == 0);
        // how far each place is reached at all: the most that is left of a range when it comes there
        Map<Long, Double> left = new HashMap<>();
        PriorityQueue<Way> q = new PriorityQueue<>(Comparator.comparingDouble(w -> -w.cost));
        for (Undone u : undone) more(left, q, place(u.chunk, pages), rule == Rule.NO_LEAVE ? 1e18 : u.range);
        while (!q.isEmpty()) {
            Way w = q.poll();
            if (w.cost < left.get(w.chunk)) continue;
            double go = w.chunk == AWAY ? 1e18 : Math.max(w.cost, pages.get(w.chunk).stores(laws));
            if (go > w.cost) { more(left, q, w.chunk, go); continue; }
            each(w.chunk, n -> more(left, q, n, go - open(w.chunk, pages, bound)));
        }
        // and when: the tick after it is done, and from there on by the ground it has to cross; the first tick's way is in that tick already
        Map<Long, Come> when = new HashMap<>();
        PriorityQueue<Way> r = new PriorityQueue<>(Comparator.comparingDouble(Way::cost));
        for (Undone u : undone) less(when, r, place(u.chunk, pages), (u.tick + 1) * SPEED, SPEED + u.head);
        while (!r.isEmpty()) {
            Way w = r.poll();
            Come c = when.get(w.chunk);
            if (w.cost > c.at) continue;
            double open = open(w.chunk, pages, bound), pays = Math.min(open, c.free);
            each(w.chunk, n -> { if (left.containsKey(n)) less(when, r, n, c.at + open - pays, c.free - pays); });
        }
        Map<Long, Long> s = new HashMap<>();
        for (long c : pages.keySet()) s.put(c, Long.MAX_VALUE);
        when.forEach((c, v) -> s.put(c, (long) Math.floor(v.at / SPEED)));
        others = s.getOrDefault(AWAY, Long.MAX_VALUE);
        soonest = s;
    }

    /** When something can come, and how much ground it has still free. Of two that come, the sooner and the greater: too careful by at most a tick where they meet. */
    private record Come(double at, double free) {}

    private long place(long chunk, Map<Long, Page> pages) { return pages.containsKey(chunk) ? chunk : AWAY; }
    private double open(long chunk, Map<Long, Page> pages, Set<Long> bound) { return chunk == AWAY || rule != Rule.STRAIGHT && bound.contains(chunk) ? 0 : rule == Rule.STRAIGHT ? 16 : pages.get(chunk).open(laws); }

    private void each(long chunk, java.util.function.LongConsumer to) { for (long n : beside.get(chunk)) to.accept(n); }

    /** Which land is beside which, for as long as no land is read anew or let go. */
    private final Map<Long, long[]> beside = new HashMap<>();
    void land(Collection<Long> pages) {
        beside.clear();
        List<Long> rim = new ArrayList<>();
        for (long c : pages) {
            List<Long> l = new ArrayList<>();
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { long n = At.chunk(At.cx(c) + x, At.cz(c) + z); if (n != c && pages.contains(n)) l.add(n); }
            if (l.size() < 8 && rule != Rule.UNREAD_IS_HARMLESS) { l.add(AWAY); rim.add(c); }
            beside.put(c, l.stream().mapToLong(v -> v).toArray());
        }
        beside.put(AWAY, rim.stream().mapToLong(v -> v).toArray());
    }

    private static void more(Map<Long, Double> of, PriorityQueue<Way> q, long c, double v) { if (v >= 0 && v > of.getOrDefault(c, -1.)) { of.put(c, v); q.add(new Way(c, v)); } }
    private static void less(Map<Long, Come> of, PriorityQueue<Way> q, long c, double at, double free) {
        Come was = of.get(c), now = was == null ? new Come(at, free) : new Come(Math.min(at, was.at), Math.max(free, was.free));
        if (!now.equals(was)) { of.put(c, now); q.add(new Way(c, now.at)); }
    }
}
