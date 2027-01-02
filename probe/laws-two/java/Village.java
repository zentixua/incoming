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
    record Event(List<int[]> blocks, Set<Many.Charge> gas, List<Many.Charge> all, int[] box, Map<Many.Charge, int[]> spans) {}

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
        Map<Many.Charge, int[]> spans = new HashMap<>();
        for (Many.Charge q : c) {
            if (q.kg() <= 0) { to.add(-1); continue; }
            double reach = link * Math.cbrt(q.kg()), best = Double.MAX_VALUE;
            double[] d = new double[b.size()];
            // as the plain law has it, from the building's box: who is in a hall is no way off it, whatever stands beside
            for (int i = 0; i < d.length; i++) best = Math.min(best, d[i] = away(q, box[i]));
            // so far off that nothing of it is felt
            if (best > Math.max(Blown.NEAR * Math.cbrt(q.kg()), OneFront.reach(q.kg(), true))) { to.add(-1); continue; }
            int first = -1;
            int[] span = none();
            for (int i = 0; i < d.length; i++) if (d[i] <= Math.max(reach, best)) { for (int k = 0; k < 6; k++) span[k] = k < 3 ? Math.min(span[k], box[i][k]) : Math.max(span[k], box[i][k]); if (first < 0) first = i; else up[root(up, i)] = root(up, first); }
            to.add(first);
            spans.put(q, span);
        }
        Map<Integer, Event> e = new TreeMap<>();
        for (int i = 0; i < b.size(); i++) { Event v = e.computeIfAbsent(root(up, i), k -> new Event(new ArrayList<>(), new HashSet<>(), new ArrayList<>(), none(), new HashMap<>())); v.blocks.addAll(b.get(i)); for (int k = 0; k < 6; k++) v.box[k] = k < 3 ? Math.min(v.box[k], box[i][k]) : Math.max(v.box[k], box[i][k]); }
        for (int j = 0; j < c.length; j++) if (to.get(j) >= 0) { Event v = e.get(root(up, to.get(j))); v.gas.add(c[j]); v.spans.put(c[j], spans.get(c[j])); }
        // where its front alone breaks no pane any more a charge is none
        for (Many.Charge q : c) {
            double d = q.kg() > 0 ? OneFront.reach(q.kg(), true) : 0;
            Set<Integer> cut = new HashSet<>();
            for (Many.At p : q.cut()) { Integer i = of.get(Town.key(p.x(), p.y(), p.z())); if (i != null) cut.add(root(up, i)); }
            for (var v : e.entrySet()) if (v.getValue().gas.contains(q) || away(q, v.getValue().box) < d || cut.contains(v.getKey())) v.getValue().all.add(q);
        }
        return new ArrayList<>(e.values());
    }
    private static int[] none() { return new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}; }
    private static int root(int[] up, int i) { while (up[i] != i) i = up[i] = up[up[i]]; return i; }
    private static double sq(double v) { return v * v; }
    private static int[] box(List<int[]> b) { int[] r = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}; for (int[] p : b) for (int k = 0; k < 3; k++) { r[k] = Math.min(r[k], p[k]); r[3 + k] = Math.max(r[3 + k], p[k]); } return r; }
    static double away(Many.Charge c, int[] b) { return Math.sqrt(sq(Math.max(0, Math.max(b[0] - c.x(), c.x() - b[3]))) + sq(Math.max(0, Math.max(b[1] - c.y(), c.y() - b[4]))) + sq(Math.max(0, Math.max(b[2] - c.z(), c.z() - b[5])))); }

    /** All that is lost, whoever listed what in whatever order. */
    static List<Blown.Gone> burst(Cells world, List<int[]> blocks, Collection<Many.Charge> charges, double link, double fine) {
        if (blocks.isEmpty() || Many.sorted(charges).length == 0) return List.of();
        Village v = new Village(world, blocks, charges, link, fine);
        for (double t : v.moments) { v.comes(t); double to = v.after(t); v.many.parallelStream().forEach(m -> m.on(to)); }
        while (v.pieces()) ;
        return v.answer();
    }

    final List<Event> events;
    final List<Many> many;
    /** When charges go off, s after the first. */
    final double[] moments;
    private final Cells world;
    private final Map<Many.Charge, FutureTask<OneFront>> fronts = new ConcurrentHashMap<>();
    private final Set<Long> gone = new HashSet<>();
    private Cells land;

    Village(Cells world, List<int[]> blocks, Collection<Many.Charge> charges, double link, double fine) {
        // where nothing but land is listed there is nothing to ask
        record Asked(Event e, Stand s) {}
        List<Asked> some = events(blocks, charges, link).stream().filter(e -> !e.all.isEmpty()).toList().parallelStream().map(e -> new Asked(e, Blown.stand(world, e.blocks))).filter(q -> IntStream.range(0, q.s.n).anyMatch(i -> !q.s.ground[i])).toList();
        events = some.stream().map(Asked::e).toList();
        List<Stand> s = some.stream().map(Asked::s).toList();
        int[] b0 = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE};
        // listed blocks of soil and the like: whether they are land or part of a building
        Map<Long, Integer> soil = new HashMap<>();
        for (Stand q : s) for (int i = 0; i < q.n; i++) {
            if (q.stuff[i].natural()) soil.put(Town.key(q.x[i], q.y[i], q.z[i]), q.ground[i] ? 1 : 0);
            if (q.ground[i]) continue;
            b0[0] = Math.min(b0[0], q.x[i]); b0[1] = Math.min(b0[1], q.z[i]); b0[2] = Math.max(b0[2], q.x[i]); b0[3] = Math.max(b0[3], q.y[i]); b0[4] = Math.max(b0[4], q.z[i]); b0[5] = Math.min(b0[5], q.y[i]);
        }
        Cells read = b0[0] > b0[2] ? world : new Read(world, b0[0] - 3, -2, b0[1] - 3, b0[2] + 3, b0[3] + 3, b0[4] + 3);
        this.world = land = read;
        Many.Charge[] c = Many.sorted(charges);
        double first = c[0].at();
        moments = Arrays.stream(c).mapToDouble(q -> q.at() - first).distinct().toArray();
        Map<Many.Charge, Integer> reach = new HashMap<>();
        Many.Common common = new Many.Common() {
            public Cells land() { return land; }
            public OneFront front(Many.Charge q) { FutureTask<OneFront> mine = new FutureTask<>(() -> new Lie(land, q, (x, y, z) -> soil.getOrDefault(Town.key(x, y, z), -1)).front(q.kg(), reach.get(q), b0[3], b0[5], tops())), f = fronts.putIfAbsent(q, mine); if (f == null) { mine.run(); f = mine; } try { return f.get(); } catch (Exception e) { throw new IllegalStateException(e); } }
            private Cells of;
            private Lie.Tops is;
            private synchronized Lie.Tops tops() {
                if (of == land) return is;
                int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, b0[3]};
                reach.forEach((q, r) -> { b[0] = Math.min(b[0], q.x() - r - 1); b[1] = Math.min(b[1], q.z() - r - 1); b[2] = Math.max(b[2], q.x() + r + 1); b[3] = Math.max(b[3], q.z() + r + 1); b[4] = Math.max(b[4], q.y() + r); });
                of = land;
                // charges a great way apart have little land in common
                return is = (b[2] - b[0] + 1L) * (b[3] - b[1] + 1L) > 1 << 22 ? null : new Lie.Tops(land, b[0], b[1], b[2], b[3], b[4]);
            }
        };
        many = IntStream.range(0, s.size()).parallel().mapToObj(i -> { Many m = new Many(read, s.get(i), events.get(i).all, events.get(i).gas, fine, Blown.NEAR, first); m.common = common; m.spans = events.get(i).spans; return m; }).toList();
        for (int i = 0; i < many.size(); i++) for (Many.Charge q : events.get(i).all) reach.merge(q, many.get(i).reach(q), Math::max);
    }
    double after(double t) { int i = Arrays.binarySearch(moments, t); return i + 1 < moments.length ? moments[i + 1] : Double.MAX_VALUE; }

    /** All have come to this moment: what each has left by now is the land that its charges' fronts go through. */
    void comes(double t) {
        List<Many> here = many.stream().filter(m -> m.due(t)).toList();
        here.parallelStream().forEach(Many::found);
        for (Many m : here) for (Many.At q : m.cut(t)) gone.add(Town.key(q.x(), q.y(), q.z()));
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
    /** Which event asks a block, and its number there. */
    private Map<Long, int[]> whose;
    /**
     * All pushes are over: what flew out of one event and came to another strikes there, as it stands by then; what it breaks flies on in its turn. So no event waits for another while it is worked, and none is first.
     * @return whether anything was struck: then it is to be asked again
     */
    boolean pieces() {
        List<List<double[]>> by = new ArrayList<>();
        boolean any = false;
        for (Many m : many) by.add(new ArrayList<>());
        for (Many m : many) {
            for (Many.Flight f : m.left) {
                if (whose == null) { whose = new HashMap<>(); for (int e = 0; e < many.size(); e++) { Stand s = many.get(e).s; for (int i = 0; i < s.n; i++) whose.put(Town.key(s.x[i], s.y[i], s.z[i]), new int[]{e, i}); } }
                int far = (int) (f.speed() * Many.FALLS) + 1;
                for (int d = 1; d <= far; d++) {
                    int x = f.x() + d * Many.D[f.way()][0], y = f.y() + d * Many.D[f.way()][1], z = f.z() + d * Many.D[f.way()][2];
                    int[] w = whose.get(Town.key(x, y, z));
                    if (w == null) { if (y < 0 || world.at(x, y, z).solid()) break; continue; }
                    Many o = many.get(w[0]);
                    if (o.s.ground[w[1]]) break;
                    if (!o.s.stuff[w[1]].solid() || o.s.stuff[w[1]].cover() < .5) continue;
                    double comes = f.since() + (d - 1) / f.speed();
                    // as it stands when the piece comes; what goes later stops it all the same
                    if (!o.s.here[w[1]]) { if (o.when[w[1]] <= comes) continue; break; }
                    if (o != m) { by.get(w[0]).add(new double[]{w[1], f.way() ^ 1, f.blow(), f.peak(), comes}); any = true; }
                    break;
                }
            }
            m.left.clear();
        }
        if (any) IntStream.range(0, many.size()).parallel().filter(i -> !by.get(i).isEmpty()).forEach(i -> { many.get(i).struck(by.get(i)); many.get(i).on(Double.MAX_VALUE); });
        return any;
    }
    List<Blown.Gone> answer() { return many.stream().map(Many::answer).flatMap(List::stream).sorted(Comparator.comparingDouble(Blown.Gone::when).thenComparingInt(Blown.Gone::y).thenComparingInt(Blown.Gone::x).thenComparingInt(Blown.Gone::z)).toList(); }
}
