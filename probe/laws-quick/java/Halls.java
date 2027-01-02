package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** The shapes the large cells were not made on: long halls, round houses, a hall of many small rooms, a house all of one room, a cellar; each by the metre grid to the end and by large cells after it has done its part. Args: charges. */
final class Halls {
    static Town hall(int l, int w, int h, Stuff wall, Stuff roof, int windows) { Town t = new Town(); for (int x = 0; x < l; x++) for (int z = 0; z < w; z++) { for (int y = 0; y < h; y++) if (x == 0 || z == 0 || x == l - 1 || z == w - 1) if (!(windows > 0 && y == 1 + h / 4 && x % windows == 2)) t.set(x, y, z, wall); t.set(x, h, z, roof); } t.set(0, 0, w / 2, Stuff.AIR); t.set(0, 1, w / 2, Stuff.AIR); return t; }
    static Town round(int r, int storeys, Stuff wall, Stuff floor, boolean dome) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) { double d = Math.hypot(x, z); int y = 4 * s; if (d < r + .5) { if (d >= r - .5) { for (int k = 0; k < 3; k++) if (!(k == 1 && (x == 0 || z == 0))) t.set(x, y + k, z, wall); } if (!(dome && s == storeys - 1)) t.set(x, y + 3, z, floor); } }
        if (dome) for (int y = 0; y <= r; y++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) { double d = Math.sqrt(x * x + z * z + y * y); if (d < r + .5 && d >= r - .5) t.set(x, 4 * storeys - 1 + y, z, wall); }
        t.set(r, 0, 0, Stuff.AIR); t.set(r, 1, 0, Stuff.AIR);
        return t;
    }
    static Town cells(int a, int b, Stuff wall, Stuff roof) { Town t = new Town(); for (int x = 0; x <= 4 * a; x++) for (int z = 0; z <= 4 * b; z++) { if (x % 4 == 0 || z % 4 == 0) for (int y = 0; y < 3; y++) if (!(y < 2 && (x % 4 == 2 && z % 4 == 0 && z > 0 || z % 4 == 2 && x % 4 == 0 && x > 0))) t.set(x, y, z, wall); t.set(x, 3, z, roof); } return t; }
    public static void main(String[] a) {
        Object[][] of = {{"brick hall 60 long", hall(60, 9, 5, Stuffs.BRICK, Stuffs.BOARDS, 6), new int[][]{{4, 0, 4}, {30, 0, 4}}}, {"stone hall 40 long, no window", hall(40, 7, 6, Stuffs.MASONRY, Stuffs.CONCRETE, 0), new int[][]{{3, 0, 3}, {20, 0, 2}}},
            {"concrete hall 90 long", hall(90, 11, 6, Stuffs.CONCRETE, Stuffs.CONCRETE, 5), new int[][]{{5, 0, 5}, {45, 0, 8}}}, {"wooden hall 30 long", hall(30, 12, 7, Stuffs.BOARDS, Stuffs.BOARDS, 4), new int[][]{{6, 0, 6}}},
            {"round brick house, two storeys", round(7, 2, Stuffs.BRICK, Stuffs.BOARDS, false), new int[][]{{0, 0, 0}, {4, 4, 1}}}, {"round stone tower, four", round(4, 4, Stuffs.MASONRY, Stuffs.BOARDS, false), new int[][]{{0, 0, 0}, {1, 8, 1}}}, {"brick dome", round(8, 1, Stuffs.BRICK, Stuffs.BRICK, true), new int[][]{{0, 0, 0}, {5, 0, 2}}},
            {"thirty small brick rooms", cells(6, 5, Stuffs.BRICK, Stuffs.BOARDS), new int[][]{{2, 0, 2}, {14, 0, 10}}}, {"one great wooden room", hall(20, 18, 8, Stuffs.BOARDS, Stuffs.BOARDS, 3), new int[][]{{10, 0, 9}}}};
        int n = Integer.parseInt(a[0]);
        record Job(String name, Town t, List<int[]> at, int[] c) {}
        List<Job> jobs = new ArrayList<>();
        for (Object[] o : of) for (int[] c : (int[][]) o[2]) jobs.add(new Job(o[0] + " " + Arrays.toString(c), (Town) o[1], Trial.blocks((Town) o[1]), c));
        double[] hand = {1e9, Blown.HAND, 1e9}, fine = {1, 1, .5};
        List<List<Set<Long>>> got = new ArrayList<>();
        StringBuilder took = new StringBuilder();
        for (int f = 0; f < 3; f++) { Blown.HAND = hand[f]; double ff = fine[f]; long z = System.nanoTime(); got.add(IntStream.range(0, jobs.size() * n).parallel().mapToObj(i -> { Job j = jobs.get(i / n); return Mark.keys(Joined.lost(j.t, j.at, null, j.c, Math.pow(19, (i % n + .5) / n), 0, ff)); }).toList()); took.append(String.format(Locale.ROOT, " %.0f s", (System.nanoTime() - z) / 1e9)); }
        double delta = Math.log(19) / n, e1 = 0, e2 = 0; int live = 0, b1 = 0, b2 = 0;
        for (int j = 0; j < jobs.size(); j++) {
            List<List<Set<Long>>> g = new ArrayList<>(); for (List<Set<Long>> l : got) g.add(l.subList(j * n, j * n + n));
            double k = Mark.K(g.get(0)), x = 0, y = 0; int p = 0, q = 0;
            for (int i = 0; i < n; i++) { x += Mark.D(g.get(0).get(i), g.get(1).get(i)); y += Mark.D(g.get(0).get(i), g.get(2).get(i)); p += Mark.apart(g.get(0).get(i), g.get(1).get(i)); q += Mark.apart(g.get(0).get(i), g.get(2).get(i)); }
            x *= 100 * delta / Math.max(1, k); y *= 100 * delta / Math.max(1, k); b1 += p; b2 += q;
            boolean alive = k >= Math.max(40, jobs.get(j).at.size() / 20.);
            if (alive) { live++; e1 += x; e2 += y; }
            System.out.printf(Locale.ROOT, "%-46s %s large cells %5.2f %%, %4d blocks; half the step %5.2f %%, %4d | metre grid %s | large %s%n", jobs.get(j).name, alive ? "live" : "dead", x, p, y, q, g.get(0).stream().map(v -> "" + v.size()).collect(Collectors.joining(" ")), g.get(1).stream().map(v -> "" + v.size()).collect(Collectors.joining(" ")));
        }
        System.out.printf(Locale.ROOT, "LIVE %d: large cells %.2f %% of the charge from the metre grid, %d blocks; half the step %.2f %%, %d blocks; all runs of each:%s%n", live, e1 / live, b1, e2 / live, b2, took);
    }
}
