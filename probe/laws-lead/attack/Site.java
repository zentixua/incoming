package ua.zentix.destruction.law;

import java.util.*;

/** The attacker's buildings, as players build. */
final class Site {
    static final Stuff B = Stuffs.BOARDS, L = Stuffs.LOG, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE, G = Stuffs.GLASS, O = Stuff.AIR, F = Stuffs.FENCE, T = Stuffs.TRIFLE, E = Stuffs.SOIL, V = Stuffs.LEAVES, M = Stuffs.METAL, R = Stuffs.ROCK, W = Stuffs.GOODS;
    final Town t = new Town();
    final TreeMap<String, int[]> at = new TreeMap<>();

    Site box(int a, int b, int c, int d, int e, int f, Stuff s) {
        for (int x = Math.min(a, d); x <= Math.max(a, d); x++) for (int y = Math.min(b, e); y <= Math.max(b, e); y++) for (int z = Math.min(c, f); z <= Math.max(c, f); z++) set(x, y, z, s);
        return this;
    }
    Site set(int x, int y, int z, Stuff s) {
        t.set(x, y, z, s);
        String k = x + " " + y + " " + z;
        if (s.form() == Stuff.Form.VOID) at.remove(k); else at.put(k, new int[]{x, y, z});
        return this;
    }
    /** Ground dug out: air, no block of the building. */
    Site dig(int a, int b, int c, int d, int e, int f) { return box(a, b, c, d, e, f, O); }
    List<int[]> list() { return new ArrayList<>(at.values()); }
    Stand stand() { int[][] c = Run.columns(list()); return new Stand(t, c[0], c[1], c[2]); }
    /** Moved: k quarter turns, mirrored, shifted. */
    Site moved(int turns, boolean mirror, int dx, int dz) {
        Site s = new Site();
        for (int y = -12; y < 0; y++) for (int x = -12; x < 60; x++) for (int z = -12; z < 60; z++) if (t.at(x, y, z).form() == Stuff.Form.VOID) { int[] p = move(new int[]{x, y, z}, turns, mirror, dx, dz); s.t.set(p[0], p[1], p[2], O); }
        for (int[] q : at.values()) { int[] p = move(q, turns, mirror, dx, dz); s.set(p[0], p[1], p[2], t.at(q[0], q[1], q[2])); }
        return s;
    }
    static int[] move(int[] p, int turns, boolean mirror, int dx, int dz) {
        int x = mirror ? -p[0] : p[0], z = p[2];
        for (int k = 0; k < turns; k++) { int q = x; x = -z; z = q; }
        return new int[]{x + dx, p[1], z + dz};
    }

