package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;
/**
 * A building has no north: drawn houses, sheds, decks and towers with drawn holes, half of them the same with x and z changed over, turned and mirrored all eight ways. What falls has to be the same blocks turned. The solid alone, mined and shaken.
 * Args: how many, seed.
 */
final class Turned {
    static final Stuff[] WALL = {Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE, Stuffs.BOARDS, Stuffs.LOG, Stuffs.GLASS}, FLOOR = {Stuffs.BOARDS, Stuffs.CONCRETE, Stuffs.MASONRY, Stuffs.LOG, Stuffs.ROOF};
    static int[] turn(int k, int x, int z) { int a = (k & 1) == 0 ? x : -x, b = (k & 2) == 0 ? z : -z; return (k & 4) == 0 ? new int[]{a, b} : new int[]{b, a}; }
    static Set<Long> lost(Map<Long, Stuff> of, Set<Long> holes, int k, double shake, boolean alongX) {
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        List<int[]> gone = new ArrayList<>();
        Map<Long, Long> back = new HashMap<>();
        of.forEach((c, s) -> { int[] p = at(c), q = turn(k, p[0], p[2]); t.set(q[0], p[1], q[1], s); int[] b = {q[0], p[1], q[1]}; at.add(b); back.put(Town.key(b[0], b[1], b[2]), c); if (holes.contains(c)) gone.add(b); });
        Stand s = Blown0.stand(t, at);
        for (int[] b : gone) s.lose(b[0], b[1], b[2]);
        if (shake > 0) s.shake(shake, alongX == ((k & 4) == 0) ? 0 : 4); else s.settle();
        Set<Long> l = new HashSet<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(back.get(Town.key(s.x[i], s.y[i], s.z[i])));
        return l;
    }
    /** The blocks in one order whoever lists them, as the joined law has it. */
    static final class Blown0 { static Stand stand(Cells t, List<int[]> l) { l = new ArrayList<>(l); l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2])); int[][] a = new int[3][l.size()]; for (int i = 0; i < l.size(); i++) for (int k = 0; k < 3; k++) a[k][i] = l.get(i)[k]; return new Stand(t, a[0], a[1], a[2]); } }
    static long key(int x, int y, int z) { return ((long) (x + 500) << 40) | ((long) y << 20) | (z + 500); }
    static int[] at(long c) { return new int[]{(int) (c >> 40) - 500, (int) (c >> 20 & 0xfffff), (int) (c & 0xfffff) - 500}; }
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        long seed = Long.parseLong(a[1]);
        AtomicInteger fell = new AtomicInteger(), differ = new AtomicInteger(), worst = new AtomicInteger();
        IntStream.range(0, n).parallel().forEach(j -> {
            Random r = new Random(seed * 1000003 + j);
            Map<Long, Stuff> of = new HashMap<>();
            boolean same = j % 2 == 0;
            int w = 3 + r.nextInt(8), d = same ? w : 3 + r.nextInt(8), y = 0, storeys = 1 + r.nextInt(3);
            Stuff wall = WALL[r.nextInt(WALL.length)], floor = FLOOR[r.nextInt(FLOOR.length)];
            int kind = r.nextInt(4), high = 2 + r.nextInt(3), out = r.nextInt(3) == 0 ? 1 + r.nextInt(2) : 0;
            for (int q = 0; q < storeys; q++) {
                for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
                    boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, corner = (x == 0 || x == w - 1) && (z == 0 || z == d - 1), post = (x % 3 == 0 || x == w - 1) && (z % 3 == 0 || z == d - 1);
                    if (kind == 0 ? side : kind == 1 ? post : kind == 2 ? corner : side && (x + z & 1) == 0 || corner) for (int h = 0; h < high; h++) of.put(key(x, y + h, z), wall);
                }
                for (int x = -out; x < w + out; x++) for (int z = -out; z < d + out; z++) of.put(key(x, y + high, z), floor);
                y += high + 1;
            }
            List<Long> all = new ArrayList<>(new TreeSet<>(of.keySet()));
            Set<Long> holes = new HashSet<>();
            int many = 1 + r.nextInt(10);
            for (int q = 0; q < many; q++) {
                int[] p = at(all.get(r.nextInt(all.size())));
                int wide = r.nextInt(3);
                for (int x = 0; x <= wide; x++) for (int z = 0; z <= wide; z++) { long c = key(p[0] + x, p[1], p[2] + z), e = key(p[2] + z, p[1], p[0] + x); if (of.containsKey(c)) holes.add(c); if (same && of.containsKey(e)) holes.add(e); }
            }
            double shake = j % 4 < 2 ? 0 : .1 * Math.pow(20, r.nextDouble());
            boolean x = r.nextBoolean();
            Set<Long> one = lost(of, holes, 0, shake, x);
            if (one.size() > holes.size()) fell.incrementAndGet();
            int most = 0;
            for (int k = 1; k < 8; k++) { Set<Long> o = lost(of, holes, k, shake, x), q = new HashSet<>(o), p = new HashSet<>(one); q.removeAll(one); p.removeAll(o); most = Math.max(most, q.size() + p.size()); }
            int m = most;
            worst.accumulateAndGet(m, Math::max);
            if (m > 0) { differ.incrementAndGet(); System.out.printf(Locale.ROOT, "  %d: %d by %d, %d storeys, kind %d, %s, %s, %s: %d of %d lost, %d blocks other when turned%n", j, w, d, storeys, kind, wall.name(), floor.name(), shake > 0 ? String.format(Locale.ROOT, "%.2f g", shake) : "mined", one.size(), of.size(), m); }
        });
        System.out.printf("%d buildings, eight ways each: something fell in %d; otherwise when turned: %d, worst %d blocks%n", n, fell.get(), differ.get(), worst.get());
    }
}
