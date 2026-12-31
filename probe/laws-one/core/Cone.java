import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Waiting by cause alone. Nothing goes from land to land faster than one land a tick, so an island may go on while everything unfinished is no further behind than it is far: that is always safe and needs no
 * knowledge. It is let off waiting where copies that have been read show that nothing there can ever come to it. Land that has not been read counts as able to burst, and does not go on itself.
 * Here a great slow event holds a store that bursts at tick 30 and reaches a small event beyond the great one's own reach. The disk answers when it likes. Asked: one end, whatever the machine and the disk do;
 * and the control: an island let off before the copies are read.
 */
public final class Cone {
    static final int N = 34;
    static final int GX = 10, GZ = 10, GR = 7, SX = 26, SZ = 10, SR = 3, STORE = 16 + 10 * N, FAR = 8;
    static final class Land { final long[] state = new long[64]; volatile int at; volatile boolean read; boolean asked, taken; }
    static int off(int i, int j) { return Math.max(Math.abs(i % N - j % N), Math.abs(i / N - j / N)); }
    static long mix(long v) { v ^= v >>> 31; v *= 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }

    /** {@code store}: is there one. {@code rash}: let off before all is read. Returns the end's sum and the most ticks the small event was behind. */
    static long[] run(boolean store, boolean rash, int threads, long seed, int cost) throws Exception {
        int until = 60;
        Land[] w = new Land[N * N];
        for (int i = 0; i < w.length; i++) w[i] = new Land();
        BitSet great = new BitSet(), small = new BitSet(), way = new BitSet();
        for (int i = 0; i < w.length; i++) {
            if (off(i, GX + N * GZ) <= GR) great.set(i); else if (off(i, SX + N * SZ) <= SR) small.set(i); else if (store && off(i, STORE) <= FAR) way.set(i);
            if (great.get(i)) w[i].state[0] = mix(i + 1); else w[i].read = true;
            if (small.get(i)) w[i].state[0] = mix(-i);
        }
        int[] g = great.stream().toArray(), all = java.util.stream.IntStream.range(0, w.length).filter(i -> great.get(i) || small.get(i) || way.get(i)).toArray();
        AtomicInteger tick = new AtomicInteger(), left = new AtomicInteger(g.length), late = new AtomicInteger();
        ConcurrentLinkedQueue<Integer> disk = new ConcurrentLinkedQueue<>();
        AtomicBoolean over = new AtomicBoolean();
        Random hic = new Random(seed);
        for (int i : g) disk.add(i);
        Thread world = new Thread(() -> { while (!over.get()) { try { Thread.sleep(2, hic.nextInt(900_000)); } catch (InterruptedException e) { return; }
            if (tick.get() < until) tick.incrementAndGet();
            for (int k = disk.size(); k > 0; k--) { int i = disk.poll(); if (hic.nextInt(12) == 0) { w[i].read = true; left.decrementAndGet(); } else disk.add(i); }
            late.set(Math.max(late.get(), tick.get() - w[SX + N * SZ].at)); } });
        world.start();
        Object lock = new Object();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<?>> f = new ArrayList<>();
        for (int q = 0; q < threads; q++) { Random r = new Random(seed * 31 + q); f.add(pool.submit(() -> {
            while (true) {
                int i = all[r.nextInt(all.length)], t;
                Land l = w[i];
                synchronized (lock) {
                    t = l.at;
                    if (t >= until) { if (Arrays.stream(all).allMatch(c -> w[c].at >= until)) return null; continue; }
                    if (l.taken || !l.read || t >= tick.get()) continue;
                    boolean known = left.get() == 0, ready = true;
                    for (int d : near(i)) {
                        if (!great.get(d) && !small.get(d) && !way.get(d)) continue;
                        // what lies between is known to matter only when all is read; till then the cone alone holds
                        boolean seen = small.get(i) == small.get(d) || known && store;
                        if (seen && w[d].at < t) ready = false;
                    }
                    if (small.get(i) && !known && !rash) for (int c : g) if (w[c].at < t - off(i, c)) { ready = false; break; }
                    if (!ready) continue;
                    l.taken = true;
                }
                long s = l.state[t];
                for (int d : near(i)) if (great.get(d) || small.get(d) || way.get(d)) { long o = w[d].at >= t ? w[d].state[t] : 0; if (o != 0 && !(great.get(i) && !great.get(d))) s = mix(s + o * (d + 3)); }
                if (small.get(i)) s = mix(s);
                if (way.get(i) && t < 30) s = 0;
                // the great one's own land keeps to itself but for the store
                if (great.get(i)) s = mix(l.state[t] + i);
                if (way.get(i) && t >= 30 && off(i, STORE) > t - 30 + 1) s = 0;
                if (great.get(i)) { long to = System.nanoTime() + cost * 1000L; while (System.nanoTime() < to) Thread.onSpinWait(); }
                synchronized (lock) { l.state[t + 1] = s; l.at = t + 1; l.taken = false; }
            } })); }
        for (Future<?> x : f) x.get();
        over.set(true); world.join(); pool.shutdown();
        long h = 1;
        for (int i : all) if (small.get(i)) h = 31 * h + w[i].state[until];
        return new long[]{h, late.get()};
    }
    static int[] near(int i) { return Clock2.near(i, N); }
    static final class Clock2 { static int[] near(int i, int n) { int x = i % n, z = i / n; return java.util.stream.IntStream.of(x > 0 ? i - 1 : -1, x < n - 1 ? i + 1 : -1, z > 0 ? i - n : -1, z < n - 1 ? i + n : -1).filter(v -> v >= 0).toArray(); } }

    public static void main(String[] a) throws Exception {
        for (int c = 0; c < 3; c++) {
            boolean store = c < 2, rash = c == 1;
            Map<Long, Integer> ends = new TreeMap<>();
            long late = 0;
            int runs = 0;
            for (int threads : new int[]{1, 2, 4, 8}) for (int k = 0; k < 6; k++) { long[] r = run(store, rash, threads, 1 + k * 13L + threads, k % 2 == 0 ? 5 : 60); ends.merge(r[0], 1, Integer::sum); late = Math.max(late, r[1]); runs++; }
            System.out.printf("%s: %d runs had %d end%s of the small event; at most %d ticks behind%n", store ? rash ? "CONTROL, let off before the copies are read, a store in the great event's land" : "a store in the great event's land, copies come when the disk likes" : "no store: let off as soon as all is read", runs, ends.size(), ends.size() == 1 ? "" : "s", late);
        }
    }
}
