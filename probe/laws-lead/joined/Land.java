package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** The same house on ground that is not listed and on 1, 3, 7 layers of soil that are, over a cellar too: blocks lost to a charge, to the very same blocks taken, and the limits of a shake. Args: seed of T2's scenes. */
final class Land {
    /** Everything lifted by so many layers of soil; with a cellar under the middle of the lowest but one. */
    static Town on(Town t, List<int[]> at, int layers, boolean cellar) {
        Town u = new Town();
        int lx = at.stream().mapToInt(p -> p[0]).min().orElse(0) - 2, hx = at.stream().mapToInt(p -> p[0]).max().orElse(0) + 2, lz = at.stream().mapToInt(p -> p[2]).min().orElse(0) - 2, hz = at.stream().mapToInt(p -> p[2]).max().orElse(0) + 2;
        // the land is as high all round; only what is under the house is listed
        if (layers > 0) u.box(-40, 0, -40, 70, layers - 1, 60, Stuffs.SOIL);
        if (cellar) u.box((lx + hx) / 2 - 1, 0, (lz + hz) / 2 - 1, (lx + hx) / 2 + 1, layers - 3, (lz + hz) / 2 + 1, Stuff.AIR);
        for (int[] p : at) u.set(p[0], p[1] + layers, p[2], t.at(p[0], p[1], p[2]));
        return u;
    }
    static List<int[]> under(Town u, int layers) {
        List<int[]> at = Trial.blocks(u, -2, layers, -2, 60, 80, 60), l = new ArrayList<>(at);
        int hx = at.stream().mapToInt(p -> p[0]).max().orElse(0) + 2, hz = at.stream().mapToInt(p -> p[2]).max().orElse(0) + 2;
        l.addAll(Trial.blocks(u, -2, 0, -2, hx, layers - 1, hz));
        return l;
    }
    static Set<Long> lost(Town u, int layers, int[] c, double kg) { return Blown.burst(u, under(u, layers), c[0], c[1] + layers, c[2], kg).stream().filter(g -> g.y() >= layers).map(g -> Town.key(g.x(), g.y() - layers, g.z())).collect(Collectors.toSet()); }
    static double shake(Town u, int layers, int way) {
        List<int[]> at = under(u, layers);
        long all = at.stream().filter(p -> p[1] >= layers).count();
        for (double g = .02; g < 6; g *= 1.01) { Stand s = Blown.stand(u, at); s.shake(g, way); int n = 0; for (int i = 0; i < s.n; i++) if (!s.here[i] && s.y[i] >= layers) n++; if (2 * n > all) return g; }
        return 6;
    }
    public static void main(String[] a) {
        int[][] how = {{0, 0}, {1, 0}, {3, 0}, {7, 0}, {7, 1}};
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        List<String> out = IntStream.range(0, sc.size() * 3).parallel().mapToObj(i -> {
            Mark.Scene q = sc.get(i / 3);
            double kg = new double[]{2.3, 8, 19}[i % 3];
            List<Set<Long>> l = Arrays.stream(how).map(h -> lost(on(q.town(), q.at(), h[0], h[1] == 1), h[0], q.charge(), kg)).toList();
            int most = l.stream().mapToInt(s -> Mark.apart(l.get(0), s)).max().orElse(0);
            return (most > Math.max(2, .01 * l.get(0).size()) ? "OUT " : "ok  ") + String.format(Locale.ROOT, "%-44s %4.1f kg: %s lost, at most %d other blocks", q.name(), kg, l.stream().map(s -> "" + s.size()).collect(Collectors.joining(" ")), most);
        }).toList();
        out.forEach(System.out::println);
        System.out.println(out.stream().filter(s -> s.startsWith("ok")).count() + " of " + out.size() + " the same on ground, on 1, 3, 7 layers of listed soil, and on 7 with a cellar in them");
        for (int b = 0; b < 16; b += 4) { Mark.Scene q = sc.get(b); System.out.println(q.name().split(",")[0] + ", half of it gone in a shake of " + Arrays.stream(how).parallel().map(h -> String.format(Locale.ROOT, "%.2f", shake(on(q.town(), q.at(), h[0], h[1] == 1), h[0], 0))).collect(Collectors.joining(" ")) + " g"); }
    }
}
