package ua.zentix.laws.run;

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

    /** All that is built of which a block lies within so many of a place, each building once; what lies loose alone. {@code known}: buildings by block, found before. @return the height over the highest block there, too */
    private int near(long at, int reach, Iterable<Long> chunks, Map<Long, List<Long>> known, List<List<Long>> to) {
        Set<Long> seen = new HashSet<>();
        int y = At.y(at), low = Math.max(by.bottom, y - reach), high = Integer.MIN_VALUE;
        for (long c : chunks) {
            View v = s.land(c);
            high = Math.max(high, v.high << 4);
            for (int q = Math.max(v.low, low >> 4); q < v.high && q <= y + reach >> 4; q++) if (!v.empty(q)) for (int i = 0; i < 4096; i++) {
                int a = i & 15, e = i >> 4 & 15, h = (q << 4) + (i >> 8);
                if (!by.built(v.at(a, h, e))) continue;
                long p = At.of((At.cx(c) << 4) + a, h, (At.cz(c) << 4) + e);
                if (!near(at, p, reach) || seen.contains(p)) continue;
                List<Long> l = known.get(p);
                if (l == null) { l = s.loose(p) ? List.of(p) : by.together(s, List.of(p)); for (long o : l) known.put(o, l); }
                seen.addAll(l);
                // what stands or lies about by itself is no building, and a wood would be one of a hundred thousand blocks: whoever gives the burst sees to it
                if (l.stream().anyMatch(o -> Hangs.house(by.stands(s, o)))) to.add(l);
            }
        }
        return Math.max(low, Math.min(high, y + reach + 1));
    }
    private static Set<Long> round(long at, int reach) {
        Set<Long> l = new TreeSet<>();
        int x = At.x(at), z = At.z(at);
        for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) l.add(At.chunk(cx, cz));
        return l;
    }

    /** Charges whose shake of what is built alone is ours; what they do to the rock whoever gives them does. */
    void heave(List<Heave> l) {
        for (Heave h : l) {
            int reach = Tremors.reach(h.source());
            Set<Long> chunks = round(h.at(), reach);
            s.read(chunks);
            List<List<Long>> all = new ArrayList<>();
            near(h.at(), reach, chunks, new HashMap<>(), all);
            if (by.outside) { Set<Long> f = new TreeSet<>(chunks); for (List<Long> u : all) f.addAll(whole(u)); s.foot(h, f); }
            ground(h.deed(), h.at(), r -> Math.max(1, (long) Math.ceil(r / 20)), new Tremors(s, by, h), all);
        }
    }

    /** One burst of this tick: what it may reach, and its front among what the guards keep. */
    private final class One {
        final Burst b;
        final Front.Curve curve;
        final int reach;
        final Set<Long> chunks = new TreeSet<>(), reads = new TreeSet<>(), firm = new HashSet<>(), asked = new HashSet<>();
        private List<List<Long>> buildings = new ArrayList<>();
        int low, high = Integer.MIN_VALUE;
        Front.Field front;
        One(Burst b) {
            this.b = b;
            curve = by.curve(b);
            reach = by.reach(b) + 1;
            chunks.addAll(round(b.at(), reach));
            // its outermost cells stand out over its reach, by a cell and a half: an eighth of it, and what stands at the edge is looked at to its neighbours
            reads.addAll(round(b.at(), reach + reach / 8 + 2));
        }

        /** A step begun anew finds the same. */
        void finds(Map<Long, List<Long>> known) {
            record Found(List<List<Long>> buildings, int low, int high) {}
            Found f = s.once(List.of("finds", b), () -> { looks(known); return new Found(buildings, low, high); });
            buildings = f.buildings; low = f.low; high = f.high;
        }
        private void looks(Map<Long, List<Long>> known) {
            low = Math.max(by.bottom, At.y(b.at()) - reach);
            high = near(b.at(), reach, chunks, known, buildings);
            // what stands or lies about by itself is no building, and a wood would be one of a hundred thousand blocks: whoever gives the burst sees to it
            buildings.removeIf(l -> l.stream().noneMatch(p -> Hangs.house(by.stands(s, p))));
        }

        Object key() { return List.of("front", b, Set.copyOf(firm)); }

        /** Counted from the charge. */
        Front.Field runs() {
            Sees e = s.then(s.tick);
            Set<Long> no = Set.copyOf(firm);
            int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
            Map<Long, Integer> tops = new HashMap<>();
            return by.solvers.front().run(new Front.Land() {
                @Override public Stuff at(int x, int y, int z) { long p = At.of(x + ox, y + oy, z + oz); return no.contains(p) ? Run.FIRM : by.stands(e, p); }
                @Override public int top(int x, int z) { return tops.computeIfAbsent(At.of(x + ox, 0, z + oz), k -> { int y = high - 1; while (y >= low && e.at(x + ox, y, z + oz) == 0) y--; return y - oy; }); }
                @Override public int low() { return low - oy; }
                @Override public int high() { return high - oy; }
            }, 0, 0, 0, curve);
        }

        Set<Long> takes() {
            Set<Long> l = new TreeSet<>(Hangs.ORDER);
            front.breaks((x, y, z, stuff) -> l.add(At.of(x + At.x(b.at()), y + At.y(b.at()), z + At.z(b.at()))));
            return l;
        }
    }

    /** All that go off in this tick: each finds the land as it stood before any of them. */
    void goOff(List<Burst> l) {
        if (l.isEmpty()) return;
        List<One> all = l.stream().map(One::new).toList();
        Set<Long> chunks = new TreeSet<>();
        for (One o : all) chunks.addAll(o.reads);
        s.read(chunks);
        Map<Long, List<Long>> known = new HashMap<>();
        for (One o : all) o.finds(known);
        // what it does it does to these buildings; what comes loose is flown by others, and where it lands they say
        if (by.outside) for (One o : all) { Set<Long> f = new TreeSet<>(o.chunks); for (List<Long> u : o.buildings) f.addAll(whole(u)); s.foot(o.b, f); }
        fronts(all);
        for (One o : all) {
            Burst b = o.b;
            // from its box: who is in a hall is no way off it, whatever stands beside
            double[] off = new double[o.buildings.size()];
            double best = Struck.LINK * Math.cbrt(b.kg() * by.facts.substance(b.substance()).get("bursts") / 4.6e6), first = Double.MAX_VALUE;
            for (int k = 0; k < off.length; k++) first = Math.min(first, off[k] = s.loose(o.buildings.get(k).getFirst()) ? Double.MAX_VALUE : off(b, o.buildings.get(k)));
            // those its gas has to do with are asked together
            List<Long> gas = new ArrayList<>();
            Tremors under = new Tremors(s, by, b, b.kg() * by.facts.substance(b.substance()).get("bursts") / ua.zentix.destruction.law.Doors.TNT);
            if (under.source != null) {
                ground(b.deed(), b.at(), r -> by.ticks(b, r), under, o.buildings);
                if (s.falls(b.deed())) under.sheds().forEach((r, rock) -> s.send(by.ticks(b, r), new Shed(b.deed(), rock.stream().mapToLong(a -> a).toArray())));
            }
            for (int k = 0; k < off.length; k++) if (off[k] <= Math.max(best, first) && off[k] < Double.MAX_VALUE) gas.addAll(o.buildings.get(k)); else blow(b, o.front, o.buildings.get(k), o.reach, false);
            if (!gas.isEmpty()) blow(b, o.front, gas, o.reach, true);
            loose(o);
            // heat alone weighs nothing
            if (b.given() && by.facts.substance(b.substance()).get("density") > 0) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6));
            s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(b) * 100));
        }
    }

    /** What may not be harmed is solid from the start: each front is asked what it takes with nobody refusing, the guards about that, and once more with what they keep, till nobody has anything new to say. */
    private void fronts(List<One> all) {
        Map<One, List<View>> land = new IdentityHashMap<>();
        for (One o : all) land.put(o, o.reads.stream().map(c -> s.land(c, s.tick)).toList());
        for (List<One> open = all; !open.isEmpty(); ) {
            List<Step.Question> ask = new ArrayList<>();
            for (One o : open) ask.add(new Step.Question(o.key(), o.reach, () -> by.fronts.run(o.b, Set.copyOf(o.firm), land.get(o), o.low, o.high, s.rules(), o::runs)));
            s.work(ask);
            Map<Long, Set<Long>> places = new TreeMap<>();
            for (One o : open) { o.front = s.once(o.key(), null); places.computeIfAbsent(o.b.deed(), d -> new TreeSet<>(Hangs.ORDER)).addAll(o.takes()); }
            s.kept(places);
            open = open.stream().filter(o -> { Set<Long> l = o.takes(); return o.asked.addAll(l) && o.firm.addAll(s.kept(List.of(o.b.deed()), l)); }).toList();
        }
    }

    /** A lantern, a fence, a chest that hangs together with no building: the front has said itself which of them it tears off, and each goes as it gets there. */
    private void loose(One o) {
        Map<Long, List<Long>> when = new TreeMap<>();
        Set<Long> in = new HashSet<>();
        for (List<Long> l : o.buildings) in.addAll(l);
        for (long a : o.takes()) if (!o.firm.contains(a) && !in.contains(a) && by.loose(s.at(a))) when.computeIfAbsent(by.ticks(o.b, Math.sqrt(sq(At.x(a) - At.x(o.b.at())) + sq(At.y(a) - At.y(o.b.at())) + sq(At.z(a) - At.z(o.b.at())))), t -> new ArrayList<>()).add(a);
        for (List<Long> l : when.values()) blow(o.b, o.front, l, o.reach, false);
    }

    /** What goes through the ground of a burst comes with its front, though in rock it is some ticks sooner: so each building is asked once, with both. */
    private void ground(long deed, long at, java.util.function.DoubleToLongFunction ticks, Tremors by, List<List<Long>> buildings) {
        for (List<Long> l : buildings) if (!s.loose(l.getFirst())) for (Tremor t : by.under(deed, l)) {
            double near = Double.MAX_VALUE;
            for (long a : l) near = Math.min(near, Math.sqrt(sq(At.x(a) - At.x(at)) + sq(At.y(a) - At.y(at)) + sq(At.z(a) - At.z(at))));
            if (this.by.outside) s.foot(t, whole(l));
            s.send(ticks.applyAsLong(near), t);
        }
    }

    private final Map<List<Long>, Set<Long>> wholes = new IdentityHashMap<>();
    /** The chunks of all that is asked with these blocks: what was one building with them when it was last found, all that hangs together with that now, and so on ({@link Buildings#building}). */
    private Set<Long> whole(List<Long> blocks) {
        return wholes.computeIfAbsent(blocks, k -> {
            Set<Long> chunks = new TreeSet<>(), in = new HashSet<>();
            Set<Awake> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Collection<Long> more = blocks; !more.isEmpty(); ) {
                Set<Long> fresh = new TreeSet<>();
                for (long a : more) if (in.add(a)) fresh.add(At.chunk(a));
                chunks.addAll(fresh);
                Set<Long> next = new HashSet<>();
                for (long c : chunks) for (Laws.Kept o : s.kept(c)) if (o instanceof Awake a && !seen.contains(a) && Arrays.stream(a.at()).anyMatch(in::contains)) { seen.add(a); for (long b : a.at()) if (!in.contains(b)) next.add(b); }
                more = next.isEmpty() ? next : new HashSet<>(next);
                if (!next.isEmpty()) for (long b : by.together(s, next)) if (!in.contains(b)) more.add(b);
            }
            return chunks;
        });
    }

    private static double off(Burst b, List<Long> l) {
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}, c = {At.x(b.at()), At.y(b.at()), At.z(b.at())};
        for (long a : l) { int[] p = {At.x(a), At.y(a), At.z(a)}; for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); } }
        double d = 0;
        for (int k = 0; k < 3; k++) d += sq(Math.max(0, Math.max(lo[k] - c[k], c[k] - hi[k])));
        return Math.sqrt(d);
    }

    private static boolean near(long from, long at, int reach) { long x = At.x(at) - At.x(from), y = At.y(at) - At.y(from), z = At.z(at) - At.z(from); return x * x + y * y + z * z <= (long) reach * reach; }

    private void blow(Burst b, Front.Field front, List<Long> blocks, int reach, boolean gas) {
        record Face(long at, byte face, Front.Brings brings) {}
        List<Face> l = new ArrayList<>();
        int ox = At.x(b.at()), oy = At.y(b.at()), oz = At.z(b.at());
        double near = Double.MAX_VALUE;
        for (long at : blocks) if (near(b.at(), at, reach)) {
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
        Blow w = new Blow(b.deed(), b.at(), s.tick, b.substance(), b.kg(), gas, at, face, to);
        if (by.outside) s.foot(w, whole(blocks));
        s.send(by.ticks(b, near), w);
    }
    private static double sq(double v) { return v * v; }
}
