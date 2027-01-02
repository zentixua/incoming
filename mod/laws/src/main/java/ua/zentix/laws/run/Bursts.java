package ua.zentix.laws.run;

import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Under;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Struck;

import java.util.*;

/** What goes off: the front runs once over the land as it stands at that tick, and each building in its reach gets its whole blow at the moment the front first comes to it. */
final class Bursts {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Step s;
    private final Slides slides;
    private final Run by;
    Bursts(Step s, Slides slides, Run by) { this.s = s; this.slides = slides; this.by = by; }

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
                to.add(l);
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
        /** As it was said, and where and how strong it works in the air. */
        final Burst said, b;
        final Front.Curve curve;
        final int reach;
        final Set<Long> chunks = new TreeSet<>(), reads = new TreeSet<>(), firm = new HashSet<>(), asked = new HashSet<>();
        private List<List<Long>> buildings = new ArrayList<>();
        int low, high = Integer.MIN_VALUE;
        /** Sand lies in it: what slides goes farther than the front. */
        boolean sand;
        Front.Field front;
        One(Burst said, Burst b) {
            this.said = said;
            this.b = b;
            curve = by.curve(b);
            reach = by.reach(b) + 1;
            chunks.addAll(round(b.at(), reach));
            // its outermost cells stand out over its reach by an eighth
            reads.addAll(round(b.at(), Math.max(reach + reach / 8 + 2, reach + beyond(reach))));
        }

        /** Blocks past its reach the front looks at: round what it breaks last, and two of its largest cells. Land it had to ask for in between would cost it all again from the start, for each chunk. */
        private static int beyond(int reach) { return 6 + 2 * Integer.highestOneBit(Math.max(1, reach / ua.zentix.laws.front.OneFront.N)); }

        /** A step begun anew finds the same. */
        void finds(Map<Long, List<Long>> known) {
            record Found(List<List<Long>> buildings, int low, int high, boolean sand) {}
            Found f = s.once(List.of("finds", b), () -> { looks(known); return new Found(buildings, low, high, sand); });
            buildings = f.buildings; low = f.low; high = f.high; sand = f.sand;
        }
        private void looks(Map<Long, List<Long>> known) {
            low = Math.max(by.bottom, At.y(b.at()) - reach);
            high = near(b.at(), reach, chunks, known, buildings);
            // what it takes at its rim lets slip what lies beyond; only what reaches out of the land looked through has to be asked block by block
            int y = At.y(b.at());
            for (long c : reads) if (!sand) {
                View v = s.land(c);
                for (int q = Math.max(v.low, low >> 4); q < v.high && q <= y + reach + Slides.WIDE >> 4 && !sand; q++) if (!v.empty(q)) for (int i = 0; i < 4096 && !sand; i++) { int k = v.at(i & 15, (q << 4) + (i >> 8), i >> 4 & 15); sand = k != 0 && by.facts.slope(k) > 0; }
            }
            for (List<Long> l : buildings) for (long at : l) { if (sand) return; if (At.y(at) >= y + reach || At.y(at) <= low || !inside(at)) sand = slides.near(at); }
        }

        /** All land as far from it as anything slides from has been looked through. */
        private boolean inside(long at) { for (int a = -Slides.WIDE; a <= Slides.WIDE; a += 2 * Slides.WIDE) for (int b = -Slides.WIDE; b <= Slides.WIDE; b += 2 * Slides.WIDE) if (!reads.contains(At.chunk(At.x(at) + a >> 4, At.z(at) + b >> 4))) return false; return true; }

        Object key() { return List.of("front", b, Set.copyOf(firm)); }

