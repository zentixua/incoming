package ua.zentix.destruction.law;

import ua.zentix.laws.front.OneFront;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Solid;
import ua.zentix.laws.seam.Solvers;
import ua.zentix.laws.seam.Struck;
import ua.zentix.laws.plain.Plain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** The doors to the laws as they are taken from who proves them (src/law, tools/laws_take.sh): front, solid, and both with the gas between them at one building. What the seam asks and the law has not is worked out here; nothing of a law is. */
public final class Doors {
    private Doors() {}
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** The laws where there are some, stand-ins for the rest. */
    public static Solvers with(Facts facts) { return Plain.with(facts).front(new TheFront()).solid(new TheSolid()).struck(new TheStruck()); }

    /** One curve of ours for the law and back: TNT of so many kg. */
    /** J/kg of TNT at the burst. */
    public static final double TNT = 4.6e6;
    /** A substance by its numbers, in the words of {@link Facts.Substance}. What bursts sends the front of as much TNT as has its energy. */
    public static Facts.Substance substance(String name, java.util.Map<String, Double> has) {
        java.util.Map<String, Double> all = java.util.Map.copyOf(has);
        return new Facts.Substance() {
            @Override public String name() { return name; }
            @Override public double get(String what) { return all.getOrDefault(what, Double.NaN); }
            @Override public Front.Curve curve(double kg) { return all.getOrDefault("bursts", 0.) > 0 ? tnt(kg * all.get("bursts") / TNT) : null; }
        };
    }
    public static Front.Curve tnt(double kg) { return new Tnt(OneFront.Wave.tnt(kg), kg); }
    private record Tnt(OneFront.Wave wave, double kg) implements Front.Curve {
        @Override public double peak(double r) { return wave.peak(r); }
        @Override public double push(double r) { return wave.impulse(r); }
    }
    private static OneFront.Wave wave(Front.Curve c) {
        return c instanceof Tnt t ? t.wave : new OneFront.Wave() {
            @Override public double peak(double r) { return c.peak(r); }
            @Override public double impulse(double r) { return c.push(r); }
        };
    }

    public static final class TheFront implements Front {
        @Override public int reach(Curve c) { return OneFront.reach(wave(c), true); }

        @Override public double arrives(Curve c, double r) { double s = 0; for (double a = .05; a < r; a += .1) s += .1 / ua.zentix.base.api.Shock.front(c.peak(a)); return whole(s, 1e6); }

