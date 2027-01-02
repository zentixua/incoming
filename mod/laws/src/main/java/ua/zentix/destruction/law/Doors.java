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
    public static Solvers with(Facts facts) { return Plain.with(facts).heat(new ua.zentix.fire.law.Burning()).front(new TheFront()).solid(new TheSolid()).struck(new TheStruck()); }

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
    /** ms of a thread, some, that a wave from far off costs at a building of so many blocks in a box of that size. */
    public static double waves(int blocks, int wide, int high, int deep) { long c = Wash.cells(wide, high, deep); return c > Wash.MOST_CELLS ? .01 * blocks : .005 * c; }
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

        /** Whoever asks asks for every distance of one charge, one after the other. */
        @Override public double arrives(Curve c, double r) {
            Way w = last;
            if (w == null || !(w.c == c || w.c instanceof Tnt a && c instanceof Tnt b && a.kg == b.kg)) last = w = new Way(c);
            synchronized (w) { return w.arrives(r); }
        }
        private volatile Way last;

        /** The way out from a charge, a tenth of a block after the other: each face of a field asks how long the front takes to it. */
        private static final class Way {
            private final Curve c;
            /** When it has passed so many tenths, and where the next one is asked. */
            private double[] s = new double[256], a = new double[256];
            private int n = 1;
            Way(Curve c) { this.c = c; a[0] = .05; }
            double arrives(double r) {
                while (a[n - 1] < r) {
                    if (n == s.length) { s = Arrays.copyOf(s, 2 * n); a = Arrays.copyOf(a, 2 * n); }
                    s[n] = s[n - 1] + .1 / ua.zentix.base.api.Shock.front(c.peak(a[n - 1]));
                    a[n] = a[n - 1] + .1;
                    n++;
                }
                int k = Arrays.binarySearch(a, 0, n, r);
                return whole(s[k < 0 ? -k - 1 : k], 1e6);
            }
        }

        /** Counted from the charge, so that no number of the answer hangs on where it lies. */
        @Override public Field run(Land land, int x, int y, int z, Curve c) { return run(land, x, y, z, c, reach(c)); }
        /** No farther than so many blocks: for a trial of one house, and for a wave that goes on past all that is asked. */
        static Field run(Land land, int x, int y, int z, Curve c, int reach) {
            OneFront.Wave wave = wave(c);
            record At(int x, int y, int z, Stuff stuff) {}
            List<At> breaks = new ArrayList<>();
            OneFront front = new OneFront(new OneFront.Land() {
                @Override public Stuff at(int a, int b, int d) { return land.at(a + x, b + y, d + z); }
                @Override public int top(int a, int d) { return land.top(a + x, d + z) - y; }
                @Override public int low() { return land.low() - y; }
                @Override public int high() { return land.high() - y; }
            }, 0, 0, 0, wave, reach);
            front.field((a, b, d, s) -> breaks.add(new At(a + x, b + y, d + z, land.at(a + x, b + y, d + z))));
            Way way = new Way(c);
            return new Field() {
                @Override public void breaks(Each each) { for (At a : breaks) each.at(a.x, a.y, a.z, a.stuff); }

                @Override public Brings brings(int a, int b, int d, int face) {
                    int dx = a + D[face][0] - x, dy = b + D[face][1] - y, dz = d + D[face][2] - z;
                    double r = Math.max(.5, Math.sqrt((double) dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(dx, dy, dz, false), i = wave.impulse(r) * front.share(dx, dy, dz, true), share = Math.min(1, i / wave.impulse(r));
                    if (share <= 0) return null;
                    if (p < 100) return new Brings(0, 0, 0, 0, share);
                    double on = Bends.onFace(p, Math.max(0, -(dx * D[face][0] + dy * D[face][1] + dz * D[face][2]) / r));
                    return new Brings(Math.rint(on), whole(i * on / p, 1000), Math.E * whole(i / p, 1e6), way.arrives(r), share);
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
                long a = Bends.press(now, s.x[i], s.y[i], s.z[i], p.peak(), p.push(), way);
                double bears = 1;
                if (Bends.breaks(a)) { broken[i] = true; bears = Bore.bore(now, s.x[i], s.y[i], s.z[i], p.peak(), p.push(), way); for (int k = 0; k < 3; k++) v[k][i] += D[way][k] * Bends.speed(a); }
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
     * {@link Blown} for a burst, with its gas in the air or its wave coming from without ({@link Wash}), {@link Stand} for what else comes, one after the other by their time, and {@link Many} for the bursts of one moment: each moment finds the building as all before it have left it in the end. So what comes later never changes what was, as the seam asks;
     * that two a little apart press together is not in it yet.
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
                /** By block: how far it has bent, and since when. */
                private final double[] bends = new double[n], since = new double[n];
                private double last, until;
                private int next;
                /** What it has become is asked for before anything else comes. */
                private boolean fresh = other != null;

                @Override public boolean on(double to) {
                    until = Math.max(until, to);
                    if (fresh) { fresh = false; ask(0, new boolean[n], List.of()); }
                    while (next < todo.size() && todo.get(next).when() < until) {
                        double now = todo.get(next).when();
                        if (todo.get(next) instanceof Burst) {
                            // those of one moment press together: two in a house take far more than one after the other. Then those of it that send their wave alone
                            List<Burst> gas = new ArrayList<>(), waves = new ArrayList<>();
                            for (; next < todo.size() && todo.get(next).when() == now && todo.get(next) instanceof Burst o; next++) (o.joules() == 0 || far(o) ? waves : gas).add(o);
                            if (gas.size() == 1) burst(gas.getFirst()); else if (!gas.isEmpty()) burst(gas);
                            waves.forEach(this::wave);
                            continue;
                        }
                        if (stirs(todo.get(next))) { stir(todo.get(next++), now); continue; }
                        // all that comes in one moment and is no burst is one question
                        List<Solid.Press> press = new ArrayList<>();
                        boolean[] taken = new boolean[n];
                        for (; next < todo.size() && todo.get(next).when() == now && !(todo.get(next) instanceof Burst) && !stirs(todo.get(next)); next++) switch (todo.get(next)) {
                            case Hit h -> press.add(new Solid.Press(h.block(), h.face(), h.peak(), h.push()));
                            case Taken t -> taken[t.block()] = !gone[t.block()];
                            case Burst u -> throw new IllegalStateException();
                            case Becomes w -> throw new IllegalStateException();
                            case Shake u -> throw new IllegalStateException();
                            case Wind u -> throw new IllegalStateException();
                        }
                        ask(now, taken, press);
                    }
                    // what still blows or shakes finds what the others have left
                    if (next == todo.size() && last <= until) for (Came c : todo) if (stirs(c) && c.when() + length(c) > last && went.size() + lost > (int) known.getOrDefault(c, 0)) stir(c, last);
                    return next == todo.size() && last <= until;
                }

                private static boolean stirs(Came c) { return c instanceof Shake || c instanceof Wind; }
                private static double length(Came c) { return c instanceof Shake s ? s.seconds() : ((Wind) c).seconds(); }
                /** How much had gone when each of them was last asked; and of that, what another law took. */
                private final java.util.Map<Came, Integer> known = new java.util.HashMap<>();
                private int lost;

                /** {@code from}: nothing of it goes before that. */
                private void stir(Came c, double from) {
                    List<Integer> on = c instanceof Shake k ? k.on() : ((Wind) c).on();
                    int[] of = on == null ? IntStream.range(0, n).toArray() : on.stream().mapToInt(i -> i).toArray();
                    if (Arrays.stream(of).allMatch(i -> gone[i])) { known.put(c, went.size() + lost); return; }
                    Stand s = new Stand(b.found(), Arrays.stream(of).map(i -> b.x()[i]).toArray(), Arrays.stream(of).map(i -> b.y()[i]).toArray(), Arrays.stream(of).map(i -> b.z()[i]).toArray());
                    for (int k = 0; k < of.length; k++) if (gone[of[k]]) s.here[k] = false;
                    if (b.now() != null) s.becomes(b.now());
                    for (Stirs.Gone g : c instanceof Shake k ? Stirs.shake(s, k.g(), k.way(), k.beat(), k.seconds()) : Stirs.wind(s, ((Wind) c).pa(), ((Wind) c).wx(), ((Wind) c).wz(), ((Wind) c).seconds())) {
                        double when = Math.max(from, c.when() + g.when());
                        gone[of[g.block()]] = true;
                        went.add(new Gone(of[g.block()], when, g.fell(), g.vx(), 0, g.vz(), c));
                        last = Math.max(last, when);
                    }
                    known.put(c, went.size() + lost);
                }

                private void ask(double now, boolean[] taken, List<Solid.Press> press) {
                    Cells found = left(0);
                    Solid.Answer a = solid.ask(b, gone.clone(), taken, press);
                    for (Solid.Press p : press) if (a.goes()[p.block()] == Solid.Goes.STANDS && !gone[p.block()] && !taken[p.block()]) bends(found, p.block(), b.x()[p.block()], b.y()[p.block()], b.z()[p.block()], p.face(), p.peak(), p.push(), now);
                    for (int i = 0; i < n; i++) {
                        if (taken[i]) { gone[i] = true; lost++; continue; }
                        if (gone[i] || a.goes()[i] == Solid.Goes.STANDS) continue;
                        gone[i] = true;
                        went.add(new Gone(i, now, a.goes()[i] == Solid.Goes.FALLS, a.vx()[i], a.vy()[i], a.vz()[i]));
                    }
                    last = Math.max(last, now);
                }

                /** Whether its gas has nothing to do with this building. */
                private boolean far(Burst u) {
                    int[][] at = {b.x(), b.y(), b.z()};
                    int[] c = {u.x(), u.y(), u.z()};
                    double d = 0;
                    for (int k = 0; k < 3; k++) { double o = Math.max(0, Math.max(Arrays.stream(at[k]).min().orElse(c[k]) - c[k], c[k] - Arrays.stream(at[k]).max().orElse(c[k]))); d += o * o; }
                    return Math.sqrt(d) > LINK * Math.cbrt(u.joules() / Blown.HEAT);
                }

                /** Of a charge farther off than its gas goes only the wave comes, however long ({@link Wash}). One so small that it lies beside the worked air, and one that comes to more air than is worth its time, is asked at once by its front. */
                private void wave(Burst u) {
                    int[] of = IntStream.range(0, n).filter(i -> !gone[i]).toArray();
                    if (of.length == 0) return;
                    int[] x = Arrays.stream(of).map(i -> b.x()[i]).toArray(), y = Arrays.stream(of).map(i -> b.y()[i]).toArray(), z = Arrays.stream(of).map(i -> b.z()[i]).toArray();
                    if (Wash.beside(x, y, z, u.x(), u.y(), u.z()) || Wash.cells(x, y, z) > Wash.MOST_CELLS) { front(u); return; }
                    Cells now = left(0);
                    Front.Field field = field(u, now);
                    Blown w = new Blown(now, new Stand(now, x, y, z), new Wash(new int[]{u.x(), u.y(), u.z()}, u.curve(), (i, k) -> field.brings(x[i], y[i], z[i], k)), 1, true);
                    went(u, w, now, of, x, y, z);
                }

                /** For who gives a burst without its front: it runs over this building alone. */
                private Front.Field field(Burst u, Cells now) {
                    if (u.field() != null) return u.field();
                    int high = Arrays.stream(b.y()).max().orElse(0) + 1;
                    double far = 0;
                    for (int i = 0; i < n; i++) { double p = b.x()[i] - u.x(), q = b.y()[i] - u.y(), r = b.z()[i] - u.z(); far = Math.max(far, p * p + q * q + r * r); }
                    return TheFront.run(new Front.Land() {
                        @Override public Stuff at(int p, int q, int r) { return now.at(p, q, r); }
                        @Override public int top(int p, int r) { int q = high; while (q >= 0 && now.at(p, q, r).form() == Stuff.Form.VOID) q--; return q; }
                        @Override public int low() { return -4; }
                        @Override public int high() { return high; }
                    }, u.x(), u.y(), u.z(), u.curve(), (int) Math.ceil(Math.sqrt(far)) + 2);
                }

                private void went(Burst u, Blown w, Cells left, int[] of, int[] x, int[] y, int[] z) {
                    java.util.Map<Long, Integer> index = new java.util.HashMap<>();
                    for (int k = 0; k < of.length; k++) index.put(key(x[k], y[k], z[k]), k);
                    List<Blown.Gone> l = w.answer();
                    // a wave may be long on its way
                    double pushed = w.wash() != null ? w.end : 0;
                    for (Blown.Gone g : l) {
                        int k = index.get(key(g.x(), g.y(), g.z())), i = of[k];
                        double[] v = g.fell() ? new double[3] : w.speed(k);
                        gone[i] = true;
                        if (!g.fell()) pushed = Math.max(pushed, g.when());
                        went.add(new Gone(i, u.when() + g.when(), g.fell(), v[0], v[1], v[2]));
                        last = Math.max(last, u.when() + g.when());
                    }
                    // the most it was asked with: what sucks it afterwards takes the push back, and not what it has bent
                    for (int k = 0; k < of.length; k++) if (!gone[of[k]]) for (int q = 0; q < 6; q++)
                        if (w.wash() != null) bends(of[k], w.wash().bent(6 * k + q), u.when() + pushed); else bends(left, of[k], x[k], y[k], z[k], q, w.under[6 * k + q], w.bore[6 * k + q], u.when() + pushed);
                }

                /** That face has had so much: how far its block has bent by it. One that goes all the same is not told of ({@link #bent}). */
                private void bends(Cells in, int i, int x, int y, int z, int face, double peak, double push, double when) {
                    // as the laws themselves: less is no push on a wall
                    if (peak < 300 || push <= 0) return;
                    bends(i, Bends.strain(Bends.press(in, x, y, z, peak, push, face ^ 1)), when);
                }
                private void bends(int i, double strain, double when) {
                    double share = Math.min(.99, strain);
                    if (share >= SEEN && share > bends[i]) { bends[i] = share; since[i] = when; }
                }

                private void front(Burst u) {
                    List<Solid.Press> press = new ArrayList<>();
                    double first = Double.MAX_VALUE;
                    Front.Field field = field(u, left(0));
                    for (int i = 0; i < n; i++) if (!gone[i]) for (int k = 0; k < 6; k++) {
                        if (b.is().at(b.x()[i] + D[k][0], b.y()[i] + D[k][1], b.z()[i] + D[k][2]).solid()) continue;
                        Front.Brings g = field.brings(b.x()[i], b.y()[i], b.z()[i], k);
                        if (g == null || g.peak() == 0) continue;
                        press.add(new Solid.Press(i, k, g.peak(), g.push()));
                        first = Math.min(first, g.after());
                    }
                    if (!press.isEmpty()) ask(u.when() + first, new boolean[n], press);
                }

                /** All of one moment in one air ({@link Many}). What leaves by the openings it does not tell. */
                private void burst(List<Burst> l) {
                    int[] of = IntStream.range(0, n).filter(i -> !gone[i]).toArray();
                    if (of.length == 0) return;
                    int[] x = Arrays.stream(of).map(i -> b.x()[i]).toArray(), y = Arrays.stream(of).map(i -> b.y()[i]).toArray(), z = Arrays.stream(of).map(i -> b.z()[i]).toArray();
                    int up = lift(l, y);
                    Cells now = left(up);
                    Stand s = new Stand(now, x, y, z);
                    Many w = new Many(now, s, l.stream().map(u -> new Many.Charge(u.x(), u.y() + up, u.z(), u.joules() / Blown.HEAT, 0)).toList(), 1);
                    w.work();
                    java.util.Map<Long, Integer> index = new java.util.HashMap<>();
                    for (int k = 0; k < of.length; k++) index.put(key(x[k], y[k], z[k]), k);
                    double when = l.getFirst().when();
                    double pushed = 0;
                    for (Blown.Gone g : w.answer()) {
                        int k = index.get(key(g.x(), g.y(), g.z())), i = of[k];
                        double[] v = new double[3];
                        if (!g.fell()) {
                            for (int q = 0; q < 6; q++) v[q / 2] += (q & 1) == 0 ? -w.had[6 * k + q] : w.had[6 * k + q];
                            double all = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
                            for (int q = 0; q < 3; q++) v[q] = all == 0 ? 0 : v[q] / all * w.pace[k];
                        }
                        gone[i] = true;
                        if (!g.fell()) pushed = Math.max(pushed, g.when());
                        went.add(new Gone(i, when + g.when(), g.fell(), v[0], v[1], v[2]));
                        last = Math.max(last, when + g.when());
                    }
                    for (int k = 0; k < of.length; k++) if (!gone[of[k]]) for (int q = 0; q < 6; q++) bends(now, of[k], x[k], y[k], z[k], q, w.most[6 * k + q], w.had[6 * k + q], when + pushed);
                }

                /** To the law all under 0 is ground. A charge in a cellar under the building lies lower than its lowest block: all of it is counted from the charge then. */
                private int lift(List<Burst> l, int[] y) {
                    int up = Math.max(0, -l.stream().mapToInt(Burst::y).min().orElse(0));
                    for (int k = 0; k < y.length; k++) y[k] += up;
                    return up;
                }

                /** The land without what has gone of the building, so much higher. */
                private Cells left(int up) {
                    java.util.Set<Long> lost = new java.util.HashSet<>();
                    for (int i = 0; i < n; i++) if (gone[i]) lost.add(key(b.x()[i], b.y()[i], b.z()[i]));
                    return lost.isEmpty() && up == 0 ? b.is() : (p, q, r) -> lost.contains(key(p, q - up, r)) ? Stuff.AIR : b.is().at(p, q - up, r);
                }

                private void burst(Burst u) {
                    int[] of = IntStream.range(0, n).filter(i -> !gone[i]).toArray();
                    if (of.length == 0) return;
                    int[] x = Arrays.stream(of).map(i -> b.x()[i]).toArray(), y = Arrays.stream(of).map(i -> b.y()[i]).toArray(), z = Arrays.stream(of).map(i -> b.z()[i]).toArray();
                    int up = lift(List.of(u), y);
                    Cells now = left(up);
                    Blown w = new Blown(now, new Stand(now, x, y, z), new int[]{u.x(), u.y() + up, u.z()}, u.joules() / Blown.HEAT, 1, false);
                    w.on(1e9);
                    went(u, w, now, of, x, y, z);
                }

                @Override public List<Gone> gone() { return went.stream().filter(g -> g.when() < until).sorted(Comparator.comparingDouble(Gone::when).thenComparingInt(Gone::block)).toList(); }
                @Override public double rests() { return last; }
                @Override public List<Bent> bent() { return IntStream.range(0, n).filter(i -> bends[i] > 0 && since[i] < until && !gone[i]).mapToObj(i -> new Bent(i, since[i], bends[i])).toList(); }
            };
        }
        private static long key(int x, int y, int z) { return (long) (x + 100_000) << 40 | (long) (y + 100_000) << 20 | z + 100_000; }
    }

    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
}
