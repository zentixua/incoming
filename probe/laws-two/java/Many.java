package ua.zentix.destruction.law;

import front.OneFront;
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
    /** A block. */
    public record At(int x, int y, int z) {}
    /** One charge: its block, kg, when it goes off, s, and the listed blocks it has cut by touch or flown through: they are gone at that moment, before its front. */
    public record Charge(int x, int y, int z, double kg, double at, List<At> cut) { public Charge(int x, int y, int z, double kg, double at) { this(x, y, z, kg, at, List.of()); } }
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static final double HEAT = Blown.HEAT, CALM = Double.parseDouble(System.getProperty("calm", "" + Blown.CALM)), LOW = Blown.LOW, BURNS = Blown.BURNS, LONG = 4, REST = .2;
    /** From rest a quarter of a metre down: by the same quarter a wall is out of its hole. */
    static final double DROPS = Math.sqrt(2 * .25 / 9.81);
    /** What burns on after the burst, J/kg; the trial against the gas equations has none. */
    static double AFTER = Blown.AFTER;
    /** In a charge's own size, m / kg^(1/3): past that from the building its gas is not worked. */
    final double far;
    /** For the trial: bare ground that another charge joins is worked again from its beginning. */
    static boolean ANEW;
    /** Bare ground of several goes by large cells with the air of the houses. */
    static boolean COARSE = !Boolean.getBoolean("finebare");
    /** For the trial: what is thrown out strikes nothing. */
    static boolean THROWS = !Boolean.getBoolean("throwless");
    /** For the trial: the gas is worked wherever it is near, though every wall holds many times what the fronts bring. */
    static boolean WORKS = Boolean.getBoolean("works");
    /** For the trial: the box is that of all charges from the first on. */
    static boolean BIG;
    /** For the trial: bare ground as the sum of each charge alone. */
    static boolean SUM = Boolean.getBoolean("sum");

    final Read world;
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
    /** The charges whose gas is worked here; null: all that are near. */
    private final Set<Charge> mine;
    /** The world as it was given, for the building's own questions; {@link #world} is without what a charge has dug of the land. */
    private final Cells as;
    private int lowest = Integer.MAX_VALUE;
    /** Which part of all that is asked here a charge's gas has to do with, the least and the most of x, y and z; whoever is not in it: all. */
    Map<Charge, int[]> spans = Map.of();
    private int[] span(Charge c) { int[] b = spans.get(c); int[] all = {lo[0], lowest, lo[1], hi[0], hi[1], hi[2]}; if (b != null) for (int k = 0; k < 6; k++) all[k] = k < 3 ? Math.max(all[k], b[k]) : Math.min(all[k], b[k]); return all; }
    private final double first;
    // the faces
    /** N s and Pa since all was last at rest; once it is over, of the greatest push each face has had. */
    final double[] had, most, pace;
    private final double[] asked, borne, under, struck, hits, gap, back, got, kept, kept2;
    /** What all fronts since the last rest bring to a face, Pa and N s. */
    private final double[] peaks, blows;
    /** Blocks that something has struck since they were last asked. */
    private final boolean[] hit;
    /** How much of its bending each block has used up by pushes that are over. */
    private final double[] hurt;
    /** What a face bears for ever, Pa, 0 if not asked yet; the motion it has now, N s; all it has had for the building's question. */
    private final double[] holds, moves, had2, most2b;
    /** The sides it was pressed out by: what sucks there afterwards holds it back. */
    private final int[] flew;
    final double[] press;
    private final int[] node, list, went;
    final boolean[] gives;
    private int looks;
    // the fronts that are under way
    private final List<Front> fronts = new ArrayList<>();
    /** How many fronts press a face now; of the push since nothing pressed it: what the fronts have brought, kg of those that have pressed. Worked only where more than one has to do with a face. */
    private final int[] on;
    private final double[] brought;
    /** Which push this is, counted from the last time nothing pressed there; and what the fronts would bring now without a ceiling. */
    private final int[] push;
    private final double[] raw;
    private Air air;
    private Bare bare;
    private final List<double[]> gone = new ArrayList<>();
    private final List<Fuel> fuels = new ArrayList<>();
    private record Fuel(Air.Fuel it, double kg, double until) {}
    double given, paid, after, end;
    private long steps;
    /** For trials: blocks of the worked air. */
    int cells;
    int next, step;
    double now, last, burns, lastCharge, stage = -1;
    private boolean started;
    /** For trials: told of every step, with its length, once {@link #press} is known; and when to leave off. */
    java.util.function.DoubleConsumer seen;
    double stop = Double.MAX_VALUE;
    /** The land as it is at the last charge, through which its front goes; and as it was when last at rest, by which every wall is asked, as in the plain case. */
    private Cells land, rested;
    private boolean[] then;
    /** How much of each charge's first blow comes to a face: so much of the open's gas came with it, and is taken off. */
    private final Map<Charge, double[]> parts = new HashMap<>();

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
        /** How far each of them is through its push in this step; its peak had it been of so many kg, and of how many that was. */
        double[] u, as, asKg;
        double last;
    }

    Many(Cells world, Stand s, Collection<Charge> charges, double fine) { this(world, s, charges, fine, Blown.NEAR); }
    Many(Cells world, Stand s, Collection<Charge> charges, double fine, double far) { this(world, s, charges, null, fine, far, Double.NaN); }
    /** {@code mine}: whose gas is worked here, null for all that are near enough; the others send their front. */
    Many(Cells world, Stand s, Collection<Charge> charges, Set<Charge> mine, double fine, double far, double start) {
        int[] q = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int i = 0; i < s.n; i++) { q[0] = Math.min(q[0], s.x[i]); q[1] = Math.min(q[1], s.z[i]); q[2] = Math.max(q[2], s.x[i]); q[3] = Math.max(q[3], s.y[i]); q[4] = Math.max(q[4], s.z[i]); }
        as = world;
        this.world = new Read(world, q[0] - 3, -2, q[1] - 3, q[2] + 3, q[3] + 3, q[4] + 3);
        this.s = s; this.fine = fine; this.far = far; this.mine = mine;
        n = s.n;
        of = sorted(charges);
        first = Double.isNaN(start) ? of[0].at : start;
        out = new boolean[n]; fell = new boolean[n]; gives = new boolean[n]; when = new double[n]; leaves = new double[n];
        Arrays.fill(leaves, Double.MAX_VALUE);
        for (int i = 0; i < n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[1] = Math.min(lo[1], s.z[i]); lowest = Math.min(lowest, s.y[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        int f = 6 * n;
        by = new double[f + 1]; net = new double[f]; got1 = new double[f]; top1 = new double[f]; all1 = new double[f]; high1 = new double[f]; next1 = new double[f]; due1 = new double[f]; place = new int[f]; mate = new int[f]; wall = new int[n + 1]; where = new int[f];
        had = new double[f]; most = new double[f]; asked = new double[f]; borne = new double[f]; under = new double[f]; struck = new double[f]; hits = new double[f]; kept = new double[f]; kept2 = new double[f]; hit = new boolean[n]; plates = new Break.Plate[f]; peaks = new double[f]; blows = new double[f]; hurt = new double[n]; holds = new double[f]; moves = new double[f]; had2 = new double[f]; most2b = new double[f]; flew = new int[n]; then = new boolean[n]; press = new double[f]; back = new double[f]; got = new double[f]; pace = new double[n]; gap = new double[n];
        node = new int[f]; list = new int[f]; went = new int[n]; on = new int[f]; brought = new double[f]; push = new int[f]; raw = new double[f]; nowKg = new double[f]; allKg = new double[f]; top = new double[f]; most2 = new double[f]; many = new int[f]; touch = new int[f]; seenAt = new boolean[f]; capKg = new double[f]; fresh = new double[f]; capOf = new int[f]; Arrays.fill(push, 1);
        land = rested = without(then);
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = s.ground[i] || solid(x, y, z) ? -2 : -1; }
        list();
    }

    /** Those that weigh something, by moment and place. */
    static Charge[] sorted(Collection<Charge> l) {
        List<Charge> q = new ArrayList<>(l), r = new ArrayList<>();
        for (Charge c : q) if (!Double.isFinite(c.kg) || !(Math.abs(c.at) <= 1e9)) throw new IllegalArgumentException("no such charge: " + c);
        // what bursts not may have cut something on its way
        q.removeIf(c -> c.kg <= 0 && c.cut.isEmpty());
        q.sort(Comparator.comparingDouble(Charge::at).thenComparingInt(Charge::y).thenComparingInt(Charge::x).thenComparingInt(Charge::z).thenComparingDouble(Charge::kg));
        for (Charge c : q) { Charge p = r.isEmpty() ? null : r.getLast(); if (p != null && p.at == c.at && p.x == c.x && p.y == c.y && p.z == c.z) { List<At> cut = new ArrayList<>(p.cut); cut.addAll(c.cut); r.set(r.size() - 1, new Charge(c.x, c.y, c.z, p.kg + c.kg, c.at, cut)); } else r.add(c); }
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
    private boolean near(Charge c) { return c.kg > 0 && (mine == null || mine.contains(c)) && Math.sqrt(sq(c.x, lo[0], hi[0]) + sq(c.z, lo[1], hi[2]) + sq(c.y, 0, hi[1])) <= far * Math.cbrt(c.kg); }
    /** How high over a plain a charge has as much land as near ({@link Lie#height}), as the land lay when it went off. */
    private final Map<Charge, Integer> ups = new HashMap<>();
    private int level(Charge c) { return c.y - ups.get(c); }
    int reach(Charge c) { return Math.max(Math.max(Math.max(c.x - lo[0], hi[0] - c.x), Math.max(c.z - lo[1], hi[2] - c.z)), Math.max(c.y + 1 - Math.min(c.y, lowest), hi[1] + 1 - c.y)) + 2; }

    /** Those whose gas is worked since all was last at rest, the box it is worked in, and the steps since: what is still to come has no say in what goes on before it. */
    private final List<Charge> live = new ArrayList<>();
    private int[] box;
    /** A charge in the water has the water open round it. */
    private boolean wet;
    private final List<double[]> log = new ArrayList<>();

    /** The gas of these is to be worked too from now on: the box grows by what they need, with all that goes on in it, and bare ground is that of all. */
    private void joins(List<Charge> g) {
        int[] b;
        tells();
        if (box == null) wet = g.stream().anyMatch(c -> Lie.water(world.at(c.x, c.y, c.z)));
        // who is calm by now is let go, and the box with them
        List<Charge> on = BIG ? List.of(of) : new ArrayList<>(g);
        if (!BIG) for (Charge c : going) if (!calm(c)) on.add(c);
        b = null;
        for (Charge c : on) {
            int[] a = span(c);
            int edge = 3 + (int) Math.ceil(Blown.EDGE * Math.cbrt(c.kg));
            int[] q = {Math.min(a[0], c.x - 1) - edge, floor(Math.min(a[0], c.x - 1) - edge, Math.min(a[2], c.z - 1) - edge, Math.max(a[3], c.x + 1) + edge, Math.max(a[5], c.z + 1) + edge, edge, Math.min(c.y, a[1])), Math.min(a[2], c.z - 1) - edge, Math.max(a[3], c.x + 1) + edge + 1, Math.max(a[4], c.y + 1) + edge + 1, Math.max(a[5], c.z + 1) + edge + 1};
            if (b == null) b = q; else for (int k = 0; k < 6; k++) b[k] = k < 3 ? Math.min(b[k], q[k]) : Math.max(b[k], q[k]);
        }
        from = to = null;
        for (Charge c : on) {
            int[] a = span(c), q = {a[0], Math.min(a[1], c.y), a[2]}, e = {a[3] + 1, a[4] + 1, a[5] + 1};
            if (from == null) { from = q; to = e; } else for (int k = 0; k < 3; k++) { from[k] = Math.min(from[k], q[k]); to[k] = Math.max(to[k], e[k]); }
        }
        // a charge outside its houses counts from when its front has gone over the last of them
        double free = longest();
        hand = 0;
        for (Charge c : g) { int[] a = span(c); hand = Math.max(hand, Blown.hand(Blown.sq(c.x, a[0], a[3]) + Blown.sq(c.z, a[2], a[5]) + Blown.sq(c.y, 0, a[4]) > 0 ? passed.getOrDefault(c, now) - now : 0, free)); }
        if (air != null) air.fine();
        if (air == null || !Arrays.equals(b, box)) {
            Air was = air;
            air = air(this::solid, b);
            if (was != null) air.takes(was);
            box = b;
            cells = (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
        }
        gone.removeIf(q -> on.stream().noneMatch(c -> c.x + .5 == q[0] && c.y + .5 == q[1] && c.z + .5 == q[2]));
        going.retainAll(on); going.addAll(g);
        live.removeIf(c -> !on.contains(c)); live.addAll(g);
        List<Bare> old = bare == null ? List.of() : bare.parts();
        if (bare != null) live.removeIf(c -> !g.contains(c) && old.stream().noneMatch(p -> p.of().contains(c)));
        bare = bare(live, old);
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int o = 6 * i + k, x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; if (node[o] != -2) node[o] = air.at(x, y, z); }
    }
    /** From so long after the last charge on, s, the air goes by large cells, and where the houses in it begin and end. */
    private double hand = Double.MAX_VALUE;
    private int[] from, to;
    /** {@code Blown.longest}: how far the air goes free from wall to wall. */
    private double longest() {
        double most = 1;
        for (int k = 0; k < 3; k++) {
            int p = (k + 1) % 3, q = (k + 2) % 3;
            double runs = 0, blocks = 0;
            int[] c = new int[3];
            for (c[p] = from[p]; c[p] < to[p]; c[p]++) for (c[q] = from[q]; c[q] < to[q]; c[q]++) {
                int a = Integer.MIN_VALUE;
                for (c[k] = from[k] - (k == 1 ? 1 : 0); c[k] < to[k]; c[k]++) if (solid(c[0], c[1], c[2])) { double run = a > Integer.MIN_VALUE ? c[k] - a - 1 : 0; runs += run * run; blocks += run; a = c[k]; }
            }
            if (blocks > 0) most = Math.max(most, runs / blocks);
        }
        return most;
    }
    /** Those whose gas goes on among the walls, and when their fronts have passed. */
    private final List<Charge> going = new ArrayList<>();
    private final Map<Charge, Double> passed = new HashMap<>();
    /** Whether nothing presses any more where the gas of this one is. */
    private boolean calm(Charge c) {
        if (now <= c.at - first + BURNS || now <= passed.getOrDefault(c, 0.)) return false;
        int[] a = span(c);
        for (int i = 0; i < n; i++) if (!out[i] && s.x[i] >= a[0] && s.x[i] <= a[3] && s.z[i] >= a[2] && s.z[i] <= a[5] && s.y[i] >= a[1] && s.y[i] <= a[4]) for (int k = 0; k < 6; k++) if (node[6 * i + k] != -2 && Math.abs(press[6 * i + k]) >= CALM) return false;
        return true;
    }
    /** The lowest the air is worked: as far under house and charge as beside them, or where all is land. */
    private int floor(int x0, int z0, int x1, int z1, int edge, int h) {
        for (int y = h - 1 - edge; y < h; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!solid(x, y, z)) return y - 1;
        return h - 1;
    }
    private Air air(Gas.Land l, int[] b) { Air a = new Air(l, b[0], b[1], b[2], b[3], b[4], b[5]); a.fine = fine; a.sleeps(); return a; }

    /** The gas of the charges on bare ground. */
    private interface Bare {
        /** Pa at a face, as much of it as the fronts brought there; past what was worked it goes on as a ball does, later by the way at the speed of sound and weaker by the distance. */
        double over(int face);
        void off(List<Charge> l);
        /** Takes off what each of these faces has of it. */
        default void takes(int n, int[] faces, double[] from) { for (int q = 0; q < n; q++) from[q] -= over(faces[q]); }
        default void lists(int n, int[] faces) {}
        /** Whose it is, while it presses at all; and what it is made of. */
        List<Charge> of();
        default List<Bare> parts() { return List.of(this); }
        /** In the steps of the building's. */
        default void on(double since, double h) {}
        default void settles(int[] lo, int[] hi) {}
    }

    /** One charge: worked once for a weight and a height and kept ({@link Blown.Bare}), and laid on any land as {@code Blown.Plain} does. */
    private final class Kept implements Bare {
        private final Charge c;
        private final Blown.Bare of;
        private final int[] at = new int[24 * n];
        private final float[] by = new float[24 * n];
        private final double[] fades = new double[6 * n], tardy = new double[6 * n];
        private double[] part;
        private int step = -1;
        private float[] free;
        /** Time since it went off, and when its next kept picture is due: the building's steps are other ones as soon as another charge comes. */
        private double mine, due;
        Kept(Charge c) {
            this.c = c;
            int up = ups.get(c);
            of = Blown.Bare.of(c.kg, up, fine);
            for (int i = 0; i < n; i++) if (!s.ground[i]) for (int k = 0; k < 6; k++) {
                int dy = s.y[i] + D[k][1] - c.y, y = dy + up, o = 6 * i + k;
                int sx = s.x[i] + D[k][0] < c.x ? -1 : 1, sz = s.z[i] + D[k][2] < c.z ? -1 : 1;
                double ax = Math.abs(s.x[i] + D[k][0] - c.x), az = Math.abs(s.z[i] + D[k][2] - c.z);
                if (y < 0) {
                    double flat = ax * ax + az * az, on = Math.sqrt(Math.max(0, flat + dy * dy - up * up));
                    if (flat == 0) ax = on; else { ax *= on / Math.sqrt(flat); az *= on / Math.sqrt(flat); }
                    y = 0;
                }
                int x0 = (int) ax, z0 = (int) az;
                boolean past = false;
                for (int j = 0; j < 4; j++) {
                    double g = ((j & 1) == 0 ? 1 - ax + x0 : ax - x0) * ((j & 2) == 0 ? 1 - az + z0 : az - z0);
                    if (g <= 0) continue;
                    int a = of.at(sx * (x0 + (j & 1)), y, sz * (z0 + (j >> 1)));
                    past |= a < 0;
                    at[4 * o + j] = a; by[4 * o + j] = (float) g;
                }
                if (!past) continue;
                double b = of.within(sx * (int) Math.rint(ax), y - up, sz * (int) Math.rint(az));
                fades[o] = b; tardy[o] = Math.sqrt(ax * ax + (double) (y - up) * (y - up) + az * az) * (1 - b) / Air.SOUND;
                at[4 * o] = of.at(sx * (int) Math.rint(ax * b), (int) Math.rint((y - up) * b) + up, sz * (int) Math.rint(az * b));
            }
        }
        public double over(int o) {
            if (step < 0 || part[o] == 0) return 0;
            if (fades[o] > 0) return part[o] * (fades[o] * of.then(mine - tardy[o], at[4 * o]));
            double v = 0;
            for (int j = 4 * o; j < 4 * o + 4; j++) if (by[j] > 0) v += by[j] * (double) free[at[j]];
            return part[o] * v;
        }
        /** In the order of the list: four places and their weights each, those without any left out. */
        private int[] q4, a4, far;
        private float[] g4;
        private int near4, far4;
        @Override public void lists(int m, int[] faces) {
            if (q4 == null) { q4 = new int[6 * n]; far = new int[6 * n]; a4 = new int[24 * n]; g4 = new float[24 * n]; }
            near4 = far4 = 0;
            if (part == null) return;
            for (int q = 0; q < m; q++) {
                int o = faces[q];
                if (part[o] == 0) continue;
                if (fades[o] > 0) { far[far4++] = q; continue; }
                // a place of no weight is as good as the first
                for (int j = 0; j < 4; j++) { boolean is = by[4 * o + j] > 0; a4[4 * near4 + j] = is ? at[4 * o + j] : at[4 * o + first(o)]; g4[4 * near4 + j] = is ? by[4 * o + j] : 0; }
                q4[near4++] = q;
            }
        }
        private int first(int o) { int j = 0; while (by[4 * o + j] <= 0) j++; return j; }
        @Override public void takes(int m, int[] faces, double[] from) {
            if (step < 0) return;
            for (int l = 0; l < far4; l++) { int o = faces[far[l]]; from[far[l]] -= part[o] * (fades[o] * of.then(mine - tardy[o], at[4 * o])); }
            for (int l = 0; l < near4; l++) { int q = q4[l], j = 4 * l; from[q] -= part[faces[q]] * (g4[j] * (double) free[a4[j]] + g4[j + 1] * (double) free[a4[j + 1]] + g4[j + 2] * (double) free[a4[j + 2]] + g4[j + 3] * (double) free[a4[j + 3]]); }
        }
        /** It presses no more: what is kept of it has come to its end. */
        private boolean done;
        public List<Charge> of() { return done ? List.of() : List.of(c); }
        public void off(List<Charge> l) { if (l.contains(c)) { step = 0; free = of.at(0); part = parts.get(c); mine = 0; due = Blown.step(0, fine); } }
        public void on(double since, double h) { if (step < 0) return; mine += h; while (due <= mine + 1e-9) { step++; due += Blown.step(due, fine); } float[] was = free; free = of.at(step); done |= was == free && step > last; last = step; }
        private int last = -1;
    }

    /** Several: worked beside the building's air, at the same moments, in the same steps and in the same box. Whoever comes to them joins what goes on. */
    private final class Open implements Bare {
        private final List<Charge> all;
        private final int[] lifts, open = new int[6 * n], of, places;
        private final int low;
        private final double[] share = new double[6 * n], sum = new double[6 * n], near = new double[6 * n];
        private final List<double[]> gone = new ArrayList<>();
        private final List<Fuel> fuels = new ArrayList<>();
        private Air r;
        private double till;
        /** {@code old}: what goes on already and is gone on with; null: from nothing. */
        Open(List<Charge> l, Open old) {
            all = l;
            lifts = l.stream().mapToInt(Many.this::level).toArray();
            low = Arrays.stream(lifts).min().orElse(0);
            of = box;
            boolean flat = Arrays.stream(lifts).allMatch(v -> v == low);
            if (old != null && Arrays.equals(old.of, of)) r = old.r;
            else r = air(flat ? (x, y, z) -> y < low : this::ground, of);
            if (old != null) {
                old.r.fine();
                if (r != old.r) r.takes(old.r);
                for (double[] q : old.gone) if (l.stream().anyMatch(c -> c.x + .5 == q[0] && c.y + .5 == q[1] && c.z + .5 == q[2])) gone.add(q);
                fuels.addAll(old.fuels); till = old.till;
                for (Charge c : l) if (old.all.contains(c)) shares(c);
            }
            for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
                int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2], j = nearest(x, z);
                // lower than the plain it lies on it, as far from the charge
                if (y < lifts[j]) {
                    Charge c = all.get(j);
                    double dx = x - c.x, dz = z - c.z, way = Math.sqrt(dx * dx + dz * dz), on = Math.sqrt(Math.max(0, way * way + (double) (y - c.y) * (y - c.y) - (double) (c.y - lifts[j]) * (c.y - lifts[j])));
                    x = c.x + (int) Math.rint(way == 0 ? on : dx * on / way); z = c.z + (int) Math.rint(way == 0 ? 0 : dz * on / way); y = lifts[j];
                }
                open[6 * i + k] = r.at(x, y, z);
            }
            places = Arrays.stream(open).filter(q -> q >= 0).distinct().toArray();
        }
        /** Whether others can join it: on one level ground; else the ground itself is another and all begins again. */
        boolean takes(List<Charge> l) { return r != null && !ANEW && l.stream().allMatch(c -> level(c) == low) && Arrays.stream(lifts).allMatch(v -> v == low); }
        private int nearest(int x, int z) {
            long best = Long.MAX_VALUE; int j = 0;
            for (int i = 0; i < lifts.length; i++) { Charge c = all.get(i); long d = (long) (x - c.x) * (x - c.x) + (long) (z - c.z) * (z - c.z); if (d < best || d == best && lifts[i] < lifts[j]) { best = d; j = i; } }
            return j;
        }
        /** The ground at a place is that of the nearest charge, the lower of two as near. */
        private boolean ground(int x, int y, int z) {
            if (y < low) return true;
            return y < lifts[nearest(x, z)];
        }
        public double over(int o) { return r == null || open[o] < 0 || share[o] == 0 ? 0 : share[o] * (float) r.over(open[o]); }
        public void off(List<Charge> of) {
            List<Charge> l = of.stream().filter(all::contains).toList();
            if (l.isEmpty() || r == null) return;
            Air.Fuel f = r.fuel();
            double kg = 0;
            for (Charge c : l) {
                double w = Math.min(Blown.NEAR * Math.cbrt(c.kg), Math.sqrt(Math.pow(Math.max(Math.abs(c.x - lo[0]), Math.abs(c.x - hi[0])), 2) + Math.pow(Math.max(Math.abs(c.z - lo[1]), Math.abs(c.z - hi[2])), 2) + Math.pow(Math.max(c.y, Math.abs(hi[1] - c.y)), 2)) + 1);
                OneFront.Wave v = OneFront.Wave.tnt(c.kg);
                till = Math.max(till, now + arrives(v, w) + Math.E * v.impulse(w) / v.peak(w));
                r.give(r.at(c.x, c.y, c.z), c.kg * HEAT, c.kg, f);
                gone.add(new double[]{c.x + .5, c.y + .5, c.z + .5, c.kg});
                kg += c.kg;
            }
            fuels.add(new Fuel(f, kg, now + BURNS));
            r.from(gone.toArray(new double[0][]));
            // the share of what each front brought there, by what each has to do with the gas there
            for (Charge c : l) shares(c);
        }
        private void shares(Charge c) {
            double[] p = parts.get(c);
            for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int o = 6 * i + k; double v = c.kg / Math.max(.5, Math.sqrt(sq(s.x[i] + D[k][0] - c.x, 0, 0) + sq(s.y[i] + D[k][1] - c.y, 0, 0) + sq(s.z[i] + D[k][2] - c.z, 0, 0))); sum[o] += v * p[o]; near[o] += v; }
            for (int o = 0; o < share.length; o++) share[o] = sum[o] / near[o];
        }
        public void on(double since, double h) {
            if (r == null || gone.isEmpty()) return;
            burn(r, fuels, h);
            r.tau = Blown.swing(since);
            r.on(h);
            if (now + h < till) return;
            double most = 0;
            for (int p : places) most = Math.max(most, Math.abs(r.over(p)));
            if (most <= CALM || since + h >= 1) r = null;
        }
        @Override public void takes(int m, int[] faces, double[] from) { if (r != null) for (int q = 0; q < m; q++) { int o = faces[q]; if (open[o] >= 0 && share[o] != 0) from[q] -= share[o] * (float) r.over(open[o]); } }
        public void settles(int[] lo, int[] hi) { if (r != null) r.settles(lo, hi); }
        public List<Charge> of() { return r == null ? List.of() : all; }
    }

    /** Bare ground is worked for each alone, which is kept ({@link Blown.Bare}), unless two are nearer to each other than so many of both their sizes: as far as each is asked at all. Then for all of them together. At 2 a charge between two houses took a tenth more or less of them. */
    static double MEET = Double.parseDouble(System.getProperty("meet", "5"));
    private Bare bare(List<Charge> l, List<Bare> old) {
        l = l.stream().sorted(Comparator.comparingInt(c -> Arrays.asList(of).indexOf(c))).toList();
        Open goes = old.stream().filter(p -> p instanceof Open && !p.of().isEmpty()).map(p -> (Open) p).findFirst().orElse(null);
        boolean meet = goes != null || l.size() == 1 && AFTER != Blown.AFTER;
        for (int i = 0; i < l.size() && !meet; i++) for (int j = 0; j < i && !meet; j++) { Charge c = l.get(i), q = l.get(j); meet = sq(q.x - c.x, 0, 0) + sq(q.y - c.y, 0, 0) + sq(q.z - c.z, 0, 0) <= Math.pow(MEET * (Math.cbrt(c.kg) + Math.cbrt(q.kg)), 2); }
        if (meet && !SUM) {
            if (goes != null && goes.takes(l)) return new Open(l, goes);
            Bare b = new Open(l, null);
            again(b, l);
            return b;
        }
        List<Bare> b = new ArrayList<>();
        for (Charge c : l) { Bare as = old.stream().filter(p -> p.of().equals(List.of(c))).findFirst().orElse(null); if (as == null) { as = AFTER == Blown.AFTER ? new Kept(c) : new Open(List.of(c), null); again(as, List.of(c)); } b.add(as); }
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
        Apart(List<Bare> l) { this.l = l; }
        public double over(int o) { double v = 0; for (Bare b : l) v += b.over(o); return v; }
        private final double[] all = new double[6 * n];
        @Override public void lists(int m, int[] faces) { for (Bare b : l) b.lists(m, faces); }
        @Override public void takes(int m, int[] faces, double[] from) { Arrays.fill(all, 0, m, 0); for (Bare b : l) b.takes(m, faces, all); for (int q = 0; q < m; q++) from[q] += all[q]; }
        public void off(List<Charge> c) { for (Bare b : l) b.off(c); }
        public void on(double since, double h) { for (Bare b : l) b.on(since, h); }
        public List<Charge> of() { return l.stream().flatMap(b -> b.of().stream()).toList(); }
        public List<Bare> parts() { return l; }
    }

    private double burn(Air r, List<Fuel> fuels, double h) {
        double j = 0;
        for (Iterator<Fuel> i = fuels.iterator(); i.hasNext(); ) { Fuel f = i.next(); if (now < f.until) j += r.burn(f.kg * AFTER * Math.min(h, f.until - now) / BURNS, f.it); if (now + h >= f.until) { r.burnt(f.it); i.remove(); } }
        return j;
    }

    /** All charges of the next moment go off. */
    private void off() {
        double at = of[next].at - first;
        now = at;
        List<Charge> l = new ArrayList<>();
        while (next < of.length && of[next].at - first == at) l.add(of[next++]);
        if (started && common == null) found();
        cuts(l);
        int had = fronts.size();
        resting = false;
        for (Charge c : l) if (c.kg > 0) front(c);
        List<Charge> g = l.stream().filter(this::near).toList();
        // once worked it is worked for all that come to it
        if (!g.isEmpty() && box == null && !WORKS && shrugs(g)) g = List.of();
        if (!g.isEmpty()) {
            joins(g);
            Air.Fuel f = air.fuel();
            double kg = 0;
            for (Charge c : g) { air.give(air.at(c.x, c.y, c.z), c.kg * HEAT, c.kg, f); given += c.kg * HEAT; kg += c.kg; gone.add(new double[]{c.x + .5, c.y + .5, c.z + .5, c.kg}); }
            fuels.add(new Fuel(f, kg, now + BURNS));
            air.from(gone.toArray(new double[0][]));
            bare.off(g);
            burns = now + BURNS;
        }
        noise = now;
        // a charge of which nothing comes here is none
        if (!started || !g.isEmpty() || fronts.size() > had) {
            // what is a speck beside all that goes on does not begin the clock anew for it
            List<Charge> here = g;
            double is = going.stream().filter(c -> !here.contains(c)).mapToDouble(Charge::kg).sum(), comes = l.stream().mapToDouble(Charge::kg).sum();
            lastCharge = started && is > 0 ? now - (now - lastCharge) * Math.max(0, 1 - comes / (SPECK * is)) : now;
        }
        started = true;
    }

    /**
     * What a later charge finds: what the push took is gone, and what lost its hold by it and is a quarter of a metre down. A push that is still going on stays one question: the wall is asked by all of it with what held it when last
     * at rest, and the building by all of it when it is over, so a charge that brings nothing changes nothing.
     */
    void found() {
        if (!started) return;
        if (stage < now) {
            Stand then = new Stand(as, s.x, s.y, s.z);
            boolean any = false;
            for (int i = 0; i < n; i++) if (!s.here[i] || out[i]) { then.lose(s.x[i], s.y[i], s.z[i]); any |= s.here[i]; }
            if (any) { then.settle(); falls(then, stage); }
        }
        boolean still = resting;
        drop();
        boolean[] is = out.clone();
        land = without(is);
        if (still) { rested = land; then = is; Arrays.fill(plates, null); }
    }
    private Cells without(boolean[] is) {
        return new Cells() {
            @Override public Stuff at(int x, int y, int z) { int i = s.at(x, y, z); return i >= 0 && is[i] ? Stuff.AIR : world.at(x, y, z); }
            @Override public double strain(int x, int y, int z) { int i = s.at(x, y, z); return i < 0 ? world.strain(x, y, z) : Math.max(hurt[i], world.strain(x, y, z)); }
            @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
            @Override public boolean gone(int x, int y, int z) { int i = s.at(x, y, z); return i >= 0 && is[i] || world.gone(x, y, z); }
        };
    }

    /**
     * Whether the gas of these need not be worked ({@link Blown#holds}): every wall holds {@link Blown#SURE} times what all fronts since the last rest bring to it together, and as many times more as the charge that is shut in most is shut in; and none of them
     * is shut in by this building for more than half.
     */
    private boolean shrugs(List<Charge> l) {
        double free = 1;
        for (Charge c : l) { double[] r = room(c); if (r[1] > .5) return false; free = Math.min(free, r[0]); }
        double times = Math.min(1e4, Blown.SURE / free);
        for (int o = 0; o < peaks.length; o++) if (peaks[o] > 0 && !out[o / 6] && Break.breaks(Break.press(rested, s.x[o / 6], s.y[o / 6], s.z[o / 6], times * peaks[o], times * blows[o], o % 6 ^ 1))) return false;
        return true;
    }
    /** {@link Blown#room}. */
    private static final double ROOM = 6;
    private double[] room(Charge c) {
        int far = (int) Math.ceil(ROOM * Math.cbrt(c.kg)), floor = level(c);
        double has = 0, open = 0, own = 0;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int d = -4; d <= 4; d++) {
            if (Math.max(Math.abs(a), Math.max(Math.abs(b), Math.abs(d))) < 4) continue;
            double l = Math.sqrt(a * a + b * b + d * d);
            int free = 0, bare = 0, by = -1;
            for (boolean on = true; bare < far; ) {
                int x = (int) Math.rint((bare + 1) * a / l), y = c.y + (int) Math.rint((bare + 1) * b / l), z = (int) Math.rint((bare + 1) * d / l);
                if (y < floor) break;
                bare++;
                if (on && solid(c.x + x, y, c.z + z)) { on = false; by = s.at(c.x + x, y, c.z + z); }
                if (on) free = bare;
            }
            double of = 1 / (l * l * l);
            has += of * free * free * free;
            open += of * bare * bare * bare;
            if (by >= 0 && !s.ground[by]) own += of * (bare * bare * bare - free * free * free);
        }
        return new double[]{has / open, own / open};
    }

    /** What a charge has gone before its front: the blocks it cut, and the block it is set into, if its gas shut in there breaks it: from then on it stands in the room the block has left. */
    List<At> cut(Collection<Charge> l) {
        Set<At> r = new LinkedHashSet<>();
        for (Charge c : l) {
            for (At q : c.cut) { int i = s.at(q.x, q.y, q.z); if (i >= 0 && !s.ground[i] && !out[i]) r.add(q); }
            int i = s.at(c.x, c.y, c.z);
            double p = c.kg * HEAT * Air.G1;
            if (c.kg <= 0 || i >= 0 && out[i]) continue;
            if (i >= 0 && !s.ground[i] && s.stuff[i].solid() && java.util.stream.IntStream.range(0, 6).anyMatch(k -> Break.breaks(Break.press(land, c.x, c.y, c.z, p, p * BURNS, k)))) r.add(new At(c.x, c.y, c.z));
            // set into soil or rock at its face it throws that open, as it lies there or listed; deep under, its gas stays shut in
            if (c.y >= 0 && (i < 0 || s.ground[i]) && land.at(c.x, c.y, c.z).natural() && Arrays.stream(D).anyMatch(d -> !land.at(c.x + d[0], c.y + d[1], c.z + d[2]).solid())) r.add(new At(c.x, c.y, c.z));
        }
        return List.copyOf(r);
    }
    private void cuts(List<Charge> l) {
        List<At> c = cut(l);
        if (c.isEmpty()) return;
        boolean[] is = then.clone();
        int g = 0;
        for (At q : c) {
            int i = s.at(q.x, q.y, q.z);
            if (i >= 0) { gives[i] = out[i] = is[i] = true; when[i] = now; went[g++] = i; continue; }
            world.empty(q.x, q.y, q.z);
            if (air != null) air.opens(q.x, q.y, q.z);
            beside(q.x, q.y, q.z);
        }
        opens(g);
        land = without(out.clone());
        rested = without(then = is);
        Arrays.fill(plates, null);
    }
    /** What goes at that moment before any front; the same whoever asks. */
    List<At> cut(double t) { int k = next; while (k < of.length && of[k].at - first == t) k++; return cut(List.of(of).subList(next, k)); }

    /** What falls and is far enough down is out of the air's way. */
    private void drop() {
        int g = 0;
        for (int i = 0; i < n; i++) if (!out[i] && leaves[i] <= now) { out[i] = true; went[g++] = i; }
        opens(g);
    }

    private void front(Charge c) {
        OneFront.Wave wave = OneFront.Wave.tnt(c.kg);
        Cells t = common == null ? land : common.land();
        OneFront front = common != null ? common.front(c) : new Lie(t, c, (x, y, z) -> { int i = s.at(x, y, z); return i < 0 ? -1 : s.ground[i] ? 1 : 0; }).front(c.kg, reach(c), hi[1], lowest);
        ups.put(c, new Lie(t, c, null).height());
        double[] part = near(c) ? new double[6 * n] : null;
        if (part != null) parts.put(c, part);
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
            if (part != null) part[6 * i + k] = whole(Math.min(1, im / wave.impulse(r)), 1e3);
            if (p < 100) continue;
            double cos = Blown.cos(dx, dy, dz, k);
            face[m] = 6 * i + k;
            v[0][m] = Math.rint(Break.onFace(p, cos));
            v[1][m] = Math.E * whole(Blown.push(r, c.kg, la, im, cos) / v[0][m], 1e6);
            peaks[6 * i + k] += v[0][m]; blows[6 * i + k] += v[0][m] * v[1][m] / Math.E;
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
        f.live = new int[m]; f.u = new double[m]; f.as = new double[m]; f.asKg = new double[m];
        f.owed = new double[m];
        last = Math.max(last, f.last);
        f.in = new int[m];
        fronts.add(f);
        passed.put(c, f.last);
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
                f.u[left] = u;
                f.live[left++] = j;
                if (!seenAt[o]) { seenAt[o] = true; touch[touched++] = o; }
                if (u < 1) { got[o] += f.peak[j] * Blown.pushed(u); if (on[o]++ == 1) pressed++; f.in[j] = push[o]; }
                else back[o] -= f.owed[j] * Math.E * Blown.pushed(u) / f.lasts[j];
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
            for (int l = 0; l < f.alive; l++) { int j = f.live[l], o = f.face[j]; if (on[o] == 0 || f.in[j] != push[o]) continue; if (f.u[l] < 1) nowKg[o] += f.c.kg; allKg[o] += f.c.kg; many[o]++; }
        }
        // the push of all is asked again only when another has come to it
        for (int l = 0; l < touched; l++) { int o = touch[l]; if (many[o] > 1 && (capKg[o] != allKg[o] || capOf[o] != push[o])) { most2[o] = -1; capKg[o] = allKg[o]; capOf[o] = push[o]; } }
        for (Front f : fronts) {
            for (int l = 0; l < f.alive; l++) {
                int j = f.live[l], o = f.face[j];
                if (on[o] == 0 || many[o] < 2 || f.in[j] != push[o]) continue;
                if (f.u[l] < 1 && on[o] > 1) {
                    if (f.asKg[j] != nowKg[o]) { f.asKg[j] = nowKg[o]; f.as[j] = Break.onFace(Shock.peak(f.r[j], nowKg[o]) * f.share[j], f.cos[j]); }
                    top[o] = Math.max(top[o], f.as[j]);
                }
                if (most2[o] >= 0) continue;
                fresh[o] = Math.max(fresh[o], Blown.push(f.r[j], allKg[o], f.late[j], Shock.impulse(f.r[j], allKg[o]) * f.late[j], f.cos[j]));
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
            lands();
            if (!due.isEmpty()) h = Math.min(h, due.getFirst()[4] - now);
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
                air.tau = Blown.swing(since);
                if (since >= hand / fine) { air.settles(this.from, this.to); if (COARSE) bare.settles(this.from, this.to); }
                air.on(h);
                TIME[1].add(System.nanoTime() - t1);
            }
            now = meets ? to : now + h;
            step++;
            if (top >= CALM || now <= last || now <= burns) noise = now;
            // what is calm stays so: what is still in the air flies on and falls, and the air is no more asked
            if (air != null && now - noise > REST) { tells(); airless(); for (int o = 0; o < node.length; o++) if (node[o] >= 0) node[o] = -1; }
            drop();
            if (now >= stop) { over = true; break; }
            if (now - lastCharge >= LONG && due.isEmpty() || now > last && now > burns && top < CALM && flights.isEmpty() && due.isEmpty() && !going()) {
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
    private boolean running, over, resting;
    /** Fronts worked once for all the events of a village, through the land as all of them have left it; null where this is all there is. */
    interface Common { OneFront front(Charge c); Cells land(); }
    Common common;
    /** Whether a charge that comes here goes off at that moment. */
    boolean due(double t) { return next < of.length && of[next].at - first == t; }
    double now() { return now; }
    /** For trials: steps of the worked air. */
    long steps() { return steps + (air == null ? 0 : air.steps); }
    /** What of the listed is out of the way now. */
    boolean out(int i) { return out[i]; }

    /**
     * In the order of the list, for plain loops, as {@link Blown} has them: what presses on a face, and what is left of that against the face across the wall; what it has had and the most of it, of this push and of all; when it is to be
     * asked again, and how near that is. By the faces they are only when {@link #tells} has said so.
     */
    private final double[] by, net, got1, top1, all1, high1, next1, due1;
    private final int[] place, mate, wall, where;
    private int walls;
    private boolean listed;
    private void lists() {
        listed = true;
        walls = 0;
        for (int q = 0, i = -1; q < looks; q++) {
            int o = list[q];
            if (o / 6 != i) { i = o / 6; wall[walls++] = q; }
            where[o] = q;
            mate[q] = (o % 6 & 1) == 1 && q > 0 && list[q - 1] == o - 1 ? q - 1 : looks;
            if (mate[q] < looks) mate[q - 1] = q;
            got1[q] = had[o]; top1[q] = most[o]; all1[q] = had2[o]; high1[q] = most2b[o]; next1[q] = asked[o]; place[q] = node[o];
        }
        wall[walls] = looks;
        if (bare != null) bare.lists(looks, list);
    }
    /** The faces know again what each has had. */
    private void tells() {
        if (!listed) return;
        listed = false;
        for (int q = 0; q < looks; q++) { int o = list[q]; had[o] = got1[q]; most[o] = top1[q]; had2[o] = all1[q]; most2b[o] = high1[q]; asked[o] = next1[q]; press[o] = by[q]; }
    }
    private static void wholes(int n, int[] place, double[] p) { for (int q = 0; q < n; q++) p[q] = place[q] < 0 ? 0 : Math.rint(p[q]); }
    private static double most(int n, double[] p) { double m = 0; for (int q = 0; q < n; q++) m = Math.max(m, Math.abs(p[q])); return m; }
    private static void adds(int n, double h, double[] net, double[] got, double[] top) { for (int q = 0; q < n; q++) { got[q] = Math.max(0, got[q] + net[q] * h); top[q] = Math.max(top[q], net[q]); } }
    private static void nears(int n, double[] net, double[] got, double[] top, double[] next, double[] due) { for (int q = 0; q < n; q++) due[q] = Math.min(Math.min(top[q] - 300, got[q] - next[q]), net[q]); }

    /** The push on every face, what gives by it and what has gone. @return the greatest pressure there, Pa */
    private double faces(double h) {
        if (!listed) lists();
        if (bare == null) Arrays.fill(by, 0, looks, 0); else { air.over(looks, place, by); bare.takes(looks, list, by); wholes(looks, place, by); }
        for (int l = 0; l < touched; l++) {
            int o = touch[l], q = where[o];
            double g = by[q], p = g;
            if (on[o] > 0) { p = Math.max(g, got[o]); got[o] = p - g; }
            if (back[o] != 0) p = Math.max(LOW, p - back[o]);
            by[q] = p;
        }
        if (of.length > 1) for (int q = 0; q < looks; q++) if (by[q] <= 0) { int o = list[q]; push[o]++; brought[o] = 0; }
        double top = most(looks, by);
        by[looks] = 0;
        // equal pushes on both sides hold each other, and what sucks behind a wall helps what presses before it
        for (int q = 0; q < looks; q++) net[q] = by[q] - by[mate[q]];
        int lost = 0;
        for (int b = 0; b < walls; b++) {
            int from = wall[b], to = wall[b + 1], i = list[from] / 6;
            if (gives[i]) {
                double hard = 0;
                int sides = 0;
                for (int q = from; q < to; q++) { int k = list[q] - 6 * i; if ((flew[i] >> k & 1) == 0) continue; hard = sides == 0 ? net[q] : Math.max(hard, net[q]); sides |= 1 << k; }
                pace[i] = Math.max(0, pace[i] + hard / s.stuff[i].mass() * h);
                gap[i] += pace[i] * h;
                if (gap[i] >= .25) { when[i] = now + h; asks(i, sides); flies(i, sides); out[i] = true; went[lost++] = i; }
                // it has had what it has had
                Arrays.fill(net, from, to, 0);
            }
            if (!hit[i]) continue;
            hit[i] = false;
            for (int q = from; q < to; q++) {
                int o = list[q];
                if (!gives[i] && struck[o] > 0) { got1[q] += struck[o]; all1[q] += struck[o]; high1[q] = Math.max(high1[q], hits[o]); moves[o] += struck[o]; top1[q] = Math.max(top1[q], hits[o]); next1[q] = 0; net[q] = Math.max(net[q], 1e-9); }
                struck[o] = hits[o] = 0;
            }
        }
        adds(looks, h, net, all1, high1);
        // a push counts only while the wall moves under it: what has been stopped by what holds it stands as bent as it is, and the next push that is more than it bears begins anew
        for (int q = 0; q < looks; q++) if (high1[q] >= 300) {
            int o = list[q], i = o / 6;
            if (gives[i]) continue;
            if (holds[o] == 0) holds[o] = holds(i, o - 6 * i);
            if (moves[o] > 0) moves[o] += (net[q] - holds[o]) * h;
            else if (net[q] > holds[o]) {
                if (top1[q] >= 300) hurt[i] = Math.max(hurt[i], Break.strain(plate(o).press(top1[q], got1[q])));
                for (int k = 6 * i; k < 6 * i + 6; k++) if (plates[k] != null) plates[k].bent(rested.strain(s.x[i], s.y[i], s.z[i]));
                got1[q] = top1[q] = next1[q] = borne[o] = under[o] = 0;
                moves[o] = (net[q] - holds[o]) * h;
            }
        }
        adds(looks, h, net, got1, top1);
        nears(looks, net, got1, top1, next1, due1);
        for (int q = 0; q < looks; q++) {
            if (!(due1[q] >= 0) || net[q] <= 0) continue;
            int i = list[q] / 6, sides = 0;
            double flies = 0;
            for (; q < looks && list[q] / 6 == i; q++) {
                int o = list[q];
                if (!(due1[q] >= 0) || net[q] <= 0 || got1[q] <= borne[o] && top1[q] == under[o]) continue;
                borne[o] = got1[q]; under[o] = top1[q];
                Break.Plate p = plate(o);
                if (got1[q] < p.light) { next1[q] = 1.1 * got1[q]; continue; }
                long a = p.press(top1[q], got1[q]);
                if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << o - 6 * i; }
                else next1[q] = Break.strain(a) < .4 ? 1.1 * got1[q] : 0;
            }
            q--;
            if (sides != 0) { gives[i] = true; pace[i] = flies; flew[i] = sides; }
        }
        if (seen != null) for (int q = 0; q < looks; q++) press[list[q]] = by[q];
        if (seen != null) seen.accept(h);
        // what a front was over the gas its suction will give back, each front its share
        for (Front f : fronts) {
            for (int l = 0; l < f.alive; l++) {
                int j = f.live[l], o = f.face[j];
                double u = f.u[l];
                if (u >= 1 || node[o] == -2) continue;
                if (on[o] == 1) f.owed[j] += got[o] * h;
                else f.owed[j] += got[o] * h * f.peak[j] * Blown.pushed(u) / raw[o];
            }
        }
        pays();
        opens(lost);
        strikes(now + h);
        return top;
    }

    /** The plate each face is of, looked up once, for a wall is asked as it was hit: what goes meanwhile is still on its way. */
    private final Break.Plate[] plates;
    private Break.Plate plate(int o) { int i = o / 6; if (plates[o] == null) plates[o] = Break.plate(rested, s.x[i], s.y[i], s.z[i], o - 6 * i ^ 1); return plates[o]; }
    private double[] bent() {
        double[] b = hurt.clone();
        for (int i = 0; i < n; i++) if (!out[i]) for (int k = 0; k < 6; k++) { int o = 6 * i + k; if (node[o] != -2 && most[o] >= 300 && had[o] > 0) b[i] = Math.max(b[i], Break.strain(plate(o).press(most[o], had[o]))); }
        return b;
    }
    /** What a face bears however long it presses, Pa. */
    private double holds(int i, int k) {
        return plate(6 * i + k).bears();
    }

    /** What the blocks that go at this moment ask of the air, by its blocks: each block of air is asked once, for all of them together. So no one of them is first. */
    private final List<double[]> asks = new ArrayList<>();
    private void asks(int i, int sides) {
        double speed = pace[i];
        if (air == null || speed <= 0) return;
        double j = .5 * s.stuff[i].mass() * speed * speed / Math.max(1, Integer.bitCount(sides));
        if (sides == 0) { air.pays(-1, j); paid += j; }
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) asks.add(new double[]{node[6 * i + k], j});
    }
    private void pays() {
        asks.sort(Comparator.<double[]>comparingDouble(p -> p[0]).thenComparingDouble(p -> p[1]));
        for (int k = 0; k < asks.size(); ) {
            int of = (int) asks.get(k)[0];
            double all = 0;
            for (; k < asks.size() && asks.get(k)[0] == of; k++) all += asks.get(k)[1];
            all = Math.min(all, air.can(of));
            air.pays(of, all);
            paid += all;
        }
        asks.clear();
    }

    /** A piece in flight: from where, which way, how quick, N s, Pa, since when. */
    record Flight(int x, int y, int z, int way, double speed, double blow, double peak, double since) {}
    private final List<Flight> flights = new ArrayList<>();
    /** Those that came to what is no part of this. */
    final List<Flight> left = new ArrayList<>();
    /** s in which a thing falls a metre. */
    static final double FALLS = Math.sqrt(2 / 9.81);
    private void flies(int i, int sides) {
        if (!THROWS) return;
        double speed = pace[i], m = s.stuff[i].mass() * speed / Math.max(1, Integer.bitCount(sides)), thick = Math.max(.001, s.stuff[i].thickness());
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) flights.add(new Flight(s.x[i], s.y[i], s.z[i], k ^ 1, speed, m, m * speed / thick, when[i]));
    }
    /** What has been thrown out gives its motion to the first thing in its way, as long as that stands within the metre it falls by then. What breaks by it flies on in its turn. */
    private void strikes(double now) {
        for (Iterator<Flight> l = flights.iterator(); l.hasNext(); ) {
            Flight f = l.next();
            double gone = f.speed * (now - f.since), most = f.speed * FALLS;
            int far = (int) Math.min(gone, most) + 1;
            boolean ends = gone > most;
            for (int d = 1; d <= far; d++) {
                int x = f.x + d * D[f.way][0], y = f.y + d * D[f.way][1], z = f.z + d * D[f.way][2];
                if (!solid(x, y, z)) continue;
                int q = s.at(x, y, z);
                // what stands there is asked elsewhere: it goes to who knows it
                if (q < 0 && common != null) left.add(f);
                if (q >= 0 && !s.ground[q]) { int o = 6 * q + (f.way ^ 1); struck[o] += Math.rint(f.blow); hit[q] = true; hits[o] = Math.max(hits[o], Math.rint(f.peak)); }
                ends = true;
                break;
            }
            if (ends) l.remove();
        }
    }

    private boolean solid(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); if (i < 0) { Stuff q = world.at(x, y, z); return q.solid() || !wet && Lie.water(q) && Lie.wide(world, wet, x, y, z); } return !out[i] && s.stuff[i].solid() && s.stuff[i].cover() >= .5; }
    private void opens(int g) {
        if (g == 0) return;
        if (air != null) for (int q = 0; q < g; q++) air.opens(s.x[went[q]], s.y[went[q]], s.z[went[q]]);
        for (int q = 0; q < g; q++) { int i = went[q]; for (int k = 0; k < 6; k++) {
            node[6 * i + k] = -2;
        } beside(s.x[i], s.y[i], s.z[i]); }
        list();
    }
    /** Who looked at a block that has gone looks into the open. */
    private void beside(int x, int y, int z) { tells(); for (int k = 0; k < 6; k++) { int b = s.at(x + D[k][0], y + D[k][1], z + D[k][2]); if (b >= 0 && !out[b] && !s.ground[b]) { node[6 * b + (k ^ 1)] = air == null ? -1 : air.at(x, y, z); } } }
    private void list() { tells(); looks = 0; for (int o = 0; o < node.length; o++) if (node[o] != -2) list[looks++] = o; }

    /** Nothing presses any more: what was giving is gone, the building is asked with all it was pushed by, and the air is the open air's again. */
    /**
     * What flew out of another building strikes this one when its own push is over: blocks, the side, N s, Pa, s after the first charge. A push counts only while a wall moves under it, so what comes later is one of its own.
     */
    void struck(List<double[]> by) {
        reset(bent);
        over = false; running = true; thrown = true; resting = false;
        due.clear();
        for (double[] b : by) { int i = (int) b[0]; if (!out[i] && !fell[i] && s.here[i]) due.add(b); }
        due.sort(Comparator.<double[]>comparingDouble(b -> b[4]).thenComparingDouble(b -> b[0]).thenComparingDouble(b -> b[1]).thenComparingDouble(b -> b[2]));
        // the building stands as it was left
        boolean[] is = new boolean[n];
        for (int i = 0; i < n; i++) if (out[i] || !s.here[i]) { is[i] = true; if (!out[i]) { out[i] = true; went[0] = i; opens(1); } }
        land = rested = without(then = is);
        if (!due.isEmpty()) now = Math.max(now, due.getFirst()[4]);
        lastCharge = last = burns = now;
    }
    private boolean thrown;
    /** Pieces still on their way here, by the moment they come. */
    private final List<double[]> due = new ArrayList<>();
    private void lands() {
        while (!due.isEmpty() && due.getFirst()[4] <= now + 1e-9) {
            double[] b = due.removeFirst();
            int i = (int) b[0], o = 6 * i + (int) b[1];
            if (out[i]) continue;
            struck[o] += Math.rint(b[2]); hits[o] = Math.max(hits[o], Math.rint(b[3])); hit[i] = true;
        }
    }
    private double[] bent;
    /** Whether something is on its way out of its place still. */
    private boolean going() { if (!thrown) return false; for (int i = 0; i < n; i++) if (gives[i] && !out[i] && pace[i] > .5) return true; return false; }
    private void reset(double[] bent) {
        System.arraycopy(bent, 0, hurt, 0, n);
        listed = false;
        Arrays.fill(plates, null);
        Arrays.fill(peaks, 0); Arrays.fill(blows, 0);
        Arrays.fill(holds, 0); Arrays.fill(moves, 0); Arrays.fill(had2, 0); Arrays.fill(most2b, 0);
        Arrays.fill(had, 0); Arrays.fill(most, 0); Arrays.fill(asked, 0); Arrays.fill(borne, 0); Arrays.fill(under, 0); Arrays.fill(struck, 0); Arrays.fill(hits, 0); Arrays.fill(hit, false); flights.clear(); Arrays.fill(press, 0);
        Arrays.fill(brought, 0); Arrays.fill(back, 0); Arrays.fill(on, 0); Arrays.fill(seenAt, false); touched = 0;
        fronts.clear();
    }
    private void rests() {
        int g = 0;
        for (int i = 0; i < n; i++) if (gives[i] && !out[i]) { out[i] = true; when[i] = now; went[g++] = i; }
        opens(g);
        // how bent each wall is left, for the next charge
        tells();
        bent = next < of.length || common != null ? bent() : null;
        for (int o = 0; o < had.length; o++) if (!gives[o / 6]) { had[o] = had2[o]; most[o] = most2b[o]; }
        Stand.Push px = new Stand.Push(n, true, true), pz = new Stand.Push(n, false, true);
        boolean any = false;
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0 && k / 2 != 1) {
            double m = most[6 * i + k], im = had[6 * i + k];
            if (gives[i]) { double b = Blast.bore(rested, s.x[i], s.y[i], s.z[i], m, im, k ^ 1); m *= b; im *= b; }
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
        resting = true;
        // for whoever wants to know how near a wall was to its end
        for (int o = 0; o < had.length; o++) if (had[o] * most[o] > kept[o] * kept2[o]) { kept[o] = had[o]; kept2[o] = most[o]; }
        if (next == of.length) { System.arraycopy(kept, 0, had, 0, had.length); System.arraycopy(kept2, 0, most, 0, most.length); return; }
        reset(bent);
        if (air == null) return;
        airless();
    }
    /** The open keeps nothing, and neither does the house: the next charge finds its air cold and still. */
    private void airless() {
        bare = null; live.clear(); log.clear(); going.clear();
        after += air.energy(); steps += air.steps; air = null; box = null; gone.clear(); fuels.clear(); hand = Double.MAX_VALUE;
    }
    private double noise;
    /** So small a part of what goes on moves it less than a step does (est.). */
    private static final double SPECK = .01;

    private double lastWent() { double l = 0; for (int i = 0; i < n; i++) if (gives[i] && out[i]) l = Math.max(l, when[i]); return l; }

    /** When what has lost its hold since {@code from} lost it: as {@link Blown}, by looking at the building as it stood at sixteen of the moments between. */
    private void falls(Stand s, double from) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (!s.here[i] && !out[i] && !fell[i]) l.add(i);
        if (l.isEmpty()) return;
        // what a push only overturns goes no earlier than the charge that pushed it
        double end = Math.max(lastWent(), lastCharge);
        for (int i : l) { fell[i] = true; when[i] = end; }
        double[] t = java.util.stream.IntStream.range(0, n).filter(i -> gives[i] && out[i] && when[i] >= from).mapToDouble(i -> when[i]).sorted().distinct().toArray();
        Set<Integer> mine = new HashSet<>(l);
        int m = Math.min(16, t.length);
        // between a moment at which it holds and a later one at which it does not, the one in the middle is asked, and only as long as something fell between the two
        int[] stood = new int[n], gone = new int[n];
        Arrays.fill(stood, -1); Arrays.fill(gone, m);
        for (int step = Integer.highestOneBit(Math.max(1, m)); step > 0; step >>= 1) for (int k = step - 1; k < m; k += 2 * step) {
            int a = k;
            if (l.stream().noneMatch(i -> stood[i] < a && a < gone[i])) continue;
            double at = t[(int) ((long) k * (t.length - 1) / Math.max(1, m - 1))];
            Stand then = new Stand(s);
            for (int i = 0; i < n; i++) if ((gives[i] && out[i] && when[i] <= at) || fell[i] && !mine.contains(i)) then.lose(s.x[i], s.y[i], s.z[i]);
            then.settle();
            for (int i : l) if (then.here[i]) stood[i] = Math.max(stood[i], k); else gone[i] = Math.min(gone[i], k);
        }
        for (int i : l) if (gone[i] < m) when[i] = t[(int) ((long) gone[i] * (t.length - 1) / Math.max(1, m - 1))];
        for (int i : l) leaves[i] = when[i] + DROPS;
    }

    /** One block that is gone: where, when (s after the first charge), and whether the push took it or it lost its hold. */
    public static List<Blown.Gone> burst(Cells world, List<int[]> blocks, Collection<Charge> charges) {
        if (sorted(charges).length == 0 || blocks.isEmpty()) return List.of();
        Stand s = Blown.stand(world, once(blocks));
        for (int i = 0; i < s.n; i++) if (!s.ground[i]) return new Many(world, s, charges, 1).work().answer();
        // nothing but land
        return List.of();
    }

    /** A block listed twice is one. */
    static Collection<int[]> once(List<int[]> l) { Map<Long, int[]> m = new LinkedHashMap<>(); for (int[] p : l) m.put((p[0] + (1L << 25)) << 38 | (p[2] + (1L << 25)) << 12 | p[1] + 2048L & 0xFFF, p); return m.values(); }

    List<Blown.Gone> answer() {
        List<Blown.Gone> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (!s.here[i]) l.add(new Blown.Gone(s.x[i], s.y[i], s.z[i], when[i], fell[i]));
        l.sort(Comparator.comparingDouble(Blown.Gone::when));
        return l;
    }
}
