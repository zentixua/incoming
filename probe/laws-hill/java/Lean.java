package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
/** H6: what leans on its hill. The same with the soil beside it listed and not: lost to a charge, limits of a shake along the hill (x) and across it (z); the soil beside dug away; a wall of its foot mined, on the hill's side and on the other. */
final class Lean {
    static final int F = Hills.F;
    record Case(String name, Town t, List<int[]> house, int w, int d) {}
    static List<int[]> with(Case c, int margin, int deep) {
        List<int[]> l = new ArrayList<>(c.house);
        Set<Long> own = Ruin.keys(c.house);
        int top = c.house.stream().mapToInt(p -> p[1]).max().orElse(0);
        if (margin > 0) for (int x = -margin; x < c.w + margin; x++) for (int z = -margin; z < c.d + margin; z++) for (int y = F - deep; y <= top; y++) if (c.t.at(x, y, z).natural() && !own.contains(Town.key(x, y, z))) l.add(new int[]{x, y, z});
        return l;
    }
    static Set<Long> own(Case c, Set<Long> l) { l.retainAll(Ruin.keys(c.house)); return l; }
    static double shake(Case c, List<int[]> at, int way) {
        Set<Long> own = Ruin.keys(c.house);
        double from = .02;
        for (double by : new double[]{1.2, 1.01}) for (double g = from; ; g *= by) { if (g > 8) return 8; Stand s = Blown.stand(c.t, at); s.shake(g, way); int n = 0; for (int i = 0; i < s.n; i++) if (!s.here[i] && own.contains(Town.key(s.x[i], s.y[i], s.z[i]))) n++; if (4 * n <= own.size()) continue; if (by < 1.1) return g; from = g / by; break; }
        return 8;
    }
    static int mined(Case c, List<int[]> at, Predicate<int[]> what) {
        Stand s = Blown.stand(c.t, at);
        int k = 0, n = 0;
        Set<Long> own = Ruin.keys(c.house);
        boolean[] took = new boolean[s.n];
        for (int i = 0; i < s.n; i++) if (what.test(new int[]{s.x[i], s.y[i], s.z[i], own.contains(Town.key(s.x[i], s.y[i], s.z[i])) ? 1 : 0})) { s.lose(s.x[i], s.y[i], s.z[i]); took[i] = true; k++; }
        s.settle();
        for (int i = 0; i < s.n; i++) if (!s.here[i] && !took[i] && own.contains(Town.key(s.x[i], s.y[i], s.z[i]))) n++;
        return k == 0 ? -1 : n;
    }
    public static void main(String[] a) {
        List<Case> l = new ArrayList<>();
        Map<String, Town> h = new LinkedHashMap<>(Ruin.HOUSES);
        h.put("tower", Buildings.tower());
        h.forEach((n, t) -> {
            List<int[]> at = Trial.blocks(t);
            int w = at.stream().mapToInt(p -> p[0]).max().orElse(0) + 1, d = at.stream().mapToInt(p -> p[2]).max().orElse(0) + 1;
            Map<String, Hills.Land> m = new LinkedHashMap<>();
            m.put("free", (x, z) -> F); m.put("bank 3", Hills.bluff(w, 3)); m.put("cliff 12", Hills.bluff(w, 12)); m.put("slope 1:1", Hills.slope(1, w, d, 0));
            m.put("in a pit 3", (x, z) -> x >= 0 && x < w && z >= 0 && z < d ? F : F + 3);
            m.forEach((k, q) -> { Town u = Hills.land(q); l.add(new Case(n + ", " + k, u, Hills.put(u, t, at, F), w, d)); });
        });
        l.parallelStream().filter(c -> a.length == 0 || c.name.contains(a[0])).map(c -> {
            List<List<int[]>> how = List.of(with(c, 0, 0), with(c, 1, 1), with(c, 3, 3));
            StringBuilder b = new StringBuilder(String.format("%-18s", c.name));
            b.append(" | shake x"); for (List<int[]> q : how) b.append(String.format(Locale.ROOT, " %.2f", shake(c, q, 0)));
            b.append(" z"); for (List<int[]> q : how) b.append(String.format(Locale.ROOT, " %.2f", shake(c, q, 4)));
            for (double kg : new double[]{4, 19}) { b.append(" | ").append((int) kg).append(" kg:"); Set<Long> first = null; int most = 0; for (List<int[]> q : how) { Set<Long> s = own(c, Ruin.lost(c.t, q, new int[]{3, F, 4}, kg)); if (first == null) first = s; most = Math.max(most, Mark.apart(first, s)); b.append(" ").append(s.size()); } b.append(" (").append(most).append(")"); }
            List<int[]> q = how.get(2);
            b.append(" | dug beside: ").append(mined(c, q, p -> p[3] == 0 && p[1] >= F)).append(", dug under its free half: ").append(mined(c, q, p -> p[3] == 0 && p[1] < F && p[0] < c.w / 2));
            b.append(" | foot of the wall by the hill gone: ").append(mined(c, q, p -> p[3] == 1 && p[1] < F + 2 && p[0] >= c.w - 2)).append(", of the other: ").append(mined(c, q, p -> p[3] == 1 && p[1] < F + 2 && p[0] < 2));
            return b.append(" of ").append(c.house.size()).toString();
        }).toList().forEach(System.out::println);
    }
}
