package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The buildings of expected.md: `cuts` or `charges`; each against what was written down before. */
final class Twenty {
    record Cut(String name, Town t, int[] box, double from, double to) {}
    record Blow(String name, Town t, int[] at, double[] band) {}
    static final Stuff W = Stuffs.BOARDS, L = Stuffs.LOG, B = Stuffs.BRICK, M = Stuffs.MASONRY, C = Stuffs.CONCRETE;

    static List<Cut> cuts() {
        Town cabin = Scenes.cabin(W, L, W), plaza = Scenes.plaza(), stair = Scenes.stair(), chimney = Scenes.chimney(), air = Scenes.aloft();
        List<Cut> l = new ArrayList<>(List.of(
            new Cut("c1 cabin, one block", cabin, new int[]{2, 0, 0, 2, 0, 0}, 0, 0), new Cut("c2 cabin, its front", cabin, new int[]{1, 0, 0, 7, 3, 0}, 0, 25),
            new Cut("c3 hall, a corner", Scenes.hall(), new int[]{0, 0, 0, 2, 4, 2}, 0, 10)));
        for (int h = 0; h < 3; h++) { String s = new String[]{"wood", "brick", "stone"}[h]; l.add(new Cut("c4 home of " + s + ", one block", Scenes.home(h), new int[]{2, 0, 0, 2, 0, 0}, 0, 0)); l.add(new Cut("c5 home of " + s + ", a room's front", Scenes.home(h), new int[]{1, 0, 0, 7, 3, 0}, 0, 35)); }
        l.addAll(List.of(
            new Cut("c6 five storeys, one post", Scenes.storeys(), new int[]{0, 0, 0, 0, 3, 0}, 0, 2), new Cut("c7 five storeys, a corner's posts", Scenes.storeys(), new int[]{0, 0, 0, 5, 3, 5}, 0, 60),
            new Cut("c8 tower, half its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}, 50, 100), new Cut("c9 tower, one block", Buildings.tower(), new int[]{0, 0, 2, 0, 0, 2}, 0, 0),
            new Cut("c10 bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}, 15, 30), new Cut("c11 mast, its middle", Scenes.mast(), new int[]{0, 12, 0, 0, 12, 0}, 45, 50),
            new Cut("c12 barn, a post", Scenes.barn(), new int[]{0, 0, 8, 0, 3, 8}, 0, 10), new Cut("c13 stair, an edge block", stair, new int[]{0, 3, 3, 0, 3, 3}, 0, 10), new Cut("c13 stair, an edge block behind", stair, new int[]{0, 2, 3, 0, 2, 3}, 0, 10), new Cut("c13 stair, in its first step", stair, new int[]{0, 0, 1, 0, 0, 1}, 0, 10),
            new Cut("c14 stair, a step", stair, new int[]{0, 4, 4, 2, 4, 5}, 65, 80), new Cut("c15 plaza, its rim", plaza, new int[]{0, 8, 10, 0, 8, 10}, 0, 2), new Cut("c16 plaza, beside the post", plaza, new int[]{11, 8, 10, 11, 8, 10}, 0, 10),
            new Cut("c17 plaza, the post's foot", plaza, new int[]{10, 0, 10, 10, 0, 10}, 90, 100), new Cut("c18 house in the air, one block", air, new int[]{3, 20, 3, 3, 20, 3}, 0, 1), new Cut("c19 house in the air, cut across", air, new int[]{3, 20, 0, 3, 24, 6}, 20, 50),
            new Cut("c20 arch, its keystones", Scenes.arch(), new int[]{7, 7, 0, 7, 8, 4}, 20, 80), new Cut("c21 chimney, a side block", chimney, new int[]{0, 0, 1, 0, 0, 1}, 0, 5), new Cut("c22 chimney, two deep", chimney, new int[]{0, 0, 0, 1, 0, 2}, 80, 100),
            new Cut("c23 tank, a leg", Scenes.tank(), new int[]{1, 0, 1, 1, 3, 1}, 0, 100), new Cut("c24 row, a party wall", Scenes.row(), new int[]{14, 0, 1, 14, 2, 7}, 0, 25)));
        return l;
    }

    static List<Blow> blows() {
        return List.of(
            new Blow("b1 cabin of wood", Scenes.cabin(W, L, W), new int[]{4, 1, 3}, new double[]{30, 100, 50, 100, 70, 100}), new Blow("b2 cabin of brick", Scenes.cabin(B, B, C), new int[]{4, 1, 3}, new double[]{0, 60, 30, 100, 60, 100}), new Blow("b3 cabin of stone", Scenes.cabin(M, M, W), new int[]{4, 1, 3}, new double[]{0, 50, 20, 100, 50, 100}),
            new Blow("b4 hall of wood", Scenes.hall(), new int[]{5, 1, 8}, new double[]{5, 80, 30, 100, 60, 100}), new Blow("b5 home of wood", Scenes.home(0), new int[]{4, 1, 5}, new double[]{2, 40, 20, 100, 50, 100}), new Blow("b6 home of brick", Scenes.home(1), new int[]{4, 1, 5}, new double[]{0, 15, 5, 60, 30, 100}), new Blow("b7 home of stone", Scenes.home(2), new int[]{4, 1, 5}, new double[]{0, 25, 5, 70, 30, 100}),
            new Blow("b8 five storeys on posts", Scenes.storeys(), new int[]{7, 6, 6}, new double[]{0, 2, 0, 10, 0, 40}), new Blow("b9 tower, in its foot", Buildings.tower(), new int[]{3, 1, 3}, new double[]{0, 20, 5, 100, 50, 100}), new Blow("b10 flats, a room", Buildings.flats(), new int[]{8, 1, 3}, new double[]{0, 3, 0, 15, 1, 40}),
            new Blow("b11 barn", Scenes.barn(), new int[]{5, 1, 7}, new double[]{5, 80, 30, 100, 60, 100}), new Blow("b12 row, one house", Scenes.row(), new int[]{10, 1, 4}, new double[]{0, 15, 3, 40, 10, 75}), new Blow("b13 bunker", Scenes.bunker(), new int[]{5, 1, 4}, new double[]{0, 0, 0, 5, 0, 30}),
            new Blow("b14 mast, 2 m off", Scenes.mast(), new int[]{2, 1, 0}, new double[]{0, 0, 0, 100, 0, 100}), new Blow("b15 bridge, its deck", Buildings.bridge(), new int[]{26, 12, 3}, new double[]{0, 3, 0, 15, 0, 30}), new Blow("b16 glass house", Scenes.glass(), new int[]{4, 1, 3}, new double[]{50, 100, 50, 100, 50, 100}));
    }

    static Bear cut(Cut c, double step) {
        Bear b = new Bear(c.t, Look.blocks(c.t), step);
        for (int i = 0; i < b.n; i++) { int[] o = c.box; if (b.x[i] >= o[0] && b.x[i] <= o[3] && b.y[i] >= o[1] && b.y[i] <= o[4] && b.z[i] >= o[2] && b.z[i] <= o[5]) b.take(i); }
        b.run(.5, 15);
        return b;
    }

    public static void main(String[] a) {
        double[] kgs = a.length > 1 ? Arrays.stream(a, 1, a.length).mapToDouble(Double::parseDouble).toArray() : new double[]{1, 4, 19};
        if (a[0].equals("cuts")) cuts().parallelStream().map(c -> {
            Bear s = new Bear(c.t, Look.blocks(c.t)); s.run(.5, 2);
            long z = System.nanoTime();
            Bear b = cut(c, Bear.STEP);
            double ms = (System.nanoTime() - z) / 1e6, p = 100. * b.fell.size() / b.n;
            Bear h = cut(c, Bear.STEP / 2);
            return String.format(Locale.ROOT, "%-34s %5d of %5d, %5.1f %% (%.0f to %.0f) %s; half the step: %d%s; before the cut %d fell; %.1f s, %.0f ms", c.name, b.fell.size(), b.n, p, c.from, c.to, p >= c.from && p <= c.to ? "as expected" : "NOT as expected", h.fell.size(), Judge.off(b.lost(), h.lost()) > 0 ? " off " + Judge.off(b.lost(), h.lost()) : " same", s.fell.size(), b.time, ms);
        }).toList().forEach(System.out::println);
        else {
            List<Blow> l = blows();
            if (a[0].equals("small")) l = l.stream().filter(b -> !b.name.startsWith("b10")).toList();
            List<Blow> k = l;
            List<String> out = IntStream.range(0, 2 * kgs.length * l.size()).boxed().sorted(Comparator.comparing(i -> k.get(i / 2 / kgs.length).name.startsWith("b10") ? 0 : 1)).parallel().map(i -> {
                Blow b = k.get(i / 2 / kgs.length);
                Charge c = new Charge(b.t, Look.blocks(b.t), b.at, kgs[i / 2 % kgs.length], Bear.STEP / (1 + i % 2));
                c.run(12, 1);
                return Map.entry(i, c);
            }).sorted(Map.Entry.comparingByKey()).map(e -> e.getValue().d.lost()).collect(Collectors.collectingAndThen(Collectors.toList(), r -> IntStream.range(0, k.size()).mapToObj(i -> {
                StringBuilder s = new StringBuilder(String.format("%-26s", k.get(i).name));
                for (int j = 0; j < kgs.length; j++) { Set<Long> x = r.get(2 * (i * kgs.length + j)), y = r.get(2 * (i * kgs.length + j) + 1); int n = Look.blocks(k.get(i).t).size(); double p = 100. * x.size() / n; double[] q = k.get(i).band;
                    s.append(String.format(Locale.ROOT, " | %4.1f kg %5.1f %%%s, half step off %d of %d", kgs[j], p, kgs.length != 3 ? "" : p >= q[2 * j] && p <= q[2 * j + 1] ? " ok" : " NOT (" + (int) q[2 * j] + "-" + (int) q[2 * j + 1] + ")", Judge.off(x, y), x.size())); }
                return s.toString();
            }).toList()));
            out.forEach(System.out::println);
        }
    }
}
