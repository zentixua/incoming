package ua.zentix.destruction.law;

import air.Equations;
import ua.zentix.base.api.Shock;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * M2 and M3: the push on walls that never break, by {@link Many} and by the full equations, whose fronts are given back by the curve as in ../laws-lead/seam/Near.java. Args: cell of the equations, m; then scenes by number, or none. -Dref=<file>: what the equations gave, kept there; -Dequations=true: only they are worked.
 * A patch with two sides is the difference of its two.
 */
final class Walls {
    static final Stuff F = Stuffs.FIRM, O = Stuff.AIR;
    record Side(int x, int way, int y, int z, int sign) {}
    record Scene(String name, Town t, int[] box, List<Many.Charge> c, List<Side> p, double from) {}
    static Many.Charge c(int x, int y, int z, double kg, double at) { return new Many.Charge(x, y, z, kg, at); }
    /** A shell one thick round w x h x d of air whose corner is x 0 z. */
    static Town room(Town t, int x, int z, int w, int h, int d) { return t.box(x - 1, 0, z - 1, x + w, h, z + d, F).box(x, 0, z, x + w - 1, h - 1, z + d - 1, O); }
    static List<Scene> all() {
        List<Scene> l = new ArrayList<>();
        int[] shut = {-1, -1, -1, 13, 7, 13};
        Town big = room(new Town(), 0, 0, 12, 6, 12);
        List<Side> near = List.of(new Side(0, 1, 3, 6, 1));
        l.add(new Scene("control: one in a room, 3 m", big, shut, List.of(c(3, 2, 5, 1, 0)), near, 0));
        l.add(new Scene("control: one in a room, 8 m", big, shut, List.of(c(8, 2, 5, 1, 0)), near, 0));
        for (double d : new double[]{0, .1, .3}) {
            l.add(new Scene("two in one room, 3 and 8 m", big, shut, List.of(c(3, 2, 5, 1, 0), c(8, 2, 5, 1, d)), near, d));
            l.add(new Scene("two in one room, both aslant", big, shut, List.of(c(3, 2, 2, 1, 0), c(3, 2, 8, 1, d)), near, d));
            l.add(new Scene("5 kg at 8 m and 1 kg at 3 m", big, shut, List.of(c(8, 2, 5, 5, 0), c(3, 2, 5, 1, d)), near, d));
        }
        // two rooms with a door between, the far one with a door to the open
        Town two = room(room(new Town(), 0, 0, 6, 4, 6), 7, 0, 6, 4, 6).box(6, 0, 2, 6, 1, 3, O).box(13, 0, 2, 13, 1, 3, O);
        int[] open = {-1, -1, -1, 18, 5, 7};
        l.add(new Scene("control: one in the near of two rooms", two, open, List.of(c(3, 1, 2, 1, 0)), List.of(new Side(0, 1, 2, 3, 1)), 0));
        for (double d : new double[]{0, .1, .3}) l.add(new Scene("two rooms and a door, one in each", two, open, List.of(c(3, 1, 2, 1, 0), c(10, 1, 2, 1, d)), List.of(new Side(0, 1, 2, 3, 1)), d));
        // one wall, a room on each side; each has a door to the open
        Town wall = room(room(new Town(), 0, 0, 6, 4, 6), 7, 0, 6, 4, 6).box(-1, 0, 2, -1, 1, 3, O).box(13, 0, 2, 13, 1, 3, O);
        int[] both = {-6, -1, -1, 19, 5, 7};
        List<Side> net = List.of(new Side(5, -1, 2, 3, 1), new Side(7, 1, 2, 3, -1));
        l.add(new Scene("control: one at one side of a wall, 3 m", wall, both, List.of(c(3, 1, 2, 1, 0)), net, 0));
        l.add(new Scene("equal at two sides of a wall, 3 m", wall, both, List.of(c(3, 1, 2, 1, 0), c(9, 1, 2, 1, 0)), net, 0));
        for (double d : new double[]{0, .1}) l.add(new Scene("4 kg and 1 kg at two sides of a wall", wall, both, List.of(c(3, 1, 2, 4, 0), c(9, 1, 2, 1, d)), net, d));
        // one inside, one outside
        Town one = room(new Town(), 0, 0, 6, 4, 6).box(6, 0, 2, 6, 1, 3, O);
        int[] yard = {-9, -1, -4, 11, 9, 10};
        List<Side> in = List.of(new Side(0, 1, 2, 3, 1)), out = List.of(new Side(0, 1, 2, 3, 1), new Side(-2, -1, 2, 3, -1));
        l.add(new Scene("control: one in a room with a door", one, yard, List.of(c(3, 1, 2, 1, 0)), in, 0));
        l.add(new Scene("control: one outside, the wall's outside", one, yard, List.of(c(-5, 1, 2, 2, 0)), List.of(new Side(-2, -1, 2, 3, 1)), 0));
        for (double d : new double[]{0, .1}) { l.add(new Scene("one in, one out: the inner side", one, yard, List.of(c(3, 1, 2, 1, 0), c(-5, 1, 2, 2, d)), in, d)); l.add(new Scene("one in, one out: inner less outer", one, yard, List.of(c(3, 1, 2, 1, 0), c(-5, 1, 2, 2, d)), out, d)); }
        // the first charge alone, later: what the gas of one does by then is the plain law's
        for (double d : new double[]{.1, .3}) {
            l.add(new Scene("control: one in a room, 3 m, later", big, shut, List.of(c(3, 2, 5, 1, 0)), near, d));
            l.add(new Scene("control: one in a room, aslant, later", big, shut, List.of(c(3, 2, 2, 1, 0)), near, d));
            l.add(new Scene("control: 5 kg in a room, 8 m, later", big, shut, List.of(c(8, 2, 5, 5, 0)), near, d));
            l.add(new Scene("control: one in the near of two rooms, later", two, open, List.of(c(3, 1, 2, 1, 0)), List.of(new Side(0, 1, 2, 3, 1)), d));
        }
        l.add(new Scene("control: 4 kg at one side of a wall, later", wall, both, List.of(c(3, 1, 2, 4, 0)), net, .1));
        l.add(new Scene("control: one in a room with a door, later", one, yard, List.of(c(3, 1, 2, 1, 0)), in, .1));
        // long after: in the first's hot air, and in none
        int[] near2 = {-4, -1, -3, 11, 8, 9};
        l.add(new Scene("late: 2 kg in cold air", one, near2, List.of(c(3, 1, 2, 2, 0)), in, 0));
        Town wide = room(new Town(), 0, 0, 12, 6, 12).box(12, 0, 4, 12, 2, 7, O);
        int[] far = {-1, -1, -1, 18, 7, 13};
        for (double d : new double[]{.05, .1, .3, .6, 1.5}) {
            l.add(new Scene("late: 2 kg where 4 kg was", one, near2, List.of(c(3, 1, 2, 4, 0), c(3, 1, 2, 2, d)), in, d));
            l.add(new Scene("late: 4 kg alone, later", one, near2, List.of(c(3, 1, 2, 4, 0)), in, d));
            l.add(new Scene("late: hall, 5 kg where 8 kg was", wide, far, List.of(c(6, 2, 5, 8, 0), c(6, 2, 5, 5, d)), near, d));
            l.add(new Scene("late: hall, 8 kg alone, later", wide, far, List.of(c(6, 2, 5, 8, 0)), near, d));
        }
        l.add(new Scene("late: hall, 5 kg in cold air", wide, far, List.of(c(6, 2, 5, 5, 0)), near, 0));
        return l;
    }
    static final double[] T = {.005, .01, .02, .05, .1};
    static final Map<String, double[]> known = new ConcurrentHashMap<>();
    static java.nio.file.Path file;
    /** The curve asked where the law asks it: to the middle of the air before the wall, half a metre nearer than the wall. */
    static final boolean HALF = Boolean.getBoolean("half");
    static final Map<String, FutureTask<double[]>> OPEN = new ConcurrentHashMap<>();

