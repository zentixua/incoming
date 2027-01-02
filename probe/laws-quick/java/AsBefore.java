package ua.zentix.destruction.law;
import java.util.*;
/** One number for what is left of many buildings after many losses, mined, blown and shaken: the same number before and after a change that only makes it quicker. Args: cases. */
final class AsBefore {
    /** Storeys of walls and floors, one or two stuffs to each, and here and there a block of any stuff at all: leaves, fences, panes, soil, things that hang in the air. */
    /** No soil in the air: what hangs under a floor and is soil has a proof that never ends (told to laws-lead). */
    static Stuff noise(Random r, List<Stuff> all) { while (true) { Stuff s = all.get(r.nextInt(all.size())); if (!s.natural()) return s; } }
    static Town drawn(Random r, List<Stuff> all) {
        Town t = new Town();
        int w = 4 + r.nextInt(10), d = 4 + r.nextInt(10), y = 0;
        for (int s = 1 + r.nextInt(3); s > 0; s--) {
            Stuff a = noise(r, all), b = noise(r, all);
            int high = 2 + r.nextInt(3);
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) { boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1 || x == w / 2; for (int h = 0; h < high; h++) if (side && r.nextInt(12) > 0) t.set(x, y + h, z, a); else if (r.nextInt(60) == 0) t.set(x, y + h, z, noise(r, all)); if (r.nextInt(25) > 0) t.set(x, y + high, z, b); }
            y += high + 1;
        }
        return t;
    }
    static List<Stuff> stuffs() {
        List<Stuff> all = new ArrayList<>();
        for (java.lang.reflect.Field f : Stuffs.class.getDeclaredFields()) if (f.getType() == Stuff.class) try { f.setAccessible(true); Stuff q = (Stuff) f.get(null); if (q != Stuff.AIR) all.add(q); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        return all;
    }
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        int[] sum = new int[n];
        long z = System.nanoTime();
        List<Stuff> all = stuffs();
        java.util.stream.IntStream.range(0, n).parallel().forEach(k -> {
            Random r = new Random(k);
            Town t = drawn(r, all);
            List<int[]> at = Trial.blocks(t);
            Collections.shuffle(at, r);
            int[][] p = new int[3][at.size()];
            for (int i = 0; i < at.size(); i++) for (int q = 0; q < 3; q++) p[q][i] = at.get(i)[q];
            Stand s = new Stand(t, p[0], p[1], p[2]);
            for (int again = 0; again < 3; again++) {
                int m = r.nextInt(1 + at.size() / (4 + r.nextInt(40))), c = r.nextInt(at.size());
                for (int i = 0; i < at.size() && m > 0; i++) if (Math.abs(p[0][i] - p[0][c]) + Math.abs(p[2][i] - p[2][c]) + Math.abs(p[1][i] - p[1][c]) < 7 && r.nextInt(3) > 0 && s.lose(p[0][i], p[1][i], p[2][i])) m--;
                s.settle();
                if (again == 1) s.shake(.3 * r.nextDouble(), 4 * r.nextInt(2));
                if (again == 2) s.wind(400 + 3000 * r.nextDouble(), new int[]{0, 1, 4, 5}[r.nextInt(4)]);
                sum[k] = 31 * sum[k] + Arrays.hashCode(s.here);
            }
        });
        System.out.printf("%d cases: %08x, %.1f s%n", n, Arrays.hashCode(sum), (System.nanoTime() - z) / 1e9);
    }
}
