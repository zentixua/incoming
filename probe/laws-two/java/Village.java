package ua.zentix.destruction.law;

import front.OneFront;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * Any blocks and any charges behind one call. What touches is a building. A charge's gas belongs to the building nearest to it and to every one within {@link #LINK} of its own sizes; buildings that share a charge are one event,
 * worked by {@link Many} in one air. To all others a charge sends its front alone. So what is worked with what hangs on the places and the weights, never on who asked first.
 */
final class Village {
    static final double LINK = Double.parseDouble(System.getProperty("link", "4"));
    /** One event: its blocks, whose gas it has, whose front. */
    record Event(List<int[]> blocks, Set<Many.Charge> gas, List<Many.Charge> all, int[] box) {}

    /** What touches, by face, edge or corner, in the order of its lowest block. */
    static List<List<int[]>> buildings(List<int[]> blocks) {
        Map<Long, int[]> left = new HashMap<>(2 * blocks.size());
        List<int[]> l = new ArrayList<>(blocks);
        l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        for (int[] p : l) left.put(Town.key(p[0], p[1], p[2]), p);
        List<List<int[]>> r = new ArrayList<>();
        for (int[] p : l) {
            if (left.remove(Town.key(p[0], p[1], p[2])) == null) continue;
            List<int[]> b = new ArrayList<>(List.of(p));
            for (int q = 0; q < b.size(); q++) { int[] o = b.get(q); for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) { int[] w = left.remove(Town.key(o[0] + x, o[1] + y, o[2] + z)); if (w != null) b.add(w); } }
            r.add(b);
        }
        return r;
    }

    static List<Event> events(List<int[]> blocks, Collection<Many.Charge> charges, double link) {
        List<List<int[]>> b = buildings(blocks);
        Many.Charge[] c = Many.sorted(charges);
        Map<Long, Integer> of = new HashMap<>();
        if (Arrays.stream(c).anyMatch(q -> !q.cut().isEmpty())) for (int i = 0; i < b.size(); i++) for (int[] p : b.get(i)) of.put(Town.key(p[0], p[1], p[2]), i);
        int[] up = IntStream.range(0, b.size()).toArray();
        int[][] box = b.stream().map(Village::box).toArray(int[][]::new);
        List<Integer> to = new ArrayList<>();
        for (Many.Charge q : c) {
            if (q.kg() <= 0) { to.add(-1); continue; }
            double reach = link * Math.cbrt(q.kg()), best = Double.MAX_VALUE;
            double[] d = new double[b.size()];
            // as the plain law has it, from the building's box: who is in a hall is no way off it, whatever stands beside
            for (int i = 0; i < d.length; i++) best = Math.min(best, d[i] = away(q, box[i]));
            int first = -1;
            for (int i = 0; i < d.length; i++) if (d[i] <= Math.max(reach, best)) { if (first < 0) first = i; else up[root(up, i)] = root(up, first); }
            to.add(first);
        }
        Map<Integer, Event> e = new TreeMap<>();
        for (int i = 0; i < b.size(); i++) { Event v = e.computeIfAbsent(root(up, i), k -> new Event(new ArrayList<>(), new HashSet<>(), new ArrayList<>(), new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE})); v.blocks.addAll(b.get(i)); for (int k = 0; k < 6; k++) v.box[k] = k < 3 ? Math.min(v.box[k], box[i][k]) : Math.max(v.box[k], box[i][k]); }
        for (int j = 0; j < c.length; j++) if (to.get(j) >= 0) e.get(root(up, to.get(j))).gas.add(c[j]);
        // where its front alone breaks no pane any more a charge is none
        for (Many.Charge q : c) {
            double d = q.kg() > 0 ? OneFront.reach(q.kg(), true) : 0;
            Set<Integer> cut = new HashSet<>();
            for (Many.At p : q.cut()) { Integer i = of.get(Town.key(p.x(), p.y(), p.z())); if (i != null) cut.add(root(up, i)); }
            for (var v : e.entrySet()) if (v.getValue().gas.contains(q) || away(q, v.getValue().box) < d || cut.contains(v.getKey())) v.getValue().all.add(q);
        }
        return new ArrayList<>(e.values());
    }
    private static int root(int[] up, int i) { while (up[i] != i) i = up[i] = up[up[i]]; return i; }
    private static double sq(double v) { return v * v; }
    private static int[] box(List<int[]> b) { int[] r = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}; for (int[] p : b) for (int k = 0; k < 3; k++) { r[k] = Math.min(r[k], p[k]); r[3 + k] = Math.max(r[3 + k], p[k]); } return r; }
    static double away(Many.Charge c, int[] b) { return Math.sqrt(sq(Math.max(0, Math.max(b[0] - c.x(), c.x() - b[3]))) + sq(Math.max(0, Math.max(b[1] - c.y(), c.y() - b[4]))) + sq(Math.max(0, Math.max(b[2] - c.z(), c.z() - b[5])))); }

    /** All that is lost, whoever listed what in whatever order. */
    static List<Blown.Gone> burst(Cells world, List<int[]> blocks, Collection<Many.Charge> charges, double link, double fine) {
        if (blocks.isEmpty() || Many.sorted(charges).length == 0) return List.of();
        Village v = new Village(world, blocks, charges, link, fine);
        for (double t : v.moments) { v.comes(t); double to = v.after(t); v.many.parallelStream().forEach(m -> m.on(to)); }
        return v.answer();
    }

    final List<Event> events;
    final List<Many> many;
    /** When charges go off, s after the first. */
    final double[] moments;
    private final Cells world;
    private final Many.Tops tops;
    private final Map<Many.Charge, FutureTask<OneFront>> fronts = new ConcurrentHashMap<>();
    private final Set<Long> gone = new HashSet<>();
    private Cells land;

    Village(Cells world, List<int[]> blocks, Collection<Many.Charge> charges, double link, double fine) {
        events = events(blocks, charges, link).stream().filter(e -> !e.all.isEmpty()).toList();
        List<Stand> s = events.parallelStream().map(e -> Blown.stand(world, e.blocks)).toList();
        tops = new Many.Tops(s);
        Cells read = new Read(world, tops.lo[0] - 3, -2, tops.lo[1] - 3, tops.hi[0] + 3, tops.hi[1] + 3, tops.hi[2] + 3);
        this.world = land = read;
        Many.Charge[] c = Many.sorted(charges);
        double first = c[0].at();
        moments = Arrays.stream(c).mapToDouble(q -> q.at() - first).distinct().toArray();
        Map<Many.Charge, Integer> reach = new HashMap<>();
        for (Event e : events) for (Many.Charge q : e.all) { int[] b = e.box; int d = Math.max(Math.max(Math.max(q.x() - b[0], b[3] - q.x()), Math.max(q.z() - b[2], b[5] - q.z())), Math.max(q.y() + 1, b[4] + 1 - q.y())) + 2; reach.merge(q, d, Math::max); }
        Many.Common common = new Many.Common() {
            public Cells land() { return land; }
            public OneFront front(Many.Charge q) { FutureTask<OneFront> mine = new FutureTask<>(() -> Many.front(land, tops, q, Many.lift(read, q), reach.get(q))), f = fronts.putIfAbsent(q, mine); if (f == null) { mine.run(); f = mine; } try { return f.get(); } catch (Exception e) { throw new IllegalStateException(e); } }
        };
        many = IntStream.range(0, s.size()).parallel().mapToObj(i -> { Many m = new Many(read, s.get(i), events.get(i).all, events.get(i).gas, tops, fine, Blown.NEAR, first); m.common = common; return m; }).toList();
    }
    double after(double t) { int i = Arrays.binarySearch(moments, t); return i + 1 < moments.length ? moments[i + 1] : Double.MAX_VALUE; }

    /** All have come to this moment: what each has left by now is the land that its charges' fronts go through. */
    void comes(double t) {
        List<Many> here = many.stream().filter(m -> m.due(t)).toList();
        here.parallelStream().forEach(Many::found);
        for (Many m : here) for (int i : m.cut(t)) gone.add(Town.key(m.s.x[i], m.s.y[i], m.s.z[i]));
        for (Many m : many) for (int i = 0; i < m.s.n; i++) if (m.out(i)) gone.add(Town.key(m.s.x[i], m.s.y[i], m.s.z[i]));
        if (gone.isEmpty()) return;
        Set<Long> is = Set.copyOf(gone);
        fronts.clear();
        land = new Cells() {
            @Override public Stuff at(int x, int y, int z) { return is.contains(Town.key(x, y, z)) ? Stuff.AIR : world.at(x, y, z); }
            @Override public double strain(int x, int y, int z) { return world.strain(x, y, z); }
            @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
            @Override public boolean gone(int x, int y, int z) { return is.contains(Town.key(x, y, z)) || world.gone(x, y, z); }
        };
    }
    List<Blown.Gone> answer() { return many.stream().map(Many::answer).flatMap(List::stream).sorted(Comparator.comparingDouble(Blown.Gone::when).thenComparingInt(Blown.Gone::y).thenComparingInt(Blown.Gone::x).thenComparingInt(Blown.Gone::z)).toList(); }
}
