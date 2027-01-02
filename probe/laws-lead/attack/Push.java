package ua.zentix.destruction.law;

import java.util.*;

/** Direction: the wind (Pa) at which more than a tenth goes, for a wall and what is set against it. */
final class Push {
    static double wind(Site w, int way) {
        double lo = 1, hi = 1e7;
        for (int k = 0; k < 24; k++) { double m = Math.sqrt(lo * hi); Stand s = w.stand(); s.wind(m, way); if (s.lost() > s.n / 10) hi = m; else lo = m; }
        return hi;
    }
    static double shake(Site w, int way) {
        double lo = .001, hi = 100;
        for (int k = 0; k < 20; k++) { double m = Math.sqrt(lo * hi); Stand s = w.stand(); s.shake(m, way); if (s.lost() > s.n / 10) hi = m; else lo = m; }
        return hi;
    }
    public static void main(String[] a) {
        Stuff S = Site.S, K = Site.K, L = Site.L, B = Site.B;
        LinkedHashMap<String, Site> m = new LinkedHashMap<>();
        m.put("brick wall 15 x 6", new Site().box(0, 0, 0, 14, 5, 0, K));
        m.put("  3 buttresses 2 deep, 3 high behind", b(new Site().box(0, 0, 0, 14, 5, 0, K), 2, 2, 1, K));
        m.put("  the same 6 high", b(new Site().box(0, 0, 0, 14, 5, 0, K), 2, 5, 1, K));
        m.put("  stepped 3,2,1", step(new Site().box(0, 0, 0, 14, 5, 0, K), K));
        m.put("  before it instead", b(new Site().box(0, 0, 0, 14, 5, 0, K), 2, 5, -1, K));
        m.put("  a roof slab 3 deep on top, free", new Site().box(0, 0, 0, 14, 5, 0, K).box(0, 6, 0, 14, 6, 2, K));
        m.put("  two blocks thick", new Site().box(0, 0, 0, 14, 5, 1, K));
        m.put("  an L: return of 6 at one end", new Site().box(0, 0, 0, 14, 5, 0, K).box(0, 0, 0, 0, 5, 6, K));
        m.put("  a slant strut of logs at each third, 45 degrees", strut(new Site().box(0, 0, 0, 14, 5, 0, K), L));
        m.put("  a battlement of wood on it 2 high", new Site().box(0, 0, 0, 14, 5, 0, K).box(0, 6, 0, 14, 7, 0, B));
        m.put("log frame 2 bays, 9 x 4, boards on it", frame(0));
        m.put("  X of slants in the bays along x", frame(1));
        m.put("  one slant only", frame(2));
        m.put("  knee braces 2 long", frame(3));
        m.put("  a full board wall in one bay along x", frame(4));
        for (var e : m.entrySet()) System.out.printf(Locale.ROOT, "%-54s wind +x %9.0f  -x %9.0f  +z %9.0f  -z %9.0f Pa; shake x %6.2f z %6.2f g%n", e.getKey(), wind(e.getValue(), 0), wind(e.getValue(), 1), wind(e.getValue(), 4), wind(e.getValue(), 5), shake(e.getValue(), 0), shake(e.getValue(), 4));
    }
    static Site b(Site s, int deep, int h, int to, Stuff q) { for (int x : new int[]{1, 7, 13}) for (int k = 1; k <= deep; k++) s.box(x, 0, to * k, x, h, to * k, q); return s; }
    static Site step(Site s, Stuff q) { for (int x : new int[]{1, 7, 13}) for (int k = 1; k <= 3; k++) s.box(x, 0, k, x, 5 - 2 * (k - 1), k, q); return s; }
    static Site strut(Site s, Stuff q) { for (int x : new int[]{1, 7, 13}) for (int k = 1; k <= 5; k++) s.set(x, 5 - k, k, q); return s; }
    static Site frame(int how) {
        Site s = new Site();
        for (int x : new int[]{0, 5, 10}) for (int z : new int[]{0, 5}) s.box(x, 0, z, x, 4, z, Site.L);
        s.box(0, 5, 0, 10, 5, 5, Site.B);
        for (int z : new int[]{0, 5}) {
            if (how == 1) for (int k = 0; k < 5; k++) s.set(k, k, z, Site.L).set(5 - k, k, z, Site.L).set(5 + k, k, z, Site.L).set(10 - k, k, z, Site.L);
            if (how == 2) for (int k = 0; k < 5; k++) s.set(k, k, z, Site.L);
            if (how == 3) for (int x : new int[]{0, 5}) s.set(x + 1, 3, z, Site.L).set(x + 2, 4, z, Site.L).set(x + 4, 3, z, Site.L).set(x + 3, 4, z, Site.L);
            if (how == 4) s.box(1, 0, z, 4, 4, z, Site.B);
        }
        return s;
    }
}