    /** The front of one charge at a patch: its curve with the suction behind it, less what the equations keep of it before a wall alone in the open. {@code t} since it went off. */
    static double[] owed(Many.Charge c, Side p, double dx, double[] t) {
        double wall = p.way > 0 ? p.x : p.x + 1, off = Math.abs(c.x() + .5 - wall), dy = p.y - c.y() - .5, dz = p.z - c.z() - .5, true0 = Math.sqrt(off * off + dy * dy + dz * dz);
        String k = off + " " + dy + " " + dz + " " + c.kg();
        FutureTask<double[]> f = new FutureTask<>(() -> {
            int far = (int) Math.ceil(off) + 4, a = (int) Math.ceil(Math.max(Math.abs(dy), Math.abs(dz)));
            double[] until = IntStream.rangeClosed(1, 80).mapToDouble(i -> i * 2.5e-4).toArray();
            double[] open = known.get("open " + k + " 0.0");
            if (open == null) open = kept(file, "open " + k, 0, Equations.push((x, y, z) -> x < 0, dx, new int[]{-1, -far, -far, (int) Math.ceil(off) + 4, far + a, far + a}, new Equations.Charge[]{new Equations.Charge(off, 0, 0, c.kg(), 0)}, new Equations.Patch[]{new Equations.Patch(0, 1, dy, dz)}, until)[0]);
            double r = HALF ? Math.sqrt((off - .5) * (off - .5) + dy * dy + dz * dz) : true0, p0 = Shock.peak(r, c.kg()), up = Break.onFace(p0, (HALF ? off - .5 : off) / r), l = Math.E * Shock.impulse(r, c.kg()) / p0, comes = 0, s = 0, at = 0;
            for (double x = .05; x < r; x += .1) comes += .1 / Shock.front(Shock.peak(x, c.kg()));
            double[] o = new double[81];
            for (int i = 0; i < 80; i++) { for (; at < until[i]; at += 1e-5) { double u = (at - comes) / l; if (u >= 0) s += Math.max(Many.LOW, up * (1 - u) * Math.exp(-u)) * 1e-5; } o[i + 1] = s - open[i]; }
            return o;
        });
        FutureTask<double[]> g = OPEN.putIfAbsent(k, f);
        if (g == null) { f.run(); g = f; }
        try { double[] v = g.get(); return Arrays.stream(t).map(q -> { double u = Math.clamp(q, 0, .02) / 2.5e-4; int i = Math.min(79, (int) u); return v[i] + (u - i) * (v[i + 1] - v[i]); }).toArray(); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    static boolean sees(Town t, Many.Charge c, Side p) { for (double q = 0; q < 1; q += .01) { double x = c.x() + .5 + q * (p.x + .5 - c.x() - .5), y = c.y() + .5 + q * (p.y - c.y() - .5), z = c.z() + .5 + q * (p.z - c.z() - .5); if (t.at((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)).solid()) return false; } return true; }

    static double[] law(Scene s, double[] until) {
        List<int[]> at = Trial.blocks(s.t, -40, 0, -40, 60, 40, 60);
        Stand st = Blown.stand(s.t, at);
        Many m = new Many(s.t, st, s.c, 1);
        m.stop = until[until.length - 1];
        double[] sum = {0}, was = {0}, r = new double[until.length];
        m.seen = h -> {
            double p = 0;
            for (Side q : s.p) for (int y = -1; y < 1; y++) for (int z = -1; z < 1; z++) { int i = st.at(q.x - q.way, q.y + y, q.z + z); p += q.sign * m.press[6 * i + (q.way > 0 ? 0 : 1)] / 4; }
            // it may have rested in between
            for (int k = 0; k < until.length; k++) if (until[k] <= m.now && until[k] > was[0]) r[k] = sum[0];
            was[0] = m.now + h + 1e-12;
            for (int k = 0; k < until.length; k++) if (until[k] > m.now && until[k] <= m.now + h + 1e-12) r[k] = sum[0] + p * (until[k] - m.now);
            sum[0] += p * h;
        };
        m.work();
        return r;
    }

    static double[] kept(java.nio.file.Path file, String name, double from, double[] v) { keep(file, name + "|" + from + "|" + Arrays.stream(v).mapToObj(q -> String.format(Locale.ROOT, "%.2f", q)).collect(Collectors.joining(" ")) + "\n"); return v; }
    static synchronized void keep(java.nio.file.Path file, String l) { try { java.nio.file.Files.writeString(file, l, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); } }
    static double[] equations(Scene s, double[] until, double dx, java.nio.file.Path file) {
        double[] ref = known.get(s.name + " " + s.from);
        if (ref == null) {
            ref = new double[until.length];
            Equations.Charge[] c = s.c.stream().sorted(Comparator.comparingDouble(Many.Charge::at)).map(q -> new Equations.Charge(q.x() + .5, q.y() + .5, q.z() + .5, q.kg(), q.at())).toArray(Equations.Charge[]::new);
            double[][] e = Equations.push((x, y, z) -> y < 0 || s.t.at(x, y, z).solid(), dx, s.box, c, s.p.stream().map(q -> new Equations.Patch(q.x, q.way, q.y, q.z)).toArray(Equations.Patch[]::new), until);
            for (int j = 0; j < s.p.size(); j++) for (int k = 0; k < until.length; k++) ref[k] += s.p.get(j).sign * e[j][k];
            kept(file, s.name, s.from, ref);
        }
        ref = ref.clone();
        for (Side p : s.p) for (Many.Charge q : s.c) if (sees(s.t, q, p)) { double[] w = owed(q, p, dx, Arrays.stream(until).map(t -> Math.max(0, t - q.at())).toArray()); for (int k = 0; k < until.length; k++) ref[k] += p.sign * w[k]; }
        return ref;
    }

    public static void main(String[] a) throws Exception {
        double dx = Double.parseDouble(a[0]);
        Many.AFTER = 0; Many.WORKS = true;
        List<Scene> l = all();
        int[] of = a.length > 1 ? Arrays.stream(a, 1, a.length).mapToInt(Integer::parseInt).toArray() : IntStream.range(0, l.size()).toArray();
        file = java.nio.file.Path.of(System.getProperty("ref"));
        boolean eq = Boolean.getBoolean("equations");
        if (java.nio.file.Files.exists(file)) for (String q : java.nio.file.Files.readAllLines(file)) { String[] w = q.split("\\|"); known.put(w[0] + " " + Double.parseDouble(w[1]), Arrays.stream(w[2].split(" ")).mapToDouble(Double::parseDouble).toArray()); }
        Map<String, double[][]> rows = new ConcurrentHashMap<>();
        int[][] good = new int[3][2];
        System.out.println("push from the later charge's moment on until .005 .01 .02 .05 .1 s, Pa s: the law / the equations at " + dx + " m, their fronts by the curve");
        String[] o = new String[of.length];
        Arrays.stream(IntStream.range(0, of.length).toArray()).parallel().forEach(i -> {
            Scene s = l.get(of[i]);
            double[] until = DoubleStream.concat(DoubleStream.of(Math.max(1e-6, s.from)), Arrays.stream(T).map(t -> t + s.from)).toArray();
            double[] ref = equations(s, until, dx, file), law = eq ? new double[until.length] : law(s, until);
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%2d %-40s %4.2f s", of[i], s.name, s.from));
            int kind = s.name.startsWith("control") || s.name.startsWith("late") ? 0 : s.from == 0 ? 1 : 2;
            for (int k = 1; k < until.length; k++) {
                double x = law[k] - law[0], y = ref[k] - ref[0];
                boolean ok = Math.abs(x - y) < 30 || x / y < 1.5 && y / x < 1.5 && x / y > 0;
                synchronized (good) { good[kind][1]++; if (ok) good[kind][0]++; }
                b.append(String.format(Locale.ROOT, "  %5.0f/%-5.0f%s", x, y, ok ? " " : "!"));
            }
            o[i] = b.toString();
            rows.put(s.name + s.from, new double[][]{IntStream.range(1, until.length).mapToDouble(k -> law[k] - law[0]).toArray(), IntStream.range(1, until.length).mapToDouble(k -> ref[k] - ref[0]).toArray()});
        });
        for (String s : o) System.out.println(s);
        // what the later charge adds to what the first alone does then
        String[][] less = {{"two in one room, 3 and 8 m", "one in a room, 3 m, later"}, {"two in one room, both aslant", "one in a room, aslant, later"}, {"5 kg at 8 m and 1 kg at 3 m", "5 kg in a room, 8 m, later"}, {"two rooms and a door, one in each", "one in the near of two rooms, later"}, {"4 kg and 1 kg at two sides of a wall", "4 kg at one side of a wall, later"}, {"one in, one out: the inner side", "one in a room with a door, later"}, {"2 kg where 4 kg was", "4 kg alone, later"}, {"hall, 5 kg where 8 kg was", "hall, 8 kg alone, later"}};
        int fit = 0, every = 0;
        System.out.println("what the later charge adds to the first alone:");
        for (String[] q : less) for (double d : new double[]{.05, .1, .3, .6, 1.5}) {
            double[][] x = rows.getOrDefault(q[0] + d, rows.get("late: " + q[0] + d)), y = rows.getOrDefault("control: " + q[1] + d, rows.get("late: " + q[1] + d));
            if (x == null || y == null) continue;
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "   %-40s %4.2f s", q[0], d));
            for (int k = 0; k < 5; k++) { double u = x[0][k] - y[0][k], v = x[1][k] - y[1][k]; boolean ok = Math.abs(u - v) < 30 || u / v < 1.5 && v / u < 1.5 && u / v > 0; every++; if (ok) fit++; b.append(String.format(Locale.ROOT, "  %5.0f/%-5.0f%s", u, v, ok ? " " : "!")); }
            System.out.println(b);
        }
        System.out.println("   within the same: " + fit + " of " + every);
        System.out.printf("within 1.5 times or 30 Pa s: one charge %d of %d, several at once %d of %d, one after another %d of %d%n", good[0][0], good[0][1], good[1][0], good[1][1], good[2][0], good[2][1]);
    }
}
