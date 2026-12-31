import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Time as the foundation has it. All that comes from outside carries the world's tick at which it happened: a gift, a block the game or a player changed, a refusal. Land under an event takes it when it
 * comes to that tick, never sooner or later. An event says at its start how far it can reach; events whose reaches do not meet never wait for each other, those that meet go in step. Land that is reached
 * for the first time waits for the answer of the guards; other land goes on.
 * The world's own thread here hiccups, answers late and never waits for a worker. Asked: is the end the same whatever the machine does, and is a small event held up by a great slow one far away or beside it.
 */
public final class Inputs {
    static final int N = 40;
    record Event(int x, int z, int reach, int from, int cost) {}
    static final class Land { final long[] state = new long[3]; volatile int at; volatile Integer may; boolean taken; int event; volatile long asked; }
    static long mix(long v) { v ^= v >>> 31; v *= 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }
    /** What the game does by itself at a tick: a few blocks of some lands, by the world alone. */
    static long game(int i, int t) { long h = mix(i * 7919L + t); return (h & 63) == 0 ? h | 1 : 0; }
    static int guard(int i) { return (mix(i) & 7) == 0 ? 0 : 1; }

    static int[] run(List<Event> events, int until, int threads, long seed, double worldMs, long[] end) throws Exception {
        Land[] w = new Land[N * N];
        for (int i = 0; i < w.length; i++) { w[i] = new Land(); w[i].event = -1; w[i].state[0] = mix(i); }
        for (int e = 0; e < events.size(); e++) { Event v = events.get(e); for (int i = 0; i < w.length; i++) if (Math.max(Math.abs(i % N - v.x), Math.abs(i / N - v.z)) <= v.reach) w[i].event = w[i].event < 0 ? e : 1000; }
        // reaches that meet are one group: here only their common land shows it, and neighbours below
        int[] all = java.util.stream.IntStream.range(0, w.length).filter(i -> w[i].event >= 0).toArray();
        AtomicInteger tick = new AtomicInteger();
        ConcurrentLinkedQueue<Integer> asks = new ConcurrentLinkedQueue<>();
        AtomicBoolean over = new AtomicBoolean();
        int[] late = new int[events.size()];
        Random hic = new Random(seed);
        Thread world = new Thread(() -> {
            while (!over.get()) {
                try { Thread.sleep((long) worldMs + (hic.nextInt(30) == 0 ? 8 : 0)); } catch (InterruptedException e) { return; }
                if (tick.get() < until) tick.incrementAndGet();
                for (int k = asks.size(); k > 0; k--) { int i = asks.poll(); if (hic.nextInt(3) == 0) asks.add(i); else w[i].may = guard(i); }
                for (int e = 0; e < late.length; e++) { Event v = events.get(e); late[e] = Math.max(late[e], tick.get() - w[v.x + N * v.z].at); }
            }
        });
        world.start();
        Object lock = new Object();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<?>> f = new ArrayList<>();
        for (int q = 0; q < threads; q++) {
            Random r = new Random(seed * 31 + q);
            f.add(pool.submit(() -> {
                while (true) {
                    Event turn = events.get(r.nextInt(events.size()));     // each event has an equal share of the workers
                    int i = turn.x - turn.reach + r.nextInt(2 * turn.reach + 1) + N * (turn.z - turn.reach + r.nextInt(2 * turn.reach + 1)), t;
                    Land l = w[i];
                    synchronized (lock) {
                        t = l.at;
                        if (t >= until) { if (Arrays.stream(all).allMatch(c -> w[c].at >= until)) return null; continue; }
                        if (l.taken || t >= tick.get()) { continue; }                 // never ahead of the world
                        boolean ready = true;
                        for (int d : near(i)) if (w[d].event >= 0 && w[d].at < t) ready = false;
                        if (!ready) continue;
                        if (l.may == null) { if (l.asked == 0) { l.asked = 1; asks.add(i); } continue; }   // parked; the worker does other work
                        l.taken = true;
                    }
                    long s = l.state[t % 3] * 6364136223846793005L + l.may;
                    for (int d : near(i)) if (w[d].event >= 0) s ^= Long.rotateLeft(w[d].state[t % 3], 13) * (d + 31);
                    s += game(i, t);
                    int cost = 0;
                    for (Event e : events) { if (i == e.x + N * e.z && t == e.from) s += 99; if (Math.max(Math.abs(i % N - e.x), Math.abs(i / N - e.z)) <= e.reach && t >= e.from) cost += e.cost; }
                    long to = System.nanoTime() + cost * 1000L;
                    while (System.nanoTime() < to) Thread.onSpinWait();
                    synchronized (lock) { l.state[(t + 1) % 3] = s; l.at = t + 1; l.taken = false; }
                }
            }));
        }
        for (Future<?> x : f) x.get();
        over.set(true);
        world.join();
        pool.shutdown();
        long h = 1;
        for (int i : all) h = 31 * h + w[i].state[until % 3];
        end[0] = h;
        return late;
    }
    static int[] near(int i) { int x = i % N, z = i / N; return java.util.stream.IntStream.of(x > 0 ? i - 1 : -1, x < N - 1 ? i + 1 : -1, z > 0 ? i - N : -1, z < N - 1 ? i + N : -1).filter(v -> v >= 0).toArray(); }

    public static void main(String[] a) throws Exception {
        Event great = new Event(10, 10, 8, 3, 60), far = new Event(34, 34, 2, 10, 5), beside = new Event(16, 10, 1, 10, 5);
        for (boolean near : new boolean[]{false, true}) {
            List<Event> all = List.of(great, near ? beside : far);
            Set<Long> ends = new HashSet<>();
            int runs = 0;
            for (int threads : new int[]{1, 2, 4, 8}) for (double ms : new double[]{0, 2}) for (int k = 0; k < 3; k++) {
                long[] end = new long[1];
                run(all, 80, threads, k * 7 + threads, ms, end);
                ends.add(end[0]);
                runs++;
            }
            long[] end = new long[1];
            int[] late = run(List.of(new Event(10, 10, 8, 3, 300), near ? beside : far), 80, 3, 5, 10, end);
            System.out.printf("a great slow event and a small one %s: %d runs (1 to 8 threads, a slow world and a quick one, guards that answer late, the game changing blocks meanwhile) had %d end; with a tick of 10 ms and three workers most ticks behind: great %d, small %d%n", near ? "inside its reach" : "out of its reach", runs, ends.size(), late[0], late[1]);
        }
    }
}
