import java.util.*;
import ua.zentix.laws.v1.*;
import ua.zentix.laws.v1.Values.*;
import ua.zentix.laws.v1.Handle;

/**
 * A rough core behind the outer contract, to see whether scenes nobody wrote come out of the laws' meeting. NOT the engine: every part is as crude as it can be (holding up is only "hangs together with
 * what stands", pieces fall straight), so that what it shows is the joining. The air is the air trial's. One thread; what threads and lateness do is Clock's to show.
 * No line here names a scene.
 */
final class Core implements Laws {
    /** Facts of a substance: data, anyone may add. kg/m3; Pa a face bears; K it lights at; J/kg it gives; kg of oxygen a kg takes; how fast it burns (solid: kg/s a block; gas: m/s of flame); what it leaves; share of smoke. */
    record Fact(String name, char kind, double density, double bears, double lights, double burns, double air, double speed, String becomes, double soot) {}
    static final Map<String, Fact> FACTS = new TreeMap<>();
    static void fact(String line) {
        String[] f = line.trim().split("\\s+");
        FACTS.put(f[0], new Fact(f[0], f[1].charAt(0), n(f[2]), n(f[3]), n(f[4]), n(f[5]), n(f[6]), n(f[7]), f[8], n(f[9])));
    }
    private static double n(String s) { return s.equals("-") ? Double.POSITIVE_INFINITY : Double.parseDouble(s); }
    static {
        for (String s : """
            rock s 2400 400000 - 0 0 0 - 0
            crate l 300 9000 570 15e6 1.1 .3 char .1
            stone s 2400 40000 - 0 0 0 - 0
            iron s 7800 300000 - 0 0 0 - 0
            planks s 500 12000 570 15e6 1.1 .3 char .1
            char s 200 1000 - 0 0 0 - 0
            glass s 150 5000 - 0 0 0 - 0
            sand s 1600 2000 - 0 0 0 - 0
            tnt b 1600 - 520 4.6e6 0 0 smoke 1
            methane g 0.66 - 860 50e6 4 6 smoke .02
            mist g 4 - 500 44e6 3.4 300 smoke .1
            smoke g 1.2 - - 0 0 0 - 1
            oxygen g 1.3 - - 0 0 0 - 0
            ash d 700 - - 0 0 0 - 0
            """.split("\n")) if (!s.isBlank()) fact(s);
    }
    static final double DT = .05, OXYGEN = .23 * Flow.RHO0, CP = 1000, SKIN = .05;

    final String world;
    final int nx, ny, nz;
    final String[] block;                 // null: air
    final double[] heat, left, lies;      // J over the world's warmth; share of the fuel left; kg that settled on top
    final Map<Integer, Map<UUID, Map<String, Double>>> stuck = new TreeMap<>();   // factors that stick to a block
    final boolean[] unknown;              // land not in memory
    Mesh mesh;
    Flow air;
    double[] alight;                      // share of a node its flame has gone through
    boolean changed = true;               // blocks changed: the air's shape is old
    boolean loose = true;                 // something lost its hold
    long tick;
    final List<Running> running = new ArrayList<>();
    final List<Piece> pieces = new ArrayList<>();
    final List<Body> bodies = new ArrayList<>();
    final List<Guard> guards = new ArrayList<>();
    final Map<String, List<java.util.function.Consumer<News>>> ears = new TreeMap<>();
    final List<News> told = new ArrayList<>();
    final Map<Integer, List<News>> reasons = new TreeMap<>();
    final List<Runnable> intake = new ArrayList<>();
    final List<Object[]> given = new ArrayList<>();
    final boolean[] stands;               // was held when last asked: what hangs in the world as found is no business of ours
    double spentJ, inJ, inKg, outKg, sunKg;           // the account: energy that broke things or was radiated off, all that was given
    Cause last;                           // whose energy moved the air last (the rough core keeps one, the engine shares)

    static final class Running implements Deed {
        final UUID id; Object what; boolean ended; double age; final Core core; double done;
        final Set<Object> on = new HashSet<>();
        final Map<String, Double> moved = new TreeMap<>();
        Running(Core c, Object w) { core = c; what = w; UUID u = cause().id(); id = new UUID(u.getMostSignificantBits() ^ (long) w.toString().hashCode() << 20, u.getLeastSignificantBits() + c.tick * 31 + c.many++); }
        public Cause cause() { return what instanceof G g ? g.by() : ((R) what).by(); }
        public double moved(String w) { return moved.getOrDefault(w, 0.); }
        void move(String w, double v) { moved.merge(w, v, Double::sum); }
        public void change(Gift g) { put(g, G.class); }
        public void change(Rule r) { put(r, R.class); }
        private void put(Object o, Class<?> as) { if (!as.isInstance(what)) throw new IllegalArgumentException("a gift cannot become a rule, nor the other way round"); core.known(o); synchronized (core.intake) { core.intake.add(() -> { if (o instanceof R u) core.rule(this, (R) what, false); what = o; if (o instanceof R u) core.rule(this, u, true); }); } }
        public UUID id() { return id; }
        public void end() { synchronized (core.intake) { core.intake.add(() -> ended = true); } }
    }
    static final class Piece { UUID id = new UUID(0, 0); List<int[]> at = new ArrayList<>(); List<String> of = new ArrayList<>(); List<double[]> state = new ArrayList<>(); double x, y, z, vx, vy, vz, kg; Map<UUID, Map<String, Double>> times = new TreeMap<>(); Cause by; }
    static final class Body { UUID id = UUID.randomUUID(); String name; double x, y, z, vx, vy, vz, kg = 70, area = .6; }
    record Told(String what, Place at, long tick, Cause cause, Map<String, Double> n, Map<String, String> t) implements News {
        public double get(String k) { return n.getOrDefault(k, Double.NaN); }
        public String text(String k) { return t.getOrDefault(k, ""); }
    }

    Core(String world, int nx, int ny, int nz) {
        this.world = world; this.nx = nx; this.ny = ny; this.nz = nz;
        block = new String[nx * ny * nz];
        heat = new double[block.length]; left = new double[block.length]; lies = new double[block.length]; stands = new boolean[block.length];
        Arrays.fill(left, 1);
        unknown = new boolean[block.length];
    }

