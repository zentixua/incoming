package ua.zentix.laws.core;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The building's law for the long runs, which put the same question hundreds of times: an answer is taken again only if all that is asked is the same and every block the law looked at is what it was then. So what it hides is the time, and nothing a run could get
 * wrong; that the law itself answers the same each time is {@code SeamTest}'s.
 */
record Remembered(Struck law) implements Struck {
    static final AtomicLong asked = new AtomicLong(), worked = new AtomicLong(), nanos = new AtomicLong();
    private record Answer(int[] at, Stuff[] was, List<Gone> gone, List<Out> out, double rests) {
        boolean holds(Cells c) { for (int k = 0; k < was.length; k++) if (!was[k].equals(c.at(at[3 * k], at[3 * k + 1], at[3 * k + 2]))) return false; return true; }
    }
    private static final Map<List<Object>, List<Answer>> KNOWN = new ConcurrentHashMap<>();

    @Override public Work begin(Building b, boolean[] gone, List<Came> came) {
        List<Object> says = new ArrayList<>();
        for (Came c : came) says.add(c instanceof Burst u ? burst(u, b) : c);
        List<Object> key = List.of(law.getClass(), ints(b.x()), ints(b.y()), ints(b.z()), Arrays.toString(gone), says);
        return new Work() {
            private Answer a;
            @Override public boolean on(double until) {
                if (until < 1e9) throw new UnsupportedOperationException("the whole of it or nothing");
                asked.incrementAndGet();
                List<Answer> l = KNOWN.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>());
                for (Answer o : l) if (o.holds(b.found())) { a = o; return true; }
                long z = System.nanoTime();
                record P(int x, int y, int z) {}
                Map<P, Stuff> read = new ConcurrentHashMap<>();
                Work w = law.begin(new Building((x, y, q) -> read.computeIfAbsent(new P(x, y, q), p -> b.found().at(x, y, q)), b.x(), b.y(), b.z()), gone, came);
                boolean over = w.on(until);
                int[] at = new int[3 * read.size()];
                Stuff[] was = new Stuff[read.size()];
                int n = 0;
                for (var e : read.entrySet()) { at[3 * n] = e.getKey().x; at[3 * n + 1] = e.getKey().y; at[3 * n + 2] = e.getKey().z; was[n++] = e.getValue(); }
                a = new Answer(at, was, w.gone(), w.out(), w.rests());
                if (over) l.add(a);
                worked.incrementAndGet();
                nanos.addAndGet(System.nanoTime() - z);
                return over;
            }
            @Override public List<Gone> gone() { return a.gone; }
            @Override public List<Out> out() { return a.out; }
            @Override public double rests() { return a.rests; }
        };
    }
    private static List<Integer> ints(int[] v) { return Arrays.stream(v).boxed().toList(); }

    /** All it says, its curve by some places and its field by every face of the building. */
    private static List<Object> burst(Burst u, Building b) {
        List<Object> l = new ArrayList<>(List.of(u.when(), u.x(), u.y(), u.z(), u.joules(), u.burns(), u.kg()));
        for (double r : new double[]{1, 3, 10, 40}) { l.add(u.curve().peak(r)); l.add(u.curve().push(r)); }
        for (int i = 0; i < b.size(); i++) for (int f = 0; f < 6; f++) { Front.Brings g = u.field().brings(b.x()[i], b.y()[i], b.z()[i], f); if (g != null) { l.add(i * 6 + f); l.add(g); } }
        return l;
    }
}
