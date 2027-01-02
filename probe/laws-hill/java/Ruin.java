package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
/**
 * Houses of the twenty on land that is not flat, with real stuff. Args: table (what is lost, by kind of land) | turns (H3) | far (H5) | jump (H7) | still (H8) | steps (the slope made steeper by little), any of them.
 */
final class Ruin {
    record Scene(String land, String house, String where, Cells t, List<int[]> at, Set<Long> own, int[] c) { String name() { return String.format("%-12s %-6s %-9s", land, house, where); } }
    static final int F = Hills.F;
    static final Map<String, Town> HOUSES = new LinkedHashMap<>();
    static { HOUSES.put("wood", Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS)); HOUSES.put("brick", Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE)); HOUSES.put("stone", Twenty.village(Stuffs.MASONRY, Stuffs.BOARDS)); }
    /** All have the village's plan, 13 by 9. */
    static Map<String, Hills.Land> lands() {
        Map<String, Hills.Land> m = new LinkedHashMap<>();
        m.put("plain", (x, z) -> F);
        m.put("slope 1:4", Hills.slope(.25, 13, 9, 1)); m.put("slope 1:2", Hills.slope(.5, 13, 9, 1)); m.put("slope 1:1", Hills.slope(1, 13, 9, 1));
        m.put("terrace", Hills.slope(.5, 13, 9, 5)); m.put("cliff edge", Hills.cliff(-2, 12)); m.put("cliff foot", Hills.bluff(16, 12)); m.put("brow", Hills.brow(14, 1, 6));
        m.put("leaning", Hills.bluff(13, 3));
        return m;
    }
    static List<int[]> listed(Cells t, List<int[]> house, int margin, int deep) {
        List<int[]> l = new ArrayList<>(house);
        if (deep <= 0) return l;
        Set<Long> own = keys(house);
        int top = house.stream().mapToInt(p -> p[1]).max().orElse(0);
        for (int x = -margin; x < 13 + margin; x++) for (int z = -margin; z < 9 + margin; z++) for (int y = F - deep; y <= top; y++) if (t.at(x, y, z).natural() && !own.contains(Town.key(x, y, z))) l.add(new int[]{x, y, z});
        return l;
    }
    static Set<Long> keys(Collection<int[]> l) { Set<Long> s = new HashSet<>(); for (int[] p : l) s.add(Town.key(p[0], p[1], p[2])); return s; }
    static List<Scene> scenes(Collection<String> houses, int margin, int deep) {
        List<Scene> l = new ArrayList<>();
        for (String hn : houses) {
            Town h = HOUSES.get(hn);
            List<int[]> at = Trial.blocks(h);
            lands().forEach((n, w) -> {
                Town t = Hills.land(w);
                List<int[]> b = Hills.put(t, h, at, F);
                add(l, n, hn, t, b, margin, deep);
            });
            Town t = Hills.land((x, z) -> F);
            List<int[]> b = new ArrayList<>();
            t.box(1, F - 4, 1, 11, F - 2, 7, Stuff.AIR);
            for (int x = 0; x < 13; x++) for (int z = 0; z < 9; z++) { t.set(x, F - 1, z, Stuffs.BOARDS); b.add(new int[]{x, F - 1, z}); }
            b.addAll(Hills.put(t, h, at, F));
            add(l, "cellar", hn, t, b, margin, deep > 0 ? deep + 4 : 0);
            Town u = Hills.land((x, z) -> F - 5).box(-Hills.WIDE, F - 5, -Hills.WIDE, Hills.WIDE + 12, F - 4, Hills.WIDE, Hills.WATER);
            b = new ArrayList<>();
            Town g = new Town().box(0, 4, 0, 12, 4, 8, Stuffs.BOARDS);
            for (int x = 0; x <= 12; x += 4) for (int z = 0; z <= 8; z += 4) g.box(x, 0, z, x, 3, z, Stuffs.LOG);
            b.addAll(Hills.put(u, g, Trial.blocks(g), F - 5)); b.addAll(Hills.put(u, h, at, F));
            add(l, "stilts", hn, u, b, margin, 0);
        }
        return l;
    }
    static void add(List<Scene> l, String n, String hn, Town t, List<int[]> b, int margin, int deep) {
        List<int[]> at = listed(t, b, margin, deep);
        Set<Long> own = keys(b);
        int[][] c = {{3, F, 4}, {15, F, 4}, {-3, F, 4}, {5, F, -3}, {n.equals("cellar") ? 4 : n.equals("stilts") ? 6 : n.equals("brow") ? 24 : 20, n.equals("cellar") ? F - 4 : F, n.equals("stilts") ? 2 : 4}};
        String[] w = {"inside", "uphill", "downhill", "beside", n.equals("cellar") ? "in it" : n.equals("stilts") ? "under it" : n.equals("brow") ? "behind it" : "uphill 8"};
        for (int k = 0; k < c.length; k++) {
            if (k == 0 || k == 4 && n.equals("cellar")) { l.add(new Scene(n, hn, w[k], t, at, own, c[k])); continue; }
            if (n.equals("stilts") && k == 4) c[k][1] = F - 4;
            while (t.at(c[k][0], c[k][1], c[k][2]).solid()) c[k][1]++;
            while (!t.at(c[k][0], c[k][1] - 1, c[k][2]).solid() && !(t.at(c[k][0], c[k][1] - 1, c[k][2]).density() > 500)) c[k][1]--;
            l.add(new Scene(n, hn, w[k], t, at, own, c[k]));
        }
    }
    static Set<Long> lost(Cells t, List<int[]> at, int[] c, double kg) { return Blown.burst(t, at, c[0], c[1], c[2], kg).stream().map(g -> Town.key(g.x(), g.y(), g.z())).collect(Collectors.toSet()); }
    static Set<Long> house(Scene s, Set<Long> l) { Set<Long> q = new HashSet<>(l); q.retainAll(s.own); return q; }
    static <T> List<T> all(List<Supplier<T>> j) { return j.parallelStream().map(Supplier::get).toList(); }

    static final double[] KG = {4, 19};

    static void table(List<Scene> sc) {
        List<Supplier<Set<Long>>> j = new ArrayList<>();
        for (Scene s : sc) for (double kg : KG) j.add(() -> lost(s.t, s.at, s.c, kg));
        long z = System.nanoTime();
        List<Set<Long>> r = all(j);
        System.out.printf("lost of the house at 4 and 19 kg (and of the land); %d runs in %.0f s%n", j.size(), (System.nanoTime() - z) / 1e9);
        for (int i = 0; i < sc.size(); i++) { Scene s = sc.get(i); StringBuilder b = new StringBuilder(s.name()); for (int k = 0; k < 2; k++) { Set<Long> l = r.get(2 * i + k); int h = house(s, l).size(); b.append(String.format(" %4d (%d)", h, l.size() - h)); } System.out.println(b + "  of " + s.own.size()); }
    }
    /** H3: turned by quarters, mirrored, moved by 37, -21, and up by 16. */
    static void turns(List<Scene> sc) {
        List<Supplier<String>> j = new ArrayList<>();
        int[] bad = new int[3];
        for (Scene s : sc) for (double kg : KG) j.add(() -> {
            Set<Long> was = lost(s.t, s.at, s.c, kg);
            int off = 0, move = 0;
            for (int q = 0; q < 10; q++) {
                int k = q;
                // there and back
                UnaryOperator<int[]> to = p -> { int x = p[0], z = p[2]; if (k >= 8) return new int[]{x + 37, p[1] + (k == 9 ? 16 : 0), z - 21}; if (k >= 4) x = -x; for (int i = 0; i < k % 4; i++) { int w = x; x = -z; z = w; } return new int[]{x, p[1], z}; };
                UnaryOperator<int[]> back = p -> { int x = p[0], z = p[2]; if (k >= 8) return new int[]{x - 37, p[1] - (k == 9 ? 16 : 0), z + 21}; for (int i = 0; i < k % 4; i++) { int w = x; x = z; z = -w; } if (k >= 4) x = -x; return new int[]{x, p[1], z}; };
                Cells t = (x, y, z) -> { int[] p = back.apply(new int[]{x, y, z}); return s.t.at(p[0], p[1], p[2]); };
                if (k == 0) continue;
                Set<Long> now = Blown.burst(t, s.at.stream().map(to).toList(), to.apply(s.c)[0], to.apply(s.c)[1], to.apply(s.c)[2], kg).stream().map(g -> back.apply(new int[]{g.x(), g.y(), g.z()})).map(p -> Town.key(p[0], p[1], p[2])).collect(Collectors.toSet());
                int d = Mark.apart(was, now);
                if (k >= 8) move = Math.max(move, d); else { off = Math.max(off, d); synchronized (bad) { bad[1]++; if (d > Math.max(2, .01 * Math.max(was.size(), now.size()))) bad[0]++; } }
            }
            synchronized (bad) { if (move > 0) bad[2]++; }
            return off + move == 0 ? null : s.name() + String.format(Locale.ROOT, " %4.0f kg: %d lost, turned or mirrored at most %d other blocks, moved or lifted %d", kg, was.size(), off, move);
        });
        all(j).stream().filter(Objects::nonNull).forEach(System.out::println);
        System.out.println("turned and mirrored: " + bad[0] + " of " + bad[1] + " out of the mark; moved and lifted: " + bad[2] + " of " + j.size() + " differ");
    }
    /** H7: one block of land put or taken. */
    static void jump(List<Scene> sc, double kg) {
        List<Supplier<String>> j = new ArrayList<>();
        int[] n = new int[2];
        List<Integer> bases = all(sc.stream().flatMap(s -> DoubleStream.of(.95, 1, 1.05).<Supplier<Integer>>mapToObj(f -> () -> lost(s.t, s.at, s.c, kg * f).size())).toList());
        for (int e = 0; e < sc.size(); e++) {
            Scene s = sc.get(e);
            int base = bases.get(3 * e + 1), l0 = Math.min(base, Math.min(bases.get(3 * e), bases.get(3 * e + 2))), h0 = Math.max(base, Math.max(bases.get(3 * e), bases.get(3 * e + 2)));
            Random r = new Random(7);
            List<int[]> where = new ArrayList<>();
            for (int q = 0; q < 16; q++) {
                int x, z;
                // half of them near the charge, half by the house
                do { boolean by = where.size() % 2 == 0 && !s.where.equals("inside"); x = by ? s.c[0] + r.nextInt(7) - 3 : r.nextInt(21) - 4; z = by ? s.c[2] + r.nextInt(7) - 3 : r.nextInt(17) - 4; } while (x == s.c[0] && z == s.c[2] && q % 4 != 2 || x >= 0 && x <= 12 && z >= 0 && z <= 8);
                int top = F + 30;
                while (!s.t.at(x, top, z).natural()) top--;
                boolean put = q % 4 < 2;
                where.add(new int[]{x, put ? top + 1 : top, z, put ? 1 : 0});
            }
            for (int[] w : where) j.add(() -> {
                Cells t = (x, y, z) -> x == w[0] && y == w[1] && z == w[2] ? w[3] == 1 ? Stuffs.SOIL : Stuff.AIR : s.t.at(x, y, z);
                List<int[]> at = w[3] == 1 ? s.at : s.at.stream().filter(p -> !Arrays.equals(p, Arrays.copyOf(w, 3))).toList();
                int l = lost(t, at, s.c, kg).size(), room = (int) Math.max(2, .01 * s.own.size());
                boolean ok = l >= l0 - room && l <= h0 + room;
                synchronized (n) { n[1]++; if (ok) n[0]++; }
                return ok ? null : s.name() + String.format(Locale.ROOT, " %.0f kg: %d lost (5 %% of charge: %d to %d), with a block %s at %d %d %d: %d", kg, base, l0, h0, w[3] == 1 ? "put" : "taken", w[0], w[1], w[2], l);
            });
        }
        all(j).stream().filter(Objects::nonNull).forEach(System.out::println);
        System.out.println("one block of land: " + n[0] + " of " + n[1] + " within what 5 % of charge does, and two blocks or 1 %");
    }
    /** H7 where it hurts: at the largest leap each house has between 1 and 19 kg, to a hundredth of charge, one block of land put or taken beside it or the charge; held against what a hundredth of charge does, block by block. */
    static void sharp(List<Scene> sc) {
        int[] n = new int[2];
        all(sc.stream().<Supplier<String>>map(s -> () -> {
            double[] kg = new double[16];
            List<Set<Long>> l = new ArrayList<>();
            for (int i = 0; i < 16; i++) l.add(lost(s.t, s.at, s.c, kg[i] = Math.pow(19, i / 15.)));
            int k = 0;
            for (int i = 1; i < 15; i++) if (Mark.apart(l.get(i), l.get(i + 1)) > Mark.apart(l.get(k), l.get(k + 1))) k = i;
            double a = kg[k], b = kg[k + 1];
            Set<Long> low = l.get(k), high = l.get(k + 1);
            while (b / a > 1.01) { double m = Math.sqrt(a * b); Set<Long> q = lost(s.t, s.at, s.c, m); if (Mark.apart(low, q) >= Mark.apart(q, high)) { b = m; high = q; } else { a = m; low = q; } }
            int may = Math.max(Mark.apart(low, high), (int) Math.max(2, .01 * s.own.size())), most = 0;
            StringBuilder o = new StringBuilder();
            for (int[] w : new int[][]{{-2, 4, 1}, {14, 4, 1}, {5, -2, 1}, {5, 10, 0}, {-3, 2, 0}, {15, 6, 0}}) for (boolean up : new boolean[]{false, true}) {
                if (w[0] == s.c[0] && w[1] == s.c[2]) continue;
                int top = F + 30;
                while (!s.t.at(w[0], top, w[1]).natural()) top--;
                int y = top + w[2];
                Cells t = (p, q, r) -> p == w[0] && q == y && r == w[1] ? w[2] == 1 ? Stuffs.SOIL : Stuff.AIR : s.t.at(p, q, r);
                List<int[]> at = s.at.stream().filter(p -> !(p[0] == w[0] && p[1] == y && p[2] == w[1])).toList();
                int d = Mark.apart(up ? high : low, lost(t, at, s.c, up ? b : a));
                most = Math.max(most, d);
                synchronized (n) { n[1]++; if (d <= may) n[0]++; }
            }
            return s.name() + String.format(Locale.ROOT, " from %.2f kg to %.2f: %d to %d lost; a block of land at most %d others%s", a, b, low.size(), high.size(), most, most > may ? " OUT" : "");
        }).toList()).forEach(System.out::println);
        System.out.println("one block of land at the largest leap of each: " + n[0] + " of " + n[1] + " within what a hundredth of charge does there, or two blocks or 1 %");
    }
    public static void main(String[] a) {
        Set<String> w = new HashSet<>(Arrays.asList(a));
        List<String> houses = HOUSES.keySet().stream().filter(w::contains).toList();
        if (houses.isEmpty()) houses = List.of("wood", "brick");
        List<Scene> sc = scenes(houses, 2, 3);
        if (w.contains("still")) { int n = 0, k = 0; for (Scene s : sc) if (s.where.equals("inside")) { Stand st = Blown.stand(s.t, s.at); st.settle(); k++; if (st.lost() > 0) { n++; System.out.println(s.name() + " loses " + st.lost() + " untouched"); } } System.out.println("untouched: " + (k - n) + " of " + k + " stand whole"); }
        if (w.contains("table")) table(sc);
        if (w.contains("turns")) turns(sc.stream().filter(s -> !s.where.equals("beside")).toList());
        if (w.contains("jump")) jump(sc.stream().filter(s -> List.of("uphill", "downhill", "inside").contains(s.where) && !s.land.equals("plain")).toList(), 8);
        if (w.contains("sharp")) sharp(sc.stream().filter(s -> List.of("uphill", "inside").contains(s.where)).toList());
        if (w.contains("steps")) for (String h : houses) for (int c : new int[]{0, 1, 2}) {
            System.out.print(h + (c == 0 ? " inside  " : c == 1 ? " uphill  " : " downhill") + " at 8 kg, slope from 0 to 1 by sixteenths:");
            int k = c;
            String hn = h;
            all(IntStream.rangeClosed(0, 16).<Supplier<Integer>>mapToObj(i -> () -> { Town t = Hills.land(Hills.slope(i / 16., 13, 9, 1)); List<int[]> b = Hills.put(t, HOUSES.get(hn), Trial.blocks(HOUSES.get(hn)), F); List<Scene> l = new ArrayList<>(); add(l, "", hn, t, b, 2, 3); Scene s = l.get(k); return house(s, lost(s.t, s.at, s.c, 8)).size(); }).toList()).forEach(v -> System.out.print(" " + v));
            System.out.println();
        }
        if (w.contains("far")) {
            // a hill or a fall that begins 12 m past house and charge
            int n = 0, k = 0;
            for (String h : houses) for (int[] c : new int[][]{{3, F, 4}, {15, F, 4}, {-3, F, 4}}) for (double kg : KG) {
                int x0 = Math.max(12, c[0]) + 12, x1 = Math.min(0, c[0]) - 12;
                List<Set<Long>> r = all(List.<Hills.Land>of((x, z) -> F, (x, z) -> x < x0 ? F : F + Math.min(12, x - x0 + 1), (x, z) -> x < x0 ? F : F - 12, (x, z) -> x > x1 ? F : F + 12).stream().<Supplier<Set<Long>>>map(q -> () -> { Town t = Hills.land(q); List<int[]> b = Hills.put(t, HOUSES.get(h), Trial.blocks(HOUSES.get(h)), F); return lost(t, listed(t, b, 2, 3), c, kg); }).toList());
                int most = r.stream().mapToInt(q -> Mark.apart(q, r.get(0))).max().orElse(0);
                k++; if (most <= Math.max(2, .01 * r.get(0).size())) n++; else System.out.println(h + " " + Arrays.toString(c) + " " + kg + " kg: " + r.stream().map(q -> "" + q.size()).collect(Collectors.joining(" ")) + ", at most " + most + " others");
            }
            System.out.println("a hill, a fall and a cliff that begin 12 m off: " + n + " of " + k + " as on the plain");
        }
    }
}
