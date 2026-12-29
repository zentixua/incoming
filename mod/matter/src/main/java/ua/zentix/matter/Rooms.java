package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Rooms, caves and tunnels that matter was born in, and the widest cells that still tell their air from what lies behind their walls. A cell has one number for all its air: one that holds a room
 * and the street beside it puts the room's smoke into the street, however thick the wall. So while a room holds matter its cells stay that small, whatever is short; the farthest from the eye go first.
 */
final class Rooms {
    /** Air of a room that is looked at, blocks, and how far from the burst, m: as far as a wall is one ({@link MatterBlocks#HALL}). */
    static final int BLOCKS = 16384, FAR = (int) MatterBlocks.HALL;
    /** The widest cells of a room; a brick of them is 64 m wide, so they cost next to nothing. */
    private static final int WIDEST = 3;
    /** So much of a room's air may lie in cells where it meets other air (est.), at a door or a mouth. None may where a wall parts the two. */
    private static final double MEETS = 1 / 8.;
    /** Rooms that keep their cells at once (est.), s after which one without matter is forgotten, and after which its walls are looked at anew. */
    static final int MOST = 12; private static final double KEPT = 3, ANEW = 5;

    /** A room's box, engine metres, and its widest cells, m. */
    record Room(float x0, float y0, float z0, float x1, float y1, float z1, float cell) {
        boolean holds(double x, double y, double z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }
        boolean meets(float x, float y, float z, float s, float t) { return x < x1 && x + s > x0 && y < y1 && y + t > y0 && z < z1 && z + s > z0; }
    }

    private static final class Known {
        final double x, y, z; Room room; double held, looked;
        Known(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    }

    private final List<Known> all = new ArrayList<>();

    /** A source stands under a roof at the place at {@code now}, s; {@code anew}: its burst has just broken walls. */
    void add(MatterBlocks blocks, double x, double y, double z, double now, boolean anew) {
        for (Known k : all) if (k.room.holds(x, y, z)) { k.held = now; if (anew) look(k, blocks, now); if (k.room == null) all.remove(k); return; }
        Known k = new Known(x, y, z); look(k, blocks, now); if (k.room != null) { k.held = now; all.add(k); }
    }

    private static void look(Known k, MatterBlocks blocks, double now) { k.looked = now; k.room = of(blocks, k.x, k.y, k.z); }

    /** Lets go of those without matter ({@code holds} answers) and of the farthest of too many, and looks at the walls of one more. The boxes for {@link MatterEngine#rooms}. */
    List<Room> now(MatterBlocks blocks, Predicate<Room> holds, double now, double eyeX, double eyeY, double eyeZ) {
        if (all.isEmpty()) return List.of();
        Known old = null; for (Known k : all) { if (holds.test(k.room)) k.held = now; if (now - k.looked > ANEW && (old == null || k.looked < old.looked)) old = k; }
        all.removeIf(k -> now - k.held > KEPT);
        if (old != null && all.contains(old)) { look(old, blocks, now); if (old.room == null) all.remove(old); }
        if (all.size() > MOST) { all.sort(java.util.Comparator.comparingDouble(k -> (k.x - eyeX) * (k.x - eyeX) + (k.y - eyeY) * (k.y - eyeY) + (k.z - eyeZ) * (k.z - eyeZ))); all.subList(MOST, all.size()).clear(); }
        return all.stream().map(k -> k.room).toList();
    }

    void clear() { all.clear(); }

    /** A cave looked at for nobody: Java compiles the way of it before the first burst in one, whose frame it would take 20 ms ({@link MatterWarm#run}). */
    static double rehearse(int seed) {
        int wide = 6 + seed % 7; MatterBlocks cave = new MatterBlocks() {
            @Override public float height(float x, float z) { return x == .5f && z == .5f ? -12 : 0; }
            @Override public ua.zentix.matter.source.Dust kind(float x, float z) { return ua.zentix.matter.source.Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < -12 || y < 0 && !(x == 0 && z == 0) && (y >= -3 || Math.abs(x) > wide || Math.abs(z) > wide); }
        };
        double[] at = cave.covered(.5, -11.5, .5, cave.walls(.5, -11.5, .5)); Room r = at == null ? null : of(cave, at[0], at[1], at[2]); double sum = r == null ? 0 : r.cell;
        for (int i = 0; i < 64; i++) sum += cave.blown(.5, -11.5, .5, i - 32, 0, seed % 9) ? 1 : 0; return sum;
    }

