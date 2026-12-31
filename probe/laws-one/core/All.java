import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * The rule of waiting as it stands (foundation, section 4), with all at once that was tried apart before: islands that form, join and part; a long building that carries an effect from end to end in one step;
 * copies of land that the disk gives when it likes; guards that answer late, land parked meanwhile; the game changing blocks; a store that bursts when it is reached; a slow great event and a quick small one.
 * What spreads has a strength that falls by one a land and is nothing at nought. Every run is held against the plain one, tick after tick with nobody waiting.
 */
public final class All {
    static final int N = 22, UNTIL = 60, STRONG = 9;
    record Source(int x, int z, int e, int from, int to, int cost) {}
    static final List<Source> SOURCES = List.of(new Source(5, 5, 7, 3, 44, 60), new Source(17, 5, 2, 8, 50, 3), new Source(16, 18, 2, 8, 50, 3));
    /** A store that bursts when something reaches it. */
    static final int[] STORES = {9 + N * 6, 11 + N * 12};
    static long mix(long v) { v ^= v >>> 31; v *= 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }
    static long game(int i, int t) { long h = mix(i * 7919L + t); return (h & 63) == 0 ? h | 1 : 0; }
    static boolean keeps(int i) { return (mix(i + 77) & 15) == 0; }
    static int[] near(int i) { int x = i % N, z = i / N; return java.util.stream.IntStream.of(x > 0 ? i - 1 : -1, x < N - 1 ? i + 1 : -1, z > 0 ? i - N : -1, z < N - 1 ? i + N : -1).filter(v -> v >= 0).toArray(); }
    /** One building over eight lands. */
    static boolean house(int i) { return i / N == 9 && i % N >= 8 && i % N < 16; }

    static final int[][] D = new int[N * N][];
    static {
        for (int s = 0; s < N * N; s++) {
            int[] d = new int[N * N];
            Arrays.fill(d, 999);
            ArrayDeque<Integer> q = new ArrayDeque<>(List.of(s));
            d[s] = 0;
            while (!q.isEmpty()) { int c = q.poll(); for (int o : near(c)) { int w = house(c) && house(o) ? 0 : 1; if (d[c] + w < d[o]) { d[o] = d[c] + w; if (w == 0) q.addFirst(o); else q.add(o); } } }
            D[s] = d;
        }
    }

    static final class World {
        final long[][] state = new long[N * N][UNTIL + 1];
        final byte[][] e = new byte[N * N][UNTIL + 1];
        final int[] burst = new int[N * N];
        final int[] at = new int[N * N];
        final boolean[] read = new boolean[N * N], taken = new boolean[N * N], asked = new boolean[N * N];
        final BitSet[] hits = new BitSet[N * N];
        final int[] top = new int[N * N];
        final Boolean[] keep = new Boolean[N * N];
        World() { for (int i = 0; i < N * N; i++) { state[i][0] = mix(i); burst[i] = 999; } }
        boolean joined(int a, int b, int t) { return house(a) && house(b) || e[a][t] > 0 && e[b][t] > 0 && (((state[a][t] ^ state[b][t]) * 0x9E3779B97F4A7C15L) >>> 60) < 5; }
        /** All that hangs together with i at t, or null if a piece of it has not come so far. Of what lies beside it and is behind, {@link #may} says whether that is allowed. */
        int[] island(int i, int t) {
            BitSet in = new BitSet();
            ArrayDeque<Integer> q = new ArrayDeque<>(List.of(i));
            in.set(i);
            while (!q.isEmpty()) { int c = q.poll(); if (at[c] != t || taken[c]) return null; for (int d : near(c)) { if (at[d] < t) { if (house(c) && house(d)) return null; continue; } if (!in.get(d) && joined(c, d, t)) { in.set(d); q.add(d); } } }
            return in.stream().toArray();
        }
        /** The answer of a whole island: every piece of it hangs on all of it. */
        void step(int[] in, int t, long[] s, byte[] m) {
            long sum = 0;
            int strong = 0;
            for (int c : in) { if (e[c][t] > 0) sum += state[c][t] * (c + 1); if (house(c)) for (int d : near(c)) strong = Math.max(strong, e[d][t] - 1); }
            for (int k = 0; k < in.length; k++) {
                int c = in[k], x = 0;
                for (int d : near(c)) x = Math.max(x, e[d][t] - 1);
                if (house(c)) x = Math.max(x, strong);
                for (Source q : SOURCES) if (c == q.x + N * q.z && t >= q.from && t < q.to) x = Math.max(x, q.e);
                for (int b : STORES) if (c == b) { if (e[c][t] > 0 && burst[c] > t) burst[c] = t; if (t >= burst[c] && t < burst[c] + 3) x = STRONG; }
                long v = state[c][t] + game(c, t);
                if (e[c][t] > 0 || x > 0) { v = mix(v + sum); for (int d : near(c)) if (e[d][t] > 0) v ^= Long.rotateLeft(state[d][t], 13) * (d + 31); }
                // what may not be harmed is solid from the start: nothing enters it
                if (x > 0 && keeps(c)) x = 0;
                s[k] = v;
                m[k] = (byte) x;
            }
        }
        long sum() { long h = 1; for (int i = 0; i < N * N; i++) h = 31 * h + state[i][UNTIL]; return h; }
    }

