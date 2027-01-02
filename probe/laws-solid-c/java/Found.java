package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Heaps of drawn blocks of all stuffs, as found: each is proven in time and loses nothing untouched. Args: how many, seed. */
final class Found {
    static final Stuff[] OF = {Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE, Stuffs.BOARDS, Stuffs.LOG, Stuffs.GLASS, Stuffs.ROOF, Stuffs.DOOR, Stuffs.SOIL, Stuffs.METAL, Stuff.UNKNOWN};
    public static void main(String[] a) {
        long seed = Long.parseLong(a[1]);
        int[] r = IntStream.range(0, Integer.parseInt(a[0])).parallel().map(j -> {
            Random q = new Random(seed * 1000003 + j);
            Town t = new Town();
            int wide = 2 + q.nextInt(6), high = 2 + q.nextInt(6);
            double full = .1 + .6 * q.nextDouble();
            List<int[]> l = new ArrayList<>();
            for (int y = 0; y < high; y++) for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) if (q.nextDouble() < full) { t.set(x, y, z, OF[q.nextInt(OF.length)]); l.add(new int[]{x, y, z}); }
            if (l.isEmpty()) return 0;
            long from = System.nanoTime();
            Stand[] s = {null};
            Thread w = new Thread(() -> { Stand b = Turned.Blown0.stand(t, l); b.settle(); s[0] = b; });
            w.setDaemon(true); w.start();
            try { w.join(20000); } catch (InterruptedException e) { }
            if (s[0] == null) return 1000000;
            int n = 0; for (boolean b : s[0].here) if (!b) n++;
            return n > 0 ? 1 : 0;
        }).toArray();
        System.out.println(r.length + " heaps: never proven " + Arrays.stream(r).filter(n -> n == 1000000).count() + ", lost something untouched " + Arrays.stream(r).filter(n -> n == 1).count());
    }
}
