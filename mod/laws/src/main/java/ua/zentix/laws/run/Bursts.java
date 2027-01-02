package ua.zentix.laws.run;

import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Crater;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Struck;

import java.util.*;

/** What goes off: the front runs once over the land as it stands at that tick, and each building in its reach gets its whole blow at the moment the front first comes to it. */
final class Bursts {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Step s;
    private final Run by;
    Bursts(Step s, Run by) { this.s = s; this.by = by; }

    /** J a kilogram of TNT bursts with: what touch cuts is known by its weight. */
    private static final double TNT = 4.6e6;
    private record Ran(Removals hole, Front.Field front) {}

    /** One burst of this tick: what it may reach, and its front among what the guards keep. */
    private final class One {
        final Burst b;
        final Front.Curve curve;
        final int reach;
        final Set<Long> chunks = new TreeSet<>(), firm = new HashSet<>(), asked = new HashSet<>();
        final List<List<Long>> buildings = new ArrayList<>();
        int low, high = Integer.MIN_VALUE;
        Ran ran;
        One(Burst b) {
            this.b = b;
            curve = by.curve(b);
            reach = by.reach(b) + 1;
            int x = At.x(b.at()), z = At.z(b.at());
            for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) chunks.add(At.chunk(cx, cz));
        }

        void finds(Map<Long, List<Long>> known) {
            Set<Long> seen = new HashSet<>();
            int y = At.y(b.at());
            low = Math.max(by.bottom, y - reach);
            for (long c : chunks) {
                View v = s.land(c);
                high = Math.max(high, v.high << 4);
                for (int q = Math.max(v.low, low >> 4); q < v.high && q <= y + reach >> 4; q++) if (!v.empty(q)) for (int i = 0; i < 4096; i++) {
                    int a = i & 15, e = i >> 4 & 15, h = (q << 4) + (i >> 8);
                    if (!by.built(v.at(a, h, e))) continue;
                    long at = At.of((At.cx(c) << 4) + a, h, (At.cz(c) << 4) + e);
                    if (!near(b, at, reach) || seen.contains(at)) continue;
                    List<Long> l = known.get(at);
                    if (l == null) { l = s.loose(at) ? List.of(at) : by.together(s, List.of(at)); for (long p : l) known.put(p, l); }
                    seen.addAll(l);
                    buildings.add(l);
                }
            }
            high = Math.max(low, Math.min(high, y + reach + 1));
        }

        Object key() { return List.of("front", b, Set.copyOf(firm)); }

        /** Counted from the charge: first what it digs and cuts where it lies, then the front, over the hole. */
        Ran runs() {
            Sees e = s.eye();
            Set<Long> no = Set.copyOf(firm);
            int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
            Map<Long, Integer> tops = new HashMap<>();
            Removals hole = hole((x, y, z) -> { long p = At.of(x + ox, y + oy, z + oz); return no.contains(p) ? Run.FIRM : by.stands(e, p); });
            Set<Long> cut = new HashSet<>();
            for (int k = 0; k < hole.size; k++) cut.add(At.of(hole.x[k] + ox, hole.y[k] + oy, hole.z[k] + oz));
            return new Ran(hole, by.solvers.front().run(new Front.Land() {
                @Override public Stuff at(int x, int y, int z) { long p = At.of(x + ox, y + oy, z + oz); return cut.contains(p) ? Stuff.AIR : no.contains(p) ? Run.FIRM : by.stands(e, p); }
                @Override public int top(int x, int z) { return tops.computeIfAbsent(At.of(x + ox, 0, z + oz), k -> { int y = high - 1; while (y >= low && e.at(x + ox, y, z + oz) == 0) y--; return y - oy; }); }
                @Override public int low() { return low - oy; }
                @Override public int high() { return high - oy; }
            }, 0, 0, 0, curve));
        }