    /**
     * The room round a place by its blocks: the air under roofs that is joined to it. Its cells are the widest of which hardly any holds that air and the sky's or another room's; null: the place is in
     * the open.
     */
    static @Nullable Room of(MatterBlocks blocks, double x, double y, double z) {
        int n = 2 * FAR + 1, bx = (int) Math.floor(x) - FAR, by = (int) Math.floor(y) - FAR, bz = (int) Math.floor(z) - FAR; int[] top = new int[n * n]; Arrays.fill(top, Integer.MIN_VALUE);
        java.util.BitSet in = new java.util.BitSet(n * n * n); int[] at = new int[BLOCKS]; int first = 0, met = 0, start = FAR + n * (FAR + n * FAR);
        if (blocks.full(bx + FAR, by + FAR, bz + FAR) || by + FAR >= top(blocks, top, n, bx, bz, FAR, FAR)) return null;
        in.set(start); at[met++] = start; int x0 = FAR, y0 = FAR, z0 = FAR, x1 = FAR, y1 = FAR, z1 = FAR;
        while (first < met && met < BLOCKS) {
            int i = at[first++], a = i % n, c = i / n % n, d = i / (n * n);
            x0 = Math.min(x0, a); x1 = Math.max(x1, a); y0 = Math.min(y0, c); y1 = Math.max(y1, c); z0 = Math.min(z0, d); z1 = Math.max(z1, d);
            for (int s = 0; s < 6 && met < BLOCKS; s++) {
                int e = (s & 1) * 2 - 1, p = a + (s >> 1 == 0 ? e : 0), q = c + (s >> 1 == 1 ? e : 0), r = d + (s >> 1 == 2 ? e : 0); if (p < 0 || q < 0 || r < 0 || p >= n || q >= n || r >= n) continue;
                int j = p + n * (q + n * r); if (in.get(j) || by + q >= top(blocks, top, n, bx, bz, p, r) || blocks.full(bx + p, by + q, bz + r)) continue;
                in.set(j); at[met++] = j;
            }
        }
        boolean whole = met < BLOCKS; int l = WIDEST; while (l > 1 && mixed(blocks, top, in, at, met, n, bx, by, bz, l, whole) > MEETS * met) l--;
        return new Room(bx + x0 - 1, by + y0 - 1, bz + z0 - 1, bx + x1 + 2, by + y1 + 2, bz + z1 + 2, MatterGrid.ACROSS[l]);
    }

    /** Blocks of the room's air in cells of the level that hold air of the sky or, where the room is known {@code whole}, of another room; as good as all of it if in one a wall parts them. */
    private static int mixed(MatterBlocks blocks, int[] top, java.util.BitSet in, int[] at, int met, int n, int bx, int by, int bz, int l, boolean whole) {
        int s = (int) MatterGrid.ACROSS[l], sum = 0; var cells = new it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap();
        for (int k = 0; k < met; k++) {
            int i = at[k], cx = Math.floorDiv(bx + i % n, s), cy = Math.floorDiv(by + i / n % n, s), cz = Math.floorDiv(bz + i / (n * n), s); long key = MatterGrid.key(cx, cy, cz);
            byte with = cells.get(key); if (with == 0) cells.put(key, with = other(blocks, top, in, n, bx, by, bz, cx * s, cy * s, cz * s, s, whole));
            if (with == PARTED) return Integer.MAX_VALUE; if (with == JOINED) sum++;
        }
        return sum;
    }

    private static final byte ALONE = 1, JOINED = 2, PARTED = 3;

    /** Whether the cell holds other air beside the room's, and whether the two touch in it. */
    private static byte other(MatterBlocks blocks, int[] top, java.util.BitSet in, int n, int bx, int by, int bz, int x, int y, int z, int s, boolean whole) {
        byte[] of = new byte[s * s * s]; boolean any = false;       // 1: the room's air, 2: other
        for (int c = 0; c < s; c++) for (int a = 0; a < s; a++) {
            int p = x + a - bx, r = z + c - bz; boolean known = p >= 0 && r >= 0 && p < n && r < n; int high = known ? top(blocks, top, n, bx, bz, p, r) : (int) blocks.height(x + a + .5f, z + c + .5f);
            for (int b = 0; b < s; b++) {
                int q = y + b - by; boolean mine = known && q >= 0 && q < n && in.get(p + n * (q + n * r));
                if (mine) of[a + s * (b + s * c)] = 1; else if (y + b >= high || whole && !blocks.full(x + a, y + b, z + c)) { of[a + s * (b + s * c)] = 2; any = true; }
            }
        }
        if (!any) return ALONE;
        for (int c = 0; c < s; c++) for (int b = 0; b < s; b++) for (int a = 0; a < s; a++) {
            int i = a + s * (b + s * c), f = of[i]; if (f == 0) continue;
            if (a > 0 && of[i - 1] + f == 3 || b > 0 && of[i - s] + f == 3 || c > 0 && of[i - s * s] + f == 3) return JOINED;
        }
        return PARTED;
    }

    private static int top(MatterBlocks blocks, int[] top, int n, int bx, int bz, int p, int r) { int i = p + n * r; return top[i] != Integer.MIN_VALUE ? top[i] : (top[i] = (int) blocks.height(bx + p + .5f, bz + r + .5f)); }
}
