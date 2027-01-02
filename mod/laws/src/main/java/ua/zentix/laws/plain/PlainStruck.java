package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Solid;
import ua.zentix.laws.seam.Struck;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/** The solid asked once for each moment at which something comes, a burst when its front first touches the building. No gas: nothing presses after that. */
public final class PlainStruck implements Struck {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Solid solid;
    public PlainStruck(Solid solid) { this.solid = solid; }

    @Override public Work begin(Building b, boolean[] before, List<Came> came) {
        int n = b.size();
        TreeMap<Double, List<Solid.Press>> press = new TreeMap<>();
        TreeMap<Double, List<Integer>> takes = new TreeMap<>();
        for (Came c : came) switch (c) {
            case Taken t -> { press.computeIfAbsent(t.when(), k -> new ArrayList<>()); takes.computeIfAbsent(t.when(), k -> new ArrayList<>()).add(t.block()); }
            case Becomes w -> { }
            // these ask for a law of their own
            case Shake u -> { }
            case Wind u -> { }
            case Hit h -> press.computeIfAbsent(h.when(), k -> new ArrayList<>()).add(new Solid.Press(h.block(), h.face(), h.peak(), h.push()));
            case Burst u -> {
                double first = Double.MAX_VALUE;
                List<Solid.Press> l = new ArrayList<>();
                for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
                    int x = b.x()[i], y = b.y()[i], z = b.z()[i];
                    if (b.found().at(x + D[k][0], y + D[k][1], z + D[k][2]).solid()) continue;
                    Front.Brings g = u.field().brings(x, y, z, k);
                    if (g == null || g.peak() == 0) continue;
                    l.add(new Solid.Press(i, k, g.peak(), g.push()));
                    first = Math.min(first, g.after());
                }
                if (!l.isEmpty()) press.computeIfAbsent(u.when() + first, k -> new ArrayList<>()).addAll(l);
            }
        }
        boolean[] gone = before.clone();
        return new Work() {
            private final List<Gone> went = new ArrayList<>();
            private double last;

            @Override public boolean on(double until) {
                while (!press.isEmpty() && press.firstKey() < until) {
                    var e = press.pollFirstEntry();
                    last = e.getKey();
                    boolean[] taken = new boolean[n];
                    for (int i : takes.getOrDefault(last, List.of())) taken[i] = !gone[i];
                    e.getValue().sort(Comparator.comparingInt(Solid.Press::block).thenComparingInt(Solid.Press::face).thenComparingDouble(Solid.Press::peak).thenComparingDouble(Solid.Press::push));
                    Solid.Answer a = solid.ask(b, gone.clone(), taken, e.getValue());
                    for (int i = 0; i < n; i++) if (taken[i] || a.goes()[i] != Solid.Goes.STANDS && !gone[i]) { gone[i] = true; if (!taken[i]) went.add(new Gone(i, last, a.goes()[i] == Solid.Goes.FALLS, a.vx()[i], a.vy()[i], a.vz()[i])); }
                }
                return press.isEmpty();
            }
            @Override public List<Gone> gone() { return List.copyOf(went); }
            @Override public List<Out> out() { return List.of(); }
            @Override public double rests() { return last; }
        };
    }
}
