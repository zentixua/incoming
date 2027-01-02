package ua.zentix.laws.core;

import java.util.*;

/**
 * When land may go on. For each chunk: the earliest tick at which anything that is not done yet could still come to it. What is below that is settled for ever, for this tick only ever moves on, but for what the world says later ({@link #told}); so an
 * old look is only too careful, and a new one is taken when there is nothing else to do.
 * <p>Nothing goes faster than {@link #SPEED} over open ground. Through a chunk with something at its edge, and through land nobody has read, it may go at once. And nothing comes farther than what set it off can send it, unless it meets a store or
 * land nobody has read on its way.
 */
final class Wait {
    /** Blocks a tick, 400 m/s. */
    static final double SPEED = 20;
    /** For the controls of the trial: what happens without a part of the rule. */
    enum Rule { ALL, NONE, STRAIGHT, UNREAD_IS_HARMLESS, SLOW_IS_DONE, OLD_LOOK_HOLDS, NO_STORES, NOT_AS_ONE, NO_HEAD, NO_LEAVE }

    /** What is not done: where, when at the earliest, how far what it sets off can go, how far ahead of SPEED. */
    record Undone(long chunk, long tick, double range, double head) {}

    private final Laws laws;
    private final Rule rule;
    /**
     * What the last look found, and the tick of the first thing that was given, or changed by the game, since: that look cannot have known what comes of it. One thing and never changed, for it is read by workers while another looks.
     */
    record Known(Map<Long, Long> soonest, long others, long news) {}
    private volatile Known known = new Known(Map.of(), Long.MIN_VALUE, Long.MAX_VALUE);

    // the land that was read, by number; the last number is all the land nobody has read, one place, for nobody knows how it hangs together
    private final Map<Long, Integer> number = new HashMap<>();
    private int[][] beside = {{}};
    private int away;

    Wait(Laws laws, Rule rule) { this.laws = laws; this.rule = rule; }

    /** The first tick of anything told since the look that is under way began: it has not seen that. */
    private long since = Long.MAX_VALUE;
    void begins() { since = Long.MAX_VALUE; }
    void ends(Known k) { if (k != null) known = new Known(k.soonest, k.others, since); }

    void told(long tick) { since = Math.min(since, tick); Known k = known; if (rule != Rule.OLD_LOOK_HOLDS && tick < k.news) known = new Known(k.soonest, k.others, tick); }

    /** Whether all that could come to this chunk by that tick has come. */
    boolean settled(long chunk, long tick) { Known k = known; return rule == Rule.NONE || tick <= k.news && k.soonest.getOrDefault(chunk, k.others) > tick; }

    /** Which land is beside which: for as long as no land is read anew or let go. */
    void land(Collection<Long> pages) {
        number.clear();
        for (long c : pages) number.put(c, number.size());
        away = number.size();
        beside = new int[away + 1][];
        List<Integer> rim = new ArrayList<>();
        number.forEach((c, i) -> {
            int[] l = new int[9];
            int n = 0;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { Integer o = number.get(At.chunk(At.cx(c) + x, At.cz(c) + z)); if (o != null && !o.equals(i)) l[n++] = o; }
            if (n < 8 && rule != Rule.UNREAD_IS_HARMLESS) { l[n++] = away; rim.add(i); }
            beside[i] = Arrays.copyOf(l, n);
        });
        beside[away] = rim.stream().mapToInt(i -> i).toArray();
    }

    private record Way(int place, double cost) {}

    /** @param bound chunks held together by something that is answered as one
     * @param closed by chunk, the earliest tick of what may come there and goes nowhere else from it ({@link Step#foot}) */
    Known look(List<Undone> undone, Map<Long, Page> pages, Set<Long> bound, Map<Long, Long> closed) {
        if (rule == Rule.NONE) return null;
        if (rule == Rule.SLOW_IS_DONE) undone.removeIf(u -> u.range == 0);
        double[] open = new double[away + 1], stores = new double[away + 1];
        stores[away] = 1e18;
        number.forEach((c, i) -> { Page p = pages.get(c); if (p == null) { stores[i] = 1e18; return; } stores[i] = rule == Rule.NO_STORES ? 0 : p.seen.stores(); open[i] = rule == Rule.STRAIGHT ? 16 : rule != Rule.NOT_AS_ONE && bound.contains(c) ? 0 : p.seen.open(); });

        // how far each place is reached at all: the most that is left of a range when it comes there
        double[] left = new double[away + 1];
        Arrays.fill(left, -1);
        PriorityQueue<Way> q = new PriorityQueue<>(Comparator.comparingDouble(w -> -w.cost));
        // what sets out from a chunk may set out from its very edge: the next one is as near to it as its own
        for (Undone u : undone) { int p = number.getOrDefault(u.chunk, away); double r = rule == Rule.NO_LEAVE ? 1e18 : u.range; reach(q, left, p, r); for (int n : beside[p]) reach(q, left, n, r); }
        while (!q.isEmpty()) {
            Way w = q.poll();
            if (w.cost < left[w.place]) continue;
            double then = Math.max(w.cost - open[w.place], stores[w.place] > 0 ? stores[w.place] : -1);
            for (int n : beside[w.place]) reach(q, left, n, then);
        }

        // and when: the tick after it is done, and from there on by the ground it has to cross; the first tick's way is in that tick already. Of two that come, the sooner and the more ground still free: too careful by a tick at most where they meet
        double[] at = new double[away + 1], free = new double[away + 1];
        Arrays.fill(at, Double.MAX_VALUE);
        PriorityQueue<Way> r = new PriorityQueue<>(Comparator.comparingDouble(Way::cost));
        for (Undone u : undone) { int p = number.getOrDefault(u.chunk, away); come(r, at, free, p, (u.tick + 1) * SPEED, SPEED + (rule == Rule.NO_HEAD ? 0 : u.head)); for (int n : beside[p]) if (left[n] >= 0) come(r, at, free, n, (u.tick + 1) * SPEED, SPEED + (rule == Rule.NO_HEAD ? 0 : u.head)); }
        while (!r.isEmpty()) {
            Way w = r.poll();
            int p = w.place;
            if (w.cost > at[p]) continue;
            double pays = Math.min(open[p], free[p]);
            for (int n : beside[p]) if (left[n] >= 0) come(r, at, free, n, at[p] + open[p] - pays, free[p] - pays);
        }
        Map<Long, Long> s = new HashMap<>();
        number.forEach((c, i) -> s.put(c, tick(at[i])));
        long others = tick(at[away]);
        closed.forEach((c, t) -> s.put(c, Math.min(s.getOrDefault(c, others), t + 1)));
        return new Known(s, others, Long.MAX_VALUE);
    }
    private static void reach(PriorityQueue<Way> q, double[] left, int n, double range) { if (range >= 0 && range > left[n]) q.add(new Way(n, left[n] = range)); }
    private static long tick(double at) { return at == Double.MAX_VALUE ? Long.MAX_VALUE : (long) Math.floor(at / SPEED); }

    private static void come(PriorityQueue<Way> q, double[] at, double[] free, int n, double when, double ground) {
        if (when >= at[n] && ground <= free[n]) return;
        at[n] = Math.min(at[n], when);
        free[n] = Math.max(free[n], ground);
        q.add(new Way(n, at[n]));
    }
}
