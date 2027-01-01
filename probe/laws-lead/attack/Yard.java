package ua.zentix.destruction.law;

import java.util.*;

/** The same loss by the law and by the yardstick (limit equilibrium, SolidB). Yard [part of a name]. */
final class Yard {
    static void one(String what, Site w, int... take) {
        List<int[]> l = w.list();
        if (l.size() > 700) return;
        long z = System.nanoTime();
        Collection<int[]> c = Door.lost(w.t, l, take, null, 0, 0, 1), b;
        try { b = SolidB.lost(w.t, l, take, null, 0, 0, 1); } catch (UnsupportedOperationException e) { System.out.println(what + ": the yardstick cannot say"); return; }
        Set<String> cs = new HashSet<>(), bs = new HashSet<>();
        for (int[] p : c) cs.add(Arrays.toString(p)); for (int[] p : b) bs.add(Arrays.toString(p));
        int both = 0; for (String s : cs) if (bs.contains(s)) both++;
        System.out.printf(Locale.ROOT, "%-62s %4d blocks: law %4d, yardstick %4d, both %4d%s  [%.1f s]%n", what, l.size(), cs.size(), bs.size(), both, Math.abs(cs.size() - bs.size()) > Math.max(6, l.size() / 10) ? "  <- disagree" : "", (System.nanoTime() - z) / 1e9);
    }
    public static void main(String[] a) {
        Map<String, Site> m = Site.all();
        LinkedHashMap<String, Runnable> r = new LinkedHashMap<>();
        Stuff S = Site.S, B = Site.B, L = Site.L, K = Site.K, C = Site.C;
        r.put("arch row", () -> one("arch bridge, a row of 3 of its deck at x 1", m.get("archbridge"), 1, 9, 0, 1, 9, 2));
        r.put("arch crown", () -> one("arch bridge, its crown's row", m.get("archbridge"), 12, 8, 0, 12, 9, 2));
        r.put("arch foot", () -> one("arch bridge, one springing", m.get("archbridge"), 0, 0, 0, 1, 4, 2));
        r.put("modern", () -> one("modern house, wall under the overhang x 10", m.get("modern"), 10, 0, 0, 10, 2, 8));
        r.put("modern2", () -> one("modern house, front wall z 0 below", m.get("modern"), 0, 0, 0, 10, 2, 0));
        r.put("dome", () -> one("dome, a quarter of its foot", m.get("dome"), 1, 0, 1, 9, 2, 9));
        r.put("dome2", () -> one("dome, its crown 5x5", m.get("dome"), -2, 8, -2, 2, 9, 2));
        r.put("dome3", () -> one("dome, its foot but for a quarter", m.get("dome"), -9, 0, -9, 9, 1, 0));
        r.put("market", () -> one("market, one middle fence post", m.get("market"), 5, 0, 5, 5, 2, 5));
        r.put("market2", () -> one("market, a side of posts", m.get("market"), 0, 0, 0, 15, 2, 0));
        r.put("water", () -> one("water tower, one leg", m.get("watertower"), 1, 0, 1, 1, 8, 1));
        r.put("water2", () -> one("water tower, two legs of a side", m.get("watertower"), 1, 0, 1, 1, 8, 5));
        r.put("water3", () -> one("water tower, two legs across", m.get("watertower"), 1, 0, 1, 1, 0, 1));
        r.put("tree", () -> one("tree house, 3 of its trunk of 4", m.get("treehouse"), 0, 2, 0, 1, 2, 0));
        r.put("jetty", () -> one("jetty, the two legs under the statue", m.get("jetty"), 20, 0, 0, 20, 2, 2));
        r.put("jetty2", () -> one("jetty, four legs at the statue's end", m.get("jetty"), 16, 0, 0, 20, 2, 2));
        r.put("tower", () -> one("tower by a cottage, its foot gone", m.get("tower+cottage"), 0, 0, 0, 4, 3, 4));
        r.put("tower half", () -> one("tower by a cottage, its foot but the side at the cottage", m.get("tower+cottage"), 0, 0, 0, 3, 3, 4));
        r.put("cabin", () -> one("cabin, its front wall", m.get("cabin"), 0, 0, 0, 7, 3, 0));
        r.put("barn", () -> one("barn, a long wall", m.get("barn"), 0, 0, 0, 16, 3, 0));
        r.put("barn2", () -> one("barn, half of both long walls", m.get("barn"), 0, 0, 0, 8, 3, 10));
        r.put("chand", () -> one("hall with a chandelier, three walls of four below", m.get("chandelier"), 1, 0, 0, 12, 2, 12));
        r.put("ramp", () -> one("rampart 21 long, foot out but for both ends", new Site().box(0, 0, 0, 2, 6, 20, S), 0, 0, 1, 2, 0, 19));
        r.put("deep", () -> one("brick wall 21 x 5, foot out but for both ends", new Site().box(0, 0, 0, 0, 4, 20, K), 0, 0, 1, 0, 0, 19));
        r.put("cant", () -> one("slab 5 wide fixed to a wall, sticks out 3, its post mined", new Site().box(0, 0, 0, 0, 8, 4, S).box(1, 4, 0, 3, 4, 4, C).box(3, 0, 2, 3, 3, 2, L), 3, 0, 2, 3, 3, 2));
        r.put("store", () -> one("stone store on a deck of boards on walls, one wall out", new Site().box(0, 0, 0, 8, 3, 8, B).box(1, 0, 1, 7, 3, 7, Site.O).box(0, 4, 0, 8, 4, 8, B).box(3, 5, 3, 5, 9, 5, S), 0, 0, 1, 0, 3, 8));
        r.put("mill", () -> one("stone ring over an open hall on 4 posts, one post", ring(), 0, 0, 0, 0, 3, 0));
        for (var e : r.entrySet()) if (a.length == 0 || e.getKey().contains(a[0])) e.getValue().run();
    }
    static Site ring() { Site s = new Site(); for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) s.box(x, 0, z, x, 3, z, Site.S); return s.box(0, 4, 0, 8, 8, 8, Site.S).box(1, 4, 1, 7, 8, 7, Site.O); }
}