        /** What it takes by touch ({@link Opening}). Water it lies in has the whole of it, as the game has it. */
        private Removals hole(Cells land) {
            Removals out = new Removals();
            double kg = by.joules(b) / TNT;
            if (wet(land.at(0, 0, 0))) return out;
            // the rim is as uneven as chance has it: by the deed and the burst, or every pit would be the same one; never by where in the world it is
            long seed = (b.deed() * 0x9E3779B97F4A7C15L ^ s.tick) * 0xD6E8FEB86659FD93L;
            int sx = (int) (seed >>> 44), sy = (int) (seed >>> 24 & 0xFFFFF), sz = (int) (seed & 0xFFFFF);
            Cells there = (x, y, z) -> land.at(x - sx, y - sy, z - sz);
            if (b.way() >= 0) {
                int[] w = D[b.way()];
                Opening.contact(there, sx + .5 + .49 * w[0], sy + .5 + .49 * w[1], sz + .5 + .49 * w[2], w[0], w[1], w[2], 0, kg, by.facts.digs(), out);
            } else for (int y = -1; Crater.raised(kg, -1 - y) > 0; y--) {
                Stuff s = land.at(0, y, 0);
                if (s.solid() && s.natural()) Opening.contact(there, sx + .5, sy + y + 1.05, sz + .5, 0, -1, 0, 0, kg, by.facts.digs() * Crater.raised(kg, -1 - y), out);
                if (s.solid() || wet(s)) break;
            }
            for (int k = 0; k < out.size; k++) {
                out.crushed[k] |= out.crater[k] && Break.hash(out.x[k], out.y[k], out.z[k] + 1) < Crater.SCATTERED;
                out.x[k] -= sx;
                out.y[k] -= sy;
                out.z[k] -= sz;
            }
            for (int k = 0; k < 3 * out.torn; k++) out.loosened[k] -= k % 3 == 0 ? sx : k % 3 == 1 ? sy : sz;
            return out;
        }
        private static boolean wet(Stuff s) { return s.form() == Stuff.Form.VOID && s.density() > 0; }

        /** It goes in the next tick, when the front first comes to anything. */
        void digs() {
            Removals r = ran.hole;
            int n = r.size + r.torn;
            if (n == 0) return;
            Map<Long, Integer> of = new TreeMap<>(Hangs.ORDER);
            long[] at = new long[n];
            for (int k = 0; k < n; k++) { int q = 3 * (k - r.size); of.put(at[k] = k < r.size ? At.of(r.x[k] + At.x(b.at()), r.y[k] + At.y(b.at()), r.z[k] + At.z(b.at())) : At.of(r.loosened[q] + At.x(b.at()), r.loosened[q + 1] + At.y(b.at()), r.loosened[q + 2] + At.z(b.at())), k); }
            long[] l = of.keySet().stream().filter(a -> !firm.contains(a) && s.at(a) != 0).mapToLong(a -> a).toArray();
            double[] way = new double[3 * l.length];
            boolean[] bits = new boolean[l.length];
            for (int i = 0; i < l.length; i++) {
                int k = of.get(l[i]);
                // ground over a hollow sinks as it is
                if (k >= r.size) continue;
                way[3 * i] = r.vx[k]; way[3 * i + 1] = r.vy[k]; way[3 * i + 2] = r.vz[k];
                bits[i] = r.crushed[k];
            }
            if (l.length > 0) s.send(1, new Dug(b.deed(), l, Arrays.stream(l).mapToInt(s::at).toArray(), Run.ways(way), bits, false));
        }

