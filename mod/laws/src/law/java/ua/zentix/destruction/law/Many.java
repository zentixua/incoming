package ua.zentix.destruction.law;

import ua.zentix.laws.front.OneFront;
import ua.zentix.base.api.Shock;

import java.util.*;

/**
 * {@link Blown} for any number of charges at any times. One air, one building, one clock; a charge is a gift of heat to that air at its moment and a front of its own. One charge at once is the plain case: the same numbers to the block.
 * <ul>
 * <li><b>Gas.</b> All charges give to one air among the walls and, at the same moments, to one air on bare ground; a wall feels the one less the other. So "what the walls add" is said of all of them together.
 * <li><b>Fronts.</b> Each goes through the land as it stands at its moment. At a face they add up by time, each with the suction behind it that gives back what it was over the gas; never above the peak, nor above the push since
 * nothing pressed there, of one charge of all that press from the best place any of them has.
 * <li><b>What the first has left.</b> At each later moment what the push took is gone, what lost its hold a quarter of a metre's fall ago is gone, and a face that nothing presses begins anew. When nothing presses anywhere before the
 * next charge, the building is asked as after any burst, and the air rests.
 * </ul>
 */
final class Many {
    /** One charge: its block, kg, and when it goes off, s. */
    public record Charge(int x, int y, int z, double kg, double at) {}
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static final double HEAT = Blown.HEAT, CALM = Blown.CALM, LOW = Blown.LOW, BURNS = .08, LONG = 4;
    /** From rest a quarter of a metre down: by the same quarter a wall is out of its hole. */
    static final double DROPS = Math.sqrt(2 * .25 / 9.81);
    /** What burns on after the burst, J/kg; the trial against the gas equations has none. */
    static double AFTER = Blown.AFTER;
    static final boolean QUICK = true;
    /** The pressure on the far side of a block holds it: a change of the law offered apart, for it moves the single charge too. */
    static int SIDES = Integer.getInteger("sides", 0);
    int sides2 = SIDES;
    /** In a charge's own size, m / kg^(1/3): past that from the building its gas is not worked. */
    final double far;
    /** For the trial: bare ground as the sum of each charge alone. */
    static boolean SUM = Boolean.getBoolean("sum");
    /** For the trial: the air is kept when nothing presses any more. */
    static boolean KEEP = Boolean.getBoolean("keep");

