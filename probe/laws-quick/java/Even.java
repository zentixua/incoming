package ua.zentix.destruction.law;
import java.util.*;
/** How even the pressure of each room is, by the moment of play. Rooms: what hangs together when it is cut wherever a passage is narrower than half of what it opens into. Args: house, kg, x, y, z. */
final class Even {
    static int[] rooms(Air a, float[][] open, float[] air) {
        int[] dim = {a.nx, a.ny, a.nz}, by = {a.nz, a.n, 1};
        int all = a.all;
        int[] root = new int[all];
        for (int i = 0; i < all; i++) root[i] = i;
        boolean[] sky = new boolean[all];
        for (int y = 0; y < a.ny; y++) for (int x = 0; x < a.nx; x++) for (int z = 0; z < a.nz; z++) sky[((y + 1) * a.nx + x) * a.nz + z] = x == 0 || y == 0 || z == 0 || x == a.nx - 1 || y == a.ny - 1 || z == a.nz - 1;
        int[] stack = new int[all];
        for (int k = 0; k < 3; k++) {
            int p = (k + 1) % 3, q = (k + 2) % 3;
            int[] area = new int[all];
            boolean[] seen = new boolean[all];
            for (int i = 0; i < all; i++) if (air[i] > 0 && !seen[i]) {
                int n = 0, t = 0; stack[t++] = i; seen[i] = true;
                while (n < t) { int j = stack[n++]; for (int o : new int[]{by[p], -by[p], by[q], -by[q]}) { int m = j + o; if (m >= 0 && m < all && air[m] > 0 && !seen[m]) { seen[m] = true; stack[t++] = m; } } }
                for (int j = 0; j < t; j++) area[stack[j]] = t;
            }
            Arrays.fill(seen, false);
            for (int i = 0; i < all; i++) if (open[k][i] > 0 && !seen[i] && air[i] > 0 && air[i + by[k]] > 0) {
                int n = 0, t = 0; stack[t++] = i; seen[i] = true;
                while (n < t) { int j = stack[n++]; for (int o : new int[]{by[p], -by[p], by[q], -by[q]}) { int m = j + o; if (m >= 0 && m < all && open[k][m] > 0 && air[m] > 0 && air[m + by[k]] > 0 && !seen[m]) { seen[m] = true; stack[t++] = m; } } }
                if (t * 2 < Math.max(area[i], area[i + by[k]])) continue;
                for (int j = 0; j < t; j++) join(root, stack[j], stack[j] + by[k]);
            }
        }
        for (int i = 0; i < all; i++) root[i] = air[i] > 0 ? find(root, i) : -1;
        // what touches the rim is outdoors: 0 is never a block of air
        Set<Integer> out = new HashSet<>();
        for (int i = 0; i < all; i++) if (root[i] > 0) for (int o : by) if (sky[i - o] || sky[i + o]) out.add(root[i]);
        for (int i = 0; i < all; i++) if (out.contains(root[i])) root[i] = 0;
        return root;
    }
    static int find(int[] r, int i) { while (r[i] != i) i = r[i] = r[r[i]]; return i; }
    static void join(int[] r, int a, int b) { a = find(r, a); b = find(r, b); if (a < b) r[b] = a; else r[a] = b; }

    public static void main(String[] a) {
        Town t = (Town) Home.OF[Integer.parseInt(a[0])][1];
        Blown b = Blown.begin(t, Houses.BLOCKS.get(t), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]), Double.parseDouble(a[1]));
        Air air = (Air) Spent.get(b, "air");
        float[] e = (float[]) Spent.get(air, "e"), is = (float[]) Spent.get(air, "air"), mass = (float[]) Spent.get(air, "mass");
        for (double w : new double[]{.01, .02, .03, .04, .06, .08, .1, .15, .2, .3, .4, .6, .8, 1, 1.5, 2, 3}) {
            boolean over = b.on(w);
            int[] r = rooms(air, (float[][]) Spent.get(air, "open"), is);
            Map<Integer, double[]> m = new TreeMap<>();
            for (int i = 0; i < air.all; i++) if (r[i] >= 0) { double p = .4 * e[i]; double[] v = m.computeIfAbsent(r[i], q -> new double[6]); v[0]++; v[1] += p; v[2] += p * p; v[3] += mass[i]; v[4] = Math.max(v[4], p); v[5] = Math.min(v[5], p); }
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%.3f s, lost %d, %d rooms:", b.now(), count(b.broken), m.size()));
            m.forEach((k, v) -> { if (v[0] >= 8) s.append(String.format(Locale.ROOT, " | %s%.0f m3 %.0f +- %.0f Pa (%.0f..%.0f) %.2f kg/m3", k == 0 ? "OUT " : "", v[0], v[1] / v[0], Math.sqrt(Math.max(0, v[2] / v[0] - v[1] * v[1] / v[0] / v[0])), v[5], v[4], v[3] / v[0])); });
            System.out.println(s);
            if (over) break;
        }
    }
    static int count(boolean[] b) { int n = 0; for (boolean q : b) if (q) n++; return n; }
}
