package ua.zentix.destruction.law;

import front.OneFront;

/** The land round a charge as it lies: soil, rock and water that are no part of a building ({@link Blown}'s own, for any number of charges and houses). */
final class Lie {
    /** Of a block: -1 not listed, 0 part of a building, 1 land that was listed. */
    interface Listed { int is(int x, int y, int z); }
    private static final Stuff ROCK = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);
    private final Cells t;
    private final int cx, cy, cz;
    private final boolean wet;
    private final Listed listed;
    Lie(Cells t, Many.Charge c, Listed listed) { this.t = t; cx = c.x(); cy = c.y(); cz = c.z(); this.listed = listed; wet = water(t.at(cx, cy, cz)); }
    /** To a wave from without water is as hard as rock; to a charge in the water it is open. */
    static boolean water(Stuff s) { return !s.solid() && s.density() > 500; }
    private static boolean raw(Cells t, boolean wet, int x, int y, int z) { if (y < 0) return true; Stuff q = t.at(x, y, z); return q.natural() || !wet && water(q); }
    /** Three wide or more at its height: narrower it is a wall or a curtain. */
    static boolean wide(Cells t, boolean wet, int x, int y, int z) {
        for (int k = 0; k < 9; k++) {
            int o = k == 0 ? 4 : k == 4 ? 0 : k, a = x + o / 3 - 1, b = z + o % 3 - 1;
            boolean all = true;
            for (int i = 0; i < 9 && all; i++) all = raw(t, wet, a + i / 3 - 1, y, b + i % 3 - 1);
            if (all) return true;
        }
        return false;
    }
    private boolean near(int x, int y, int z) { return raw(t, wet, x, y, z) && wide(t, wet, x, y, z); }
    private boolean is(int x, int y, int z) { if (y < 0) return true; if (!raw(t, wet, x, y, z)) return false; int i = listed.is(x, y, z); return i >= 0 ? i == 1 : wide(t, wet, x, y, z); }

    /** The highest block or water of every column under a height, looked for once for all the charges over one land. Any thread. */
    static final class Tops {
        private final Cells t;
        private final int x0, z0, w, d, from;
        private final int[] is;
        Tops(Cells t, int x0, int z0, int x1, int z1, int from) { this.t = t; this.x0 = x0; this.z0 = z0; w = x1 - x0 + 1; d = z1 - z0 + 1; this.from = from; is = new int[w * d]; }
        /** -1: nothing over the ground. */
        int at(int x, int z) {
            int k = (x - x0) * d + z - z0, v = is[k];
            if (v != 0) return v - 2;
            int y = from;
            while (y > -1) { Stuff q = t.at(x, y, z); if (q.solid() || water(q)) break; y--; }
            is[k] = y + 2;
            return y;
        }
        boolean has(int x, int z, int reach, int y) { return x - reach >= x0 && z - reach >= z0 && x + reach < x0 + w && z + reach < z0 + d && y <= from; }
    }
    OneFront front(double kg, int reach, int roof, int lowest) { return front(kg, reach, roof, lowest, null); }
    /** roof and lowest: of all that is listed. */
    OneFront front(double kg, int reach, int roof, int lowest, Tops known) {
        int side = 2 * reach + 3;
        int[] tops = new int[side * side];
        int lo = Math.min(cy, lowest), hi = roof;
        boolean share = known != null && !wet && known.has(cx, cz, reach + 1, Math.max(roof, cy + reach));
        for (int a = -reach - 1, k = 0; a <= reach + 1; a++) for (int b = -reach - 1; b <= reach + 1; b++, k++) {
            int y = Math.max(roof, cy + reach), least = Math.max(-1, cy - reach);
            if (share) { int h = known.at(cx + a, cz + b); if (h <= y) y = Math.max(h, least); }
            while (y > least) { Stuff q = t.at(cx + a, y, cz + b); if (q.solid() || !wet && water(q)) break; y--; }
            tops[k] = y;
            lo = Math.min(lo, y + 1);
            hi = Math.max(hi, y);
        }
        int floor = lo, high = hi;
        OneFront f = new OneFront(new OneFront.Land() {
            public Stuff at(int x, int y, int z) { x += cx; y += cy; z += cz; return is(x, y, z) ? ROCK : t.at(x, y, z); }
            public int top(int x, int z) { x += reach + 1; z += reach + 1; return (x < 0 || z < 0 || x >= side || z >= side ? cy - 1 : tops[x * side + z]) - cy; }
            public int low() { return floor - 4 - cy; }
            public int high() { return high + 1 - cy; }
        }, 0, 0, 0, OneFront.Wave.tnt(kg), reach);
        f.field((x, y, z, r) -> {});
        return f;
    }

    /** {@code Blown.Lie.height}: how high over a plain the charge would have as much land as near. */
    int height() {
        double sum = 0;
        int many = 0, round = Blown.ROUND;
        for (int a = -round; a <= round; a++) for (int b = -round; b <= round; b++) if (a * a + b * b <= round * round) {
            int d = 0;
            if (near(cx + a, cy, cz + b)) { while (d < 16 && near(cx + a, cy + d, cz + b)) d++; sum += 4 - 1 / (d + .5); }
            else { while (!near(cx + a, cy - 1 - d, cz + b)) d++; sum += 1 / (d + .5); }
            many++;
        }
        return (int) Math.max(0, Math.rint(Math.rint((many / sum - .5) * 1e6) / 1e6));
    }
}