    final Cells world;
    final Stand s;
    /** In the order of their moments; those of one moment and place are one. */
    final Charge[] of;
    final double fine;
    private final int n;
    /** Gone, by push or by fall, and out of the air's way; lost its hold; when it went or began to fall, s after the first charge. */
    final boolean[] out, fell;
    final double[] when;
    private final double[] leaves;
    private final int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
    private final Tops tops;
    private final Set<Charge> mine;
    /** The highest block of each column of all that is listed, land left out. */
    static final class Tops {
        final int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        private final int wide, deep;
        private final int[] top;
        Tops(List<Stand> l) {
            for (Stand s : l) for (int i = 0; i < s.n; i++) if (!s.ground[i]) { lo[0] = Math.min(lo[0], s.x[i]); lo[1] = Math.min(lo[1], s.z[i]); hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]); }
            wide = hi[0] - lo[0] + 1; deep = hi[2] - lo[1] + 1;
            top = new int[Math.max(0, wide * deep)];
            Arrays.fill(top, -1);
            for (Stand s : l) for (int i = 0; i < s.n; i++) if (!s.ground[i]) { int k = (s.x[i] - lo[0]) * deep + s.z[i] - lo[1]; top[k] = Math.max(top[k], s.y[i]); }
        }
        int at(int x, int z) { x -= lo[0]; z -= lo[1]; return x >= 0 && z >= 0 && x < wide && z < deep ? top[x * deep + z] : -1; }
    }
    private final double first;
    // the faces
    final double[] had, most, asked, pace, gap, back, got;
    final double[] press;
    private final int[] node, open, list, went;
    private final boolean[] gives;
    private int looks;
    // the fronts that are under way
    private final List<Front> fronts = new ArrayList<>();
    /** How many fronts press a face now; of the push since nothing pressed it: what the fronts have brought, kg of those that have pressed. Worked only where more than one has to do with a face. */
    private final int[] on;
    private final double[] brought;
    /** Which push this is, counted from the last time nothing pressed there; and what the fronts would bring now without a ceiling. */
    private final int[] push;
    private final double[] raw;
    private Sky air;
    private Bare bare;
    private final List<double[]> gone = new ArrayList<>();
    private final List<Fuel> fuels = new ArrayList<>();
    private record Fuel(Object it, double kg, double until) {}
    double given, paid, after, end;
    long steps, airSteps;
    /** For trials: blocks of the worked air. */
    int cells;
    int next, step;
    double now, last, burns, lastCharge, stage;
    private boolean started;
    /** For trials: told of every step, with its length, once {@link #press} is known; and when to leave off. */
    java.util.function.DoubleConsumer seen;
    double stop = Double.MAX_VALUE;
    /** The land as it is at the last charge, through which its front goes; and as it was when last at rest, by which every wall is asked, as in the plain case. */
    private Cells land, rested; 

    /** A front at the faces it comes to. */
    private static final class Front {
        Charge c;
        int[] face;
        double[] peak, lasts, comes, owed, share, late, cos, r;
        /** The push of its face in which it has pressed. */
        int[] in;
        /** Those it has come to and not left yet, and how far along it has come. */
        int[] live;
        int alive, come;
        double last;
    }

    Many(Cells world, Stand s, Collection<Charge> charges, double fine) { this(world, s, charges, fine, Blown.NEAR); }
    Many(Cells world, Stand s, Collection<Charge> charges, double fine, double far) { this(world, s, charges, null, null, fine, far, Double.NaN); }
    /** {@code mine}: whose gas is worked here, null for all that are near enough; the others send their front. {@code around}: how high all that is listed stands, null for this building alone. */
    Many(Cells world, Stand s, Collection<Charge> charges, Set<Charge> mine, Tops around, double fine, double far, double start) {
        int[] q = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int i = 0; i < s.n; i++) { q[0] = Math.min(q[0], s.x[i]); q[1] = Math.min(q[1], s.z[i]); q[2] = Math.max(q[2], s.x[i]); q[3] = Math.max(q[3], s.y[i]); q[4] = Math.max(q[4], s.z[i]); }
        this.world = world = new Read(world, q[0] - 3, -2, q[1] - 3, q[2] + 3, q[3] + 3, q[4] + 3);
        this.s = s; this.fine = fine; this.far = far; this.mine = mine;
        n = s.n;
        of = sorted(charges);
        first = Double.isNaN(start) ? of[0].at : start;
        out = new boolean[n]; fell = new boolean[n]; gives = new boolean[n]; when = new double[n]; leaves = new double[n];
        Arrays.fill(leaves, Double.MAX_VALUE);
        for (int i = 0; i < n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[1] = Math.min(lo[1], s.z[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        tops = around != null ? around : new Tops(List.of(s));
        int f = 6 * n;
        had = new double[f]; most = new double[f]; asked = new double[f]; press = new double[f]; back = new double[f]; got = new double[f]; pace = new double[n]; gap = new double[n];
        node = new int[f]; open = new int[f]; list = new int[f]; went = new int[n]; on = new int[f]; brought = new double[f]; push = new int[f]; raw = new double[f]; nowKg = new double[f]; allKg = new double[f]; top = new double[f]; most2 = new double[f]; many = new int[f]; touch = new int[f]; seenAt = new boolean[f]; capKg = new double[f]; fresh = new double[f]; capOf = new int[f]; Arrays.fill(push, 1);
        land = rested = world;
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = s.ground[i] || solid(x, y, z) ? -2 : -1; open[6 * i + k] = -1; }
        list();
    }

    /** Those that weigh something, by moment and place. */
    static Charge[] sorted(Collection<Charge> l) {
        List<Charge> q = new ArrayList<>(l), r = new ArrayList<>();
        for (Charge c : q) if (!Double.isFinite(c.kg) || !(Math.abs(c.at) <= 1e9)) throw new IllegalArgumentException("no such charge: " + c);
        q.removeIf(c -> c.kg <= 0);
        q.sort(Comparator.comparingDouble(Charge::at).thenComparingInt(Charge::y).thenComparingInt(Charge::x).thenComparingInt(Charge::z).thenComparingDouble(Charge::kg));
        for (Charge c : q) { Charge p = r.isEmpty() ? null : r.getLast(); if (p != null && p.at == c.at && p.x == c.x && p.y == c.y && p.z == c.z) r.set(r.size() - 1, new Charge(c.x, c.y, c.z, p.kg + c.kg, c.at)); else r.add(c); }
        return r.toArray(new Charge[0]);
    }

    private static double sq(int v, int lo, int hi) { double d = Math.max(0, Math.max(lo - v, v - hi)); return d * d; }
    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
    /** {@link #arrives} for many distances of one charge: the same sums, each kept. */
    private static final class Way {
        private final OneFront.Wave w;
        private double[] x = {.05}, s = {0};
        private int n = 1;
        Way(OneFront.Wave w) { this.w = w; }
        double to(double r) {
            while (x[n - 1] < r) { if (n == x.length) { x = Arrays.copyOf(x, 2 * n); s = Arrays.copyOf(s, 2 * n); } x[n] = x[n - 1] + .1; s[n] = s[n - 1] + .1 / Shock.front(w.peak(x[n - 1])); n++; }
            int i = Arrays.binarySearch(x, 0, n, r);
            return s[i >= 0 ? i : -i - 1];
        }
    }
    static double arrives(OneFront.Wave w, double r) { double s = 0; for (double x = .05; x < r; x += .1) s += .1 / Shock.front(w.peak(x)); return s; }
    /** Whether its gas is worked: past that from the building nothing breaks by it. */
    private boolean near(Charge c) { return (mine == null || mine.contains(c)) && Math.sqrt(sq(c.x, lo[0], hi[0]) + sq(c.z, lo[1], hi[2]) + sq(c.y, 0, hi[1])) <= far * Math.cbrt(c.kg); }
    /** The ground of bare ground is the land under the charge, listed or not. */
    private int lift(Charge c) { return lift(world, c); }
    static int lift(Cells world, Charge c) { int low = 0; while (low < c.y && world.at(c.x, low, c.z).natural()) low++; return low; }

    /** Those whose gas is worked since all was last at rest, the box it is worked in, and the steps since: what is still to come has no say in what goes on before it. */
    private final List<Charge> live = new ArrayList<>();
    private int[] box;
    private final List<double[]> log = new ArrayList<>();

    /** The gas of these is to be worked too from now on: the box grows by what they need, with all that goes on in it, and bare ground is that of all. */
    private void joins(List<Charge> g) {
        int[] b = box == null ? null : box.clone();
        for (Charge c : g) {
            int edge = 3 + (int) Math.ceil(Blown.EDGE * Math.cbrt(c.kg));
            int[] q = {Math.min(lo[0], c.x - 1) - edge, -1, Math.min(lo[1], c.z - 1) - edge, Math.max(hi[0], c.x + 1) + edge + 1, Math.max(hi[1], c.y + 1) + edge + 1, Math.max(hi[2], c.z + 1) + edge + 1};
            if (b == null) b = q; else for (int k = 0; k < 6; k++) b[k] = k < 3 ? Math.min(b[k], q[k]) : Math.max(b[k], q[k]);
        }
        if (air == null || !Arrays.equals(b, box)) {
            Sky was = air;
            air = air(this::solid, b);
            if (was != null) air.takes(was);
            box = b;
            cells = (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
        }
        live.addAll(g);
        List<Bare> old = bare == null ? List.of() : bare.parts();
        if (bare != null) live.removeIf(c -> !g.contains(c) && old.stream().noneMatch(p -> p.of().contains(c)));
        bare = bare(live, old);
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int o = 6 * i + k, x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; if (node[o] != -2) node[o] = air.at(x, y, z); open[o] = bare.at(x, y, z); }
    }
    private Sky air(Gas.Land l, int[] b) { Sky a = QUICK ? new QuickAir(l, b[0], b[1], b[2], b[3], b[4], b[5]) : new SlowAir(l, b[0], b[1], b[2], b[3], b[4], b[5]); a.fine(fine); return a; }

    /** The gas of the charges on bare ground. */
    private interface Bare {
        int at(int x, int y, int z);
        double over(int node);
        void off(List<Charge> l);
        /** Whose it is, while it presses at all; and what it is made of. */
        List<Charge> of();
        default List<Bare> parts() { return List.of(this); }
        /** In the steps of the building's. */
        default void on(double since, double h) {}
    }

    /** One charge: worked once for a weight and a height and kept ({@link Blown.Bare}). */
    private final class Kept implements Bare {
        private final Charge c;
        private final int lift;
        private final Object of;
        private int step = -1;
        /** Time since it went off, and when its next kept picture is due: the building's steps are other ones as soon as another charge comes. */
        private double mine, due;
        Kept(Charge c) { this.c = c; lift = lift(c); of = QUICK ? QuickBare.of(c.kg, c.y - lift, fine) : Blown.Bare.of(c.kg, c.y - lift, fine); }
        public int at(int x, int y, int z) { return of instanceof Blown.Bare b ? b.at(x - c.x, y - lift, z - c.z) : ((QuickBare) of).at(x - c.x, y - lift, z - c.z); }
        public double over(int node) { return step < 0 ? 0 : of instanceof Blown.Bare b ? b.at(step)[node] : ((QuickBare) of).over(step, node); }
        public List<Charge> of() { return List.of(c); }
        public void off(List<Charge> l) { if (l.contains(c)) { step = 0; mine = 0; due = Blown.step(0, fine); } }
        public void on(double since, double h) { if (step < 0) return; mine += h; while (due <= mine + 1e-9) { step++; due += Blown.step(due, fine); } }
    }

    /** Several: worked beside the building's air, at the same moments and in the same steps, as far as each alone is asked. */
    private final class Open implements Bare {
        private final int[] b = {Integer.MAX_VALUE, 0, Integer.MAX_VALUE, Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        private final List<int[]> boxes = new ArrayList<>();
        private final List<Charge> all;
        private final int[] lifts;
        private Sky r;
        private final List<double[]> gone = new ArrayList<>();
        private final List<Fuel> fuels = new ArrayList<>();
        private double till;
        private int[] places;
        Open(List<Charge> l) {
            all = l;
            lifts = new int[l.size()];
            for (int i = 0; i < l.size(); i++) {
                Charge c = l.get(i);
                int w = (int) Math.ceil(5 * Math.cbrt(c.kg)) + 1, g = lifts[i] = lift(c);
                int[] q = {c.x - w, g, c.z - w, c.x + w, c.y + w, c.z + w};
                boxes.add(q);
                for (int k = 0; k < 6; k++) b[k] = k < 3 ? Math.min(b[k], q[k]) : Math.max(b[k], q[k]);
            }
            b[1] = Arrays.stream(lifts).min().orElse(0);
            begins();
            List<int[]> p = new ArrayList<>();
            for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int a = at(s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]); if (a >= 0) p.add(new int[]{a}); }
            places = p.stream().mapToInt(q -> q[0]).distinct().toArray();
        }
        /** The ground at a place is that of the nearest charge, the lower of two as near. */
        private boolean ground(int x, int y, int z) {
            if (y < b[1]) return true;
            long best = Long.MAX_VALUE; int g = 0;
            for (int i = 0; i < lifts.length; i++) { Charge c = all.get(i); long d = (long) (x - c.x) * (x - c.x) + (long) (z - c.z) * (z - c.z); if (d < best || d == best && lifts[i] < g) { best = d; g = lifts[i]; } }
            return y < g;
        }
        private void begins() {
            boolean flat = Arrays.stream(lifts).allMatch(v -> v == b[1]);
            Gas.Land l = flat ? (x, y, z) -> y < b[1] : this::ground;
            r = air(l, new int[]{b[0], b[1] - 1, b[2], b[3] + 1, b[4] + 1, b[5] + 1});
        }
        public int at(int x, int y, int z) { for (int[] q : boxes) if (x >= q[0] && z >= q[2] && x <= q[3] && z <= q[5] && y >= q[1] && y <= q[4]) return done ? -1 : r.at(x, y, z); return -1; }
        public double over(int node) { return node < 0 || done || gone.isEmpty() ? 0 : (float) r.over(node); }
        public void off(List<Charge> of) {
            List<Charge> l = of.stream().filter(all::contains).toList();
            if (l.isEmpty()) return;
            Object f = r.fuel();
            double kg = 0;
            for (Charge c : l) {
                double w = (int) Math.ceil(5 * Math.cbrt(c.kg)) + 1;
                OneFront.Wave v = OneFront.Wave.tnt(c.kg);
                till = Math.max(gone.isEmpty() ? 0 : till, now + arrives(v, w) + Math.E * v.impulse(w) / v.peak(w));
                r.give(r.at(c.x, c.y, c.z), c.kg * HEAT, c.kg, f);
                gone.add(new double[]{c.x + .5, c.y + .5, c.z + .5, c.kg});
                kg += c.kg;
                off++;
            }
            fuels.add(new Fuel(f, kg, now + BURNS));
            r.from(gone.toArray(new double[0][]));
        }
        public void on(double since, double h) {
            if (done || gone.isEmpty()) return;
            burn(r, fuels, h);
            r.swing(Blown.step(since, 1) * .05);
            r.on(h);
            if (now + h < till) return;
            double most = 0;
            for (int p : places) most = Math.max(most, Math.abs(r.over(p)));
            if (most <= CALM || since + h >= 1) rests();
        }
        private boolean done;
        private int off;
        private void rests() { gone.clear(); fuels.clear(); if (off == all.size()) { done = true; r = null; } else begins(); }
        public List<Charge> of() { return done ? List.of() : all; }
    }

    /** Bare ground is worked together for those nearer to each other than so many of both their sizes: as far as each is asked at all. At 2 a charge between two houses took a tenth more or less of them. */
    static double MEET = Double.parseDouble(System.getProperty("meet", "5"));
    private Bare bare(List<Charge> l, List<Bare> old) {
        List<List<Charge>> g = new ArrayList<>();
        for (Charge c : l) {
            List<Charge> mine = new ArrayList<>(List.of(c));
            for (Iterator<List<Charge>> i = g.iterator(); i.hasNext(); ) { List<Charge> o = i.next(); if (!SUM && o.stream().anyMatch(q -> sq(q.x - c.x, 0, 0) + sq(q.y - c.y, 0, 0) + sq(q.z - c.z, 0, 0) <= Math.pow(MEET * (Math.cbrt(c.kg) + Math.cbrt(q.kg)), 2))) { mine.addAll(o); i.remove(); } }
            g.add(mine);
        }
        List<Bare> b = new ArrayList<>();
        for (List<Charge> q : g) {
            q.sort(Comparator.comparingInt(c -> Arrays.asList(of).indexOf(c)));
            Bare as = old.stream().filter(p -> p.of().equals(q)).findFirst().orElse(null);
            if (as == null) { as = q.size() == 1 && AFTER == Blown.AFTER ? new Kept(q.getFirst()) : new Open(q); again(as, q); }
            b.add(as);
        }
        return b.size() == 1 ? b.getFirst() : new Apart(b);
    }
    /** What was worked apart until another charge came between is worked together from its beginning, in the steps that were taken. */
    private void again(Bare b, List<Charge> l) {
        double is = now;
        if (l.stream().allMatch(c -> c.at - first == is)) return;
        List<Charge> left = new ArrayList<>(l);
        for (double[] q : log) {
            now = q[0];
            List<Charge> here = left.stream().filter(c -> c.at - first <= now).toList();
            if (!here.isEmpty()) { b.off(here); left.removeAll(here); }
            b.on(q[1], q[2]);
        }
        now = is;
    }
    private final class Apart implements Bare {
        private final List<Bare> l;
        private int[][] node = new int[64][];
        private int many;
        Apart(List<Bare> l) { this.l = l; }
        public int at(int x, int y, int z) {
            int[] a = new int[l.size()];
            int k = 0;
            for (int i = 0; i < l.size(); i++) { int q = l.get(i).at(x, y, z); if (q >= 0) { a[k++] = i; a = k == a.length ? Arrays.copyOf(a, 2 * k + 2) : a; a[k++] = q; if (k == a.length) a = Arrays.copyOf(a, 2 * k + 2); } }
            if (k == 0) return -1;
            if (many == node.length) node = Arrays.copyOf(node, 2 * many);
            node[many] = Arrays.copyOf(a, k);
            return many++;
        }
        public double over(int n) { if (n < 0) return 0; double v = 0; int[] a = node[n]; for (int i = 0; i < a.length; i += 2) v += l.get(a[i]).over(a[i + 1]); return v; }
        public void off(List<Charge> c) { for (Bare b : l) b.off(c); }
        public void on(double since, double h) { for (Bare b : l) b.on(since, h); }
        public List<Charge> of() { return l.stream().flatMap(b -> b.of().stream()).toList(); }
        public List<Bare> parts() { return l; }
    }

    private double burn(Sky r, List<Fuel> fuels, double h) {
        double j = 0;
        for (Iterator<Fuel> i = fuels.iterator(); i.hasNext(); ) { Fuel f = i.next(); if (now < f.until) j += r.burn(f.it, f.kg * AFTER * Math.min(h, f.until - now) / BURNS); if (now + h >= f.until) { r.burnt(f.it); i.remove(); } }
        return j;
    }

    /** All charges of the next moment go off. */
    private void off() {
        double at = of[next].at - first;
        if (KEEP && started && air != null) while (now < at - 1e-9) { double h = Math.min(2e-3, at - now); air.on(h); now += h; }
        now = at;
        List<Charge> l = new ArrayList<>();
        while (next < of.length && of[next].at - first == at) l.add(of[next++]);
        if (started && common == null) found();
        int had = fronts.size();
        for (Charge c : l) front(c);
        List<Charge> g = l.stream().filter(this::near).toList();
        if (!g.isEmpty()) {
            joins(g);
            Object f = air.fuel();
            double kg = 0;
            for (Charge c : g) { air.give(air.at(c.x, c.y, c.z), c.kg * HEAT, c.kg, f); given += c.kg * HEAT; kg += c.kg; gone.add(new double[]{c.x + .5, c.y + .5, c.z + .5, c.kg}); }
            fuels.add(new Fuel(f, kg, now + BURNS));
            air.from(gone.toArray(new double[0][]));
            bare.off(g);
            burns = now + BURNS;
        }
        // a charge of which nothing comes here is none
        if (!started || !g.isEmpty() || fronts.size() > had) lastCharge = now;
        started = true;
    }

    /**
     * What a later charge finds: what the push took is gone, and what lost its hold by it and is a quarter of a metre down. A push that is still going on stays one question: the wall is asked by all of it with what held it when last
     * at rest, and the building by all of it when it is over, so a charge that brings nothing changes nothing.
     */
    void found() {
        if (!started) return;
        if (stage < now) {
            Stand then = new Stand(world, s.x, s.y, s.z);
            boolean any = false;
            for (int i = 0; i < n; i++) if (!s.here[i] || out[i]) { then.lose(s.x[i], s.y[i], s.z[i]); any |= s.here[i]; }
            if (any) { then.settle(); falls(then, stage); }
        }
        boolean still = stage > 0 && gone.isEmpty();
        drop();
        boolean[] is = out.clone();
        land = new Cells() {
            @Override public Stuff at(int x, int y, int z) { int i = s.at(x, y, z); return i >= 0 && is[i] ? Stuff.AIR : world.at(x, y, z); }
            @Override public double strain(int x, int y, int z) { return world.strain(x, y, z); }
            @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
            @Override public boolean gone(int x, int y, int z) { int i = s.at(x, y, z); return i >= 0 && is[i] || world.gone(x, y, z); }
        };
        if (still) rested = land;
    }

    /** What falls and is far enough down is out of the air's way. */
    private void drop() {
        int g = 0;
        for (int i = 0; i < n; i++) if (!out[i] && leaves[i] <= now) { out[i] = true; went[g++] = i; }
        opens(g);
    }

    static OneFront front(Cells t, Tops tops, Charge c, int lift, int reach) {
        OneFront.Land w = new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return t.at(x + c.x, y + c.y, z + c.z); }
            public int top(int x, int z) { return -c.y + Math.max(tops.at(x + c.x, z + c.z), lift - 1); }
            public int low() { return lift - 4 - c.y; }
            public int high() { return tops.hi[1] + 1 - c.y; }
        };
        OneFront front = new OneFront(w, 0, 0, 0, OneFront.Wave.tnt(c.kg), reach);
        front.field((x, y, z, r) -> {});
        return front;
    }

    private void front(Charge c) {
        OneFront.Wave wave = OneFront.Wave.tnt(c.kg);
        Cells t = common == null ? land : common.land();
        OneFront front = common != null ? common.front(c) : front(t, tops, c, lift(c), Math.min(60, Math.max(Math.max(Math.max(c.x - lo[0], hi[0] - c.x), Math.max(c.z - lo[1], hi[2] - c.z)), Math.max(c.y + 1, hi[1] + 1 - c.y)) + 2));
        Way way = new Way(wave);
        Front f = new Front();
        f.c = c;
        int m = 0;
        int[] face = new int[6 * n];
        double[][] v = new double[7][6 * n];
        for (int i = 0; i < n; i++) if (!out[i]) for (int k = 0; k < 6; k++) {
            int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2];
            if (s.ground[i] || t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c.x, dy = y - c.y, dz = z - c.z, r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), sh = front.share(x - c.x, y - c.y, z - c.z, false), la = front.share(x - c.x, y - c.y, z - c.z, true), p = wave.peak(r) * sh, im = wave.impulse(r) * la;
            if (p < 100) continue;
            double cos = Math.max(0, -(dx * D[k][0] + dy * D[k][1] + dz * D[k][2]) / r);
            face[m] = 6 * i + k;
            v[0][m] = Math.rint(Break.onFace(p, cos));
            v[1][m] = Math.E * whole(im / p, 1e6);
            v[2][m] = whole(way.to(r), 1e6);
            v[3][m] = sh; v[4][m] = la; v[5][m] = cos; v[6][m] = r;
            f.last = Math.max(f.last, now + v[2][m] + v[1][m]);
            m++;
        }
        if (m == 0) return;
        // in the order it comes to them
        int[] by = java.util.stream.IntStream.range(0, m).boxed().sorted(Comparator.comparingDouble(q -> v[2][q])).mapToInt(q -> q).toArray();
        double[][] w = new double[7][m];
        f.face = new int[m];
        for (int j = 0; j < m; j++) { f.face[j] = face[by[j]]; for (int k = 0; k < 7; k++) w[k][j] = v[k][by[j]]; }
        f.peak = w[0]; f.lasts = w[1]; f.comes = w[2]; f.share = w[3]; f.late = w[4]; f.cos = w[5]; f.r = w[6];
        f.live = new int[m];
        f.owed = new double[m];
        last = Math.max(last, f.last);
        f.in = new int[m];
        fronts.add(f);
    }

    /** What all fronts bring to the faces in this step: {@link #got} while they press, {@link #back} what the suction behind them gives back. */
    private void fronts(double h) {
        for (int l = 0; l < touched; l++) { int o = touch[l]; got[o] = 0; back[o] = 0; on[o] = 0; seenAt[o] = false; }
        touched = 0;
        pressed = 0;
        for (Front f : fronts) {
            double t = now + h / 2 - (f.c.at - first);
            while (f.come < f.face.length && f.comes[f.come] <= t) f.live[f.alive++] = f.come++;
            int left = 0;
            for (int l = 0; l < f.alive; l++) {
                int j = f.live[l], o = f.face[j];
                double u = (t - f.comes[j]) / f.lasts[j];
                if (u >= 12 || node[o] == -2) continue;
                f.live[left++] = j;
                if (!seenAt[o]) { seenAt[o] = true; touch[touched++] = o; }
                if (u < 1) { got[o] += f.peak[j] * (1 - u) * Math.exp(-u); if (on[o]++ == 1) pressed++; f.in[j] = push[o]; }
                else back[o] += f.owed[j] * Math.E * (u - 1) * Math.exp(-u) / f.lasts[j];
            }
            f.alive = left;
        }
        if (of.length > 1) caps(h);
    }
    /** The faces some front has to do with in this step; how many have two that press. */
    private final int[] touch;
    private final boolean[] seenAt;
    private int touched, pressed;

    /** Two ceilings where more than one presses or has pressed: as one charge of all that press now, and of all since nothing pressed, from the best place any of them has. */
    private void caps(double h) {
        for (int l = 0; l < touched; l++) { int o = touch[l]; nowKg[o] = allKg[o] = top[o] = 0; many[o] = 0; }
        for (Front f : fronts) {
            double t = now + h / 2 - (f.c.at - first);
            for (int l = 0; l < f.alive; l++) { int j = f.live[l], o = f.face[j]; if (on[o] == 0 || f.in[j] != push[o]) continue; double u = (t - f.comes[j]) / f.lasts[j]; if (u < 1) nowKg[o] += f.c.kg; allKg[o] += f.c.kg; many[o]++; }
        }
        // the push of all is asked again only when another has come to it
        for (int l = 0; l < touched; l++) { int o = touch[l]; if (many[o] > 1 && (capKg[o] != allKg[o] || capOf[o] != push[o])) { most2[o] = -1; capKg[o] = allKg[o]; capOf[o] = push[o]; } }
        for (Front f : fronts) {
            double t = now + h / 2 - (f.c.at - first);
            for (int l = 0; l < f.alive; l++) {
                int j = f.live[l], o = f.face[j];
                if (on[o] == 0 || many[o] < 2 || f.in[j] != push[o]) continue;
                double u = (t - f.comes[j]) / f.lasts[j];
                if (u < 1 && on[o] > 1) top[o] = Math.max(top[o], Break.onFace(Shock.peak(f.r[j], nowKg[o]) * f.share[j], f.cos[j]));
                if (most2[o] >= 0) continue;
                double p = Shock.peak(f.r[j], allKg[o]) * f.share[j];
                fresh[o] = Math.max(fresh[o], Break.onFace(p, f.cos[j]) * Shock.impulse(f.r[j], allKg[o]) * f.late[j] / p);
            }
        }
        for (int l = 0; l < touched; l++) {
            int o = touch[l];
            if (on[o] == 0) continue;
            raw[o] = got[o];
            if (on[o] > 1) got[o] = Math.min(got[o], top[o]);
            if (many[o] > 1) { if (most2[o] < 0) { most2[o] = fresh[o]; fresh[o] = 0; } got[o] = Math.min(got[o], Math.max(0, most2[o] - brought[o]) / h); }
            brought[o] += got[o] * h;
        }
    }
    private final double[] capKg, fresh;
    private final int[] capOf;
    private final double[] nowKg, allKg, top, most2;
    private final int[] many;

    /** Goes on until nothing presses any more after the last charge. */
    Many work() { on(Double.MAX_VALUE); return this; }

    /** Goes on to that moment, s after the first charge, or until it is over. What goes off at that very moment has not yet. @return whether it is over */
    void cut(int i) { gives[i] = true; gap[i] = .25; }
    boolean on(double until) {
        while (!over) {
            if (!running) {
                if (next == of.length) { over = true; break; }
                if (of[next].at - first >= until) { if (started) now = Math.max(now, until); break; }
                long z = System.nanoTime();
                off();
                TIME[4].add(System.nanoTime() - z);
                running = true;
            }
            double since = now - lastCharge, h = Blown.step(since, fine), to = next < of.length ? of[next].at - first : Double.MAX_VALUE;
            boolean meets = now + h >= to;
            if (meets) h = to - now;
            long a = System.nanoTime();
            fronts(h);
            long b = System.nanoTime(); TIME[2].add(b - a);
            double top = faces(h);
            TIME[3].add(System.nanoTime() - b);
            if (bare != null) {
                long t0 = System.nanoTime();
                bare.on(since, h);
                if (of.length > 1) log.add(new double[]{now, since, h});
                long t1 = System.nanoTime(); TIME[0].add(t1 - t0);
                given += burn(air, fuels, h);
                air.swing(Blown.step(since, 1) * .05);
                air.on(h);
                TIME[1].add(System.nanoTime() - t1);
            }
            now = meets ? to : now + h;
            step++;
            drop();
            if (now >= stop) { over = true; break; }
            if (now - lastCharge >= LONG || now > last && now > burns && top < CALM) {
                long z = System.nanoTime();
                rests();
                TIME[5].add(System.nanoTime() - z);
                running = false;
                if (next == of.length) { over = true; end = now; if (air != null) after += air.energy(); }
            } else if (meets) running = false;
            else if (now >= until) break;
        }
        return over;
    }
    /** For trials: ns in bare ground, air, fronts, faces, setting up. */
    static final java.util.concurrent.atomic.LongAdder[] TIME = java.util.stream.Stream.generate(java.util.concurrent.atomic.LongAdder::new).limit(6).toArray(java.util.concurrent.atomic.LongAdder[]::new);
    private boolean running, over;
    /** Fronts worked once for all the events of a village, through the land as all of them have left it; null where this is all there is. */
    interface Common { OneFront front(Charge c); Cells land(); }
    Common common;
    /** Whether a charge that comes here goes off at that moment. */
    boolean due(double t) { return next < of.length && of[next].at - first == t; }
    double now() { return now; }
    Sky air() { return air; }
    /** What of the listed is out of the way now. */
    boolean out(int i) { return out[i]; }

    /** The push on every face, what gives by it and what has gone. @return the greatest pressure there, Pa */
    private double faces(double h) {
        double top = 0;
        int lost = 0;
        for (int q = 0; q < looks; ) {
            int i = list[q] / 6, sides = 0;
            double flies = 0, hard = 0;
            boolean gave = gives[i];
            int from = q;
            for (int o; q < looks && (o = list[q]) / 6 == i; q++) {
                double g = bare == null ? 0 : Math.rint(air.over(node[o]) - bare.over(open[o])), p = g;
                if (on[o] > 0) p = Math.max(g, got[o]);
                if (on[o] > 0) got[o] = p - g;
                if (back[o] != 0) p = Math.max(LOW, p - back[o]);
                press[o] = p;
                top = Math.max(top, Math.abs(p));
                if (p <= 0) { push[o]++; brought[o] = 0; }
            }
            for (int l = from; l < q; l++) {
                int o = list[l], k = o - 6 * i;
                double p = press[o];
                if (sides2 > 0 && node[o ^ 1] != -2) p -= sides2 == 1 ? Math.max(0, press[o ^ 1]) : press[o ^ 1];
                if (gave) { if (p > hard) { hard = p; sides = 1 << k; } else if (p == hard && p > 0) sides |= 1 << k; continue; }
                if (p <= 0) { had[o] = Math.max(0, had[o] + p * h); continue; }
                had[o] += p * h;
                most[o] = Math.max(most[o], p);
                if (most[o] < 300 || had[o] < asked[o]) continue;
                long a = Break.press(rested, s.x[i], s.y[i], s.z[i], most[o], had[o], k ^ 1);
                if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << k; continue; }
                asked[o] = Break.strain(a) < .4 ? 1.1 * had[o] : 0;
            }
            if (gave) {
                pace[i] += hard / s.stuff[i].mass() * h;
                gap[i] += pace[i] * h;
                if (gap[i] >= .25) { when[i] = now + h; pays(i, sides); out[i] = true; went[lost++] = i; }
            } else if (sides != 0) { gives[i] = true; pace[i] = flies; }
        }
        if (seen != null) seen.accept(h);
        // what a front was over the gas its suction will give back, each front its share
        for (Front f : fronts) {
            double t = now + h / 2 - (f.c.at - first);
            for (int l = 0; l < f.alive; l++) {
                int j = f.live[l], o = f.face[j];
                double u = (t - f.comes[j]) / f.lasts[j];
                if (u >= 1 || node[o] == -2) continue;
                if (on[o] == 1) f.owed[j] += got[o] * h;
                else f.owed[j] += got[o] * h * f.peak[j] * (1 - u) * Math.exp(-u) / raw[o];
            }
        }
        opens(lost);
        return top;
    }

    private void pays(int i, int sides) {
        double speed = pace[i];
        if (air == null || speed <= 0) return;
        double j = .5 * s.stuff[i].mass() * speed * speed / Math.max(1, Integer.bitCount(sides));
        if (sides == 0) { air.pays(-1, j); paid += j; }
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) { double q = Math.min(j, air.can(node[6 * i + k])); air.pays(node[6 * i + k], q); paid += q; }
    }

    private boolean solid(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); if (i < 0) return world.at(x, y, z).solid(); return !out[i] && s.stuff[i].solid() && s.stuff[i].cover() >= .5; }
    private void opens(int g) {
        if (g == 0) return;
        if (air != null) air.opens(s, went, g, this::solid);
        for (int q = 0; q < g; q++) { int i = went[q]; for (int k = 0; k < 6; k++) {
            node[6 * i + k] = -2;
            int b = s.at(s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]);
            if (b >= 0 && !out[b] && !s.ground[b]) node[6 * b + (k ^ 1)] = air == null ? -1 : air.at(s.x[i], s.y[i], s.z[i]);
        } }
        list();
    }
    private void list() { looks = 0; for (int o = 0; o < node.length; o++) if (node[o] != -2) list[looks++] = o; }

    /** Nothing presses any more: what was giving is gone, the building is asked with all it was pushed by, and the air is the open air's again. */
    private void rests() {
        int g = 0;
        for (int i = 0; i < n; i++) if (gives[i] && !out[i]) { out[i] = true; when[i] = now; went[g++] = i; }
        opens(g);
        Stand.Push px = new Stand.Push(n, true, true), pz = new Stand.Push(n, false, true);
        boolean any = false;
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0 && k / 2 != 1) {
            double m = most[6 * i + k], im = had[6 * i + k];
            if (gives[i]) { double b = Bore.bore(rested, s.x[i], s.y[i], s.z[i], m, im, k ^ 1); m *= b; im *= b; }
            Stand.Push to = k < 2 ? px : pz;
            to.force[i] += (k & 1) == 0 ? -Math.round(m) : Math.round(m);
            to.blow[i] += (k & 1) == 0 ? -Math.round(im) : Math.round(im);
        }
        boolean[] by = new boolean[n];
        for (int i = 0; i < n; i++) by[i] = out[i] && !fell[i] && s.here[i];
        s.blow(by, px, pz);
        // what fell in the meantime by the same losses
        boolean more = false;
        for (int i = 0; i < n; i++) if (fell[i] && s.here[i]) { s.here[i] = false; more = true; }
        if (more) s.settle();
        falls(s, stage);
        stage = now;
        Arrays.fill(had, 0); Arrays.fill(most, 0); Arrays.fill(asked, 0); Arrays.fill(press, 0);
        Arrays.fill(brought, 0); Arrays.fill(back, 0); Arrays.fill(on, 0); Arrays.fill(seenAt, false); touched = 0;
        fronts.clear();
        if (air == null) return;
        // the open keeps nothing, and neither does the house: the next charge finds its air cold and still
        bare = null; live.clear(); log.clear();
        if (next < of.length && !KEEP) { after += air.energy(); air = null; box = null; gone.clear(); fuels.clear(); }
    }

    private double lastWent() { double l = 0; for (int i = 0; i < n; i++) if (gives[i] && out[i]) l = Math.max(l, when[i]); return l; }

    /** When what has lost its hold since {@code from} lost it: as {@link Blown}, by looking at the building as it stood at sixteen of the moments between. */
    private void falls(Stand s, double from) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (!s.here[i] && !out[i] && !fell[i]) l.add(i);
        if (l.isEmpty()) return;
        // what a push only overturns goes no earlier than the charge that pushed it
        double end = Math.max(lastWent(), lastCharge);
        for (int i : l) { fell[i] = true; when[i] = end; }
        double[] t = java.util.stream.IntStream.range(0, n).filter(i -> gives[i] && out[i] && when[i] > from).mapToDouble(i -> when[i]).sorted().distinct().toArray();
        Set<Integer> mine = new HashSet<>(l);
        for (int k = Math.min(16, t.length) - 1, m = Math.min(16, t.length); k >= 0; k--) {
            double at = t[(int) ((long) k * (t.length - 1) / Math.max(1, m - 1))];
            Stand then = new Stand(world, s.x, s.y, s.z);
            for (int i = 0; i < n; i++) if ((gives[i] && out[i] && when[i] <= at) || fell[i] && !mine.contains(i)) then.lose(s.x[i], s.y[i], s.z[i]);
            then.settle();
            for (int i : l) if (!then.here[i]) when[i] = Math.min(when[i], at);
        }
        for (int i : l) leaves[i] = when[i] + DROPS;
    }

    /** One block that is gone: where, when (s after the first charge), and whether the push took it or it lost its hold. */
    public static List<Blown.Gone> burst(Cells world, List<int[]> blocks, Collection<Charge> charges) { return sorted(charges).length == 0 || blocks.isEmpty() ? List.of() : new Many(world, Blown.stand(world, once(blocks)), charges, 1).work().answer(); }

    /** A block listed twice is one. */
    static Collection<int[]> once(List<int[]> l) { Map<Long, int[]> m = new LinkedHashMap<>(); for (int[] p : l) m.put((p[0] + (1L << 25)) << 38 | (p[2] + (1L << 25)) << 12 | p[1] + 2048L & 0xFFF, p); return m.values(); }

    List<Blown.Gone> answer() {
        List<Blown.Gone> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (!s.here[i]) l.add(new Blown.Gone(s.x[i], s.y[i], s.z[i], when[i], fell[i]));
        l.sort(Comparator.comparingDouble(Blown.Gone::when));
        return l;
    }
}
