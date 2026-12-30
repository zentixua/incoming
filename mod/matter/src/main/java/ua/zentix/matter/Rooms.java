package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Rooms, caves and tunnels that matter was born in, and the widest cells that still tell their air from what lies behind their walls. A cell has one number for all its air: one that holds a room
 * and the street beside it puts the room's smoke into the street, however thick the wall. So while a room holds matter its cells stay that small, whatever is short; the farthest from the eye go first.
 * What is shut in does not thin away, so a room far from the eye is let go of after a while: from there nobody sees by which side its smoke leaves.
 */
final class Rooms {
    /** Air of a room that is looked at, blocks, and how far from the burst, m: as far as a wall is one ({@link MatterBlocks#HALL}). */
    static final int BLOCKS = 16384, FAR = (int) MatterBlocks.HALL;
    /** The widest cells of a room; a brick of them is 64 m wide, so they cost next to nothing. */
    private static final int WIDEST = 3;
    /** So much of a room's air may lie in cells where it meets other air (est.), at a door or a mouth. None may where a wall parts the two. */
    private static final double MEETS = 1 / 8.;
    /** Rooms that keep their cells at once (est.) and those that are known, s after which one without matter is forgotten, and after which its walls are looked at anew. */
    static final int MOST = 12, KNOWN = 64; private static final double KEPT = 10, ANEW = 5;
    /** So far off, m, a room keeps its cells no longer than so many s after its last source (est.); and all rooms together have at most this share of the bricks, the nearest first. */
    static final double OFF = 200, LONG = 60, SHARE = 1 / 5.;
    /** The contrast at which a dark thing is told from the haze, and that of the air's haze by day, below which nothing is (the visual range by the WMO's .05 and by Koschmieder's .02): between them a room stays as it was. */
    static final double SEEN = .05, UNSEEN = .02;
    /** Seconds after which a room is asked that again, and rooms asked in a step. */
    private static final double AGAIN = .2; private static final int ASKS = 16;
    /** Cells of this width, m, and wider ones are there under any cloud: they are not a room's price. */
    private static final float SHARED = 16;

    /** A room's box, engine metres, its widest cells, m, and its air, a block a bit from the low corner of the box looked at, and how many blocks that is. */
    record Room(float x0, float y0, float z0, float x1, float y1, float z1, float cell, java.util.BitSet air, int many, int bx, int by, int bz) {
        /** Whether the block at the place is the room's air: the next room may stand in the same box. */
        boolean holds(double x, double y, double z) {
            int n = 2 * FAR + 1, a = (int) Math.floor(x) - bx, b = (int) Math.floor(y) - by, c = (int) Math.floor(z) - bz; return a >= 0 && b >= 0 && c >= 0 && a < n && b < n && c < n && air.get(a + n * (b + n * c));
        }
        /**
         * Adds the bricks it asks for to {@code of}, by level: those of its cells, their parents and the neighbours those come with ({@link MatterGrid#make}), up to cells of {@link #SHARED}, which any cloud there has.
         * @return how many were not there
         */
        int bricks(List<it.unimi.dsi.fastutil.longs.LongOpenHashSet> of) {
            int l = 0, more = 0; while (MatterGrid.ACROSS[l] < cell) l++; double s = 16 * cell; List<int[]> now = new ArrayList<>();
            for (int x = (int) Math.floor(x0 / s); x <= Math.floor(x1 / s); x++) for (int y = (int) Math.floor(y0 / s); y <= Math.floor(y1 / s); y++) for (int z = (int) Math.floor(z0 / s); z <= Math.floor(z1 / s); z++) now.add(new int[]{x, y, z});
            for (; MatterGrid.ACROSS[l] < SHARED; l++) {
                List<int[]> up = new ArrayList<>();
                for (int[] b : now) {
                    if (!of.get(l).add(MatterGrid.key(b[0], b[1], b[2]))) continue; more++; int x = b[0] >> 1, y = b[1] >> 1, z = b[2] >> 1;
                    up.add(new int[]{x, y, z}); up.add(new int[]{x + (b[0] & 1) * 2 - 1, y, z}); up.add(new int[]{x, y + (b[1] & 1) * 2 - 1, z}); up.add(new int[]{x, y, z + (b[2] & 1) * 2 - 1});
                }
                now = up;
            }
            return more;
        }
        boolean meets(float x, float y, float z, float s, float t) { return x < x1 && x + s > x0 && y < y1 && y + t > y0 && z < z1 && z + s > z0; }
    }

    private static final class Known {
        double x, y, z, held, looked, fed, born, asked = -1e9; boolean shows = true; Room room;
        double off(double ex, double ey, double ez) { return Math.sqrt((x - ex) * (x - ex) + (y - ey) * (y - ey) + (z - ez) * (z - ez)); }
    }