        Set<Long> takes() {
            Set<Long> l = new TreeSet<>(Hangs.ORDER);
            for (int k = 0; k < ran.hole.size; k++) l.add(At.of(ran.hole.x[k] + At.x(b.at()), ran.hole.y[k] + At.y(b.at()), ran.hole.z[k] + At.z(b.at())));
            ran.front.breaks((x, y, z, stuff) -> l.add(At.of(x + At.x(b.at()), y + At.y(b.at()), z + At.z(b.at()))));
            return l;
        }
    }

    /** All that go off in this tick: each finds the land as it stood before any of them. */
    void goOff(List<Burst> l) {
        if (l.isEmpty()) return;
        List<One> all = l.stream().map(One::new).toList();
        Set<Long> chunks = new TreeSet<>();
        for (One o : all) chunks.addAll(o.chunks);
        s.read(chunks);
        Map<Long, List<Long>> known = new HashMap<>();
        for (One o : all) o.finds(known);
        fronts(all);
        for (One o : all) {
            Burst b = o.b;
            // from its box: who is in a hall is no way off it, whatever stands beside
            double[] off = new double[o.buildings.size()];
            double best = Struck.LINK * Math.cbrt(b.kg() * by.facts.substance(b.substance()).get("bursts") / 4.6e6), first = Double.MAX_VALUE;
            for (int k = 0; k < off.length; k++) first = Math.min(first, off[k] = s.loose(o.buildings.get(k).getFirst()) || tree(o.buildings.get(k)) ? Double.MAX_VALUE : off(b, o.buildings.get(k)));
            for (int k = 0; k < off.length; k++) blow(b, o.ran.front, o.buildings.get(k), o.reach, off[k] <= Math.max(best, first) && off[k] < Double.MAX_VALUE);
            torn(o);
            o.digs();
            if (b.given()) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6));
            s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(b) * 100));
        }
    }

    /** What may not be harmed is solid from the start: each front is asked what it takes with nobody refusing, the guards about that, and once more with what they keep, till nobody has anything new to say. */
    private void fronts(List<One> all) {
        for (List<One> open = all; !open.isEmpty(); ) {
            Map<Object, java.util.function.Supplier<?>> ask = new LinkedHashMap<>();
            for (One o : open) ask.put(o.key(), o::runs);
            s.work(ask);
            Map<Long, Set<Long>> places = new TreeMap<>();
            for (One o : open) { o.ran = s.once(o.key(), null); places.computeIfAbsent(o.b.deed(), d -> new TreeSet<>(Hangs.ORDER)).addAll(o.takes()); }
            s.kept(places);
            open = open.stream().filter(o -> { Set<Long> l = o.takes(); return o.asked.addAll(l) && o.firm.addAll(s.kept(List.of(o.b.deed()), l)); }).toList();
        }
    }

    /** Leaves, grass, crops, torches: nothing stands on them, so the front alone says whether they go, each when it comes there. By chunks, or a wood would be one piece of work. */
    private void torn(One o) {
        record When(long in, long chunk) {}
        Map<When, List<Long>> l = new TreeMap<>(Comparator.comparingLong(When::in).thenComparingLong(When::chunk));
        for (long at : o.takes()) {
            int c = s.at(at);
            if (c == 0 || by.stuff(c).solid() || o.firm.contains(at)) continue;
            l.computeIfAbsent(new When(by.ticks(o.b, Math.sqrt(sq(At.x(at) - At.x(o.b.at())) + sq(At.y(at) - At.y(o.b.at())) + sq(At.z(at) - At.z(o.b.at())))), At.chunk(at)), k -> new ArrayList<>()).add(at);
        }
        l.forEach((w, of) -> {
            long[] at = of.stream().mapToLong(a -> a).toArray();
            boolean[] bits = new boolean[at.length];
            Arrays.fill(bits, true);
            s.send(w.in, new Dug(o.b.deed(), at, Arrays.stream(at).mapToInt(s::at).toArray(), new float[3 * at.length], bits, false));
        });
    }

    /** It shuts no gas in. */
    private boolean tree(List<Long> l) { return Trees.is(by, s, l.stream().mapToLong(a -> a).toArray(), l.stream().mapToInt(s::at).toArray()); }

    private static double off(Burst b, List<Long> l) {
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}, c = {At.x(b.at()), At.y(b.at()), At.z(b.at())};
        for (long a : l) { int[] p = {At.x(a), At.y(a), At.z(a)}; for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); } }
        double d = 0;
        for (int k = 0; k < 3; k++) d += sq(Math.max(0, Math.max(lo[k] - c[k], c[k] - hi[k])));
        return Math.sqrt(d);
    }

    private static boolean near(Burst b, long at, int reach) { long x = At.x(at) - At.x(b.at()), y = At.y(at) - At.y(b.at()), z = At.z(at) - At.z(b.at()); return x * x + y * y + z * z <= (long) reach * reach; }

    private void blow(Burst b, Front.Field front, List<Long> blocks, int reach, boolean gas) {
        record Face(long at, byte face, Front.Brings brings) {}
        List<Face> l = new ArrayList<>();
        int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
        double near = Double.MAX_VALUE;
        for (long at : blocks) if (near(b, at, reach)) {
            int x = At.x(at), y = At.y(at), z = At.z(at);
            for (int k = 0; k < 6; k++) {
                if (by.stands(s, At.of(x + D[k][0], y + D[k][1], z + D[k][2])).solid()) continue;
                Front.Brings g = front.brings(x - ox, y - oy, z - oz, k);
                if (g == null) continue;
                l.add(new Face(at, (byte) k, g));
                if (g.peak() > 0) near = Math.min(near, Math.sqrt(sq(x - ox) + sq(y - oy) + sq(z - oz)));
            }
        }
        if (near == Double.MAX_VALUE) return;
        int n = l.size();
        long[] at = new long[n]; byte[] face = new byte[n]; float[] to = new float[Blow.OF * n];
        for (int k = 0; k < n; k++) {
            Front.Brings g = l.get(k).brings;
            at[k] = l.get(k).at; face[k] = l.get(k).face;
            double[] v = {Math.rint(g.peak()), Math.rint(g.push() * 1000) / 1000, g.lasts(), g.after(), g.share()};
            for (int q = 0; q < Blow.OF; q++) to[Blow.OF * k + q] = (float) v[q];
        }
        s.send(by.ticks(b, near), new Blow(b.deed(), b.at(), s.tick, b.substance(), b.kg(), gas, at, face, to));
    }
    private static double sq(double v) { return v * v; }
}
