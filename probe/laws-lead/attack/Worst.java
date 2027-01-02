package ua.zentix.destruction.law;

import java.util.*;

/** Time and memory of the joints' flow: shapes that are bad for it. Worst [name]. */
final class Worst {
    interface Make { Site of(); }
    public static void main(String[] a) {
        LinkedHashMap<String, Make> m = new LinkedHashMap<>();
        Stuff S = Site.S, B = Site.B, M = Site.M, L = Site.L, C = Site.C, O = Site.O;
        m.put("warm", () -> new Site().box(0, 0, 0, 30, 3, 30, B));
        m.put("flat roof 77x77 of concrete on 4 posts", () -> { Site s = new Site().box(0, 3, 0, 76, 3, 76, C); for (int x : new int[]{0, 76}) for (int z : new int[]{0, 76}) s.box(x, 0, z, x, 2, z, C); return s; });
        m.put("flat roof 77x77 of stone on one post", () -> new Site().box(0, 3, 0, 76, 3, 76, S).box(38, 0, 38, 38, 2, 38, S));
        m.put("flat roof 120x120 on one post", () -> new Site().box(0, 3, 0, 119, 3, 119, S).box(60, 0, 60, 60, 2, 60, S));
        m.put("chequerboard 25x25x40, 12500", () -> { Site s = new Site(); for (int x = 0; x < 25; x++) for (int z = 0; z < 25; z++) for (int y = 0; y < 40; y++) if ((x + y + z) % 2 == 0) s.set(x, y, z, S); return s; });
        m.put("the same on one foot", () -> { Site s = new Site(); for (int x = 0; x < 25; x++) for (int z = 0; z < 25; z++) for (int y = 1; y < 40; y++) if ((x + y + z) % 2 == 0) s.set(x, y, z, S); return s.set(12, 0, 12, S).set(12, 1, 12, S); });
        m.put("maze tower: floors joined by one post each, 20 of 30x30", () -> { Site s = new Site(); for (int k = 0; k < 20; k++) { s.box(0, 2 * k + 1, 0, 29, 2 * k + 1, 29, S); int p = k % 2 == 0 ? 0 : 29; s.set(p, 2 * k, p, S); } return s; });
        m.put("comb: beam with 60 hung iron chains of 60, one foot", () -> { Site s = new Site().box(0, 61, 0, 119, 61, 0, M).box(0, 0, 0, 0, 60, 0, M); for (int x = 2; x < 120; x += 2) s.box(x, 1, 0, x, 60, 0, M); return s; });
        m.put("snake 9000 long, flat, one foot", () -> { Site s = new Site().set(0, 0, 0, S); for (int z = 0; z < 150; z++) if (z % 2 == 0) s.box(0, 1, z, 119, 1, z, S); else s.set(z % 4 == 1 ? 119 : 0, 1, z, S); return s; });
        m.put("field of 10000 fence posts", () -> { Site s = new Site(); for (int x = 0; x < 100; x++) for (int z = 0; z < 100; z++) s.box(2 * x, 0, 2 * z, 2 * x, 1, 2 * z, Site.F); return s; });
        m.put("solid stone cube 31, 29791", () -> new Site().box(0, 0, 0, 30, 30, 30, S));
        m.put("the same cube on one foot", () -> new Site().box(0, 1, 0, 30, 31, 30, S).set(15, 0, 15, S));
        m.put("twenty storeys of concrete 30x30 on 16 posts, 20000", () -> { Site s = new Site(); for (int k = 0; k < 20; k++) { s.box(0, 4 * k + 3, 0, 30, 4 * k + 3, 30, C); for (int x = 0; x <= 30; x += 10) for (int z = 0; z <= 30; z += 10) s.box(x, 4 * k, z, x, 4 * k + 2, z, C); } return s; });
        for (var e : m.entrySet()) {
            if (a.length > 0 && !e.getKey().contains(a[0])) continue;
            Site w = e.getValue().of();
            int[][] c = Run.columns(w.list());
            long z = System.nanoTime();
            Stand s = new Stand(w.t, c[0], c[1], c[2]);
            double found = (System.nanoTime() - z) / 1e6;
            z = System.nanoTime();
            s.settle();
            int idle = s.lost();
            double rest = (System.nanoTime() - z) / 1e6;
            // the heaviest foot: a low block near the middle goes
            int cut = -1; for (int i = 0; i < s.n; i++) if (s.y[i] == 0 && s.here[i]) cut = i;
            if (cut >= 0) s.here[cut] = false;
            z = System.nanoTime();
            s.settle();
            System.out.printf(Locale.ROOT, "%-58s %6d blocks: as found %6.0f ms, settle untouched %6.0f ms (falls %d), one foot block mined %6.0f ms (falls %d)%n", e.getKey(), s.n, found, rest, idle, (System.nanoTime() - z) / 1e6, s.lost() - idle - 1);
        }
    }
}
