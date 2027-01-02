package ua.zentix.laws.run;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.*;

import java.util.*;
import java.util.concurrent.*;

/**
 * What the building's law has said lately. An answer is named by all it hangs on: the building, what has gone of it, what comes to it, and every block the law has looked at, which is why it can be worked before its time ({@link Run#ahead}) and taken
 * again if all of that is still so. It may be lost at any moment: it saves time and never changes an answer.
 */
public final class Answers {
    public record Said(List<Struck.Gone> gone, List<Struck.Bent> bent) {}

    /** Blocks looked at that are kept, 12 bytes each, over all answers: 24 MB. */
    private static final int MOST = 2_000_000;

    private static final class Question {
        final int[] x, y, z;
        final boolean[] before;
        final List<Object> came;
        final int hash;
        Question(Building b, boolean[] before, List<Struck.Came> came) {
            x = b.x(); y = b.y(); z = b.z();
            this.before = before.clone();
            this.came = new ArrayList<>();
            for (Struck.Came c : came) this.came.add(c instanceof Struck.Burst u ? says(u, b) : c);
            for (int i = 0; i < x.length; i++) { double v = b.found().strain(x[i], y[i], z[i]); if (v > 0) this.came.add(List.of(i, v)); }
            hash = Objects.hash(Arrays.hashCode(x), Arrays.hashCode(y), Arrays.hashCode(z), Arrays.hashCode(before), this.came);
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object o) { return o instanceof Question q && hash == q.hash && Arrays.equals(x, q.x) && Arrays.equals(y, q.y) && Arrays.equals(z, q.z) && Arrays.equals(before, q.before) && came.equals(q.came); }

        /** All a burst says: its numbers, its curve by some places, and what its front brings to every face there. */
        private static List<Object> says(Struck.Burst u, Building b) {
            List<Object> l = new ArrayList<>(List.of(u.when(), u.x(), u.y(), u.z(), u.joules(), u.burns(), u.kg()));
            for (double r : new double[]{1, 3, 10, 40}) { l.add(u.curve().peak(r)); l.add(u.curve().push(r)); }
            for (int i = 0; i < b.size(); i++) for (int f = 0; f < 6; f++) { Front.Brings g = u.field().brings(b.x()[i], b.y()[i], b.z()[i], f); if (g != null) { l.add(6 * i + f); l.add(g); } }
            return l;
        }
    }

    /** The land as the law looks at it, and what it has seen, by cubes of sixteen: a law looks down thousands of columns. One thread. */
    private static final class Looked implements Cells {
        private final Cells of;
        private final Map<Long, Stuff[]> cubes = new HashMap<>();
        private Stuff[] near;
        private long nearAt = Long.MIN_VALUE;
        Looked(Cells of) { this.of = of; }

        @Override public Stuff at(int x, int y, int z) {
            long c = cube(x, y, z);
            if (c != nearAt) { near = cubes.computeIfAbsent(c, k -> new Stuff[4096]); nearAt = c; }
            int i = (y & 15) << 8 | (x & 15) << 4 | z & 15;
            Stuff v = near[i];
            return v != null ? v : (near[i] = of.at(x, y, z));
        }
        /** Said with the question. */
        @Override public double strain(int x, int y, int z) { return of.strain(x, y, z); }
        private static long cube(int x, int y, int z) { return (long) (x >> 4 & 0x1FFFFF) << 42 | (long) (y >> 4 & 0x1FFFFF) << 21 | z >> 4 & 0x1FFFFF; }
        private static int part(long c, int shift) { return (int) (c >> shift << 43 >> 43) << 4; }
    }

