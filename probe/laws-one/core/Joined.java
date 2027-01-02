import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Clock with what a real solver needs: a building or a cave is answered as a whole, over many pieces of land in one step. Which pieces hang together at tick t follows from what they are at t, so islands
 * form, join and part by themselves. A whole island goes on when every piece of it and every neighbour of it has come to t. The answer of each piece hangs on all of its island.
 */
public final class Joined {
    static final int N = 24;
    static final class Land { final long[] state = new long[3]; volatile int at; }
    /** Do two neighbours hang together at t: about a third do. Seen from both alike. */
    static boolean joined(Land[] w, int i, int j, int t) { long h = (w[i].state[t % 3] ^ w[j].state[t % 3]) * 0x9E3779B97F4A7C15L; return (h >>> 60) < 6; }
    /** The island of i at t, or null when a piece it needs has not come so far. Pieces at t + 1 still know what they were at t. */
    static int[] island(Land[] w, int i, int t) {
        BitSet in = new BitSet();
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(i));
        in.set(i);
        while (!q.isEmpty()) { int c = q.poll(); if (w[c].at < t) return null; for (int d : Clock.near(c)) { if (w[d].at < t || w[d].at > t + 1) return null; if (!in.get(d) && joined(w, c, d, t)) { in.set(d); q.add(d); } } }
        return in.stream().toArray();
    }
    static long[] next(Land[] w, int[] all, int t) {
        long sum = 0;
        for (int c : all) sum += w[c].state[t % 3] * (c + 1);
        long[] out = new long[all.length];
        for (int k = 0; k < all.length; k++) {
            long s = w[all[k]].state[t % 3] * 6364136223846793005L + sum;
            for (int d : Clock.near(all[k])) s ^= Long.rotateLeft(w[d].state[t % 3], 13) * (d + 31);
            out[k] = s + (t == 20 && all[k] == 100 ? 1 : 0);
        }
        return out;
    }
    static Land[] fresh() { Land[] w = new Land[N * N]; for (int i = 0; i < w.length; i++) { w[i] = new Land(); w[i].state[0] = i * 0x9E3779B97F4A7C15L; } return w; }
    static int sum(Land[] w, int t) { int h = 1; for (Land l : w) h = 31 * h + Long.hashCode(l.state[t % 3]); return h; }

    public static void main(String[] a) throws Exception {
        int until = 200, largest = 0;
        Land[] p = fresh();
        for (int t = 0; t < until; t++) {
            long[] n = new long[p.length];
            for (int i = 0; i < p.length; i++) { int[] all = island(p, i, t); largest = Math.max(largest, all.length); long[] v = next(p, all, t); for (int k = 0; k < all.length; k++) n[all[k]] = v[k]; }
            for (int i = 0; i < p.length; i++) { p[i].state[(t + 1) % 3] = n[i]; }
            for (Land l : p) l.at = t + 1;
        }
        int want = sum(p, until), same = 0, runs = 0, apart = 0;
        for (int threads : new int[]{1, 2, 4, 8}) for (int k = 0; k < 10; k++) {
            Land[] w = fresh();
            // workers answer beside each other; what they take is marked and what they made is written under one short lock
            Object lock = new Object();
            boolean[] taken = new boolean[w.length];
            AtomicInteger far = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            List<Future<?>> all = new ArrayList<>();
            for (int q = 0; q < threads; q++) {
                Random r = new Random(k * 31L + q);
                all.add(pool.submit(() -> {
                    while (true) {
                        int i = r.nextInt(w.length), t;
                        int[] in;
                        synchronized (lock) {
                            if (Arrays.stream(w).allMatch(l -> l.at >= until)) return null;
                            t = w[i].at;
                            if (t >= until || taken[i] || (in = island(w, i, t)) == null) continue;
                            for (int c : in) taken[c] = true;
                        }
                        long[] n = next(w, in, t);
                        if (r.nextInt(20) == 0) Thread.sleep(0, r.nextInt(300_000));
                        synchronized (lock) {
                            for (int c = 0; c < in.length; c++) { w[in[c]].state[(t + 1) % 3] = n[c]; w[in[c]].at = t + 1; taken[in[c]] = false; }
                            int lo = Integer.MAX_VALUE, hi = 0; for (Land l : w) { lo = Math.min(lo, l.at); hi = Math.max(hi, l.at); }
                            far.set(Math.max(far.get(), hi - lo));
                        }
                    }
                }));
            }
            for (Future<?> f : all) f.get();
            pool.shutdown();
            runs++;
            apart = Math.max(apart, far.get());
            if (sum(w, until) == want) same++;
        }
        System.out.printf("islands that form, join and part (the largest %d pieces of 576), 200 ticks, random order and stops, 1 to 8 threads: the same to the last bit in %d of %d; pieces were up to %d ticks apart%n", largest, same, runs, apart);
    }
}
