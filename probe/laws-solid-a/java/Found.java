package ua.zentix.destruction.law;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** The game's own buildings (folder of texts made from the client's jar, see run.sh) and builds no law allows: does anything fall untouched, and how much when one block is mined. This law beside today's. */
final class Found {
    record One(String name, Town t, List<int[]> at) {}
    static One read(Path p) throws IOException {
        List<String> lines = Files.readAllLines(p);
        int low = lines.stream().mapToInt(l -> Integer.parseInt(l.split(" ")[1])).min().orElse(0);
        int[] wide = new int[4];
        for (String l : lines) { int y = Integer.parseInt(l.split(" ")[1]) - low; if (y < 4) wide[y]++; }
        for (int y = 0; y < 3 && wide[y] * 3 < wide[y + 1]; y++) low++;
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        for (String l : lines) {
            String[] w = l.split(" ");
            Stuff s = Names.of(w[3]);
            int[] b = {Integer.parseInt(w[0]), Integer.parseInt(w[1]) - low, Integer.parseInt(w[2])};
            if (s.form() == Stuff.Form.VOID) continue;
            t.set(b[0], b[1], b[2], s);
            if (b[1] >= 0) at.add(b);
        }
        return new One(p.getFileName().toString().replace(".txt", ""), t, at);
    }
    static One one(String n, Town t) { return new One(n, t, Look.blocks(t)); }
    static List<One> wild() {
        Stuff c = Stuffs.CONCRETE, b = Stuffs.BRICK, w = Stuffs.BOARDS;
        Town cone = new Town();
        for (int y = 0; y < 14; y++) cone.box(20 - y, y, 20 - y, 20 + y, y, 20 + y, b);
        return List.of(one("~plaza 41x41 on one post", new Town().box(20, 0, 20, 20, 9, 20, c).box(0, 10, 0, 40, 10, 40, c)), one("~bridge one wide, 80 long", new Town().box(0, 0, 0, 0, 8, 0, b).box(79, 0, 0, 79, 8, 0, b).box(0, 9, 0, 79, 9, 0, b)),
            one("~roof of boards 41x41 on 4 corners", new Town().box(0, 0, 0, 0, 5, 0, w).box(40, 0, 0, 40, 5, 0, w).box(0, 0, 40, 0, 5, 40, w).box(40, 0, 40, 40, 5, 40, w).box(0, 6, 0, 40, 6, 40, w)), one("~pyramid on its point", cone),
            one("~house in the air", new Town().box(10, 20, 10, 25, 20, 25, c).box(10, 21, 10, 25, 24, 10, b).box(10, 21, 25, 25, 24, 25, b).box(10, 25, 10, 25, 25, 25, w)), one("~tower 9x9x120 on a post", new Town().box(4, 0, 4, 4, 5, 4, c).box(0, 6, 0, 8, 125, 8, b).box(1, 7, 1, 7, 124, 7, Stuff.AIR)),
            one("~arm 30 out of a tower", new Town().box(0, 0, 0, 4, 30, 4, b).box(5, 25, 2, 34, 25, 2, b)), one("~free stair 3 wide, 16 high", Scenes.stair()), one("~plaza 21x21 of stone", Scenes.plaza()), one("~flats", Buildings.flats()), one("~lobby of 8 storeys", Buildings.lobby(8, c)));
    }
    public static void main(String[] a) throws IOException {
        boolean wild = a[0].equals("wild");
        List<One> all = new ArrayList<>();
        if (wild) all.addAll(wild()); else try (var s = Files.list(Path.of(a[0]))) { for (Path p : s.sorted().toList()) { One o = read(p); if (o.at.size() >= 60) all.add(o); } }
        int many = Integer.parseInt(a[1]);
        long[] ns = new long[2];
        List<String> big = Collections.synchronizedList(new ArrayList<>());
        List<int[]> rows = all.parallelStream().map(o -> {
            Bear s = new Bear(o.t, o.at);
            for (int k = 0; k < 2 / s.dt; k++) s.turn();
            List<int[]> low = new ArrayList<>();
            // wild ones are mined beside what carries them most, the rest anywhere near the ground
            if (wild) {
                Integer[] by = IntStream.range(0, s.n).boxed().toArray(Integer[]::new);
                double[] bears = new double[s.n];
                for (int k = 0; k < s.m; k++) for (int c = 4 * k; c < 4 * k + 4; c++) { double p = s.pull[c] - 4 * 0; bears[s.b[k]] = Math.max(bears[s.b[k]], p); if (s.a[k] >= 0) bears[s.a[k]] = Math.max(bears[s.a[k]], p); }
                Arrays.sort(by, Comparator.comparingDouble(i -> -bears[i]));
                // the post itself is no fair question: what only it holds falls
                for (int i : by) { if (low.size() == many) break; int beside = 0; for (int k = s.first[i]; k < s.first[i + 1]; k++) beside++; if (beside > 2) low.add(new int[]{s.x[i], s.y[i], s.z[i]}); }
            } else for (int[] b : o.at) if (b[1] < 5 && o.t.at(b[0], b[1], b[2]).solid()) low.add(b);
            int[] r = new int[10];
            r[0] = s.fell.size(); r[1] = s.n;
            int top = 0, topA = 0;
            for (int i = 0; i < many && !low.isEmpty(); i++) {
                int[] b = wild ? low.get(i % low.size()) : low.get((int) (Break.hash(i, 7, 3) * low.size()));
                long z = System.nanoTime();
                Bear m = new Bear(o.t, o.at);
                m.mine(List.of(m.at(b[0], b[1], b[2])));
                m.run(.5, 30);
                long z1 = System.nanoTime();
                Removals q = new Removals();
                q.add(b[0], b[1], b[2], 0, 0, 0, false, false);
                int f = Fall.after(o.t, q, 48).fell.size();
                long z2 = System.nanoTime();
                synchronized (ns) { ns[0] += z1 - z; ns[1] += z2 - z1; }
                int g = m.fell.size();
                r[2]++; if (g == 0) r[3]++; if (g > 8) r[4]++; if (g > m.n / 2) r[5]++; if (f == 0) r[6]++; if (f > 8) r[7]++; if (f > m.n / 2) r[8]++;
                top = Math.max(top, g); topA = Math.max(topA, f);
                if (!wild && g > 8) big.add(String.format("%s %s: %d of %d (today's law %d)", o.name, Arrays.toString(b), g, m.n, f));
            }
            if (wild || r[0] > 0) big.add(String.format("%-36s %5d blocks: untouched %d fall; one block mined beside its hold, %d times: most that falls %d, today's law %d", o.name, s.n, r[0], r[2], top, topA));
            return r;
        }).toList();
        int[] t = new int[10];
        for (int[] r : rows) for (int k = 0; k < 10; k++) t[k] += r[k];
        big.stream().sorted().limit(40).forEach(System.out::println);
        System.out.printf(Locale.ROOT, "%d buildings, %d blocks: untouched %d fall. One block mined %d times: nothing falls %.1f %% (today's law %.1f), over 8 blocks %.2f %% (%.2f), over half %d (%d); %.1f ms a look with the rest before it (today's %.1f), four at once%n", rows.size(), t[1], t[0], t[2], 100. * t[3] / t[2], 100. * t[6] / t[2], 100. * t[4] / t[2], 100. * t[7] / t[2], t[5], t[8], ns[0] / 1e6 / t[2], ns[1] / 1e6 / t[2]);
    }
}