    private record Known(Map<Long, Stuff[]> cubes, Said said) {
        /** In blocks of 12 bytes: what was asked and said takes room as well, some 50 bytes a face. */
        int size(Question q) { int n = cubes.size() * 4096 / 3 + q.x.length + 7 * (said.gone.size() + said.bent.size()); for (Object c : q.came) n += c instanceof List<?> l ? 3 * l.size() : 4; return n; }
        boolean holds(Cells now) {
            for (var e : cubes.entrySet()) {
                int x = Looked.part(e.getKey(), 42), y = Looked.part(e.getKey(), 21), z = Looked.part(e.getKey(), 0);
                Stuff[] l = e.getValue();
                for (int i = 0; i < l.length; i++) if (l[i] != null) { Stuff v = now.at(x | i >> 4 & 15, y | i >> 8, z | i & 15); if (v != l[i] && !v.equals(l[i])) return false; }
            }
            return true;
        }
    }

    private final LinkedHashMap<Question, List<Known>> of = new LinkedHashMap<>(16, .75f, true);
    private int held;
    /** For the measurement: how often it was asked, how often the law had to work, and for how long, ns. */
    public long asked, worked, nanos;

    Said ask(Struck law, Building b, boolean[] before, List<Struck.Came> came) {
        Question q = new Question(b, before, came);
        List<Known> l;
        synchronized (this) { asked++; l = of.getOrDefault(q, List.of()); }
        for (Known k : l) if (k.holds(b.found())) return k.said;
        if (ua.zentix.laws.core.T.ON) why(q, l.size(), b);
        // somebody is at the same question just now: his answer comes sooner than one begun anew
        CompletableFuture<Known> mine = new CompletableFuture<>(), his = going.putIfAbsent(q, mine);
        if (his != null) { Known k = his.join(); if (k != null && k.holds(b.found())) return k.said; }
        Known k = null;
        try { return (k = work(law, q, b, before, came)).said; } finally { if (his == null) { going.remove(q, mine); mine.complete(k); } }
    }
    private final Map<Question, CompletableFuture<Known>> going = new ConcurrentHashMap<>();

    private synchronized void why(Question q, int same, Building b) {
        StringBuilder s = new StringBuilder("ANSWER not known: blocks " + q.x.length + " came " + q.came.size() + " same name " + same);
        for (Question o : of.keySet()) {
            if (o.x.length != q.x.length) continue;
            int diff = 0; String first = "";
            if (o.came.size() == q.came.size()) for (int i = 0; i < o.came.size(); i++) if (!o.came.get(i).equals(q.came.get(i))) { if (o.came.get(i) instanceof List<?> u && q.came.get(i) instanceof List<?> v) { for (int k = 0; k < Math.min(u.size(), v.size()); k++) if (!u.get(k).equals(v.get(k))) { if (diff++ < 3) first += " [" + k + ": " + u.get(k) + " / " + v.get(k) + "]"; } } else diff++; }
            s.append("; known one: before ").append(Arrays.equals(o.before, q.before)).append(" came ").append(o.came.size()).append(" differs ").append(diff).append(first);
        }
        ua.zentix.laws.core.T.say(s.toString());
    }

    private Known work(Struck law, Question q, Building b, boolean[] before, List<Struck.Came> came) {
        long began = System.nanoTime();
        Looked at = new Looked(b.found());
        Struck.Work w = law.begin(new Building(at, b.x(), b.y(), b.z()), before, came);
        if (!w.on(1e9)) throw new IllegalStateException("it never comes to rest");
        ua.zentix.laws.core.T.say("ANSWER worked ms " + (System.nanoTime() - began) / 1000000 + " blocks " + b.size() + " gone " + w.gone().size());
        Known k = new Known(at.cubes, new Said(w.gone(), w.bent()));
        synchronized (this) {
            worked++;
            nanos += System.nanoTime() - began;
            of.merge(q, List.of(k), (a, c) -> { List<Known> n = new ArrayList<>(a); n.addAll(c); return n; });
            held += k.size(q);
            for (var i = of.entrySet().iterator(); held > MOST && i.hasNext(); ) { var e = i.next(); for (Known o : e.getValue()) held -= o.size(e.getKey()); i.remove(); }
        }
        return k;
    }
}
