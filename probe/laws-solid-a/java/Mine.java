package ua.zentix.destruction.law;
import java.util.*;
/** Examiner's own buildings. */
final class Mine {
    static final Stuff W = Stuffs.BOARDS, L = Stuffs.LOG, B = Stuffs.BRICK, M = Stuffs.MASONRY, C = Stuffs.CONCRETE, G = Stuffs.GLASS, O = Stuff.AIR, F = Stuffs.FENCE, I = Stuffs.METAL;
    /** L-shaped brick house of three floors with slabs of boards. */
    static Town ell(Stuff w, Stuff f) {
        Town t = new Town();
        for (int s = 0; s < 3; s++) { int y = 4 * s;
            t.box(0, y, 0, 18, y + 2, 7, w).box(1, y, 1, 17, y + 2, 6, O).box(0, y, 7, 7, y + 2, 16, w).box(1, y, 7, 6, y + 2, 15, O).box(7, y, 1, 7, y + 2, 6, w).box(13, y, 1, 13, y + 2, 6, w);
            t.box(7, y, 3, 7, y + 1, 3, O).box(13, y, 4, 13, y + 1, 4, O);
            for (int x : new int[]{3, 10, 15}) t.set(x, y + 1, 0, G).set(x, y + 1, 7, G);
            for (int z : new int[]{3, 11}) t.set(0, y + 1, z, G);
            t.box(0, y + 3, 0, 18, y + 3, 7, f).box(0, y + 3, 7, 7, y + 3, 16, f); }
        return t.box(4, 0, 0, 4, 1, 0, O); }
    /** Chapel: nave 9 x 19, 8 high, steep roof, tower 5 x 5 x 20 in front. */
    static Town chapel() {
        Town t = new Town().box(0, 0, 0, 8, 7, 18, M).box(1, 0, 1, 7, 7, 17, O);
        for (int k = 0; k <= 4; k++) for (int z = 0; z <= 18; z++) { t.set(k, 8 + k, z, W).set(8 - k, 8 + k, z, W); if (k > 0) t.set(k, 7 + k, z, W).set(8 - k, 7 + k, z, W); }
        for (int z = 3; z < 18; z += 4) t.box(0, 3, z, 0, 5, z, G).box(8, 3, z, 8, 5, z, G);
        t.box(2, 0, -5, 6, 19, -1, M).box(3, 0, -4, 5, 19, -2, O).box(2, 20, -5, 6, 20, -1, W);
        return t.box(4, 0, -5, 4, 2, -5, O).box(4, 0, -1, 4, 2, 0, O); }
    /** Warehouse: concrete frame with brick panels, 21 x 13, one floor high 6, flat concrete roof. */
    static Town ware() {
        Town t = new Town().box(0, 0, 0, 20, 5, 12, B).box(1, 0, 1, 19, 5, 11, O);
        for (int x = 0; x <= 20; x += 5) for (int z : new int[]{0, 6, 12}) t.box(x, 0, z, x, 5, z, C);
        return t.box(0, 6, 0, 20, 6, 12, C).box(9, 0, 0, 11, 3, 0, O); }
    static Town dome(int r, Stuff s) { Town t = new Town(); for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = 0; y <= r; y++) { double d = Math.sqrt(x * x + y * y + z * z); if (d <= r + .2 && d > r - 1.2) t.set(x + r, y, z + r, s); } return t; }
    /** Spiral of single blocks round nothing, each touching the next by a face or an edge. */
    static Town spiral(Stuff s, int turns, boolean edge) { int[][] p = {{0,0},{1,0},{2,0},{3,0},{3,1},{3,2},{3,3},{2,3},{1,3},{0,3},{0,2},{0,1}}; Town t = new Town(); int y = 0; for (int k = 0; k < 12 * turns; k++) { int[] q = p[k % 12]; t.set(q[0], y, q[1], s); if (!edge && k % 2 == 1) t.set(q[0], y + 1, q[1], s); if (edge || k % 2 == 1) y++; } return t; }
    static Town diag(Stuff s, int n) { Town t = new Town(); for (int k = 0; k < n; k++) t.set(k, k, 0, s); return t; }
    static Town checker(Stuff s) { Town t = new Town(); for (int x = 0; x < 12; x++) for (int y = 0; y < 12; y++) for (int z = 0; z < 12; z++) if ((x + y + z) % 2 == 0) t.set(x, y, z, s); return t; }
    static Town glassTower() { Town t = new Town(); for (int s = 0; s < 15; s++) t.box(0, 4 * s, 0, 8, 4 * s + 2, 8, G).box(1, 4 * s, 1, 7, 4 * s + 2, 7, O).box(0, 4 * s + 3, 0, 8, 4 * s + 3, 8, C); return t; }
    static Town onGlass() { Town t = new Town().box(0, 0, 0, 12, 0, 12, G); Town h = Scenes.cabin(M, M, C); for (int[] b : Look.blocks(h)) t.set(b[0] + 2, b[1] + 1, b[2] + 2, h.at(b[0], b[1], b[2])); return t; }
    static Town fences(int n) { Town t = new Town().box(0, 0, 0, 0, 20, 0, L).box(0, 20, 0, n, 20, 0, L); for (int y = 8; y < 20; y++) t.set(n, y, 0, F); return t.box(n - 1, 5, -1, n + 1, 7, 1, M); }
    static Town arm(Stuff s, int l) { return new Town().box(0, 0, 0, 2, 12, 2, M).box(3, 9, 1, 2 + l, 9, 1, s); }
    static Town slabOnGlassPosts() { Town t = new Town(); for (int x : new int[]{0, 10}) for (int z : new int[]{0, 10}) t.box(x, 0, z, x, 5, z, G); return t.box(0, 6, 0, 10, 8, 10, C); }
    static Town iron() { Town t = new Town().box(0, 0, 0, 0, 30, 0, I); for (int k = 1; k < 30; k++) t.set(k, 30, 0, I); return t.box(28, 27, -2, 32, 32, 2, M); }
    static LinkedHashMap<String, Town> wild() { LinkedHashMap<String, Town> m = new LinkedHashMap<>();
        m.put("dome stone r15", dome(15, M)); m.put("dome glass r12", dome(12, G)); m.put("spiral brick 4 turns", spiral(B, 4, false)); m.put("spiral stone edge-only", spiral(M, 3, true)); m.put("diagonal line stone 30", diag(M, 30)); m.put("diagonal line wood 60", diag(W, 60));
        m.put("3d checkerboard brick", checker(B)); m.put("glass tower 15 floors", glassTower()); m.put("cabin on slab of glass", onGlass()); m.put("fence chain with stone weight", fences(12)); m.put("brick arm 60", arm(B, 60)); m.put("concrete arm 90", arm(C, 87)); m.put("3 thick concrete on glass posts", slabOnGlassPosts()); m.put("weight on iron crane", iron());
        m.put("L house", ell(B, W)); m.put("chapel", chapel()); m.put("warehouse", ware()); return m; }
    static LinkedHashMap<String, Town> real() { LinkedHashMap<String, Town> m = new LinkedHashMap<>(); m.put("L brick/boards", ell(B, W)); m.put("L wood", ell(W, W)); m.put("L stone/concrete", ell(M, C)); m.put("chapel", chapel()); m.put("warehouse", ware()); m.put("dome glass", dome(7, G)); m.put("dome brick", dome(7, B)); return m; }
}
