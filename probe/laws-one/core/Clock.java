import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * An event has a clock of its own: a piece of land goes on to tick t + 1 when its neighbours have come to t, whoever is late. Then threads, load and the order of work cannot change the end, only
 * when it comes; far land is not held up; and a save in the middle, with pieces at different ticks, ends the same. The law here is a stand-in: any that reads its neighbours' last tick.
 */
public final class Clock {
    static final int N = 24, CELLS = 64;
    /** The last three ticks of a piece are kept: a neighbour may be one behind. */
    static final class Land { final long[][] state = new long[3][CELLS]; volatile int at; final AtomicBoolean busy = new AtomicBoolean(); }

    static long[] next(Land[] w, int i, int t) {
        long[] me = w[i].state[t % 3], out = new long[CELLS];
        for (int c = 0; c < CELLS; c++) {
            long s = me[c] * 6364136223846793005L + c;
            for (int d : near(i)) s ^= Long.rotateLeft(w[d].state[t % 3][(c * 7 + d) & 63], 13) * 31;
            out[c] = s + (t == 20 && i == 100 ? 1 : 0) + (t == 45 && i == 400 ? 5 : 0);      // two gifts, each at its tick
        }
        return out;
    }
    static int[] near(int i) { int x = i % N, z = i / N; return java.util.stream.IntStream.of(x > 0 ? i - 1 : -1, x < N - 1 ? i + 1 : -1, z > 0 ? i - N : -1, z < N - 1 ? i + N : -1).filter(v -> v >= 0).toArray(); }

    static Land[] fresh() { Land[] w = new Land[N * N]; for (int i = 0; i < w.length; i++) { w[i] = new Land(); for (int c = 0; c < CELLS; c++) w[i].state[0][c] = i * 1000L + c; } return w; }

    /** Goes on to {@code until}; {@code slow}: this corner of the land costs a hundred times as much. Returns when the far corner was done and when all was, ms. */
    static double[] run(Land[] w, int threads, int until, long seed, boolean slow, int stop) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger steps = new AtomicInteger();
        AtomicLong far = new AtomicLong();
        long from = System.nanoTime();
        List<Future<?>> all = new ArrayList<>();
        for (int k = 0; k < threads; k++) {
            Random r = new Random(seed + k);
            all.add(pool.submit(() -> {
                int idle = 0;
                while (steps.get() < stop) {
                    // by chance: the worst order there can be
                    int i = r.nextInt(w.length);
                    Land l = w[i];
                    if (l.at >= until || !l.busy.compareAndSet(false, true)) { if (++idle % 5000 == 0 && Arrays.stream(w).allMatch(q -> q.at >= until)) return; continue; }
                    try {
                        int t = l.at;
                        if (t >= until) continue;
                        boolean ready = true;
                        for (int d : near(i)) if (w[d].at < t || w[d].at > t + 1) ready = false;
                        if (!ready) continue;
                        long[] n = next(w, i, t);
                        if (slow && i % N < 4 && i / N < 4) { long e = System.nanoTime() + 60_000; while (System.nanoTime() < e) Thread.onSpinWait(); }
                        if (r.nextInt(50) == 0) Thread.sleep(0, r.nextInt(200_000));
                        l.state[(t + 1) % 3] = n;
                        l.at = t + 1;
                        steps.incrementAndGet();
                        if (i == w.length - 1 && t + 1 == until) far.set(System.nanoTime());
                    } catch (InterruptedException e) { return; } finally { l.busy.set(false); }
                }
            }));
        }
        for (Future<?> f : all) f.get();
        pool.shutdown();
        return new double[]{(far.get() - from) / 1e6, (System.nanoTime() - from) / 1e6};
    }
    static int sum(Land[] w, int t) { int h = 1; for (Land l : w) h = 31 * h + Arrays.hashCode(l.state[t % 3]); return h; }

    public static void main(String[] a) throws Exception {
        int until = 60;
        Land[] plain = fresh();
        for (int t = 0; t < until; t++) { long[][] n = new long[plain.length][]; for (int i = 0; i < n.length; i++) n[i] = next(plain, i, t); for (int i = 0; i < n.length; i++) { plain[i].state[(t + 1) % 3] = n[i]; plain[i].at = t + 1; } }
        int want = sum(plain, until), same = 0, runs = 0;
        for (int threads : new int[]{1, 2, 4, 8}) for (int k = 0; k < 10; k++) { Land[] w = fresh(); run(w, threads, until, k * 97L, k % 2 == 0, Integer.MAX_VALUE); runs++; if (sum(w, until) == want) same++; }
        System.out.printf("576 pieces of land, 60 ticks, work in random order with random stops, 1 to 8 threads, half the runs with one corner a hundred times dearer: the same to the last bit in %d of %d%n", same, runs);
        same = 0;
        int apart = 0;
        for (int k = 0; k < 20; k++) {
            Land[] w = fresh();
            run(w, 4, until, k, true, 5000 + 1400 * k);
            int least = Arrays.stream(w).mapToInt(l -> l.at).min().getAsInt(), most = Arrays.stream(w).mapToInt(l -> l.at).max().getAsInt();
            apart = Math.max(apart, most - least);
            // saved and loaded: each piece with its tick, this state and the one before
            Land[] v = new Land[w.length];
            for (int i = 0; i < v.length; i++) { v[i] = new Land(); int t = w[i].at; v[i].at = t; v[i].state[t % 3] = w[i].state[t % 3].clone(); if (t > 0) v[i].state[(t + 2) % 3] = w[i].state[(t + 2) % 3].clone(); }
            run(v, 4, until, k + 7, false, Integer.MAX_VALUE);
            if (sum(v, until) == want) same++;
        }
        System.out.printf("stopped in the middle with pieces up to %d ticks apart, saved, loaded, ended: the same in %d of 20%n", apart, same);
    }
}