    static int from(int[] in, int c) { int d = 999; for (int i : in) d = Math.min(d, D[c][i]); return d; }

    /**
     * May the island go from t to t + 1: 0 no, 1 all has come far enough, 2 let off by what is read. how: 0 as it stands, 1 unread land taken for harmless, 2 never let off.
     */
    static int may(World w, int[] in, int t, int how) {
        List<Integer> behind = new ArrayList<>(), all = new ArrayList<>();
        BitSet lag = new BitSet();
        for (int c : in) for (int d : near(c)) if (w.at[d] < t) lag.set(d);
        for (int c = 0; c < N * N; c++) {
            if ((w.read[c] || how == 1) && !busy(w, c)) continue;
            all.add(c);
            if (w.at[c] < t && w.at[c] < t + 1 - from(in, c)) behind.add(c);
        }
        if (lag.isEmpty() && behind.isEmpty()) return 1;
        if (how == 2) return 0;
        // what is behind, together, with all it may set off, must never come here
        BitSet here = new BitSet();
        for (int c : in) { here.set(c); for (int d : near(c)) here.set(d); }
        for (int c : behind) if (w.hits[c] == null || w.hits[c].intersects(here)) return 0;
        // and land beside us that is behind may be passed by only if nothing at all can have come to it
        if (!lag.isEmpty()) for (int c : all) if (w.hits[c] == null || w.hits[c].intersects(lag)) return 0;
        return 2;
    }

    /** All land nearer to c than k. */
    static final BitSet[][] BALL = new BitSet[N * N][STRONG + 1];
    static { for (int c = 0; c < N * N; c++) for (int k = 0; k <= STRONG; k++) { BALL[c][k] = new BitSet(); for (int d = 0; d < N * N; d++) if (D[c][d] < k) BALL[c][k].set(d); } }

    /** What each busy or unread piece of land can come to, with all it may set off, by what is read. What can be reached later can be reached now, so an older look is only too careful. */
    static void look(World w, int how) {
        // what may burst when reached
        BitSet may = new BitSet();
        for (int c = 0; c < N * N; c++) if (w.read[c] ? c == STORES[0] || c == STORES[1] : how != 1) may.set(c);
        for (int c = 0; c < N * N; c++) {
            if ((w.read[c] || how == 1) && !busy(w, c)) { w.hits[c] = null; continue; }
            BitSet h = (BitSet) BALL[c][w.read[c] || how == 1 ? strength(w, c) : STRONG].clone(), done = new BitSet();
            while (true) {
                BitSet n = (BitSet) h.clone();
                n.and(may);
                n.andNot(done);
                if (n.isEmpty()) break;
                for (int d = n.nextSetBit(0); d >= 0; d = n.nextSetBit(d + 1)) h.or(BALL[d][STRONG]);
                done.or(n);
            }
            w.hits[c] = h;
        }
    }

    static boolean busy(World w, int c) { return strength(w, c) > 0; }
    /** The most that can go out from a piece of read land by what is known at its tick. */
    static int strength(World w, int c) {
        int t = w.at[c], s = w.top[c];
        // what went out before may not have been taken in beside it yet
        for (Source q : SOURCES) if (c == q.x + N * q.z && t < q.to) s = Math.max(s, q.e);
        for (int b : STORES) if (c == b && s > 0) s = STRONG;
        return s;
    }

