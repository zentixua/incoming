package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Drawn houses with a charge inside, turned and mirrored all eight ways: the same blocks turned, by the new form and the older. Args: how many, seed, "law" to leave the older form out. -Dfar=true: a charge far off. */
final class Around {
    static Set<Long> lost(Map<Long, Stuff> of, int k, int[] c, double kg, boolean fresh) {
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        Map<Long, Long> back = new HashMap<>();
        of.forEach((q, s) -> { int[] p = Turned.at(q), b = Turned.turn(k, p[0], p[2]); t.set(b[0], p[1], b[1], s); at.add(new int[]{b[0], p[1], b[1]}); back.put(Town.key(b[0], p[1], b[1]), q); });
        int[] b = Turned.turn(k, c[0], c[2]);
        return (fresh ? Blown.burst(t, at, b[0], c[1], b[1], kg).stream().map(g -> back.get(Town.key(g.x(), g.y(), g.z()))) : Older.burst(t, at, b[0], c[1], b[1], kg).stream().map(g -> back.get(Town.key(g.x(), g.y(), g.z())))).collect(Collectors.toSet());
    }
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        long seed = Long.parseLong(a[1]);
        int forms = a.length > 2 ? 1 : 2;
        int[][] sum = new int[2][4];
        IntStream.range(0, n).parallel().forEach(j -> {
            Random r = new Random(seed * 1000003 + j);
            Map<Long, Stuff> of = new HashMap<>();
            int w = 5 + r.nextInt(7), d = r.nextInt(3) == 0 ? w : 5 + r.nextInt(7), storeys = 1 + r.nextInt(2), high = 3, y = 0;
            Stuff wall = Turned.WALL[r.nextInt(5)], floor = Turned.FLOOR[r.nextInt(5)];
            for (int q = 0; q < storeys; q++) {
                for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (x == 0 || z == 0 || x == w - 1 || z == d - 1) for (int h = 0; h < high; h++) of.put(Turned.key(x, y + h, z), h == 1 && (x + z) % 3 == 1 && !((x == 0 || x == w - 1) && (z == 0 || z == d - 1)) ? Stuffs.GLASS : wall);
                for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) of.put(Turned.key(x, y + high, z), floor);
                // a third are barns: posts of logs in the corners and under the middle, a door wide open
                if (j % 3 == 0) for (int h = 0; h < high; h++) { for (int x : new int[]{0, w / 2, w - 1}) for (int z : new int[]{0, d / 2, d - 1}) of.put(Turned.key(x, y + h, z), Stuffs.LOG); if (h < 2) for (int x = 1; x < 3; x++) of.remove(Turned.key(x, y + h, 0)); }
                y += high + 1;
            }
            int[] c = {1 + r.nextInt(w - 2), (high + 1) * r.nextInt(storeys) + r.nextInt(2), r.nextInt(3) == 0 && w == d ? 0 : 1 + r.nextInt(d - 2)};
            if (c[2] == 0) c[2] = c[0];
            double kg = Math.pow(19, r.nextDouble());
            // -Dfar=true: the charge 4 to 14 of its sizes off on any side, up to 900 kg: there its wave alone comes
            if (Boolean.getBoolean("far")) { kg = Math.pow(900, r.nextDouble()); double off = Math.cbrt(kg) * (4 + 10 * r.nextDouble()) + Math.max(w, d), way = 2 * Math.PI * r.nextDouble(); if (r.nextInt(4) == 0) way = Math.PI / 4 * r.nextInt(8); c = new int[]{(int) Math.rint(w / 2. + off * Math.cos(way)), r.nextInt(3), (int) Math.rint(d / 2. + off * Math.sin(way))}; }
            for (int f = 0; f < forms; f++) {
                Set<Long> one = lost(of, 0, c, kg, f == 0);
                if (!one.isEmpty()) synchronized (sum) { sum[f][3]++; }
                int runs = 0, most = 0;
                for (int k = 1; k < 8; k++) { Set<Long> o = lost(of, k, c, kg, f == 0), q = new HashSet<>(o), p = new HashSet<>(one); q.removeAll(one); p.removeAll(o); int m = q.size() + p.size(); if (m > 0) runs++; most = Math.max(most, m); }
                synchronized (sum) { sum[f][0] += runs; sum[f][1] = Math.max(sum[f][1], most); if (most > 0) sum[f][2]++; }
                if (most > 0) System.out.printf(Locale.ROOT, "  %d: %s form, %d by %d, %d storeys, %s, %s, %.2f kg at %d %d %d: %d of %d lost, %d of 7 ways other, by at most %d%n", j, f == 0 ? "new" : "older", w, d, storeys, wall.name(), floor.name(), kg, c[0], c[1], c[2], one.size(), of.size(), runs, most);
            }
        });
        for (int f = 0; f < forms; f++) System.out.printf("%s form: %d houses, seven ways each: other when turned %d of %d runs, in %d houses, worst %d blocks; something went in %d%n", f == 0 ? "new" : "older", n, sum[f][0], 7 * n, sum[f][2], sum[f][1], sum[f][3]);
    }
}