    private final List<Known> all = new ArrayList<>();
    /** For a comparison in the lab: as if nothing were under a roof. */
    boolean none;

    /** A source stands under a roof at the place at {@code now}, s; {@code anew}: its burst has just broken walls. */
    void add(MatterBlocks blocks, double x, double y, double z, double now, boolean anew) {
        if (none) return; Known k = null; for (Known o : all) if (o.room.holds(x, y, z)) k = o;
        if (k == null) { k = new Known(); all.add(k); } else if (!anew) { k.fed = k.held = now; return; }
        k.fed = k.held = now; if (!look(k, blocks, x, y, z, now)) all.remove(k);
    }

    /** False: there is no roof over the place any more. */
    private static boolean look(Known k, MatterBlocks blocks, double x, double y, double z, double now) { k.x = x; k.y = y; k.z = z; k.looked = now; k.room = of(blocks, x, y, z); return k.room != null; }

    /** The same where the place itself may have come under a hole, or been filled: beside it the room may stand still. */
    private static boolean again(Known k, MatterBlocks blocks, double now) {
        if (look(k, blocks, k.x, k.y, k.z, now)) return true;
        double[] at = blocks.covered(k.x, k.y, k.z, blocks.walls(k.x, k.y, k.z)); return at != null && look(k, blocks, at[0], at[1], at[2], now);
    }

    /** What is given in the step of {@code dt} s to come, for the rooms it is born in. */
    void given(List<Release> now, double dt) {
        for (Known k : all) { k.born *= Math.exp(-dt / KEPT); for (Release r : now) if (MatterEngine.bornIn(k.room, r)) k.born += r.amounts().soot() + r.amounts().fine() + r.amounts().coarse() + r.amounts().mist(); }
    }

    /** {@code shows}: how plainly an eye tells a room's smoke from a great burst's dust, by the room and what was born in it; null: there is none, and every wall counts.
     * Lets go of those without matter ({@code holds} answers) and looks at the walls of one more. The nearest that have their share of the {@code slots}, for {@link MatterEngine#rooms}. */
    List<Room> now(MatterBlocks blocks, Predicate<Room> holds, java.util.function.@Nullable ToDoubleBiFunction<Room, Double> shows, double now, double eyeX, double eyeY, double eyeZ, int slots) {
        if (all.isEmpty()) { beyond = List.of(); return List.of(); }
        for (Known k : all) if (holds.test(k.room)) k.held = now;
        if (shows == null) for (Known k : all) { k.shows = true; k.asked = -1e9; }
        // who waited longest first: by the distance the far ones of a burning town never had their turn
        else all.stream().filter(k -> now - k.asked >= AGAIN).sorted(java.util.Comparator.comparingDouble(k -> k.asked)).limit(ASKS).forEach(k -> { k.asked = now; double c = shows.applyAsDouble(k.room, k.born); if (c < UNSEEN) k.shows = false; else if (c > SEEN) k.shows = true; });
        all.removeIf(k -> now - k.held > KEPT || now - k.fed > LONG && k.off(eyeX, eyeY, eyeZ) > OFF);
        Known old = null; for (Known k : all) if (now - k.looked > ANEW && (old == null || k.looked < old.looked)) old = k;
        if (old != null && !again(old, blocks, now)) all.remove(old);
        all.sort(java.util.Comparator.comparingDouble(k -> k.off(eyeX, eyeY, eyeZ))); if (all.size() > KNOWN) all.subList(KNOWN, all.size()).clear();
        List<Room> of = new ArrayList<>(); double left = SHARE * slots; var asked = sets();
        beyond = new ArrayList<>();
        for (Known k : all) { if (!k.shows) continue; if (of.size() == MOST) { beyond.add(k.room); continue; } var with = sets(); for (int l = 0; l < with.size(); l++) with.get(l).addAll(asked.get(l)); int more = k.room.bricks(with); if (more > left) { beyond.add(k.room); continue; } left -= more; asked = with; of.add(k.room); }
        return of;
    }

    /** Rooms of the last {@link #now} that got no bricks of their own: what is born there waits. */
    List<Room> beyond = List.of();

    /** Bricks by level, none yet. */
    static List<it.unimi.dsi.fastutil.longs.LongOpenHashSet> sets() { return java.util.stream.IntStream.range(0, MatterGrid.SHALLOW).mapToObj(l -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).toList(); }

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
        return new Room(bx + x0 - 1, by + y0 - 1, bz + z0 - 1, bx + x1 + 2, by + y1 + 2, bz + z1 + 2, MatterGrid.ACROSS[l], in, met, bx, by, bz);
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
