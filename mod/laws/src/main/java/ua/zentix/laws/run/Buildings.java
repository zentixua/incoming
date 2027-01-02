package ua.zentix.laws.run;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.*;

import java.util.*;

/** Whole buildings: what hangs together with the blocks that were hit is asked once, with all that came to it in this tick. */
final class Buildings {
    /** Ticks without a question after which a building sleeps: what it is then counts as found. */
    static final int SLEEPS = 200;
    private final Step s;
    private final Fires fires;
    private final Run by;
    private final Set<Long> gone = new HashSet<>();

    Buildings(Step s, Fires fires, Run by) { this.s = s; this.fires = fires; this.by = by; }

    /** @return what has gone */
    Set<Long> ask(Hits h) {
        Set<Long> all = new TreeSet<>(Hangs.ORDER);
        all.addAll(h.on.keySet());
        all.addAll(h.taken.keySet());
        Set<Long> done = new HashSet<>();
        for (long a : all) if (!done.contains(a) && by.built(s.at(a))) { List<Long> l = building(a); done.addAll(l); one(l, h); }
        return gone;
    }

    /** These blocks' buildings belong to the step. */
    static void own(Step s, Set<Long> blocks, Run by) {
        Buildings b = new Buildings(s, null, by);
        Set<Long> done = new HashSet<>();
        for (long a : blocks) if (!done.contains(a) && by.built(s.at(a))) done.addAll(b.building(a));
    }

    private final List<Awake> awake = new ArrayList<>();

    /** What hangs together with this block now, and with whatever was one building with it when that was last found. */
    private List<Long> building(long at) {
        awake.clear();
        List<Long> l = by.together(s, List.of(at));
        while (true) {
            Set<Long> chunks = new TreeSet<>(), here = new HashSet<>(l), more = new HashSet<>(l);
            for (long a : l) chunks.add(At.chunk(a));
            for (Awake a : awake) chunks.addAll(Run.toSet(a.chunks()));
            s.own(chunks);
            for (long c : chunks) for (Laws.Kept k : s.kept(c)) if (k instanceof Awake a && !awake.contains(a) && a.until() >= s.tick && Arrays.stream(a.at()).anyMatch(here::contains)) { awake.add(a); for (long b : a.at()) more.add(b); }
            if (more.size() == here.size()) return l;
            List<Long> n = by.together(s, more);
            if (n.size() == l.size()) return l;
            l = n;
        }
    }

