package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;

/**
 * The shortest way of every block of a {@link Frame} from what holds it, in {@link #WAY}s of a reach: up and down it is free, sideways a step is the longer the less of a beam
 * is there. What is no part of a plate, a carpet, a fence, a crown, carries what stands on it and nothing else: it makes no beam deeper and bridges no gap.
 * <p>
 * A cut bond asks this of a whole street, and hardly ever is a way longer for it. So the ways are kept: what goes only makes them longer, those that went over it are looked for anew from what is
 * round them, all others are as they were (Ramalingam and Reps 1996, a shortest path tree of which parts are lost).
 */
final class Reach {
    /** Parts of one whole reach, and the longest single step. */
    static final int WAY = 256, STEP = 4 * WAY;

    private final Frame f;
    /** What is slight, glass above all, holds too, a {@link #STEP} away. */
    private final boolean glass;
    private double[] share;
    /** How far it is; {@link Integer#MAX_VALUE}: nothing holds it. */
    int[] way;
    /** The bond a block was come to by; of a step across the corner of a slab the first one, and the second, else -1. */
    private int[] by, over;
    // blocks in buckets by the length of the way: steps are whole numbers and none is longer than STEP
    private final int[] bucket = new int[2 * STEP];
    /** Only while blocks are in them. */
    private int[] next, prev;
    private int waiting;
    /** Blocks whose way was looked for by the last call, and those it was looked for from. */
    int asked;
    private boolean[] lost, seen;

    Reach(Frame f, boolean glass, double[] share) {
        this.f = f;
        this.glass = glass;
        this.share = share;
        way = f.store.ints(f.n);
        by = f.store.ints(f.n);
        over = f.store.ints(f.n);
        lost = f.store.marks(f.n);
        seen = f.store.marks(f.n);
        Arrays.fill(bucket, -1);
    }

    /** {@link Frame#leave}. */
    void leave() {
        f.store.back(way, by, over, lost, seen);
        way = by = over = null;
        share = null;
        lost = seen = null;
    }

    /** All ways from the beginning. */
    void all() {
        Arrays.fill(way, 0, f.n, Integer.MAX_VALUE);
        Arrays.fill(by, 0, f.n, -1);
        Arrays.fill(over, 0, f.n, -1);
        room();
        for (int i = 0; i < f.n; i++) if (f.here[i] && f.fixed[i]) {
            way[i] = 0;
            put(i, 0);
        }
        asked = f.n;
        go(0, new long[0]);
    }

    /** The block before it on its way, -1 for none. */
    int from(int i) {
        int e = over[i] >= 0 ? over[i] : by[i];
        return e < 0 ? -1 : f.a[e] == i ? f.b[e] : f.a[e];
    }

    /** These have lost a bond or strength, or are gone. */
    void lost(IntArrayList changed) {
        IntArrayList out = new IntArrayList();
        for (int c = 0; c < changed.size(); c++) {
            int i = changed.getInt(c);
            ask(i, out);
            for (int k = f.first[i]; k < f.first[i + 1]; k++) {
                int j = other(f.bonds[k], i);
                ask(j, out);
                if (f.kind[f.bonds[k]] == 0) for (int q = f.first[j]; q < f.first[j + 1]; q++) if (f.kind[f.bonds[q]] == 0) ask(other(f.bonds[q], j), out);
            }
        }
        // with a block all that was come to over it
        for (int c = 0; c < out.size(); c++) {
            int i = out.getInt(c);
            for (int k = f.first[i]; k < f.first[i + 1]; k++) {
                int e = f.bonds[k], j = other(e, i);
                if (by[j] == e && over[j] < 0) lose(j, out);
                if (f.kind[e] == 0) for (int q = f.first[j]; q < f.first[j + 1]; q++) {
                    int g = f.bonds[q], v = other(g, j);
                    if (over[v] == g && by[v] == e) lose(v, out);
                }
            }
        }
        // from what is round them
        IntArrayList round = new IntArrayList();
        for (int c = 0; c < out.size(); c++) {
            int i = out.getInt(c);
            way[i] = Integer.MAX_VALUE;
            by[i] = over[i] = -1;
            if (f.here[i]) for (int k = f.first[i]; k < f.first[i + 1]; k++) {
                int e = f.bonds[k];
                if (!f.on[e]) continue;
                int j = other(e, i);
                near(j, round);
                if (f.kind[e] == 0) for (int q = f.first[j]; q < f.first[j + 1]; q++) if (f.on[f.bonds[q]] && f.kind[f.bonds[q]] == 0) near(other(f.bonds[q], j), round);
            }
        }
        long[] start = new long[round.size()];
        for (int c = 0; c < start.length; c++) {
            int i = round.getInt(c);
            seen[i] = false;
            start[c] = (long) way[i] << 32 | i;
        }
        for (int c = 0; c < out.size(); c++) lost[out.getInt(c)] = false;
        Arrays.sort(start);
        asked = out.size() + start.length;
        room();
        go(start.length == 0 ? 0 : (int) (start[0] >> 32), start);
    }