    static long[] run(int threads, long seed, int how, double pause, int slow) throws Exception {
        World w = new World();
        AtomicInteger tick = new AtomicInteger();
        AtomicBoolean over = new AtomicBoolean();
        ConcurrentLinkedQueue<Integer> asks = new ConcurrentLinkedQueue<>(), disk = new ConcurrentLinkedQueue<>();
        long[] seen = new long[5];
        int[] n = {0};
        Object lock = new Object();
        for (int i = 0; i < N * N; i++) if (i % N < 13 && i / N < 16) disk.add(i); else w.read[i] = true;
        Random hic = new Random(seed);
        Thread world = new Thread(() -> {
            while (!over.get()) {
                try { Thread.sleep((long) pause, hic.nextInt(700_000)); } catch (InterruptedException x) { return; }
                synchronized (lock) {
                    if (tick.get() < UNTIL) tick.incrementAndGet();
                    for (int k = disk.size(); k > 0; k--) { int i = disk.poll(); if (hic.nextInt(slow > 1 ? 3 : 14) == 0) w.read[i] = true; else disk.add(i); }
                    for (int k = asks.size(); k > 0; k--) { int i = asks.poll(); if (hic.nextInt(3) == 0) w.keep[i] = keeps(i); else asks.add(i); }
                    if (++n[0] % 3 == 1) look(w, how);
                    for (int q = 0; q < 3; q++) { Source s = SOURCES.get(q); if (tick.get() > 40 && tick.get() < UNTIL) seen[q] = Math.max(seen[q], tick.get() - w.at[s.x + N * s.z]); }
                }
            }
        });
        world.start();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<?>> f = new ArrayList<>();
        for (int p = 0; p < threads; p++) {
            Random r = new Random(seed * 31 + p);
            f.add(pool.submit(() -> {
                while (true) {
                    int i = r.nextInt(N * N), t;
                    int[] in;
                    synchronized (lock) {
                        t = w.at[i];
                        if (t >= UNTIL) { if (Arrays.stream(w.at).allMatch(v -> v >= UNTIL)) return null; continue; }
                        if (t >= tick.get() || !w.read[i] || (in = w.island(i, t)) == null) continue;
                        boolean ready = true;
                        for (int c : in) ready &= w.read[c];
                        if (!ready) continue;
                        // guards are asked when something first comes to a land: the island is parked, the worker does other work
                        for (int c : in) if (w.keep[c] == null) { boolean comes = house(c); for (int d : near(c)) comes |= w.e[d][t] > 1; for (Source s : SOURCES) comes |= c == s.x + N * s.z; if (comes) { ready = false; if (!w.asked[c]) { w.asked[c] = true; asks.add(c); } } }
                        if (!ready) continue;
                        int may = may(w, in, t, how);
                        if (may == 0) continue;
                        if (may == 2) seen[3]++;
                        seen[4] = Math.max(seen[4], in.length);
                        for (int c : in) w.taken[c] = true;
                    }
                    long[] s = new long[in.length];
                    byte[] m = new byte[in.length];
                    w.step(in, t, s, m);
                    int cost = 0;
                    for (int c : in) if (w.e[c][t] > 0) for (Source q : SOURCES) if (Math.abs(c % N - q.x) <= q.e && Math.abs(c / N - q.z) <= q.e) cost += q.cost * (q.cost > 9 ? slow : 1);
                    long until = System.nanoTime() + cost * 1000L;
                    while (System.nanoTime() < until) Thread.onSpinWait();
                    synchronized (lock) { for (int k = 0; k < in.length; k++) { int c = in[k]; w.state[c][t + 1] = s[k]; w.e[c][t + 1] = m[k]; w.top[c] = Math.max(w.top[c], m[k]); w.at[c] = t + 1; w.taken[c] = false; } }
                }
            }));
        }
        for (Future<?> x : f) x.get();
        over.set(true);
        world.join();
        pool.shutdown();
        return new long[]{w.sum(), seen[0], seen[1], seen[2], seen[3], seen[4]};
    }

    public static void main(String[] a) throws Exception {
        World p = new World();
        int most = 0, reached = 0;
        for (int t = 0; t < UNTIL; t++) {
            boolean[] done = new boolean[N * N];
            long[][] s = new long[N * N][];
            for (int i = 0; i < N * N; i++) if (!done[i]) {
                int[] in = p.island(i, t);
                most = Math.max(most, in.length);
                long[] v = new long[in.length];
                byte[] m = new byte[in.length];
                p.step(in, t, v, m);
                for (int k = 0; k < in.length; k++) { done[in[k]] = true; p.state[in[k]][t + 1] = v[k]; p.e[in[k]][t + 1] = m[k]; }
            }
            Arrays.fill(p.at, t + 1);
        }
        for (int i = 0; i < N * N; i++) for (int t = 0; t <= UNTIL; t++) if (p.e[i][t] > 0) { reached++; break; }
        long want = p.sum();
        System.out.printf("plain, tick after tick: %d of %d lands are reached, both stores burst at %d and %d, the largest island %d lands%n", reached, N * N, p.burst[STORES[0]], p.burst[STORES[1]], most);
        int many = a.length > 0 ? Integer.parseInt(a[0]) : 10;
        String[] name = {"the rule as it stands", "CONTROL, land not yet read taken for harmless", "CONTROL, never let off"};
        for (int how = 0; how < 3; how++) {
            int same = 0, runs = 0;
            long off = 0, large = 0;
            Set<Long> ends = new HashSet<>();
            for (int threads : new int[]{1, 2, 4, 8}) for (int k = 0; k < many; k++) {
                long[] r = run(threads, 100L * how + k * 17 + threads, how, k % 2 * 2, 1);
                runs++;
                ends.add(r[0]);
                if (r[0] == want) same++;
                off += r[4];
                large = Math.max(large, r[5]);
            }
            System.out.printf("%s: the same to the last bit as the plain run in %d of %d (1 to 8 threads, %d ends); steps let off waiting %d a run%n", name[how], same, runs, ends.size(), off / runs);
        }
        for (int how : new int[]{0, 2}) {
            long[] r = run(3, 7, how, 100, 60);
            System.out.printf("a tick of 100 ms, three workers, copies read within some 15 ticks, the great event %s: most ticks behind after the 40th: great %d, small beside a store %d, small far off %d; the same end: %s%n", how == 0 ? "slow, the rule as it stands" : "slow, nobody let off", r[1], r[2], r[3], r[0] == want);
        }
    }
}
