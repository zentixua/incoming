package ua.zentix.laws.core;

import ua.zentix.laws.run.Run;

import java.util.*;

import static ua.zentix.laws.plain.PlainFacts.*;

/**
 * What a fire in a house costs the engine: blocks weaken by tenths and go one after another for minutes, told as the game tells it. Args: storeys of a tower 37 wide of boards, logs, brick and glass (0: ten huts), ticks. Prints the work of
 * the laws' threads and, as one number, all that fell and when: what makes it quicker may not change that.
 */
final class Burning {
    private static final int WIDE = 37;
    private final Game g;
    private final Random r = new Random(7);
    /** Alight, and since when; the share told last. */
    private final Map<Long, Integer> lit = new LinkedHashMap<>();
    private final Map<Long, Map<Long, Float>> left = new TreeMap<>();
    private final Set<Long> news = new TreeSet<>();
    private final Set<Long> asks = new TreeSet<>();

    private Burning(Scene s) { g = new Game(s, Game.Ways.PLAIN, Scene.outside(), new Engine(Scene.outside()), new Drive()); }

    static Scene tower(int storeys) {
        Scene s = new Scene("burning");
        s.land(-64, -64, WIDE + 64, WIDE + 64);
        for (int t = 0; t < storeys; t++) for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) {
            boolean side = x == 0 || z == 0 || x == WIDE - 1 || z == WIDE - 1, post = x % 6 == 0 && z % 6 == 0, wall = x % 6 == 0 && z % 6 != 3 || z % 6 == 0 && x % 6 != 3;
            if (side || wall) s.box(x, 4 * t, z, x, 4 * t + 2, z, post ? LOG : side ? (x + z) % 6 > 1 ? GLASS : BRICK : BOARDS);
            s.set(x, 4 * t + 3, z, post ? LOG : side ? BRICK : BOARDS);
        }
        return s;
    }
    static Scene huts() {
        Scene s = new Scene("huts");
        s.land(-64, -64, 144, 96);
        for (int k = 0; k < 10; k++) s.house(k % 5 * 16, k / 5 * 16, 11, 7, 2, BOARDS, BOARDS);
        return s;
    }

    private boolean burns(long at) { int c = g.at(at).code(); return (c == BOARDS || c == LOG) && !lit.containsKey(at); }
    private int life(long at) { return 300 + (int) ((At.x(at) * 31L + At.y(at) * 17L + At.z(at) * 7L & 255) * 2); }

    private void fire(int t, long deed) {
        List<Long> gone = new ArrayList<>(), next = new ArrayList<>();
        for (var i = lit.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            long at = e.getKey();
            int old = t - e.getValue(), life = life(at);
            if (g.at(at).code() == 0) { i.remove(); forget(at); continue; }
            if (old >= life) { gone.add(at); i.remove(); forget(at); continue; }
            float is = (float) Math.ceil(10 - 10. * old / life) / 10;
            if (!Float.valueOf(is).equals(left.computeIfAbsent(At.chunk(at), c -> new TreeMap<>()).put(at, is)) && is < 1) { news.add(At.chunk(at)); if (is <= .75) asks.add(at); }
            if (old > 60 && r.nextInt(120) == 0 && lit.size() < 900) { long n = At.of(At.x(at) + r.nextInt(3) - 1, At.y(at) + r.nextInt(3) - 1, At.z(at) + r.nextInt(3) - 1); if (At.y(n) >= 0 && At.y(n) < Scene.HIGH && burns(n)) next.add(n); }
        }
        for (long n : next) lit.putIfAbsent(n, t);
        for (long a : gone) { int was = g.at(a).code(); g.journal.hear(new Line.Set(a, was, Held.NOTHING, 0)); g.set(a, Held.NOTHING); }
        if (!gone.isEmpty()) g.journal.hear(new Line.Give(0, Run.took(deed, gone.stream().mapToLong(a -> a).toArray(), true)));
        if (!asks.isEmpty()) { g.journal.hear(new Line.Give(Run.next(g.engine.world() + 1), Run.asks(deed, asks.stream().mapToLong(a -> a).toArray()))); asks.clear(); }
        if (Run.next(g.engine.world() + 1) == Run.EVERY) {
            for (long c : news) {
                var l = new ArrayList<>(left.getOrDefault(c, Map.of()).entrySet());
                int[] code = new int[l.size()];
                float[] share = new float[code.length];
                for (int k = 0; k < code.length; k++) { code[k] = g.at(l.get(k).getKey()).code(); share[k] = l.get(k).getValue(); }
                g.journal.hear(new Line.Rule(5000 + c, code.length == 0 ? null : Run.weak(deed, l.stream().mapToLong(Map.Entry::getKey).toArray(), code, share)));
            }
            news.clear();
        }
    }
    private void forget(long at) { Map<Long, Float> m = left.get(At.chunk(at)); if (m != null && m.remove(at) != null) news.add(At.chunk(at)); }

    /** @return ms of the laws' threads for all of it, how many blocks have come loose, and those and their ticks as one number */
    static long[] run(Scene s, List<Long> from, int ticks) {
        s.until = ticks;
        s.back = 1;
        Burning b = new Burning(s);
        long nanos = 0;
        for (int t = 1; t <= ticks; t++) {
            if (t == 5) for (long a : from) b.lit.put(a, t);
            b.fire(t, 77);
            b.g.tick();
            long z = System.nanoTime();
            do { while (b.g.engine.work()) { } } while (b.g.serve());
            nanos += System.nanoTime() - z;
            b.g.write();
        }
        if (b.g.engine.faults > 0) throw new IllegalStateException(b.g.engine.fault);
        long fell = b.g.history.keySet().stream().filter(k -> k.endsWith("TAKE")).count();
        return new long[]{nanos / 1_000_000, fell, b.g.history.toString().hashCode(), b.g.engine.steps, b.g.engine.vain};
    }

    public static void main(String[] a) {
        int storeys = Integer.parseInt(a[0]), ticks = Integer.parseInt(a[1]);
        for (int k = 0; k < 2; k++) {
            List<Long> from = new ArrayList<>();
            if (storeys == 0) for (int h = 0; h < 10; h++) from.add(At.of(h % 5 * 16, 1, h / 5 * 16 + 3)); else for (int x = 3; x < WIDE; x += 6) for (int z = 3; z < WIDE; z += 6) from.add(At.of(x, 11, z));
            long[] w = run(storeys == 0 ? huts() : tower(storeys), from, ticks);
            System.out.printf(Locale.ROOT, "%s: %d ms of the laws' threads in %d ticks, %d steps and %d begun in vain; %d blocks came loose, %08x%n", storeys == 0 ? "ten huts" : storeys + " storeys", w[0], ticks, w[3], w[4], w[1], (int) w[2]);
        }
    }
}