    private void one(List<Long> now, Hits h) {
        // as it was found, if it is awake and nothing was added to it: the solid takes no new block into a building
        Awake was = awake.size() == 1 && covers(awake.getFirst(), now) ? awake.getFirst() : null;
        long[] at = was != null ? was.at() : now.stream().mapToLong(a -> a).toArray();
        int n = at.length;
        int[] code = new int[n];
        boolean[] before = new boolean[n];
        Map<Long, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) { index.put(at[i], i); int c = s.at(at[i]); code[i] = was != null ? was.code()[i] : c; before[i] = c == 0; }
        Map<Long, Double> doing = new TreeMap<>();
        for (long a : now) { for (Hits.Hit p : h.on.getOrDefault(a, List.of())) doing.merge(p.deed(), p.push(), Double::sum); Long d = h.taken.get(a); if (d != null) doing.merge(d, 0., Double::sum); }
        long deed = doing.entrySet().stream().max(Map.Entry.<Long, Double>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()))).orElseThrow().getKey();

        // what a guard keeps is ground to all the others, from the start; asked until nobody has anything new to say
        Set<Long> firm = new HashSet<>();
        int[] of;
        Solid.Answer w;
        while (true) {
            of = java.util.stream.IntStream.range(0, n).filter(i -> !firm.contains(at[i])).toArray();
            w = ask(at, code, before, of, index, h);
            List<Long> goes = new ArrayList<>();
            for (int k = 0; k < of.length; k++) if (w.goes()[k] != Solid.Goes.STANDS || takes(at[of[k]], before[of[k]], h)) goes.add(at[of[k]]);
            if (!firm.addAll(s.kept(doing.keySet(), goes))) break;
        }
        own = new HashSet<>(now);
        // of this building alone: what else is in the step is chance
        throwsAt = now.stream().flatMap(a -> h.on.getOrDefault(a, List.of()).stream()).mapToDouble(Hits.Hit::throwsAt).max().orElse(0);
        boolean[] after = before.clone();
        for (int k = 0; k < of.length; k++) { int i = of[k]; boolean t = takes(at[i], before[i], h); if (w.goes()[k] == Solid.Goes.STANDS && !t) continue; after[i] = true; goes(deed, at[i], t, w, k, h); }
        pushed(h, now);
        for (Awake a : awake) s.drop(a);
        s.put(new Awake(deed, at, code, after, s.tick + SLEEPS));
    }

    private boolean covers(Awake a, List<Long> now) {
        Map<Long, Integer> f = new HashMap<>();
        for (int i = 0; i < a.at().length; i++) if (!a.gone()[i]) f.put(a.at()[i], a.code()[i]);
        for (long b : now) if (!Integer.valueOf(s.at(b)).equals(f.get(b))) return false;
        return true;
    }

    /** What goes by another law than the push: burnt through, or a store that was struck hard enough. */
    private boolean takes(long at, boolean before, Hits h) {
        if (before) return false;
        if (h.taken.containsKey(at)) return true;
        Facts.Store e = by.facts.store(s.at(at));
        return e != null && h.on.getOrDefault(at, List.of()).stream().mapToDouble(Hits.Hit::push).sum() >= e.feels();
    }

    private Solid.Answer ask(long[] at, int[] code, boolean[] before, int[] of, Map<Long, Integer> index, Hits h) {
        int m = of.length, ox = Arrays.stream(at).mapToInt(At::x).min().orElse(0), oy = Arrays.stream(at).mapToInt(At::y).min().orElse(0), oz = Arrays.stream(at).mapToInt(At::z).min().orElse(0);
        int[] x = new int[m], y = new int[m], z = new int[m];
        boolean[] gone = new boolean[m], taken = new boolean[m];
        Set<Long> own = new HashSet<>();
        List<Solid.Press> push = new ArrayList<>();
        for (int k = 0; k < m; k++) {
            long a = at[of[k]];
            own.add(a);
            x[k] = At.x(a) - ox; y[k] = At.y(a) - oy; z[k] = At.z(a) - oz;
            gone[k] = before[of[k]];
            taken[k] = takes(a, gone[k], h);
            // what comes to one face in one tick is one push: the greatest peak, all the N·s
            double[][] f = new double[6][2];
            for (Hits.Hit p : h.on.getOrDefault(a, List.of())) { f[p.face()][0] = Math.max(f[p.face()][0], p.peak()); f[p.face()][1] += Math.rint(p.push() * 1000); }
            for (int q = 0; q < 6; q++) if (f[q][1] > 0) push.add(new Solid.Press(k, q, f[q][0], f[q][1] / 1000));
        }
        // what of it a guard keeps holds like the ground, and nothing moves it
        Cells found = (a, b, c) -> { long p = At.of(a + ox, b + oy, c + oz); Integer i = index.get(p); return i == null ? by.stands(s, p) : own.contains(p) ? by.stuff(code[i]) : before[i] ? Stuff.AIR : Stuff.UNKNOWN; };
        return by.solvers.solid().ask(new Building(found, x, y, z), gone, taken, push);
    }

    private void goes(long deed, long at, boolean taken, Solid.Answer w, int k, Hits h) {
        int c = s.at(at);
        Facts.Store store = by.facts.store(c);
        long mg = by.mg(c) - fires.out(at);
        gone.add(at);
        if (store != null || h.taken.containsKey(at)) {
            s.clear(deed, at, mg);
            s.move(deed, Holder.BLOCKS, Holder.SKY, Holder.KG, mg);
            // the last of it burns too
            if (store == null) s.move(deed, Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(c, mg) * 100));
            else s.send(1, new Burst(deed, at, store.substance(), store.kg(), false));
            return;
        }
        Write.Piece p = s.take(deed, at, mg);
        s.move(deed, Holder.BLOCKS, Holder.PIECES, Holder.KG, mg);
        double vx = w.vx()[k] / 20, vy = w.vy()[k] / 20, vz = w.vz()[k] / 20, v = Math.sqrt(vx * vx + vy * vy + vz * vz), most = Math.min(Run.FASTEST, throwsAt), less = v > most ? most / v : 1;
        Fly f = new Fly(deed, p, c, mg, .5, .5, .5, vx * less, vy * less, vz * less, v > 0 || !over(at));
        Pieces.gets(s, f, 0, 0, 0, Holder.SKY, Holder.GROUND);
        s.send(1, f);
    }

    /** Whether its own building is under it: what it breaks there the solid has said already. */
    private boolean over(long at) { for (int y = At.y(at) - 1; y >= by.bottom; y--) if (s.at(At.x(at), y, At.z(at)) != 0) return own.contains(At.of(At.x(at), y, At.z(at))); return false; }
    private Set<Long> own = Set.of();
    private double throwsAt;

    /** What the front pushed on faces has gone into the ground, and from there into the pieces that flew. */
    private void pushed(Hits h, List<Long> now) {
        for (long a : now) for (Hits.Hit p : h.on.getOrDefault(a, List.of())) if (p.front()) { int k = p.face(); s.move(p.deed(), Holder.SKY, Holder.GROUND, k < 2 ? Holder.NX : k < 4 ? Holder.NY : Holder.NZ, (k & 1) == 0 ? -Math.round(p.push() * 1000) : Math.round(p.push() * 1000)); }
    }
}
