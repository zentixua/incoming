package ua.zentix.destruction.law;

import java.util.*;

/** The same building in another order, turned, mirrored, shifted: must lose the same. Turn tries [joined]. */
final class Turn {
    static Set<String> lost(Site w, int[] take, int[] charge, double kg, long shuffle, boolean joined) {
        List<int[]> l = w.list();
        Collections.shuffle(l, new Random(shuffle));
        Set<String> s = new TreeSet<>();
        for (int[] p : joined ? Joined.lost(w.t, l, take, charge, kg, 0, 1) : Door.lost(w.t, l, take, charge, kg, 0, 1)) s.add(p[0] + " " + p[1] + " " + p[2]);
        return s;
    }
    static int off(Set<String> one, Set<String> other, int turns, boolean mirror, int dx, int dz) {
        int off = 0;
        Set<String> m = new TreeSet<>();
        for (String q : one) { int[] p = Arrays.stream(q.split(" ")).mapToInt(Integer::parseInt).toArray(); p = Site.move(p, turns, mirror, dx, dz); m.add(p[0] + " " + p[1] + " " + p[2]); }
        for (String q : m) if (!other.contains(q)) off++;
        for (String q : other) if (!m.contains(q)) off++;
        return off;
    }
    public static void main(String[] a) {
        // pane beside a wall's edge: a flood that begins at one or at the other
        int differ = 0;
        Set<Integer> ends = new TreeSet<>();
        for (int k = 0; k < 20; k++) { Site w = new Site().box(0, 0, 0, 0, 5, 0, Site.S).set(1, 6, 0, Site.G); ends.add(lost(w, new int[]{0, 0, 0, 0, 2, 0}, null, 0, k, false).size()); }
        System.out.println("pane on a post's edge, post cut, 20 orders of the same list: lost " + ends);
        ends.clear();
        for (int k = 0; k < 20; k++) {
            Site w = new Site().box(0, 0, 0, 6, 0, 6, Site.S);
            // a glass canopy laid aslant on posts
            for (int z = 0; z <= 6; z++) { w.box(0, 1, z, 0, 3, z, Site.S); for (int i = 1; i <= 3; i++) w.set(i, 3 + i, z, Site.G); }
            ends.add(lost(w, new int[]{0, 1, 0, 0, 3, 6}, null, 0, k, false).size());
        }
        System.out.println("a slant of glass on a wall, the wall mined, 20 orders: lost " + ends);
        int tries = Integer.parseInt(a[0]);
        boolean joined = a.length > 1;
        long from = System.nanoTime();
        List<Map.Entry<String, Site>> of = new ArrayList<>(Site.all().entrySet());
        if (joined) of.removeIf(e -> e.getValue().at.size() > 600 || e.getKey().contains("sky") || e.getKey().contains("island"));
        int runs = 0, worst = 0;
        for (int k = 0; k < tries && System.nanoTime() - from < 85e9; k++) {
            Random r = new Random(k * 31L + 7);
            var e = of.get(r.nextInt(of.size()));
            List<int[]> l = e.getValue().list();
            int[] p = l.get(r.nextInt(l.size()));
            int[] take = joined || r.nextBoolean() ? null : new int[]{p[0] - r.nextInt(4), p[1] - r.nextInt(3), p[2] - r.nextInt(4), p[0] + r.nextInt(4), p[1] + r.nextInt(3), p[2] + r.nextInt(4)}, charge = null;
            double kg = 1 + r.nextInt(joined ? 6 : 19);
            if (take == null) for (int q = 0; q < 50 && charge == null; q++) { int[] c = {p[0] + r.nextInt(5) - 2, Math.max(0, p[1] + r.nextInt(3) - 1), p[2] + r.nextInt(5) - 2}; if (e.getValue().t.at(c[0], c[1], c[2]).form() == Stuff.Form.VOID) charge = c; }
            if (take == null && charge == null) continue;
            Set<String> one = lost(e.getValue(), take, charge, kg, 1, joined);
            for (int v = 0; v < (joined ? 3 : 4); v++) {
                int turns = v == 0 && !joined ? 0 : joined ? v : 1 + r.nextInt(3), dx = joined && v == 0 ? 0 : r.nextInt(30), dz = joined && v == 0 ? 0 : r.nextInt(30);
                boolean mirror = v > 1;
                Site m = e.getValue().moved(turns, mirror, dx, dz);
                int[] t2 = null, c2 = charge == null ? null : Site.move(charge, turns, mirror, dx, dz);
                if (take != null) { int[] x = Site.move(new int[]{take[0], take[1], take[2]}, turns, mirror, dx, dz), y = Site.move(new int[]{take[3], take[4], take[5]}, turns, mirror, dx, dz); t2 = new int[]{Math.min(x[0], y[0]), x[1], Math.min(x[2], y[2]), Math.max(x[0], y[0]), y[1], Math.max(x[2], y[2])}; }
                int off = off(one, lost(m, t2, c2, kg, k + v, joined), turns, mirror, dx, dz);
                runs++;
                worst = Math.max(worst, off);
                if (off > 0 && differ++ < 12) System.out.printf("  differs by %d of %d lost: %s take %s charge %s kg %.0f turns %d mirror %b shift %d %d%n", off, one.size(), e.getKey(), Arrays.toString(take), Arrays.toString(charge), kg, turns, mirror, dx, dz);
            }
        }
        System.out.printf("%s: %d runs, %d differ, worst %d blocks%n", joined ? "joined" : "solid and its stand-in blast", runs, differ, worst);
    }
}
