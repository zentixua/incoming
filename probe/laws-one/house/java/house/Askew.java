package ua.zentix.destruction.law;

import java.util.*;

/** Where does a turned house differ: in the front's peaks, in how the air is cut, in the air's pressure. */
final class Askew {
    public static void main(String[] a) {
        Solid.strength = 1e4;
        Object[] o = House.SCENES[Integer.parseInt(a[0])];
        Town t = (Town) o[1];
        int[] c = (int[]) o[2];
        List<int[]> at = Trial.blocks(t);
        House p = new House(t, at, c, 1, .8);
        for (int k = 1; k < 8; k++) {
            int kk = k;
            Town u = new Town();
            for (int[] b : at) { int[] w = Trial.turned(b, k); u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2])); }
            House h = new House(u, at.stream().map(b -> Trial.turned(b, kk)).toList(), Trial.turned(c, k), 1, .8);
            double peak = 0, push = 0; int pieces = 0;
            Map<Integer, Integer> same = new HashMap<>();
            for (int i = 0; i < p.n; i++) for (int s = 0; s < 6; s++) {
                int[] d = Trial.turned(new int[]{House.D[s][0] + 50, 0, House.D[s][2] + 50}, k), z = Trial.turned(new int[]{50, 0, 50}, k);
                int q = -1;
                for (int j = 0; j < 6; j++) if (House.D[j][0] == d[0] - z[0] && House.D[j][1] == House.D[s][1] && House.D[j][2] == d[2] - z[2]) q = j;
                int[] w = Trial.turned(new int[]{p.d.s.x[i], p.d.s.y[i], p.d.s.z[i]}, k);
                int j = h.who.get(Town.key(w[0], w[1], w[2]));
                double x = p.peak[6 * i + s], y = h.peak[6 * j + q];
                if (Math.max(x, y) > 1000) { if (a.length > 1 && k == 4 && Math.abs(x - y) > .03 * x) System.out.printf("  cell %d %d %d of charge: %.0f, %.0f%n", p.d.s.x[i] + House.D[s][0] - c[0], p.d.s.y[i] + House.D[s][1] - c[1], p.d.s.z[i] + House.D[s][2] - c[2], x, y); peak = Math.max(peak, Math.abs(x - y) / Math.max(x, y)); push = Math.max(push, Math.abs(p.lasts[6 * i + s] - h.lasts[6 * j + q]) / Math.max(1e-9, p.lasts[6 * i + s])); }
                int n = p.node[6 * i + s], m = h.node[6 * j + q];
                if (n >= 0) { Integer was = same.putIfAbsent(n, m); if (was != null && was != m) pieces++; }
            }
            System.out.printf(Locale.ROOT, "turned %d: peak off by %.3f at most, length by %.3f; %d and %d pieces of air, faces cut otherwise %d%n", k, peak, push, p.air.pieces(), h.air.pieces(), pieces);
        }
    }
}