    static LinkedHashMap<String, Site> all() {
        LinkedHashMap<String, Site> m = new LinkedHashMap<>();
        Site s;
        // farm: gabled barn of boards on logs, loft with hay, ridge beam
        s = new Site().box(0, 0, 0, 16, 4, 10, B).box(1, 0, 1, 15, 4, 9, O);
        for (int x = 0; x <= 16; x += 4) for (int z = 0; z <= 10; z += 10) s.box(x, 0, z, x, 4, z, L);
        for (int k = 0; k <= 5; k++) { s.box(0, 5 + k, k, 16, 5 + k, k, Stuffs.ROOF).box(0, 5 + k, 10 - k, 16, 5 + k, 10 - k, Stuffs.ROOF); for (int z = k + 1; z < 10 - k; z++) s.set(0, 5 + k, z, B).set(16, 5 + k, z, B); }
        s.box(1, 4, 1, 15, 4, 9, B).box(2, 5, 3, 8, 6, 7, W).box(0, 0, 4, 0, 2, 6, O);
        m.put("barn", s);
        // castle: four towers, curtain walls with a walk, a gate arch, merlons
        s = new Site();
        for (int x : new int[]{0, 20}) for (int z : new int[]{0, 20}) { s.box(x, 0, z, x + 4, 10, z + 4, S).box(x + 1, 0, z + 1, x + 3, 9, z + 3, O); for (int k = 0; k <= 4; k += 2) s.set(x + k, 11, z, S).set(x + k, 11, z + 4, S).set(x, 11, z + k, S).set(x + 4, 11, z + k, S); }
        for (int z : new int[]{2, 22}) s.box(5, 0, z, 19, 6, z, S).box(5, 6, z - 1, 19, 6, z + 1, S);
        for (int x : new int[]{2, 22}) s.box(x, 0, 5, x, 6, 19, S).box(x - 1, 6, 5, x + 1, 6, 19, S);
        s.box(11, 0, 2, 13, 3, 2, O).set(12, 4, 2, O);
        m.put("castle", s);
        // modern house: concrete boxes, upper one overhangs 4, glass fronts, pool deck on thin posts
        s = new Site().box(0, 0, 0, 10, 2, 8, C).box(1, 0, 1, 9, 2, 7, O).box(0, 3, 0, 14, 3, 8, C).box(4, 4, 0, 14, 6, 8, C).box(5, 4, 1, 13, 6, 7, O).box(4, 7, 0, 14, 7, 8, C).box(14, 4, 1, 14, 6, 7, G).box(10, 0, 2, 10, 2, 6, G);
        m.put("modern", s);
        // tree house: trunk 2x2, leaves, deck, cabin, ladder rail
        s = new Site().box(0, 0, 0, 1, 12, 1, L).box(-4, 10, -4, 5, 13, 5, V).box(0, 0, 0, 1, 12, 1, L).box(-3, 6, -3, 4, 6, 4, B).box(0, 6, 0, 1, 6, 1, L);
        for (int k = -3; k <= 4; k++) s.set(k, 7, -3, F).set(k, 7, 4, F).set(-3, 7, k, F).set(4, 7, k, F);
        s.box(2, 7, -1, 3, 8, 2, B).box(2, 7, 0, 2, 8, 0, O).box(2, 9, -1, 3, 9, 2, B);
        m.put("treehouse", s);
        // tower crane: lattice mast of fences/metal, jib 14, counter jib with a stone weight, hook on a chain
        s = new Site().box(0, 0, 0, 2, 0, 2, S).box(1, 1, 1, 1, 18, 1, M).box(-5, 19, 1, 14, 19, 1, M).box(-5, 18, 1, -4, 18, 1, S).box(1, 20, 1, 1, 21, 1, M).box(12, 14, 1, 12, 18, 1, F).set(12, 13, 1, W);
        m.put("crane", s);
        // the same crane with a lattice mast 3x3
        s = new Site().box(0, 0, 0, 2, 18, 2, M).box(1, 0, 1, 1, 18, 1, O).box(0, 19, 0, 2, 19, 2, M).box(-6, 19, 1, 14, 19, 1, M).box(-6, 18, 1, -5, 18, 1, S).box(12, 14, 1, 12, 18, 1, F).set(12, 13, 1, W);
        for (int y = 0; y <= 18; y++) if (y % 3 != 0) for (int[] p : new int[][]{{1, 0}, {0, 1}, {2, 1}, {1, 2}}) s.set(p[0], y, p[1], O);
        m.put("crane2", s);
        // ship in a dock on keel blocks, two masts with wool sails
        s = new Site();
        for (int x = 0; x <= 22; x++) { int w = Math.min(3, Math.min(x, 22 - x) / 2 + 1); s.box(x, 1, -w + 1, x, 1, w - 1, B).box(x, 2, -w, x, 4, -w, B).box(x, 2, w, x, 4, w, B).box(x, 4, -w, x, 4, w, B); }
        for (int x = 2; x <= 20; x += 3) s.set(x, 0, 0, L);
        for (int x : new int[]{6, 15}) s.box(x, 2, 0, x, 16, 0, L).box(x, 14, -4, x, 14, 4, L).box(x, 9, -4, x, 13, -1, W).box(x, 9, 1, x, 13, 4, W).box(x, 8, -4, x, 8, 4, L);
        m.put("ship", s);
        // arch bridge, semicircle, one wide of masonry, deck over it with spandrel posts
        s = new Site();
        for (int x = 0; x <= 24; x++) { int y = (int) Math.round(Math.sqrt(Math.max(0, 144 - (x - 12) * (x - 12)))) * 2 / 3; int yn = (int) Math.round(Math.sqrt(Math.max(0, 144 - (Math.abs(x - 12) + 1.) * (Math.abs(x - 12) + 1.)))) * 2 / 3; s.box(x, Math.min(yn + (yn < y ? 1 : 0), y), 0, x, y, 2, S); if (x % 4 == 0) s.box(x, y, 0, x, 9, 2, S); }
        s.box(0, 9, 0, 24, 9, 2, S);
        m.put("archbridge", s);
        // dome of masonry, radius 9
        s = new Site();
        for (int x = -9; x <= 9; x++) for (int y = 0; y <= 9; y++) for (int z = -9; z <= 9; z++) { double r = Math.sqrt(x * x + y * y + z * z); if (r < 9.5 && r >= 8.4) s.set(x, y, z, S); }
        s.box(0, 0, -9, 0, 2, -8, O);
        m.put("dome", s);
        // two soil islands afloat and a plank bridge (skyblock)
        s = island(false);
        m.put("islands", s);
        m.put("islands-even", island(true));
        // sky base of cobble: two platforms and a walk, all man-made
        s = new Site().box(0, 30, 0, 8, 30, 8, S).box(9, 30, 4, 16, 30, 4, S).box(17, 30, 0, 24, 30, 8, S).box(18, 31, 1, 23, 33, 7, B).box(19, 31, 2, 22, 33, 6, O).box(18, 34, 1, 23, 34, 7, B).box(18, 31, 4, 18, 32, 4, O);
        m.put("skybase", s);
        // spiral stair round a post
        s = new Site().box(0, 0, 0, 0, 16, 0, L);
        int[][] ring = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
        for (int y = 0; y <= 15; y++) s.set(ring[y % 8][0], y, ring[y % 8][1], S);
        m.put("spiral", s);
        // dig-out: cellar in the ground under a house, floor boards at y = 0, soil sides
        s = new Site();
        for (int y = -4; y <= -1; y++) s.dig(0, y, 0, 8, y, 8);
        for (int y = -4; y <= -1; y++) for (int k = 0; k <= 8; k++) s.set(k, y, 0, S).set(k, y, 8, S).set(0, y, k, S).set(8, y, k, S);
        s.box(0, 0, 0, 8, 0, 8, B).box(0, 1, 0, 8, 3, 8, K).box(1, 1, 1, 7, 3, 7, O).box(0, 4, 0, 8, 4, 8, B).box(4, 1, 0, 4, 2, 0, O);
        m.put("cellar", s);
        // market hall: wide wooden roof on a colonnade of fences (players do that)
        s = new Site();
        for (int x = 0; x <= 15; x += 5) for (int z = 0; z <= 10; z += 5) s.box(x, 0, z, x, 2, z, F);
        s.box(0, 3, 0, 15, 3, 10, B).box(2, 4, 2, 13, 4, 8, B).box(4, 5, 4, 11, 5, 6, B);
        m.put("market", s);
        // chandelier hall: iron hung on chains, lanterns, all from a concrete slab
        s = new Site().box(0, 0, 0, 12, 7, 12, K).box(1, 0, 1, 11, 7, 11, O).box(0, 8, 0, 12, 8, 12, C).box(6, 5, 6, 6, 7, 6, F).box(4, 4, 6, 8, 4, 6, M).box(6, 4, 4, 6, 4, 8, M).set(4, 3, 6, T).set(8, 3, 6, T).set(6, 3, 4, T).set(6, 3, 8, T).box(6, 0, 0, 6, 2, 0, O).set(2, 7, 2, T).set(3, 7, 3, T);
        m.put("chandelier", s);
        // water tower: tank 7x7x5 of planks full of goods on four log legs
        s = new Site();
        for (int x : new int[]{1, 5}) for (int z : new int[]{1, 5}) s.box(x, 0, z, x, 8, z, L);
        s.box(0, 9, 0, 6, 13, 6, B).box(1, 10, 1, 5, 13, 5, W);
        m.put("watertower", s);
        // jetty: a big stone statue on a deck at the end of a long plank walk
        s = new Site().box(0, 0, 0, 20, 3, 2, B);
        for (int x = 0; x <= 20; x++) for (int y = 0; y < 3; y++) for (int z = 0; z <= 2; z++) if (!(x % 4 == 0 && z != 1)) s.set(x, y, z, O); else s.set(x, y, z, L);
        s.box(18, 4, 0, 20, 9, 2, S);
        m.put("jetty", s);
        // tower beside a cottage, joined by one wall block row
        s = new Site().box(0, 0, 0, 4, 25, 4, S).box(1, 0, 1, 3, 25, 3, O).box(5, 0, 0, 11, 3, 6, B).box(6, 0, 1, 10, 3, 5, O).box(5, 4, 0, 11, 4, 6, B);
        m.put("tower+cottage", s);
        // log cabin row with leaves hedge, panes, doors, torches
        s = new Site().box(0, 0, 0, 7, 3, 6, L).box(1, 0, 1, 6, 3, 5, O).box(-1, 4, -1, 8, 4, 7, B).box(0, 5, 1, 7, 5, 5, B).box(1, 6, 3, 6, 6, 3, B).set(3, 1, 0, G).set(5, 1, 0, G).box(0, 0, 3, 0, 1, 3, Stuffs.DOOR).set(3, 3, 1, T).set(1, 2, 1, T).box(-3, 0, -3, 10, 1, -3, V).box(9, 0, -2, 9, 0, 7, F);
        m.put("cabin", s);
        return m;
    }

    static Site island(boolean even) {
        Site s = new Site();
        int w = 7;
        s.box(0, 30, 0, w, 32, 7, E).box(18, 30, 0, 18 + w - (even ? 0 : 2), 32, 7, E);
        s.box(w + 1, 32, 3, 17, 32, 4, B);
        s.box(20, 33, 2, 22, 35, 5, B).box(21, 33, 3, 21, 35, 4, O).box(3, 33, 3, 3, 37, 3, L);
        return s;
    }
}
