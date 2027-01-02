package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** F6: two cabins on one deck; a charge on the deck. Which parts are left, what each is pushed by, and the same with all turned. Args: kg ... */
final class InTwo {
    static final int[] BOX = {0, 0, 0, 16, 4, 4};
    static Town twin() {
        Town t = new Town(); t.ground = Stuff.AIR;
        Stuff b = Stuffs.METAL, w = Stuffs.BOARDS, o = Stuff.AIR;
        t.box(0, 0, 0, 5, 4, 4, b).box(1, 1, 1, 4, 3, 3, o).box(11, 0, 0, 16, 4, 4, b).box(12, 1, 1, 15, 3, 3, o);
        t.box(6, 0, 1, 10, 0, 3, w).box(5, 1, 2, 5, 2, 2, o).box(11, 1, 2, 11, 2, 2, o);
        return t;
    }
    record End(Set<Long> lost, List<Set<Long>> parts, double[][] push, double[] kg, int torn, double[] whole) {}
    static End run(double kg, Stance p) {
        Town sky = new Town(); sky.ground = Stuff.AIR;
        Land a = new Land("twin", twin(), BOX, p, true), s = new Land("sky", sky, new int[]{-13, -13, -13, 12, 12, 12}, Stance.still(), false);
        double[] c = new double[3];
        p.world(7.5, 1.5, 2.5, c);
        Burst b = new Burst(new Space(a, s), c, kg, 101325, 101325 / (287 * 288.15), true, p, 1);
        // it hangs by the roofs of both cabins
        Map<Integer, Double> lift = new HashMap<>();
        double m = 0;
        for (int i = 0; i < a.holds.length; i++) m += a.cells.at(a.x(i), a.y(i), a.z(i)).mass();
        for (int x : new int[]{1, 2, 3, 4, 12, 13, 14, 15}) for (int z = 1; z < 4; z++) lift.put(a.cell(x, 4, z), m / 24);
        Hull h = new Hull(a, lift);
        h.after(a.gone);
        Map<Integer, Integer> of = new HashMap<>();
        for (int i = 0; i < h.cell.length; i++) of.put(h.cell[i], h.part[i]);
        List<Set<Long>> parts = new ArrayList<>();
        double[][] push = new double[h.parts][3];
        double[] w = new double[h.parts];
        for (int q = 1; q <= h.parts; q++) { parts.add(new TreeSet<>()); w[q - 1] = h.mass(q); }
        Set<Long> lost = new TreeSet<>();
        for (int i = 0; i < b.n; i++) if (b.s.of[b.land[i]] == a) {
            int q = of.get(b.cell[i]), e = b.cell[i];
            long key = Town.key(a.x(e), a.y(e), a.z(e));
            if (q == 0) { lost.add(key); continue; }
            parts.get(q - 1).add(key);
            for (int k = 0; k < 3; k++) push[q - 1][k] += b.got[i][k];
        }
        int l = Arrays.asList(b.s.of).indexOf(a);
        double[] all = p.in(b.push[l][0], b.push[l][1], b.push[l][2]);
        return new End(lost, parts, push, w, h.torn, all);
    }
    public static void main(String[] a) {
        double[][] by = {{0, 0, 1, 0}, {90, 0, 1, 0}, {180, 0, 1, 0}, {270, 0, 1, 0}, {30, 0, 0, 1}, {33, 0, 1, 0}, {60, .3, .5, 1}, {141, 1, -.4, .2}};
        for (String k : a) {
            double kg = Double.parseDouble(k);
            List<End> e = Arrays.stream(by).parallel().map(w -> run(kg, new Stance(new double[]{8.5, 2.5, 2.5}, new double[]{.5, .5, .5}).turn(w[0], w[1], w[2], w[3]))).toList();
            End f = e.get(0);
            int blocks = f.lost.size() + f.parts.stream().mapToInt(Set::size).sum();
            StringBuilder s = new StringBuilder();
            double[] sum = new double[3];
            for (int i = 0; i < f.parts.size(); i++) { for (int j = 0; j < 3; j++) sum[j] += f.push[i][j]; if (f.parts.get(i).size() > 3) s.append(String.format(Locale.ROOT, " %d blocks, %.0f kg, pushed to %.2f %.2f %.2f m/s;", f.parts.get(i).size(), f.kg[i], f.push[i][0] / f.kg[i], f.push[i][1] / f.kg[i], f.push[i][2] / f.kg[i])); }
            double miss = 0; for (int j = 0; j < 3; j++) miss = Math.max(miss, Math.abs(sum[j] - f.whole[j]) / Math.max(1, Math.abs(f.whole[j])));
            StringBuilder o = new StringBuilder();
            for (int i = 1; i < by.length; i++) { int off = 0; Set<Set<Long>> g = new HashSet<>(e.get(i).parts); for (Set<Long> q : f.parts) if (!g.contains(q)) off++; o.append(String.format(" %d/%d", Whole.off(f.lost, e.get(i).lost), off)); }
            if (Boolean.getBoolean("all")) for (End q : e) { StringBuilder c = new StringBuilder(); for (long v : q.lost) c.append(String.format(" %d,%d,%d", (v >> 40) - 4096, (v >> 20 & 0xFFFFF) - 4096, (v & 0xFFFFF) - 4096)); System.out.println(c); }
            System.out.printf(Locale.ROOT, "%s kg on the deck: %d blocks in %d parts and %d lost (%d joints more let go);%s the parts' pushes against the whole's: %.0e; turned (blocks/parts that differ):%s%n", k, blocks, f.parts.size(), f.lost.size(), f.torn, s, miss, o);
        }
    }
}
