package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * Drawn houses, the solid alone: ./run.sh Foot how many seed. Walls of the ground floor go in nested lots, or the same walls go under a push 1 to 30 times over: what the smaller took and the greater left, and whether any of it hangs on which way the house is turned.
 * A step back: a tenth of the house or more that the smaller took stands under the greater.
 */
final class Foot {
    record House(Town t, List<int[]> at, int w, int d, int high) {}
    static House drawn(Random r) {
        int w = 7 + r.nextInt(8), d = 7 + r.nextInt(6), st = 1 + r.nextInt(3);
        Stuff[] walls = {Stuffs.BRICK, Stuffs.BOARDS, Stuffs.BRICK, Stuffs.CONCRETE};
        Stuff wall = walls[r.nextInt(4)], floor = wall == Stuffs.BOARDS || r.nextInt(3) == 0 ? Stuffs.BOARDS : Stuffs.CONCRETE;
        Town t = new Town();
        for (int s = 0; s < st; s++) {
            int y = 4 * s;
            t.box(0, y, 0, w - 1, y + 2, d - 1, wall).box(1, y, 1, w - 2, y + 2, d - 2, Stuff.AIR);
            if (r.nextInt(4) > 0) { int x = 2 + r.nextInt(w - 4); t.box(x, y, 1, x, y + 2, d - 2, wall); t.box(x, y, d / 2, x, y + 1, d / 2, Stuff.AIR); }
            for (int k = 0; k < 4; k++) { int x = 1 + r.nextInt(w - 2), z = r.nextBoolean() ? 0 : d - 1; t.box(x, y + 1, z, x, y + 1, z, Stuff.AIR); }
            t.box(0, y + 3, 0, w - 1, y + 3, d - 1, floor);
        }
        return new House(t, Trial.blocks(t), w, d, 4 * st);
    }

    /** The house turned: k quarters, and mirrored. */
    static int[] to(int[] p, int k, boolean m) { int x = m ? 40 - p[0] : p[0], z = p[2]; for (int q = 0; q < k; q++) { int o = x; x = 40 - z; z = o; } return new int[]{x, p[1], z}; }

    /** What is lost of a house whose blocks {@code out} go under a push of so many Pa and Pa·s on the face at {@code way} (0 x, 1 z). */
    static Set<Long> lost(House h, Set<Long> out, int way, double pa, double im, int k, boolean m) {
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        Map<Long, Long> home = new HashMap<>();
        for (int[] p : h.at) { int[] q = to(p, k, m); t.set(q[0], q[1], q[2], h.t.at(p[0], p[1], p[2])); at.add(q); home.put(Town.key(q[0], q[1], q[2]), Town.key(p[0], p[1], p[2])); }
        Stand s = Blown.stand(t, at);
        boolean[] broken = new boolean[s.n];
        Stand.Push x = new Stand.Push(s.n, true, true), z = new Stand.Push(s.n, false, true);
        int[] o = to(new int[]{0, 0, 0}, k, m), e = to(way == 0 ? new int[]{1, 0, 0} : new int[]{0, 0, 1}, k, m);
        for (int i = 0; i < s.n; i++) {
            int[] p = Mark.back(home.get(Town.key(s.x[i], s.y[i], s.z[i])));
            broken[i] = out.contains(Town.key(p[0], p[1], p[2]));
            if (pa == 0 || (way == 0 ? p[0] : p[2]) != 0) continue;
            Stand.Push to = e[0] != o[0] ? x : z;
            int side = e[0] + e[2] - o[0] - o[2];
            to.force[i] = side * Math.round(pa); to.blow[i] = side * Math.round(im);
        }
        s.blow(broken, x, z);
        Set<Long> l = new HashSet<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(home.get(Town.key(s.x[i], s.y[i], s.z[i])));
        return l;
    }

    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        long seed = Long.parseLong(a[1]);
        long[] sum = IntStream.range(0, n).parallel().mapToObj(c -> {
            Random r = new Random(seed * 1_000_003 + c);
            House h = drawn(r);
            long[] out = new long[10];
            List<int[]> walls = new ArrayList<>(h.at.stream().filter(p -> p[1] < 3).toList());
            // what goes goes from one place outward, as a burst takes it
            int cx = r.nextInt(h.w), cz = r.nextInt(h.d);
            walls.sort(Comparator.comparingDouble(p -> Math.hypot(p[0] - cx, p[2] - cz) + .3 * p[1]));
            Set<Long> was = Set.of();
            for (int k = 1; k <= 8; k++) {
                Set<Long> gone = Mark.keys(walls.subList(0, walls.size() * k / 9)), now = lost(h, gone, 0, 0, 0, 0, false);
                int back = 0; for (long b : was) if (!now.contains(b)) back++;
                out[0]++; if (back > 0) out[1]++; if (back > h.at.size() / 10) out[2]++;
                was = now;
            }
            Set<Long> gone = Mark.keys(walls.subList(0, walls.size() * (1 + r.nextInt(5)) / 9));
            int way = r.nextInt(2);
            was = Set.of();
            for (double by = 1; by < 31; by *= 1.53) {
                Set<Long> now = lost(h, gone, way, 4000 * by, 60 * by, 0, false);
                int back = 0; for (long b : was) if (!now.contains(b)) back++;
                out[3]++; if (back > 0) out[4]++; if (back > h.at.size() / 10) out[5]++;
                was = now;
            }
            double by = 1 + 29 * r.nextDouble();
            Set<Long> own = lost(h, gone, way, 4000 * by, 60 * by, 0, false);
            for (int k = 0; k < 4; k++) for (boolean m : new boolean[]{false, true}) if (k > 0 || m) { out[6]++; if (!own.equals(lost(h, gone, way, 4000 * by, 60 * by, k, m))) out[7]++; }
            if (own.size() > gone.size()) out[8]++;
            return out;
        }).reduce(new long[10], (p, q) -> { long[] s = new long[10]; for (int i = 0; i < 10; i++) s[i] = p[i] + q[i]; return s; });
        System.out.printf("more walls gone: %d steps, %d leave a block the smaller took, %d a tenth of the house%nmore push: %d steps, %d, %d%nturned and mirrored: %d, %d differ; something fell in %d of %d%n", sum[0], sum[1], sum[2], sum[3], sum[4], sum[5], sum[6], sum[7], sum[8], n);
    }
}