        /** Counted from the charge, so that no number of the answer hangs on where it lies. */
        @Override public Field run(Land land, int x, int y, int z, Curve c) {
            OneFront.Wave wave = wave(c);
            record At(int x, int y, int z, Stuff stuff) {}
            List<At> breaks = new ArrayList<>();
            int reach = reach(c);
            OneFront front = new OneFront(new OneFront.Land() {
                @Override public Stuff at(int a, int b, int d) { return land.at(a + x, b + y, d + z); }
                @Override public int top(int a, int d) { return land.top(a + x, d + z) - y; }
                @Override public int low() { return land.low() - y; }
                @Override public int high() { return land.high() - y; }
            }, 0, 0, 0, wave, reach);
            front.field((a, b, d, s) -> breaks.add(new At(a + x, b + y, d + z, land.at(a + x, b + y, d + z))));
            return new Field() {
                @Override public void breaks(Each each) { for (At a : breaks) each.at(a.x, a.y, a.z, a.stuff); }

                @Override public Brings brings(int a, int b, int d, int face) {
                    int dx = a + D[face][0] - x, dy = b + D[face][1] - y, dz = d + D[face][2] - z;
                    double r = Math.max(.5, Math.sqrt((double) dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(dx, dy, dz, false), i = wave.impulse(r) * front.share(dx, dy, dz, true), share = Math.min(1, i / wave.impulse(r));
                    if (share <= 0) return null;
                    if (p < 100) return new Brings(0, 0, 0, 0, share);
                    double on = Break.onFace(p, Math.max(0, -(dx * D[face][0] + dy * D[face][1] + dz * D[face][2]) / r));
                    return new Brings(Math.rint(on), whole(i * on / p, 1000), Math.E * whole(i / p, 1e6), arrives(c, r), share);
                }
            };
        }
    }

    /** {@link Stand}: a building as it was found, what has gone from it since, what presses on it now; what goes. Nothing is kept. */
    public static final class TheSolid implements Solid {
        @Override public Answer ask(Building b, boolean[] gone, boolean[] taken, List<Press> presses) {
            int n = b.size();
            Stand s = new Stand(b.found(), b.x().clone(), b.y().clone(), b.z().clone());
            for (int i = 0; i < n; i++) if (gone[i]) s.here[i] = false;
            Cells now = (x, y, z) -> { int i = s.at(x, y, z); return i >= 0 && !s.here[i] ? Stuff.AIR : b.is().at(x, y, z); };
            if (b.now() != null) s.becomes(b.now());
            boolean[] broken = new boolean[n];
            double[][] v = new double[3][n];
            Stand.Push px = new Stand.Push(n, true, true), pz = new Stand.Push(n, false, true);
            for (Press p : presses) {
                int i = p.block(), way = p.face() ^ 1;
                if (gone[i]) continue;
                long a = Break.press(now, s.x[i], s.y[i], s.z[i], p.peak(), p.push(), way);
                double bears = 1;
                if (Break.breaks(a)) { broken[i] = true; bears = Bore.bore(now, s.x[i], s.y[i], s.z[i], p.peak(), p.push(), way); for (int k = 0; k < 3; k++) v[k][i] += D[way][k] * Break.speed(a); }
                if (way / 2 == 1) continue;
                Stand.Push to = way < 2 ? px : pz;
                int sign = (way & 1) == 0 ? 1 : -1;
                to.force[i] += sign * Math.round(p.peak() * bears);
                to.blow[i] += sign * Math.round(p.push() * bears);
            }
            boolean any = b.now() != null;
            for (int i = 0; i < n; i++) if (taken[i]) { s.here[i] = false; any = true; }
            if (any) s.settle();
            boolean[] was = s.here.clone();
            for (int i = 0; i < n; i++) broken[i] &= was[i];
            s.blow(broken, px, pz);
            Goes[] goes = new Goes[n];
            for (int i = 0; i < n; i++) goes[i] = s.here[i] || gone[i] || taken[i] ? Goes.STANDS : broken[i] ? Goes.BREAKS : Goes.FALLS;
            for (int k = 0; k < 3; k++) for (int i = 0; i < n; i++) if (goes[i] != Goes.BREAKS) v[k][i] = 0;
            return new Answer(goes, v[0], v[1], v[2]);
        }
    }

    /**
     * {@link Blown} for a burst, {@link Stand} for what else comes, one after the other by their time: each finds the building as all before it have left it in the end. So what comes later never changes what was, as the seam asks; that two
     * which overlap press together is not in the law yet.
     */
    public static final class TheStruck implements Struck {
        private final Solid solid = new TheSolid();
        private static Building becomes(Building b, Becomes w) {
            java.util.Map<Long, Stuff> is = new java.util.HashMap<>();
            for (int i = 0; i < b.size(); i++) is.put(key(b.x()[i], b.y()[i], b.z()[i]), w.now().get(i));
            return new Building(b.found(), b.x(), b.y(), b.z(), (x, y, z) -> { Stuff s = is.get(key(x, y, z)); return s != null ? s : b.found().at(x, y, z); });
        }
        private static final Comparator<Came> ORDER = Comparator.comparingDouble(Came::when).thenComparing(Came::toString);

        @Override public Work begin(Building found, boolean[] before, List<Came> came) {
            List<Came> todo = new ArrayList<>(came);
            todo.sort(ORDER);
            Becomes other = came.stream().filter(c -> c instanceof Becomes).map(c -> (Becomes) c).findFirst().orElse(null);
            todo.removeIf(c -> c instanceof Becomes);
            Building b = other == null ? found : becomes(found, other);
            int n = b.size();
            boolean[] gone = before.clone();
            return new Work() {
                private final List<Gone> went = new ArrayList<>();
                private final List<Out> outs = new ArrayList<>();
                private double last, until;
                private int next;
                /** What it has become is asked for before anything else comes. */
                private boolean fresh = other != null;

                @Override public boolean on(double to) {
                    until = Math.max(until, to);
                    if (fresh) { fresh = false; ask(0, new boolean[n], List.of()); }
                    while (next < todo.size() && todo.get(next).when() < until) {
                        double now = todo.get(next).when();
                        // the law knows no charge under the lowest block of a building: of such a one it gets the front alone
                        if (todo.get(next) instanceof Burst u) { if (u.y() < 0 || u.joules() == 0) front(u); else burst(u); next++; continue; }
                        // all that comes in one moment and is no burst is one question
                        List<Solid.Press> press = new ArrayList<>();
                        boolean[] taken = new boolean[n];
                        for (; next < todo.size() && todo.get(next).when() == now && !(todo.get(next) instanceof Burst); next++) switch (todo.get(next)) {
                            case Hit h -> press.add(new Solid.Press(h.block(), h.face(), h.peak(), h.push()));
                            case Taken t -> taken[t.block()] = !gone[t.block()];
                            case Burst u -> throw new IllegalStateException();
                            case Becomes w -> throw new IllegalStateException();
                        }
                        ask(now, taken, press);
                    }
                    return next == todo.size() && last <= until;
                }

                private void ask(double now, boolean[] taken, List<Solid.Press> press) {
                    Solid.Answer a = solid.ask(b, gone.clone(), taken, press);
                    for (int i = 0; i < n; i++) {
                        if (taken[i]) { gone[i] = true; continue; }
                        if (gone[i] || a.goes()[i] == Solid.Goes.STANDS) continue;
                        gone[i] = true;
                        went.add(new Gone(i, now, a.goes()[i] == Solid.Goes.FALLS, a.vx()[i], a.vy()[i], a.vz()[i]));
                    }
                    last = Math.max(last, now);
                }

                private void front(Burst u) {
                    List<Solid.Press> press = new ArrayList<>();
                    double first = Double.MAX_VALUE;
                    for (int i = 0; i < n; i++) if (!gone[i]) for (int k = 0; k < 6; k++) {
                        if (b.is().at(b.x()[i] + D[k][0], b.y()[i] + D[k][1], b.z()[i] + D[k][2]).solid()) continue;
                        Front.Brings g = u.field().brings(b.x()[i], b.y()[i], b.z()[i], k);
                        if (g == null || g.peak() == 0) continue;
                        press.add(new Solid.Press(i, k, g.peak(), g.push()));
                        first = Math.min(first, g.after());
                    }
                    if (!press.isEmpty()) ask(u.when() + first, new boolean[n], press);
                }

                private void burst(Burst u) {
                    int[] of = IntStream.range(0, n).filter(i -> !gone[i]).toArray();
                    if (of.length == 0) return;
                    int[] x = Arrays.stream(of).map(i -> b.x()[i]).toArray(), y = Arrays.stream(of).map(i -> b.y()[i]).toArray(), z = Arrays.stream(of).map(i -> b.z()[i]).toArray();
                    boolean[] then = gone.clone();
                    java.util.Map<Long, Integer> lost = new java.util.HashMap<>();
                    for (int i = 0; i < n; i++) if (then[i]) lost.put(key(b.x()[i], b.y()[i], b.z()[i]), i);
                    Cells now = lost.isEmpty() ? b.is() : (p, q, r) -> lost.containsKey(key(p, q, r)) ? Stuff.AIR : b.is().at(p, q, r);
                    Blown w = new Blown(now, new Stand(now, x, y, z), new int[]{u.x(), u.y(), u.z()}, u.joules() / Blown.HEAT, 1, false);
                    Outs o = new Outs(now, x, y, z, w, u);
                    for (double t = Outs.LOOKS; !w.on(t); t += Outs.LOOKS) o.look(t);
                    o.all(outs);
                    for (Out q : outs) last = Math.max(last, q.to());
                    List<Blown.Gone> l = w.answer();
                    java.util.Map<Long, Integer> index = new java.util.HashMap<>();
                    for (int k = 0; k < of.length; k++) index.put(key(x[k], y[k], z[k]), k);
                    for (Blown.Gone g : l) {
                        int k = index.get(key(g.x(), g.y(), g.z())), i = of[k];
                        double[] v = g.fell() ? new double[3] : w.speed(k);
                        gone[i] = true;
                        went.add(new Gone(i, u.when() + g.when(), g.fell(), v[0], v[1], v[2]));
                        last = Math.max(last, u.when() + g.when());
                    }
                }

                @Override public List<Gone> gone() { return went.stream().filter(g -> g.when() < until).sorted(Comparator.comparingDouble(Gone::when).thenComparingInt(Gone::block)).toList(); }
                @Override public List<Out> out() { return outs.stream().filter(o -> o.to() <= until).sorted(Comparator.comparingDouble(Out::from)).toList(); }
                @Override public double rests() { return last; }
            };
        }
        private static long key(int x, int y, int z) { return (long) (x + 100_000) << 40 | (long) (y + 100_000) << 20 | z + 100_000; }
    }

    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
}
