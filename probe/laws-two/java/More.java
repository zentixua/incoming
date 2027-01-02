package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** More never does less: some charges at a building, and the same with one more. Two small cases first (#1797), then pairs drawn by chance; told where one charge more takes less by over 2 % of the building. Args: pairs from, to. */
final class More {
    static int goes(Town t, List<Many.Charge> l) { return Many.burst(t, Trial.blocks(t), l).size(); }
    static Many.Charge c(int x, int y, int z, double kg, double at) { return new Many.Charge(x, y, z, kg, at); }
    static Town stair() { Town t = new Town(); for (int y = 0; y < 17; y++) t.box(Math.max(0, y - 1), y, 0, Math.min(15, y), y, 2, Stuffs.MASONRY); return t; }
    static Town house(int w, int d, int storeys, Stuff wall, Stuff floor) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, w - 1, y + 2, d - 1, wall).box(1, y, 1, w - 2, y + 2, d - 2, Stuff.AIR).box(0, y + 3, 0, w - 1, y + 3, d - 1, floor);
            for (int x = 2; x < w - 2; x += 3) { t.set(x, y + 1, 0, Stuffs.GLASS); t.set(x, y + 1, d - 1, Stuffs.GLASS); }
        }
        return t.box(w / 2, 0, 0, w / 2, 1, 0, Stuff.AIR);
    }
    static void tells(String n, Town t, Many.Charge a, Many.Charge b) { System.out.printf(Locale.ROOT, "%s of %d: the first %d, the second %d, both at once %d, the second 5 ms later %d%n", n, Trial.blocks(t).size(), goes(t, List.of(a)), goes(t, List.of(b)), goes(t, List.of(a, b)), goes(t, List.of(a, c(b.x(), b.y(), b.z(), b.kg(), .005)))); }
    public static void main(String[] a) {
        tells("free stair", stair(), c(-3, 0, -1, 8, 0), c(11, 0, 2, 19, 0));
        tells("cabin", house(8, 7, 1, Stuffs.BOARDS, Stuffs.BOARDS), c(6, 0, 2, 1, 0), c(4, 0, 9, 19, 0));
        int from = Integer.parseInt(a[0]), to = Integer.parseInt(a[1]);
        double[] by = IntStream.range(from, to).parallel().mapToDouble(k -> {
            Random r = new Random(k * 7919L + 13);
            int kind = r.nextInt(5), w = 7 + r.nextInt(5), d = 7 + r.nextInt(4);
            Stuff wall = new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.MASONRY}[r.nextInt(3)];
            Town t = kind == 0 ? stair() : house(w, d, 1 + kind / 3, wall, r.nextBoolean() ? Stuffs.BOARDS : wall);
            int wide = kind == 0 ? 16 : w, deep = kind == 0 ? 3 : d, n = 1 + r.nextInt(2);
            boolean once = r.nextInt(4) > 0;
            List<Many.Charge> l = new ArrayList<>();
            while (l.size() <= n) { int x = r.nextInt(wide + 8) - 4, y = r.nextInt(3) == 0 ? 1 : 0, z = r.nextInt(deep + 8) - 4; if (t.at(x, y, z) == Stuff.AIR) l.add(c(x, y, z, new double[]{1, 4, 8, 19}[r.nextInt(4)], once ? 0 : .05 * r.nextInt(12))); }
            int some = goes(t, l.subList(0, n)), all = goes(t, l), size = Trial.blocks(t).size();
            double less = 100. * (some - all) / size;
            if (less > 2) System.out.println("  " + k + " " + (kind == 0 ? "stair" : w + " x " + d + ", " + (1 + kind / 3) + " storeys, " + wall.name()) + ": " + n + " take " + some + " of " + size + ", one more " + all + (once ? "" : ", apart in time"));
            return less;
        }).toArray();
        System.out.printf(Locale.ROOT, "one more takes less by over 2 %% in %d of %d, the worst by %.0f %%%n", Arrays.stream(by).filter(q -> q > 2).count(), to - from, Arrays.stream(by).max().orElse(0));
    }
}