        /** Counted from the charge. */
        Front.Field runs() {
            return by.solvers.front().run(new Over(s, by, b.at(), Set.copyOf(firm), reach + beyond(reach), low, high), 0, 0, 0, curve);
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
        List<One> all = new ArrayList<>();
        for (Burst b : l) { Burst air = surfaces(b); if (air != null) all.add(new One(b, air)); else if (by.outside) s.foot(b, List.of(At.chunk(b.at()))); }
        if (all.isEmpty()) return;
        Set<Long> chunks = new TreeSet<>();
        for (One o : all) chunks.addAll(o.reads);
        s.read(chunks);
        Map<Long, List<Long>> known = new HashMap<>();
        for (One o : all) o.finds(known);
        // what it does it does to these buildings; what comes loose is flown by others, and where it lands they say
        if (by.outside) for (One o : all) if (!o.sand) { Set<Long> f = new TreeSet<>(o.chunks); for (List<Long> u : o.buildings) f.addAll(tree(u) ? round(whole(u)) : whole(u)); s.foot(o.said, f); }
        fronts(all);
        for (One o : all) {
            Burst b = o.b;
            // from its box: who is in a hall is no way off it, whatever stands beside
            double[] off = new double[o.buildings.size()];
            double best = Struck.LINK * Math.cbrt(b.kg() * by.facts.substance(b.substance()).get("bursts") / 4.6e6), first = Double.MAX_VALUE;
            for (int k = 0; k < off.length; k++) first = Math.min(first, off[k] = s.loose(o.buildings.get(k).getFirst()) || tree(o.buildings.get(k)) ? Double.MAX_VALUE : off(b, o.buildings.get(k)));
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
            torn(o);
            // heat alone weighs nothing
            if (b.given() && by.facts.substance(b.substance()).get("density") > 0) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6));
            s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(b) * 100));
        }
    }

    /** In water nothing breaks: that takes the blast, but for what comes out of its surface and works in the air over it ({@link Under#surfaces}). Null: nothing does. */
    private Burst surfaces(Burst b) {
        int x = At.x(b.at()), y = At.y(b.at()), z = At.z(b.at());
        if (!Under.water(by.stands(s, b.at()))) return b;
        double deep = Under.water((p, q, r) -> by.stands(s, At.of(p, q, r)), x + .5, y + .5, z + .5), kg = b.kg() * Under.surfaces(Run.tnt(by.facts, b.substance(), b.kg()), deep);
        Burst air = Run.tnt(by.facts, b.substance(), kg) < Under.LEAST ? null : new Burst(b.deed(), At.of(x, y + (int) Math.round(deep + .5), z), b.substance(), kg, b.given());
        if (b.given() && by.facts.substance(b.substance()).get("density") > 0) s.move(b.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(b.kg() * 1e6) - (air == null ? 0 : Math.round(kg * 1e6)));
        s.move(b.deed(), b.given() ? Holder.GIVEN : Holder.FUEL, Holder.GROUND, Holder.J, Math.round(by.joules(b) * 100) - (air == null ? 0 : Math.round(by.joules(air) * 100)));
        return air;
    }

    /** What may not be harmed is solid from the start: each front is asked what it takes with nobody refusing, the guards about that, and once more with what they keep, till nobody has anything new to say. */
    private void fronts(List<One> all) {
        for (List<One> open = all; !open.isEmpty(); ) {
            List<Step.Question> ask = new ArrayList<>();
            for (One o : open) ask.add(new Step.Question(o.key(), o.reach, o::runs));
            s.work(ask);
            Map<Long, Set<Long>> places = new TreeMap<>();
            for (One o : open) { o.front = s.once(o.key(), null); places.computeIfAbsent(o.b.deed(), d -> new TreeSet<>(Hangs.ORDER)).addAll(o.takes()); }
            s.kept(places);
            open = open.stream().filter(o -> { Set<Long> l = o.takes(); return o.asked.addAll(l) && o.firm.addAll(s.kept(List.of(o.b.deed()), l)); }).toList();
        }
    }

    /** Leaves: nothing stands on them, and each is torn off or stays as the front says, when it comes there. By chunks, or a wood would be one piece of work. */
    private void torn(One o) {
        record When(long in, long chunk) {}
        Map<When, List<Long>> l = new TreeMap<>(Comparator.comparingLong(When::in).thenComparingLong(When::chunk));
        for (long at : o.takes()) {
            int c = s.at(at);
            if (!by.leaf(c) || o.firm.contains(at)) continue;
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

    /** A lantern, a fence, a chest are in no building: the front has said itself which of them it tears off, and each goes as it gets there. */
    private void loose(One o) {
        Map<Long, List<Long>> when = new TreeMap<>();
        for (long a : o.takes()) if (!o.firm.contains(a) && by.loose(s.at(a))) when.computeIfAbsent(by.ticks(o.b, Math.sqrt(sq(At.x(a) - At.x(o.b.at())) + sq(At.y(a) - At.y(o.b.at())) + sq(At.z(a) - At.z(o.b.at())))), t -> new ArrayList<>()).add(a);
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

    /** With those beside them: a tree's leaves hang over them and go with it. */
    private static Set<Long> round(Set<Long> chunks) { Set<Long> s = new TreeSet<>(); for (long c : chunks) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.add(At.chunk(At.cx(c) + x, At.cz(c) + z)); return s; }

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
        if (by.outside && blocks.stream().noneMatch(slides::near)) s.foot(w, tree(blocks) ? round(whole(blocks)) : whole(blocks));
        s.send(by.ticks(b, near), w);
    }
    private static double sq(double v) { return v * v; }
}
