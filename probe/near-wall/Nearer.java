package ua.zentix.destruction.law;

import java.util.*;

/**
 * The flats of {@code six drone}, a charge before a window or a pier of them at growing distance, in the open and in a room: what goes, pushed and fallen. args: kg,... ; "told": what each block near the charge has had.
 * probe/near-wall/run.sh [args]
 */
final class Nearer {
    static long key(int x, int y, int z) { return (long) (x + 1000) << 40 | (long) (y + 1000) << 20 | z + 1000; }
    final Map<Long, Stuff> is = new HashMap<>();
    final List<int[]> blocks = new ArrayList<>();
    void put(int x, int y, int z, Stuff s) { if (is.put(key(x, y, z), s) == null) blocks.add(new int[]{x, y, z}); }
    Cells cells(Set<Long> cut) { return (x, y, z) -> y < 0 ? Stuff.UNKNOWN : cut.contains(key(x, y, z)) ? Stuff.AIR : is.getOrDefault(key(x, y, z), Stuff.AIR); }
    static Nearer flats(int w, int d, int storeys, boolean windows) {
        Nearer f = new Nearer();
        for (int n = 0; n < storeys; n++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = side || x % 8 == 0 && z != d / 2;
            for (int k = 0; k < 3; k++) if (wall) f.put(x, 4 * n + k, z, windows && side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Stuffs.GLASS : Stuffs.BRICK);
            f.put(x, 4 * n + 3, z, n == storeys - 1 ? Stuffs.ROOF : Stuffs.CONCRETE);
        }
        return f;
    }
    static String run(Nearer f, int x, int y, int z, double kg, Set<Long> cut, boolean told, int... in) {
        Cells c = f.cells(cut);
        List<int[]> l = new ArrayList<>(f.blocks);
        l.removeIf(p -> cut.contains(key(p[0], p[1], p[2])));
        long t0 = System.nanoTime();
        Blown b = Blown.begin(c, Blown.stand(c, l), in.length == 0 ? new int[]{x, y, z} : new int[]{x, y, z, in[0], in[1], in[2]}, kg, 1);
        b.on(Double.MAX_VALUE);
        List<Blown.Gone> g = b.answer();
        Map<String, int[]> by = new TreeMap<>();
        double last = 0;
        for (Blown.Gone o : g) { by.computeIfAbsent(c.at(o.x(), o.y(), o.z()).name(), k -> new int[2])[o.fell() ? 1 : 0]++; last = Math.max(last, o.when()); }
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%5d gone", g.size()));
        by.forEach((k, v) -> s.append(String.format(" | %s %d+%d", k, v[0], v[1])));
        s.append(String.format(Locale.ROOT, " | last %.2f s, %d ms", last, (System.nanoTime() - t0) / 1000000));
        if (told) for (int i = 0; i < b.s.n; i++) if (b.s.z[i] == 0 && Math.abs(b.s.x[i] - x) < 4 && Math.abs(b.s.y[i] - y) < 3) s.append(String.format(Locale.ROOT, "%n      (%d,%d %s) %.0f kPa %.0f Pa s%s", b.s.x[i], b.s.y[i], c.at(b.s.x[i], b.s.y[i], 0).name(), b.most[6 * i + 5] / 1000, b.had[6 * i + 5], b.broken[i] ? " gone at " + b.when[i] : ""));
        // the same by the law of several charges, which the game asks
        int[] bx = l.stream().mapToInt(p -> p[0]).toArray(), by2 = l.stream().mapToInt(p -> p[1]).toArray(), bz = l.stream().mapToInt(p -> p[2]).toArray();
        Many m = new Many(c, new Stand(c, bx, by2, bz), List.of(new Many.Charge(x, y, z, kg, 0, List.of(), in.length == 0 ? new Many.At(0, 0, 0) : new Many.At(in[0], in[1], in[2]))), 1);
        m.work();
        Map<String, int[]> two = new TreeMap<>();
        for (Blown.Gone o : m.answer()) two.computeIfAbsent(c.at(o.x(), o.y(), o.z()).name(), k -> new int[2])[o.fell() ? 1 : 0]++;
        s.append(" || many");
        two.forEach((k, v) -> s.append(String.format(" %s %d+%d", k, v[0], v[1])));
        return s.toString();
    }
    public static void main(String[] a) {
        boolean told = Arrays.asList(a).contains("told");
        Nearer f = flats(25, 13, 6, true);
        // as the game gives it: on the pane, which it has cut by touch
        List<Runnable> jobs = new ArrayList<>();
        for (String k : a.length > 0 && !a[0].equals("told") ? a[0].split(",") : new String[]{"50"}) {
            double kg = Double.parseDouble(k);
            jobs.add(() -> System.out.println(k + " kg on the pane, pane cut   " + run(f, 10, 9, -1, kg, Set.of(key(10, 9, 0)), told)));
            for (int q : new int[]{-5, -3, 0, 3, 5, 7}) for (boolean w : new boolean[]{false, true}) jobs.add(() -> System.out.println(k + " kg " + (w ? "at the window, pane cut" : "at the pier") + String.format(Locale.ROOT, " %.2f m off ", .5 - q / 16.) + run(f, w ? 10 : 12, 9, -1, kg, w ? Set.of(key(10, 9, 0)) : Set.of(), told, 0, 0, q)));
            for (int q : new int[]{-5, 0, 3, 7}) jobs.add(() -> System.out.println(k + " kg at the pier, its block cut" + String.format(Locale.ROOT, " %.2f m off ", .5 - q / 16.) + run(f, 12, 9, -1, kg, Set.of(key(12, 9, 0)), told, 0, 0, q)));
            for (int d : new int[]{1, 2, 3, 4, 6, 9, 14}) { jobs.add(() -> System.out.println(k + " kg at the window, " + d + " off   " + run(f, 10, 9, -d, kg, Set.of(), told))); }
            for (int d : new int[]{1, 2, 3, 4, 6, 9}) { jobs.add(() -> System.out.println(k + " kg at the pier,   " + d + " off   " + run(f, 12, 9, -d, kg, Set.of(), told))); }
            jobs.add(() -> System.out.println(k + " kg in the room          " + run(f, 11, 9, 3, kg, Set.of(), told)));
        }
        jobs.parallelStream().forEach(Runnable::run);
    }
}
