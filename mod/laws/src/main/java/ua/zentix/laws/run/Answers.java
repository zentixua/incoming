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
    public record Said(List<Struck.Gone> gone, List<Struck.Out> out, List<Struck.Bent> bent) {}

    /** Blocks looked at that are kept, 12 bytes each, over all answers: 24 MB. A house with its air is some 20,000. */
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

    /** The land as the law looks at it, and what it has seen. One thread. */
    private static final class Looked implements Cells {
        private final Cells of;
        private int[] at = new int[3 * 1024];
        private Stuff[] what = new Stuff[1024];
        private int n;
        private int[] slots = new int[4096];
        Looked(Cells of) { this.of = of; }

        @Override public Stuff at(int x, int y, int z) {
            int s = slot(x, y, z);
            if (slots[s] != 0) return what[slots[s] - 1];
            Stuff v = of.at(x, y, z);
            if (n == what.length) { what = Arrays.copyOf(what, 2 * n); at = Arrays.copyOf(at, 6 * n); }
            at[3 * n] = x; at[3 * n + 1] = y; at[3 * n + 2] = z;
            what[n++] = v;
            slots[s] = n;
            if (2 * n > slots.length) { slots = new int[2 * slots.length]; for (int k = 0; k < n; k++) slots[slot(at[3 * k], at[3 * k + 1], at[3 * k + 2])] = k + 1; }
            return v;
        }
        /** Said with the question. */
        @Override public double strain(int x, int y, int z) { return of.strain(x, y, z); }
        private int slot(int x, int y, int z) {
            int h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) * 0x9E3779B9, m = slots.length - 1, i = (h ^ h >>> 15) & m;
            for (int k; (k = slots[i] - 1) >= 0 && (at[3 * k] != x || at[3 * k + 1] != y || at[3 * k + 2] != z); ) i = i + 1 & m;
            return i;
        }
        Known known(Said said) { return new Known(Arrays.copyOf(at, 3 * n), Arrays.copyOf(what, n), said); }
    }

    private record Known(int[] at, Stuff[] what, Said said) {
        /** In blocks looked at: what was asked and said takes room as well, some 50 bytes a face and 90 an opening. */
        int size(Question q) { int n = what.length + q.x.length + 7 * (said.out.size() + said.gone.size()) + 3 * said.bent.size(); for (Object c : q.came) n += c instanceof List<?> l ? 3 * l.size() : 4; return n; }
        boolean holds(Cells now) { for (int k = 0; k < what.length; k++) if (!what[k].equals(now.at(at[3 * k], at[3 * k + 1], at[3 * k + 2]))) return false; return true; }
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
        // somebody is at the same question just now: his answer comes sooner than one begun anew
        CompletableFuture<Known> mine = new CompletableFuture<>(), his = going.putIfAbsent(q, mine);
        if (his != null) { Known k = his.join(); if (k != null && k.holds(b.found())) return k.said; }
        Known k = null;
        try { return (k = work(law, q, b, before, came)).said; } finally { if (his == null) { going.remove(q, mine); mine.complete(k); } }
    }
    private final Map<Question, CompletableFuture<Known>> going = new ConcurrentHashMap<>();

    private Known work(Struck law, Question q, Building b, boolean[] before, List<Struck.Came> came) {
        long began = System.nanoTime();
        Looked at = new Looked(b.found());
        Struck.Work w = law.begin(new Building(at, b.x(), b.y(), b.z()), before, came);
        if (!w.on(1e9)) throw new IllegalStateException("it never comes to rest");
        Known k = at.known(new Said(w.gone(), w.out(), w.bent()));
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