    int at(int x, int y, int z) { return x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz ? -1 : x + nx * (y + ny * z); }
    int x(int i) { return i % nx; }
    int y(int i) { return i / nx % ny; }
    int z(int i) { return i / nx / ny; }
    boolean solid(int x, int y, int z) { int i = at(x, y, z); return i < 0 ? y < 0 : block[i] != null || unknown[i]; }
    void box(int x0, int y0, int z0, int x1, int y1, int z1, String of) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) { block[at(x, y, z)] = of; left[at(x, y, z)] = 1; }
        changed = true;
    }

    // ---- the contract ----

    private static String order(Object o) { return o instanceof G g ? g.by().mod() + g : o.toString(); }
    int many;
    /** Known words; of these the rough core acts on weight, wind, density and bears alone. */
    static final Set<String> QUANTITIES = Set.of("weight", "wind", "ground", "density", "bears", "air", "pull", "crush", "shear");
    void known(Object o) {
        for (String q : ((C) (o instanceof G h ? h.by() : ((R) o).by())).spared()) if (!q.contains(":") && !Set.of("blocks", "creatures", "fire", "falls").contains(q) && !q.matches("[0-9a-f-]{36}")) throw new IllegalArgumentException("nothing to spare by that name: " + q);
        if (o instanceof G g) for (String q : g.put().keySet()) if (!FACTS.containsKey(q)) throw new IllegalArgumentException("no such substance: " + q);
        if (o instanceof R u) for (Set<String> k : List.of(u.times().keySet(), u.plus().keySet())) for (String q : k) if (!QUANTITIES.contains(q.split("/")[0]) || q.contains("/") && !FACTS.containsKey(q.substring(q.indexOf('/') + 1))) throw new IllegalArgumentException("no such quantity: " + q);
    }
    public Deed give(Gift g, double in) { if (!(in >= 0)) throw new IllegalArgumentException("nothing can be given " + in + " s from now"); return take(g, Math.round(in / DT)); }
    Deed give(Gift g) { return give(g, 0); }
    public Deed hold(Rule r) { return take(r, 0); }
    private Deed take(Object o, long in) { known(o); synchronized (intake) { Running r = new Running(this, o); given.add(new Object[]{r, tick + Math.max(1, in)}); return r; } }
    public List<Deed> deeds(String mod) { synchronized (intake) { List<Deed> l = new ArrayList<>(); for (Running r : running) if (r.cause().mod().equals(mod)) l.add(r); for (Object[] o : given) if (((Running) o[0]).cause().mod().equals(mod)) l.add((Running) o[0]); return l; } }
    public void touched(Place a, Place b, Cause by) { synchronized (intake) { intake.add(() -> { changed = loose = true; for (int x = (int) Math.floor(a.x()); x <= b.x(); x++) for (int y = (int) Math.floor(a.y()); y <= b.y(); y++) for (int z = (int) Math.floor(a.z()); z <= b.z(); z++) touch(x, y, z); last = by; }); } }
    private final Set<Integer> asked = new TreeSet<>();
    private void touch(int x, int y, int z) { for (int[] s : SIDE) { int i = at(x + s[0], y + s[1], z + s[2]); if (i >= 0 && block[i] != null) asked.add(i); } }
    public Handle hear(String w, java.util.function.Consumer<News> e) { ears.computeIfAbsent(w, k -> new ArrayList<>()).add(e); return () -> ears.get(w).remove(e); }
    private final Map<Guard, Set<String>> about = new IdentityHashMap<>();
    public Handle guard(Guard g, String... w) { guards.add(g); about.put(g, Set.of(w)); return () -> guards.remove(g); }
    public List<News> why(Place p) { return reasons.getOrDefault(at((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())), List.of()); }
    public Reading read(Place p) {
        int bx = (int) Math.floor(p.x()), by = (int) Math.floor(p.y()), bz = (int) Math.floor(p.z()), i = at(bx, by, bz);
        boolean known = i >= 0 && !unknown[i];
        int n = known && mesh != null ? mesh.at(bx, by, bz) : -1;
        return new Reading() {
            public boolean known() { return known; }
            public double get(String w) {
                if (!known) return Double.NaN;
                if (w.equals("pressure")) return n < 0 ? block[i] == null ? 0 : Double.NaN : air.p[n] - Flow.P0;
                if (w.equals("warmth")) return block[i] != null ? warm(i) : n < 0 ? Flow.T0 : warmth(n);
                if (w.equals("weight")) return Math.sqrt(Arrays.stream(place("weight", bx + .5, by + .5, bz + .5)).map(v -> v * v).sum());
                if (w.equals("bears")) return block[i] == null ? Double.NaN : of(i, "bears");
                if (w.equals("lies")) return lies[i];
                if (w.startsWith("kg/")) { String s = w.substring(3); return n < 0 ? s.equals("oxygen") ? OXYGEN : 0 : (s.equals("smoke") ? air.smoke : air.gases.getOrDefault(s, new double[air.n]))[n] / mesh.vol[n]; }
                return Double.NaN;
            }
            public double[] way(String w) { return !known ? null : w.equals("wind") ? wind(p.x(), p.y(), p.z()) : place(w, p.x(), p.y(), p.z()); }
            public String text(String w) { return known && w.equals("matter") && block[i] != null ? block[i] : ""; }
        };
    }

    // ---- numbers of a place and of matter ----

    /** The sum of what rules add to a quantity here, over what the world has. */
    double[] place(String q, double x, double y, double z) {
        double[] v = {0, q.equals("weight") ? -9.81 : 0, 0};
        for (Running r : running) if (r.what instanceof R u && !u.stick() && u.plus().containsKey(q) && in(u.at(), u.radius(), x, y, z)) for (int k = 0; k < 3; k++) v[k] += u.plus().get(q)[k];
        for (Running r : running) if (r.what instanceof R u && !u.stick() && u.times().containsKey(q) && in(u.at(), u.radius(), x, y, z)) for (int k = 0; k < 3; k++) v[k] *= u.times().get(q);
        return v;
    }
    static boolean in(Place p, double r, double x, double y, double z) { double a = x - p.x(), b = y - p.y(), c = z - p.z(); return a * a + b * b + c * c <= r * r; }
    double of(int i, String q) {
        Fact f = FACTS.get(block[i]);
        double v = q.equals("density") ? f.density : f.bears * weak(warm(i), f);
        v *= both(stuck.getOrDefault(i, Map.of()), q, block[i]);
        for (Running r : running) if (r.what instanceof R u && !u.stick() && in(u.at(), u.radius(), x(i) + .5, y(i) + .5, z(i) + .5)) v *= u.times().getOrDefault(q, 1.) * u.times().getOrDefault(q + "/" + block[i], 1.);
        return v;
    }
    /** The product of what every deed says of a quantity: nothing is ever divided back. */
    static double sum(Map<UUID, Map<String, Double>> of, String q) { double v = 1; for (Map<String, Double> m : of.values()) v *= m.getOrDefault(q, 1.); return v; }
    /** "bears" of all, times "bears/iron" of iron alone. */
    private static double both(Map<UUID, Map<String, Double>> of, String q, String substance) { return sum(of, q) * sum(of, q + "/" + substance); }
    /** Hot matter is weak, what burns loses with what is gone, deeply cold matter is brittle: one curve for all, est. */
    static double weak(double k, Fact f) { return k > 600 ? Math.max(.1, 1 - (k - 600) / 800) : k < 220 ? .4 : 1; }
    double warm(int i) { return Flow.T0 + heat[i] / (CP * SKIN * FACTS.get(block[i]).density); }
    double warmth(int n) { return air.p[n] * mesh.vol[n] / (Flow.R * air.mass[n]); }
    double[] wind(double x, double y, double z) {
        double[] v = place("wind", x, y, z);
        int n = mesh.at((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        double[] s = new double[3], a = new double[3];
        for (int l = 0; l < mesh.links; l++) {
            int p = mesh.a[l], q = mesh.b[l], k = mesh.axis[l];
            double w = n >= 0 && (p == n || q == n) ? 1 : 0;
            s[k] += w * air.u[l] * mesh.area[l]; a[k] += w * mesh.area[l];
        }
        for (int k = 0; k < 3; k++) if (a[k] > 0) v[k] += s[k] / a[k];
        return v;
    }

    // ---- one step ----

    void step() {
        if (body == null) found();
        tick++;
        List<Running> fresh = new ArrayList<>();
        synchronized (intake) {
            for (Runnable r : intake) r.run();
            intake.clear();
            // what was announced for later waits; what was called off has never been
            given.removeIf(o -> ((Running) o[0]).ended);
            for (Object[] o : given) if ((Long) o[1] <= tick) fresh.add((Running) o[0]);
            given.removeIf(o -> (Long) o[1] <= tick);
        }
        fresh.sort(Comparator.comparing(r -> order(r.what)));
        for (Running r : fresh) { running.add(r); if (r.what instanceof R u) rule(r, u, true); }
        if (mesh == null || changed) shape();
        // the sudden part of all gifts is asked over one world and written after
        TreeMap<Integer, double[]> hit = new TreeMap<>();
        for (Running r : running) if (r.what instanceof G g) amounts(r, g, hit);
        for (var h : hit.entrySet()) lose(h.getKey(), "front", h.getValue()[0], h.getValue()[1], last, h.getValue());
        if (changed) shape();
        flames();
        for (Running q : running) if (q.what instanceof R u && u.plus().containsKey("wind")) for (int l = 0; l < mesh.links; l++) { int n = mesh.a[l] >= 0 ? mesh.a[l] : mesh.b[l]; if (in(u.at(), u.radius() + 4, mesh.cx[n], mesh.cy[n], mesh.cz[n])) air.u[l] += (u.plus().get("wind")[mesh.axis[l]] - air.u[l]) * Math.min(1, DT * 4); }
        air.tick(DT, 1, 50);
        walls();
        solids();
        fall();
        for (Body b : bodies) push(b);
        for (Running r : running) { r.age += DT; if (r.what instanceof R u && (r.ended || r.age >= u.over())) { r.ended = true; rule(r, u, false); } else if (r.what instanceof G g && r.age >= g.over() - 1e-9) r.ended = true; }
        for (Running r : running) if (r.ended) tell("done", r.what instanceof G g ? g.at() : ((R) r.what).at(), r.what instanceof G g ? g.by() : ((R) r.what).by(), Map.of(), Map.of());
        running.removeIf(r -> r.ended);
        List<News> now = new ArrayList<>(told);
        told.clear();
        for (News n : now) for (var e : new ArrayList<>(ears.getOrDefault(n.what(), List.of()))) e.accept(n);
    }

    private void rule(Running r, R u, boolean from) {
        loose = true;
        if (!u.stick()) { ball(u.at(), u.radius(), (i, d) -> asked.add(i)); return; }
        if (from) ball(u.at(), u.radius(), (i, d) -> { if (block[i] != null) r.on.add(i); });
        for (Object o : r.on) {
            int i = o instanceof Integer k ? k : -1;
            if (i >= 0) { if (from) stuck.computeIfAbsent(i, k -> new TreeMap<>()).put(r.id, u.times()); asked.add(i); }
        }
        if (!from) { for (Map<UUID, Map<String, Double>> m : stuck.values()) m.remove(r.id); for (Piece p : pieces) p.times.remove(r.id); for (int i = 0; i < block.length; i++) if (stuck.containsKey(i)) asked.add(i); }
    }

    interface Each { void at(int i, double off); }
    private void ball(Place p, double r, Each e) {
        for (int x = (int) Math.floor(p.x() - r); x <= p.x() + r; x++) for (int y = (int) Math.floor(p.y() - r); y <= p.y() + r; y++) for (int z = (int) Math.floor(p.z() - r); z <= p.z() + r; z++) {
            int i = at(x, y, z);
            boolean mid = x == Math.floor(p.x()) && y == Math.floor(p.y()) && z == Math.floor(p.z());
            if (i >= 0 && (mid || in(p, r, x + .5, y + .5, z + .5))) e.at(i, 0);
        }
    }

    private void shape() {
        Mesh m = Mesh.of(this::solid, 0, 0, 0, nx, ny, nz, Mesh.even(8), true);
        Flow f = air == null ? new Flow(m) : air.on(m);
        double[] a = new double[m.nodes];
        if (air == null) { f.around.put("oxygen", OXYGEN); double[] o = new double[f.n]; for (int i = 0; i < f.n; i++) o[i] = OXYGEN * m.vol[i]; f.gases.put("oxygen", o); }
        else for (int i = 0; i < block.length; i++) { int was = mesh.at(x(i), y(i), z(i)), now = m.at(x(i), y(i), z(i)); if (was >= 0 && now >= 0) a[now] = Math.max(a[now], alight[was]); }
        mesh = m; air = f; alight = a; changed = false;
    }

    private int node(Place p, double r) {
        int n = mesh.at((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
        if (n >= 0) return n;
        int[] best = {-1}; double[] off = {1e9};
        ball(p, Math.max(r, 2.5), (i, d) -> { int k = mesh.at(x(i), y(i), z(i)); double o = Math.pow(x(i) + .5 - p.x(), 2) + Math.pow(y(i) + .5 - p.y(), 2) + Math.pow(z(i) + .5 - p.z(), 2); if (k >= 0 && o < off[0]) { off[0] = o; best[0] = k; } });
        return best[0];
    }

    private void amounts(Running r, G g, TreeMap<Integer, double[]> hit) {
        double share = g.over() == 0 ? 1 : Double.isInfinite(g.over()) ? DT : Math.min(DT, g.over() - r.age) / g.over();
        if (share <= 0) return;
        last = g.by();
        // evenly over the air of the ball by nodes
        TreeMap<Integer, Double> into = new TreeMap<>();
        ball(g.at(), g.radius(), (i, d) -> { int n = mesh.at(x(i), y(i), z(i)); if (n >= 0) into.merge(n, 1., Double::sum); });
        if (into.isEmpty()) { int n = node(g.at(), g.radius()); if (n >= 0) into.put(n, 1.); }
        double all = into.values().stream().mapToDouble(v -> v).sum(), joules = g.heat() * share, sudden = g.over() < .02 ? Math.max(0, joules) : 0;
        List<Integer> matter = new ArrayList<>();
        if (joules != 0) ball(g.at(), g.radius() + .5, (i, d) -> { if (block[i] != null) matter.add(i); });
        double solidly = matter.isEmpty() ? 0 : into.isEmpty() ? joules : .5 * joules;
        joules -= solidly;
        for (int i : matter) { double e = solidly / matter.size(), was = heat[i]; heat[i] = Math.max(-200 * CP * SKIN * FACTS.get(block[i]).density, was + e); inJ += heat[i] - was; r.move("heat", heat[i] - was); }
        for (var p : g.put().entrySet()) {
            Fact f = FACTS.get(p.getKey());
            if (f == null) throw new IllegalArgumentException("no such substance: " + p.getKey());
            double kg = p.getValue() * share;
            if (f.kind == 's' || f.kind == 'd' || f.kind == 'l') { if (kg > 0) { lay(g, p.getKey(), kg); r.move(p.getKey(), kg); } else ball(g.at(), g.radius(), (i, d) -> { double t = Math.min(lies[i], -kg); lies[i] -= t; inKg -= t; r.move(p.getKey(), -t); }); continue; }
            if (f.kind == 'b') { joules += kg * f.burns; if (g.over() < .02) sudden += kg * f.burns; }
            String gas = f.kind == 'b' ? f.becomes : p.getKey();
            for (var n : into.entrySet()) {
                double part = kg * n.getValue() / all;
                int i = n.getKey();
                double[] of = gas.equals("smoke") ? air.smoke : air.gases.computeIfAbsent(gas, k -> new double[air.n]);
                if (part < 0) part = -Math.min(-part, .9 * of[i]);
                of[i] += part; air.mass[i] += part; inKg += part; r.move(p.getKey(), part);
                // it comes as warm as the air there
                if (f.kind != 'b') { double e = part * Flow.R * Flow.T0 / Flow.G1; air.energy[i] += e; inJ += e; }
            }
        }
        for (var n : into.entrySet()) { double e = joules * n.getValue() / all; if (e < 0) e = -Math.min(-e, .5 * air.energy[n.getKey()]); air.energy[n.getKey()] += e; inJ += e; r.move("heat", e); }
        for (int i = 0; i < air.n; i++) air.p[i] = Flow.G1 * air.energy[i] / mesh.vol[i];
        // heat meets matter that lies in the ball, and gas that can burn there: is it warm enough by itself in so small a place?
        if (joules != 0) {
            double j = joules, v = Math.max(1e-6, 4.19 * Math.pow(g.radius(), 3)), hot = Flow.T0 + j / (v * Flow.RHO0 * CP);
            for (int n : into.keySet()) if (hot > lights(n)) alight[n] = Math.max(alight[n], 1e-3);
        }
        if (g.light() != 0) light(g, share);
        if (sudden > 1e5) front(g, sudden, hit);
        double[] v = g.push();
        if (v[0] != 0 || v[1] != 0 || v[2] != 0) {
            // what is joined bears it as a force on its face; what only stands there goes with it
            List<Integer> there = new ArrayList<>();
            if (g.put().isEmpty()) ball(g.at(), g.radius(), (i, d) -> { if (block[i] != null && y(i) > 0) there.add(i); });
            List<Body> hitBodies = new ArrayList<>();
            List<Piece> hitPieces = new ArrayList<>();
            if (g.put().isEmpty()) for (Body b : bodies) if (in(g.at(), g.radius(), b.x, b.y, b.z) && g.by().may(b.id.toString())) hitBodies.add(b);
            for (Piece q : pieces) if (in(g.at(), g.radius() + 1, q.x, q.y, q.z)) hitPieces.add(q);
            // one total, shared by the face: 1 m2 a block, a body's own
            double face = there.size();
            for (Body b : hitBodies) face += b.area;
            for (Piece q : hitPieces) face += Math.pow(q.at.size(), 2 / 3.);
            for (Body b : hitBodies) shove(b, v[0] * share * b.area / face, v[1] * share * b.area / face, v[2] * share * b.area / face, g.by());
            for (Piece q : hitPieces) { double k = share * Math.pow(q.at.size(), 2 / 3.) / face / q.kg; q.vx += v[0] * k; q.vy += v[1] * k; q.vz += v[2] * k; }
            for (int i : there) {
                double f = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]) / face, pa = f * share / DT;
                r.move("push", f * share);
                boolean stands = FACTS.get(block[i]).kind == 'l';
                if (stands ? pa < .5 * 9.81 * of(i, "density") : pa < of(i, "bears")) continue;
                lose(i, "pushed", pa, stands ? .5 * 9.81 * of(i, "density") : of(i, "bears"), g.by(), new double[]{0, 0, v[0], v[1], v[2], f * share});
            }
        }
    }

    /** The share of a fuel in air that takes just all its oxygen; it burns from half of that to two and a half times that (est., by hydrocarbons). */
    static double just(Fact f) { return 1 / (1 + f.air / .23); }
    private double lights(int n) { double k = Double.POSITIVE_INFINITY; for (var e : air.gases.entrySet()) if (e.getValue()[n] / air.mass[n] > .5 * just(FACTS.get(e.getKey()))) k = Math.min(k, FACTS.get(e.getKey()).lights); return k; }

    private void lay(G g, String of, double kg) {
        Fact f = FACTS.get(of);
        List<Integer> top = new ArrayList<>();
        int r = (int) Math.ceil(g.radius());
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (x * x + z * z <= g.radius() * g.radius() + .25) {
            int bx = (int) Math.floor(g.at().x()) + x, bz = (int) Math.floor(g.at().z()) + z;
            for (int y = (int) Math.floor(g.at().y()); y >= 0; y--) { int i = at(bx, y, bz); if (i >= 0 && block[i] != null) { top.add(i); break; } }
        }
        for (int i : top) {
            lies[i] += kg / top.size(); inKg += kg / top.size();
            int up = at(x(i), y(i) + 1, z(i));
            if (lies[i] >= f.density && f.kind == 's' && up >= 0 && block[up] == null && !kept("laid", up, g.by())) { lies[i] -= f.density; block[up] = of; left[up] = 1; heat[up] = 0; changed = true; loose = true; tell("laid", spot(up), g.by(), Map.of(), Map.of("now", of)); }
        }
    }

    /** By sight: what stands in the way takes it. */
    private void light(G g, double share) {
        int rays = 2000;
        for (int k = 0; k < rays; k++) {
            double c = 1 - 2 * (k + .5) / rays, s = Math.sqrt(1 - c * c), a = k * 2.399963;
            double dx = s * Math.cos(a), dz = s * Math.sin(a), x = g.at().x(), y = g.at().y(), z = g.at().z();
            for (int t = 0; t < 200; t++) { x += dx * .5; y += c * .5; z += dz * .5; int i = at((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); if (i < 0) { spentJ += g.light() * share / rays; break; } if (block[i] != null) { heat[i] += g.light() * share / rays; break; } }
        }
        inJ += g.light() * share;
    }

    /** The first instant of a sudden gift, which no grid can carry: a measured curve led round the blocks. It has no energy of its own: that is in the air already. */
    private void front(G g, double joules, TreeMap<Integer, double[]> hit) {
        double kg = joules / 4.6e6;
        double[] best = new double[block.length], w = new double[block.length];
        Arrays.fill(best, 1e9);
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        int s = at((int) Math.floor(g.at().x()), (int) Math.floor(g.at().y()), (int) Math.floor(g.at().z()));
        if (s < 0) return;
        best[s] = .3; w[s] = kg; q.add(new double[]{.3, s});
        while (!q.isEmpty()) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[0] > best[i]) continue;
            double p = Parts.peak(c[0], w[i]);
            if (p < 1500) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                int straight = Math.abs(dx) + Math.abs(dy) + Math.abs(dz), j = at(x(i) + dx, y(i) + dy, z(i) + dz);
                if (straight == 0 || j < 0 || unknown[j]) continue;
                double d = c[0] + Math.sqrt(straight), through = w[i];
                if (block[j] != null) {
                    if (straight > 1) continue;
                    double up = 2 * p * (7 * Flow.P0 + 4 * p) / (7 * Flow.P0 + p), last = 2 * Parts.impulse(c[0], w[i]) / p, bears = of(j, "bears"), need = bears * Math.max(1, .02 / last);
                    if (up < need || g.by() != null && !g.by().may("blocks") || kept("broken", j, g.by())) continue;
                    double[] h = hit.get(j);
                    if (h == null || h[0] < up) hit.put(j, new double[]{up, need, dx, dy, dz, Parts.impulse(c[0], w[i]) * up / p});
                    through *= .5;
                }
                if (d < best[j]) { best[j] = d; w[j] = through; q.add(new double[]{d, j}); }
            }
        }
        for (Body b : bodies) {
            int i = at((int) Math.floor(b.x), (int) Math.floor(b.y), (int) Math.floor(b.z));
            if (i < 0 || best[i] > 1e8 || !g.by().may(b.id.toString())) continue;
            double p = Parts.peak(best[i], w[i]), n = Parts.impulse(best[i], w[i]) * b.area, ax = b.x - g.at().x(), ay = b.y - g.at().y(), az = b.z - g.at().z(), l = Math.max(.1, Math.sqrt(ax * ax + ay * ay + az * az));
            shove(b, n * ax / l, n * ay / l, n * az / l, g.by());
            if (p > 1000) tell("struck", place(b), g.by(), Map.of("pressure", p, "push", n), Map.of("body", b.name));
        }
    }

    /** Gas that can burn, with air, in what the flame has reached; what is warm enough lights by itself. */
    private void flames() {
        double[] ox = air.gases.get("oxygen");
        for (var e : new ArrayList<>(air.gases.entrySet())) {
            Fact f = FACTS.get(e.getKey());
            if (f.burns == 0) continue;
            double[] g = e.getValue();
            double[] next = alight.clone();
            for (int i = 0; i < air.n; i++) {
                double rich = g[i] / air.mass[i];
                if (g[i] < 1e-6) continue;
                if (warmth(i) > f.lights && rich > .3 * just(f)) next[i] = Math.max(next[i], 1e-3);
                if (alight[i] <= 0) continue;
                if (rich > 2.5 * just(f)) continue;
                if (alight[i] < .5 && rich < .5 * just(f)) { next[i] = 0; continue; }
                // the flame goes out from where it lit, by the speed of this fuel
                double size = Math.cbrt(mesh.vol[i]), was = alight[i], now = Math.min(1, Math.pow(Math.cbrt(was) + f.speed * DT / size, 3));
                double kg = Math.min(g[i] * (now - was) / Math.max(1e-9, 1 - was), .95 * ox[i] / f.air);
                if (now >= 1 && was >= 1) kg = Math.min(g[i], .95 * ox[i] / f.air) * .5;
                next[i] = now;
                g[i] -= kg; ox[i] -= kg * f.air; air.smoke[i] += kg * (1 + f.air);
                air.energy[i] += kg * f.burns; inJ += kg * f.burns;
            }
            for (int l = 0; l < mesh.links; l++) { int a = mesh.a[l], b = mesh.b[l]; if (a < 0 || b < 0) continue; if (alight[a] > .3 && next[b] == 0 && g[b] / air.mass[b] > .5 * just(f)) next[b] = 1e-3; if (alight[b] > .3 && next[a] == 0 && g[a] / air.mass[a] > .5 * just(f)) next[a] = 1e-3; }
            alight = next;
        }
        for (int i = 0; i < air.n; i++) air.p[i] = Flow.G1 * air.energy[i] / mesh.vol[i];
    }

    static final int[][] SIDE = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** What presses on the two sides of a block, and what lies on it. */
    private void walls() {
        double most = 0;
        for (int i = 0; i < air.n; i++) most = Math.max(most, Math.abs(air.p[i] - Flow.P0));
        boolean heavy = false;
        for (double l : lies) if (l > 0) { heavy = true; break; }
        if (most < 500 && !heavy) return;
        List<double[]> go = new ArrayList<>();
        for (int i = 0; i < block.length; i++) if (block[i] != null) {
            double worst = 0;
            for (int k = 0; k < 6; k += 2) { double a = side(i, k), b = side(i, k + 1); if (!Double.isNaN(a) && !Double.isNaN(b)) worst = Math.max(worst, Math.abs(a - b)); if (k == 2 && !Double.isNaN(b)) worst = Math.max(worst, lies[i] * 9.81 + (Double.isNaN(a) ? 0 : a - b)); }
            double bears = of(i, "bears");
            if (worst > bears) go.add(new double[]{i, worst, bears});
        }
        for (double[] g : go) lose((int) g[0], "pressed", g[1], g[2], last);
    }
    /** Pressure on a side; NaN: matter stands there or nobody knows. */
    private double side(int i, int k) {
        int x = x(i) + SIDE[k][0], y = y(i) + SIDE[k][1], z = z(i) + SIDE[k][2], j = at(x, y, z);
        if (j < 0) return y < 0 ? Double.NaN : Flow.P0;
        if (unknown[j] || block[j] != null) return Double.NaN;
        int n = mesh.at(x, y, z);
        return n < 0 ? Flow.P0 : air.p[n];
    }

    boolean kept(String what, int i, Cause by) { for (Guard g : guards) if (about.get(g).contains(what) && g.keeps(new Told(what, spot(i), tick, by, Map.of(), Map.of("was", block[i] == null ? "" : block[i])))) return true; return false; }
    Place spot(int i) { return Place.of(world, null, x(i) + .5, y(i) + .5, z(i) + .5); }
    Place place(Body b) { return Place.of(world, null, b.x, b.y, b.z); }
    static final Cause WORLD = Cause.of("world", new UUID(0, 0), null);
    void tell(String w, Place p, Cause c, Map<String, Double> n, Map<String, String> t) { told.add(new Told(w, p, tick, c == null ? WORLD : c, n, t)); }

    private void lose(int i, String how, double bore, double bears, Cause by) { lose(i, how, bore, bears, by, null); }
    private void lose(int i, String how, double bore, double bears, Cause by, double[] hit) {
        if (block[i] == null || by != null && !by.may("blocks") || kept("broken", i, by)) return;
        String was = block[i];
        News n = new Told("broken", spot(i), tick, by, Map.of("bore", bore, "bears", bears), Map.of("was", was, "how", how));
        told.add(n);
        reasons.computeIfAbsent(i, k -> new ArrayList<>()).add(n);
        Piece p = new Piece();
        double f = 1;
        free(p, i, by);
        // thrown the way the pressure falls
        double[] d = hit == null ? new double[3] : new double[]{hit[2], hit[3], hit[4]};
        if (hit == null) for (int k = 0; k < 6; k++) { double q = side(i, k); if (!Double.isNaN(q)) d[k / 2] -= SIDE[k][k / 2] * (q - Flow.P0); }
        double l = Math.abs(d[0]) + Math.abs(d[1]) + Math.abs(d[2]), v = Math.min(100, (hit == null ? bore * .02 : hit[5]) / p.kg);
        if (l > 0) { p.vx = v * d[0] / l; p.vy = v * d[1] / l; p.vz = v * d[2] / l; }
        close(p);
    }
    private void free(Piece p, int i, Cause by) {
        p.by = by;
        p.at.add(new int[]{x(i), y(i), z(i)}); p.of.add(block[i]); p.state.add(new double[]{heat[i], left[i], lies[i]});
        p.kg += of(i, "density") * left[i] + lies[i];
        p.times.putAll(stuck.getOrDefault(i, Map.of()));
        stuck.remove(i);
        block[i] = null; heat[i] = 0; left[i] = 1; lies[i] = 0;
        touch(x(i), y(i), z(i));
        changed = loose = true;
    }
    private void close(Piece p) { for (int[] b : p.at) { p.x += b[0] + .5; p.y += b[1] + .5; p.z += b[2] + .5; } int n = p.at.size(); p.x /= n; p.y /= n; p.z /= n; pieces.add(p); }

    /** Warmth between matter and the air beside it; what is warm enough and has air turns into what it leaves. Then what nothing holds any more comes down. */
    private void solids() {
        double[] ox = air.gases.get("oxygen");
        for (int i = 0; i < block.length; i++) if (block[i] != null) {
            Fact f = FACTS.get(block[i]);
            boolean busy = heat[i] != 0;
            double k = busy || hot ? warm(i) : 0;
            boolean burns = false;
            if (!busy && !hot) continue;
            for (int s = 0; s < 6; s++) {
                int n = mesh.at(x(i) + SIDE[s][0], y(i) + SIDE[s][1], z(i) + SIDE[s][2]), j = at(x(i) + SIDE[s][0], y(i) + SIDE[s][1], z(i) + SIDE[s][2]);
                if (j >= 0 && block[j] != null) { double e = 40 * (warm(i) - warm(j)) * DT; if (e > 0) { heat[i] -= e; heat[j] += e; } continue; }
                if (n < 0) continue;
                double e = Math.clamp(25 * (warmth(n) - k) * DT, -.02 * air.energy[n], .02 * air.energy[n]);
                heat[i] += e; air.energy[n] -= e;
                if (f.burns > 0 && k > f.lights && left[i] > 0 && ox[n] / air.mass[n] > .12 && !burns) {
                    burns = true;
                    double kg = Math.min(Math.min(f.speed * DT, left[i] * f.density), .2 * ox[n] / f.air);
                    left[i] -= kg / f.density; ox[n] -= kg * f.air; air.mass[n] += kg; inKg += 0; air.smoke[n] += kg * (1 + f.air);
                    double j2 = kg * f.burns, stays = Math.min(.25, 1.5 * f.lights / Math.max(1, k) * .25); heat[i] += j2 * stays; air.energy[n] += j2 * (1 - stays); inJ += j2;
                    // a flame touches what is beside and above it
                    for (int[] o : new int[][]{{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}}) { int q = at(x(i) + o[0], y(i) + o[1], z(i) + o[2]); if (q >= 0 && block[q] != null && FACTS.get(block[q]).burns > 0) { double t = .04 * j2; heat[q] += t; heat[i] -= t; } }
                }
            }
            // what is left on it burns away; its own strength goes with it
            if (f.burns > 0 && left[i] < .35 && f.becomes != null && !f.becomes.equals("-")) { String was = block[i]; if (!kept("turned", i, last)) { double t = warm(i); left[i] = left[i] * f.density / FACTS.get(f.becomes).density; block[i] = f.becomes; heat[i] = heat[i] * FACTS.get(f.becomes).density / f.density; tell("turned", spot(i), last, Map.of(), Map.of("was", was, "now", f.becomes)); asked.add(i); loose = true; } }
        }
        hot = false;
        for (int n = 0; n < air.n; n++) if (Math.abs(warmth(n) - Flow.T0) > 40) { hot = true; break; }
        for (int i = 0; i < air.n; i++) air.p[i] = Flow.G1 * air.energy[i] / mesh.vol[i];
        if (loose) hold();
    }
    private boolean hot;

    /** A thing that only stands somewhere is held by what weight presses it to, and holds nothing itself but what stands on it. */
    private boolean sticks(int i, int j, int[] s, double[] w) {
        boolean a = FACTS.get(block[i]).kind == 'l', b = FACTS.get(block[j]).kind == 'l';
        if (!a && !b) return true;
        double down = s[0] * w[0] + s[1] * w[1] + s[2] * w[2];
        return a ? down > 0 : down < 0;
    }

    /** What hung in the air as found, by the body it is of, 0: nothing did; asked once, before anything has happened. */
    private int[] body;
    private List<Integer> joined(int from, boolean[] done, boolean[] ground) {
        List<Integer> all = new ArrayList<>(List.of(from));
        done[from] = true;
        for (int k = 0; k < all.size(); k++) {
            int i = all.get(k);
            double[] w = place("weight", x(i) + .5, y(i) + .5, z(i) + .5);
            if (y(i) == 0) ground[0] = true;
            for (int[] s : SIDE) { int j = at(x(i) + s[0], y(i) + s[1], z(i) + s[2]); if (j < 0) continue; if (unknown[j]) ground[0] = true; else if (block[j] != null && !done[j] && sticks(i, j, s, w)) { done[j] = true; all.add(j); } }
        }
        return all;
    }
    private void found() {
        body = new int[block.length];
        boolean[] done = new boolean[block.length];
        int many = 0;
        for (int i = 0; i < block.length; i++) if (block[i] != null && !done[i]) { boolean[] g = {false}; List<Integer> all = joined(i, done, g); if (!g[0]) { many++; for (int j : all) body[j] = many; was.put(many, all.size()); } }
    }
    /** What hung in the air keeps its hold in every part that has a tenth of it yet, and in any case in the largest (the foundation, section 6). */
    private final Map<Integer, Integer> was = new HashMap<>();
    private boolean hangs(List<Integer> part) {
        int id = body[part.getFirst()];
        if (id == 0) return false;
        if (10 * part.size() >= was.get(id)) return true;
        boolean[] done = new boolean[block.length];
        List<Integer> best = List.of();
        for (int i = 0; i < block.length; i++) if (body[i] == id && block[i] != null && !done[i]) { List<Integer> all = joined(i, done, new boolean[1]); if (all.size() > best.size()) best = all; }
        return best.contains(part.getFirst());
    }

    /** The crudest law of holding: down is where weight pulls here; what is joined to what stands is held. Only what was touched, and what hangs on it, is asked. */
    private void hold() {
        loose = false;
        boolean[] done = new boolean[block.length];
        List<Integer> now = new ArrayList<>(asked);
        asked.clear();
        for (int from : now) {
            if (block[from] != null && y(from) > 0 && of(from, "bears") < 9.81 * of(from, "density") * .05) lose(from, "bears nothing", 9.81 * of(from, "density"), of(from, "bears"), last);
            if (block[from] == null || done[from]) continue;
            ArrayDeque<Integer> q = new ArrayDeque<>(List.of(from));
            List<Integer> all = new ArrayList<>();
            done[from] = true;
            boolean held = false;
            double light = 0;
            while (!q.isEmpty()) {
                int i = q.poll();
                all.add(i);
                double[] w = place("weight", x(i) + .5, y(i) + .5, z(i) + .5);
                if (y(i) == 0 && w[1] <= 0) held = true;
                for (int[] s : SIDE) { int j = at(x(i) + s[0], y(i) + s[1], z(i) + s[2]); if (j < 0) continue; if (unknown[j]) held = true; else if (block[j] != null && !done[j] && sticks(i, j, s, w)) { done[j] = true; q.add(j); } }
            }
            if (held || hangs(all)) continue;
            Piece p = new Piece();
            for (int i : all) if (!kept("broken", i, last)) free(p, i, last);
            if (!p.at.isEmpty()) { close(p); p.id = new UUID(last == null ? 0 : last.id().getLeastSignificantBits(), tick << 20 | many++); for (int k = 0; k < p.at.size(); k++) { int[] b = p.at.get(k); tell("broken", Place.of(world, null, b[0] + .5, b[1] + .5, b[2] + .5), last, Map.of("bore", p.kg * 9.81, "bears", 0.), Map.of("how", "held by nothing", "was", p.of.get(k), "piece", p.id.toString())); } }
        }
        loose = !asked.isEmpty();
    }

    private void fall() {
        for (Piece p : new ArrayList<>(pieces)) {
            double[] w = place("weight", p.x, p.y, p.z), v = wind(p.x, p.y, p.z);
            double area = Math.pow(p.at.size(), 2 / 3.), kg = p.kg;
            double rx = v[0] - p.vx, ry = v[1] - p.vy, rz = v[2] - p.vz, r = Math.sqrt(rx * rx + ry * ry + rz * rz), c = Math.min(.9 / DT, .6 * Flow.RHO0 * area * r / p.kg);
            p.vx += (w[0] + c * rx) * DT; p.vy += (w[1] + c * ry) * DT; p.vz += (w[2] + c * rz) * DT;
            int n = (int) Math.ceil(Math.max(Math.abs(p.vx), Math.max(Math.abs(p.vy), Math.abs(p.vz))) * DT / .4) + 1;
            for (int s = 0; s < n && pieces.contains(p); s++) {
                double mx = p.vx * DT / n, my = p.vy * DT / n, mz = p.vz * DT / n;
                if (meets(p, mx, 0, mz)) { p.vx *= -.2; p.vz *= -.2; mx = mz = 0; }
                if (!meets(p, mx, my, mz)) { p.x += mx; p.y += my; p.z += mz; if (p.y < -20 || p.y > ny + 200 || Math.abs(p.x) > 500 || Math.abs(p.z) > 500) { outKg += p.kg; pieces.remove(p); } continue; }
                blow(p, my);
            }
        }
    }
    private boolean meets(Piece p, double mx, double my, double mz) {
        double[] o = {p.x + mx, p.y + my, p.z + mz};
        double[] m = middle(p);
        for (int[] b : p.at) { int x = (int) Math.round(b[0] + o[0] - m[0]), y = (int) Math.round(b[1] + o[1] - m[1]), z = (int) Math.round(b[2] + o[2] - m[2]); int i = at(x, y, z); if (y < 0 || i >= 0 && (block[i] != null || unknown[i])) return true; }
        return false;
    }
    private double[] middle(Piece p) { double[] m = new double[3]; for (int[] b : p.at) for (int k = 0; k < 3; k++) m[k] += (b[k] + .5) / p.at.size(); return m; }

    /** A falling thing meets what is below: its energy breaks what cannot take it, else it lies down there. */
    private void blow(Piece p, double my) {
        double e = .5 * p.kg * p.vy * p.vy;
        double[] m = middle(p);
        List<Integer> under = new ArrayList<>();
        for (int[] b : p.at) { int i = at((int) Math.round(b[0] + p.x - m[0]), (int) Math.round(b[1] + p.y + my - m[1]), (int) Math.round(b[2] + p.z - m[2])); if (i >= 0 && block[i] != null) under.add(i); }
        boolean broke = false;
        for (int i : under) { double need = of(i, "bears") * .2; if (e / under.size() > need && y(i) > 0 && !kept("broken", i, p.by)) { String was = block[i]; tell("broken", spot(i), p.by, Map.of("bore", e / under.size(), "bears", need), Map.of("was", was, "how", "struck from above")); Piece q = new Piece(); free(q, i, p.by); close(q); q.vy = p.vy * .5; spentJ += need; broke = true; } }
        if (broke) { p.vy *= .6; return; }
        for (int k = 0; k < p.at.size(); k++) {
            int[] b = p.at.get(k);
            int x = (int) Math.round(b[0] + p.x - m[0]), y = Math.max(0, (int) Math.round(b[1] + p.y - m[1])), z = (int) Math.round(b[2] + p.z - m[2]), i = at(x, y, z);
            while (i >= 0 && (block[i] != null || kept("laid", i, p.by))) i = at(x, ++y, z);
            if (i < 0) { outKg += p.kg / p.at.size(); continue; }
            if (!p.times.isEmpty()) stuck.put(i, new TreeMap<>(p.times));
            block[i] = p.of.get(k); heat[i] = p.state.get(k)[0]; left[i] = p.state.get(k)[1]; lies[i] = p.state.get(k)[2];
            asked.add(i);
            tell("laid", spot(i), p.by, Map.of("speed", -p.vy), Map.of("now", p.of.get(k), "piece", p.id.toString()));
        }
        changed = true; loose = true;
        pieces.remove(p);
    }

    private void push(Body b) {
        double[] v = wind(b.x, b.y, b.z);
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        double f = .5 * Flow.RHO0 * 1.1 * b.area * l * DT;
        if (l > 3) shove(b, f * v[0], f * v[1], f * v[2], last);
        double[] w = place("weight", b.x, b.y, b.z);
        b.vx += w[0] * DT; b.vy += w[1] * DT; b.vz += w[2] * DT;
        for (int s = 0; s < 8; s++) {
            double x = b.x + b.vx * DT / 8, y = b.y + b.vy * DT / 8, z = b.z + b.vz * DT / 8;
            if (solid((int) Math.floor(b.x), (int) Math.floor(y), (int) Math.floor(b.z))) { b.vy = 0; b.vx *= .8; b.vz *= .8; } else b.y = y;
            if (solid((int) Math.floor(x), (int) Math.floor(b.y), (int) Math.floor(b.z))) b.vx = 0; else b.x = x;
            if (solid((int) Math.floor(b.x), (int) Math.floor(b.y), (int) Math.floor(z))) b.vz = 0; else b.z = z;
        }
    }
    private void shove(Body b, double x, double y, double z, Cause by) { b.vx += x / b.kg; b.vy += y / b.kg; b.vz += z / b.kg; }

    // ---- the account ----

    /** kg of everything: matter at rest and in flight, lying dust, what burnt into the air. */
    double matter() {
        double s = 0;
        for (int i = 0; i < block.length; i++) if (block[i] != null) s += FACTS.get(block[i]).density * left[i] + lies[i];
        for (Piece p : pieces) s += mass(p);
        return s;
    }
    private double mass(Piece p) { double s = 0; for (int k = 0; k < p.at.size(); k++) s += FACTS.get(p.of.get(k)).density * p.state.get(k)[1] + p.state.get(k)[2]; return s; }
    int count(String of) { int n = 0; for (String b : block) if (of.equals(b)) n++; return n; }
    String picture() { StringBuilder b = new StringBuilder(); for (int i = 0; i < block.length; i++) if (block[i] != null) b.append(i).append(block[i]); return Integer.toHexString(b.toString().hashCode()); }
}