    private void room() {
        next = Scratch.own().used(4, f.n);
        prev = Scratch.own().used(5, f.n);
    }

    private int other(int e, int i) {
        return f.a[e] == i ? f.b[e] : f.a[e];
    }

    /** Whether the step a block was come to by is what it was. */
    private void ask(int i, IntArrayList out) {
        if (lost[i] || way[i] == Integer.MAX_VALUE) return;
        int e = by[i], g = over[i];
        if (!f.here[i]) lose(i, out);
        else if (e >= 0) {
            int j = other(g >= 0 ? g : e, i);
            if (!f.on[e] || g >= 0 && !f.on[g]) lose(i, out);
            else {
                int from = g >= 0 ? other(e, j) : j;
                if (way[from] == Integer.MAX_VALUE || way[from] + (g >= 0 ? across(from, j, i) : step(from, i, e)) != way[i]) lose(i, out);
            }
        }
    }

    private void lose(int i, IntArrayList out) {
        if (lost[i]) return;
        lost[i] = true;
        out.add(i);
    }

    private void near(int i, IntArrayList round) {
        if (lost[i] || seen[i] || way[i] == Integer.MAX_VALUE) return;
        seen[i] = true;
        round.add(i);
    }

    /** From block to block by the length of their ways, {@code start} those to begin with by length and number, in order. */
    private void go(int at, long[] start) {
        int c = 0;
        for (; waiting > 0 || c < start.length; at++) {
            if (waiting == 0) at = Math.max(at, (int) (start[c] >> 32));
            for (; c < start.length && (int) (start[c] >> 32) == at; c++) put((int) start[c], at);
            int slot = at % bucket.length;
            while (bucket[slot] >= 0) {
                int i = bucket[slot];
                bucket[slot] = next[i];
                if (next[i] >= 0) prev[next[i]] = -1;
                waiting--;
                on(i, at);
            }
        }
        next = prev = null;
    }

    private void on(int i, int at) {
        for (int k = f.first[i]; k < f.first[i + 1]; k++) {
            int e = f.bonds[k];
            if (!f.on[e]) continue;
            int j = other(e, i);
            boolean plates = f.solid(i) && f.solid(j);
            if (!f.solid(i) && f.y[j] <= f.y[i]) continue;
            if (!glass && f.slight(i) && !f.slight(j)) continue;
            // no step is shorter than none: most are answered by that
            if (way[j] > at) nearer(j, at + step(i, j, e), e, -1);
            if (f.kind[e] != 0 || !plates || f.pane(i) || f.pane(j)) continue;
            // across a corner of the slab
            boolean alongX = f.x[i] != f.x[j];
            for (int q = f.first[j]; q < f.first[j + 1]; q++) {
                int g = f.bonds[q];
                if (!f.on[g] || f.kind[g] != 0) continue;
                int v = other(g, j);
                if (way[v] <= at || f.x[j] != f.x[v] == alongX || !f.solid(v) || f.pane(v)) continue;
                nearer(v, at + across(i, j, v), e, g);
            }
        }
    }

    int step(int i, int j, int e) {
        return f.slight(i) && !f.slight(j) ? STEP : f.kind[e] == 2 || !f.solid(i) || !f.solid(j) ? 0 : sideways(Math.max(share[i], share[j]));
    }

    int across(int i, int j, int v) {
        return sideways(1.4142 * Math.max(share[i], Math.max(share[j], share[v])));
    }

    private static int sideways(double share) {
        return (int) Math.min(STEP, Math.round(share * WAY));
    }

    private void nearer(int j, int is, int e, int g) {
        if (is >= way[j]) return;
        if (way[j] != Integer.MAX_VALUE) {
            waiting--;
            if (prev[j] >= 0) next[prev[j]] = next[j];
            else bucket[way[j] % bucket.length] = next[j];
            if (next[j] >= 0) prev[next[j]] = prev[j];
        }
        way[j] = is;
        by[j] = e;
        over[j] = g;
        put(j, is);
    }

    private void put(int j, int is) {
        int slot = is % bucket.length;
        next[j] = bucket[slot];
        prev[j] = -1;
        if (bucket[slot] >= 0) prev[bucket[slot]] = j;
        bucket[slot] = j;
        waiting++;
    }
}
