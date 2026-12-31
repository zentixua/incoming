package ua.zentix.matter;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Which bricks exist: nested levels, neighbours and the pool of atlas slots. Where a brick of level L exists, its parent of
 * level L+1 exists too. Knows nothing of GL.
 */
final class MatterGrid {
    /** Levels in use: {@link #SHALLOW}, and all where an event's cloud is kilometres high or the store needs wider cells ({@link #deepen}). */
    static final int LEVELS = 11, SHALLOW = 8, SIDE = 16, WORDS = 48;
    int deep = SHALLOW;
    /** Cell sizes, m: across and up. Above 8 m the cells are flat: smoke is wider than it is tall. */
    static final float[] ACROSS = {.5f, 1, 2, 4, 8, 16, 32, 64, 128, 256, 512}, UP = {.5f, 1, 2, 4, 8, 8, 8, 16, 32, 64, 128};

    final int slots;
    final Brick[] at;
    private final int[] free;
    private int freeCount;
    int births;
    /** Bricks asked for that no slot was left for, since the engine began. */
    int refused;
    private final List<Long2ObjectOpenHashMap<Brick>> byPlace = new ArrayList<>();
    final List<List<Brick>> levels = new ArrayList<>();
    /** Bricks made since the last {@link #settle}, parents before children. */
    final List<Brick> fresh = new ArrayList<>();
    /** Slots whose record, and pages whose content, changed. */
    final boolean[] dirty;
    boolean changed;
    private final MatterBlocks blocks;
    /** A cloud kilometres high is in the air: its coarse bricks have neighbours on every side ({@link #beside}). */
    boolean great;
    /**
     * Places whose brick was found full of blocks ({@link MatterBlocks#solid} answers only for the deep), by level: none is made there. Their
     * blocks stay asked, so a dug one is named by {@link MatterBlocks#reread} and {@link #opened}: from then on it may be made, with the blocks already read.
     */
    private final List<Long2ObjectOpenHashMap<Full>> full = new ArrayList<>();
    private static final class Full {
        final int x, y, z, until; boolean open;
        Full(int x, int y, int z, int until) { this.x = x; this.y = y; this.z = z; this.until = until; }
    }
    private int round;
    /** Steps such a place is remembered. */
    static final int REMEMBERED = 200;

    MatterGrid(int slots, MatterBlocks blocks) {
        this.slots = slots; this.blocks = blocks;
        at = new Brick[slots]; free = new int[slots]; dirty = new boolean[slots];
        for (int i = 0; i < slots; i++) free[i] = slots - 1 - i;
        freeCount = slots;
        for (int i = 0; i < LEVELS; i++) { byPlace.add(new Long2ObjectOpenHashMap<>()); full.add(new Long2ObjectOpenHashMap<>()); levels.add(new ArrayList<>()); }
    }

    static long key(int x, int y, int z) { return (x & 0x3FFFFFL) << 42 | (z & 0x3FFFFFL) << 20 | y & 0xFFFFFL; }
    static int ratioUp(int level) { return level + 1 < LEVELS && UP[level + 1] > UP[level] ? 2 : 1; }

    /** Places remembered as full of blocks. */
    int full() { int n = 0; for (var f : full) n += f.size(); return n; }

    int freeSlots() { return freeCount; }
    /** Bricks made for what is to come and used by nothing yet. */
    int ahead() { int n = 0; for (Brick b : at) if (b != null && b.ahead) n++; return n; }
    Brick get(int level, int x, int y, int z) { return byPlace.get(level).get(key(x, y, z)); }

    private boolean solid(int level, int x, int y, int z) { Full f = full.get(level).get(key(x, y, z)); return f != null && !f.open || blocks.solid(level, x, y, z); }

    /** A step of the engine has gone by. */
    void pass() {
        if (++round % 20 != 0) return;
        for (int l = 0; l < deep; l++) {
            int level = l;
            full.get(l).values().removeIf(f -> { if (f.until > round) return false; blocks.release(level, f.x, f.y, f.z); return true; });
        }
    }

    /** The blocks at a place without a brick are others now. */
    void opened(int level, int x, int y, int z) { Full f = full.get(level).get(key(x, y, z)); if (f != null) f.open = true; }

    /** The engine goes: every place it asked the blocks of is let go. */
    void release() {
        for (Brick b : at) if (b != null) blocks.release(b.level, b.x, b.y, b.z);
        for (int l = 0; l < LEVELS; l++) for (Full f : full.get(l).values()) blocks.release(l, f.x, f.y, f.z);
        forget();
    }

    /** The air is clean and the blocks are let go of: nothing names a dug place any more, and the origin may move. */
    void forget() { for (Long2ObjectOpenHashMap<Full> f : full) f.clear(); }

    /**
     * What the blocks of a brick let through, as {@link MatterBlocks#fill} gave it. An estimate ({@code known} false) never makes it full: it takes a
     * tunnel for solid ground. A coarse brick may look full over a room that only finer cells show, so this is asked of cells up to 1 m.
     */
    static void read(Brick b, boolean known, java.nio.ByteBuffer open) {
        b.full = false; if (!known || b.level > 1) return; int pad = SIDE + 2;
        for (int z = 1; z <= SIDE; z++) for (int y = 1; y <= SIDE; y++) for (int x = 1; x <= SIDE; x++) if (open.get(4 * (x + pad * (y + pad * z)) + 3) != 0) return;
        b.full = true;
    }

    /** One slot of so many is for the coarse levels alone. */
    private static final int KEPT = 16;
    int coarse() { return slots / KEPT; }

    /** Soot and fine dust, m², too thin to be seen that went with the coarsest bricks since the air was clean: they have no parent to take it. */
    double leftSoot, leftDust;

    /** Bricks that would go soon by themselves, those missed least first; they go at once where new matter finds no slot. */
    private final java.util.ArrayDeque<Brick> spare = new java.util.ArrayDeque<>();

    /** Bricks of the last reading that may give way, the first of them first: empty, finer than is asked for now, or no different from their parent. */
    void spare(List<Brick> bricks) { spare.clear(); spare.addAll(bricks); }

    /** How many could give way now. */
    int ready() { int n = 0; for (Brick b : spare) if (at[b.slot] == b && loose(b)) n++; return n; }
    /** Of them, whose matter gives way ({@link Brick#aside}). */
    int readyAside() { int n = 0; for (Brick b : spare) if (b.aside && at[b.slot] == b && loose(b)) n++; return n; }

    /** The brick at the place, made with all its parents if missing; null where blocks fill it or no slot is left. */
    Brick make(int level, int x, int y, int z) { return make(level, x, y, z, true); }

    /**
     * The same for matter that is only about to come from beside: without the coarser neighbours of {@link #beside}. In an empty brick there is no matter whose mean could show in the air beside it; once there is, it gets them ({@link #step}).
     * Round a cloud kilometres high they are made with it.
     */
    Brick margin(int level, int x, int y, int z) { return make(level, x, y, z, great); }

    private Brick make(int level, int x, int y, int z, boolean stepped) {
        Brick b = get(level, x, y, z);
        if (b != null) { if (stepped) for (Brick p = b; p != null; p = p.parent) step(p); return b; }
        if (solid(level, x, y, z)) return null;
        // room for the brick, its parent and three beside that, before any is made: what is being made hangs on nothing yet. A place far from all
        // others needs such four on every level, each try leaves the coarser ones standing
        int least = (level < 4 ? coarse() : 0) + 4, before = refused;
        for (int tries = 0; ; tries++) {
            boolean gave = false;
            for (int n = spare.size(); n > 0 && freeCount <= least; n--) {
                Brick s = spare.poll(); if (at[s.slot] != s || s.idle <= 0 && (s.smooth <= 0 || s.level == deep - 1)) continue;       // gone, or matter came since
                // one with matter is seen as its parent first, short as the slots are: dropped before, a piece of the cloud changed its face at once
                if ((s.idle > 0 || s.grain == Brick.PARENT) && loose(s) && !over(s, level, x, y, z)) { drop(s); gave = true; } else spare.add(s);
            }
            b = make_(level, x, y, z, stepped);
            if (b != null || refused == before || !gave || tries == deep) return b;
            refused = before;
        }
    }

    /** Whether {@code s} is the parent of the place or beside it. */
    private static boolean over(Brick s, int level, int x, int y, int z) {
        return s.level == level + 1 && Math.abs(s.x - (x >> 1)) <= 1 && Math.abs(s.y - (ratioUp(level) == 2 ? y >> 1 : y)) <= 1 && Math.abs(s.z - (z >> 1)) <= 1;
    }

    /**
     * Levels differ by at most one across a face: the parent's neighbours on this brick's outer sides exist too. False: one has no place. Without it a cell of
     * the coarser level beside is read between its own air and the mean of all this brick's cloud, and that shows as a haze half such a cell wide. An ordinary
     * event's coarsest levels do without, to save the bricks; round a detonation's cloud their cells are wider than the cloud, and the haze was a plate in the sky.
     */
    private boolean beside(int level, int x, int y, int z, Brick parent) {
        if (level >= 4 && (deep == SHALLOW || !great)) return true;
        for (int a = 0; a < 3; a++) for (int e = -1; e <= 1; e += 2) {
            if (!(a == 1 && ratioUp(level) == 1) && ((a == 0 ? x : a == 1 ? y : z) & 1) != (e < 0 ? 0 : 1)) continue;
            int nx = parent.x + (a == 0 ? e : 0), ny = parent.y + (a == 1 ? e : 0), nz = parent.z + (a == 2 ? e : 0);
            if (make_(level + 1, nx, ny, nz) == null && !solid(level + 1, nx, ny, nz)) return false;
        }
        return true;
    }

    /** The coarser neighbours of a brick that matter came into, if it was made without them. False: one has no place yet. */
    boolean step(Brick b) { return b.stepped || (b.stepped = b.parent == null || beside(b.level, b.x, b.y, b.z, b.parent)); }

    private Brick make_(int level, int x, int y, int z) { return make_(level, x, y, z, true); }

    /** {@code stepped}: with what {@link #beside} asks for. */
    private Brick make_(int level, int x, int y, int z, boolean stepped) {
        Brick b = get(level, x, y, z);
        if (b != null) return b;
        if (solid(level, x, y, z)) return null;
        Brick parent = null;
        if (level + 1 < deep) {
            parent = make_(level + 1, x >> 1, ratioUp(level) == 2 ? y >> 1 : y, z >> 1, stepped);
            if (parent == null) return null;
        }
        if (parent != null && stepped && !beside(level, x, y, z, parent)) return null;
        // the last slots are the coarse levels': matter that finds no brick at all would be lost. Of those the very last are the wider levels' that are not there yet: with none a full store cannot begin to hand over to them
        if (freeCount <= (level < 4 ? coarse() : deep == SHALLOW ? LEVELS - SHALLOW + 1 : 0)) { refused++; return null; }
        b = new Brick(free[--freeCount], level, x, y, z, ++births);
        at[b.slot] = b; b.stepped = stepped;
        if (parent != null) under(b, parent);
        byPlace.get(level).put(key(x, y, z), b); levels.get(level).add(b); full.get(level).remove(key(x, y, z));
        for (int i = 0; i < 27; i++) {
            if (i == 13) continue;
            Brick n = get(level, x + i % 3 - 1, y + i / 3 % 3 - 1, z + i / 9 - 1);
            b.near[i] = n;
            if (n != null) { n.near[26 - i] = b; dirty[n.slot] = true; }
        }
        fresh.add(b); dirty[b.slot] = true; changed = true;
        return b;
    }

    private void under(Brick b, Brick parent) {
        b.parent = parent; b.octant = (b.x & 1) | (ratioUp(b.level) == 2 ? (b.y & 1) << 1 : 0) | (b.z & 1) << 2;
        parent.child[b.octant] = b; parent.kids++; dirty[b.slot] = dirty[parent.slot] = true;
    }

    /**
     * All levels from now on, or the first {@link #SHALLOW} again: the coarser ones cost every step their passes and change what the pressure finds, so they come for a cloud kilometres high ({@code great}) or when much is asked for in wider
     * cells than there are ({@link MatterEngine#wide}). The bricks there are get parents at once; the way back is open only while there are none. False: not now.
     */
    boolean deepen(boolean all, boolean great) {
        int to = all ? LEVELS : SHALLOW, was = deep; if (all) this.great |= great; if (to == deep) return true;
        if (!all) { if (freeCount < slots) return false; deep = to; this.great = false; return true; }
        List<Brick> roots = List.copyOf(levels.get(deep - 1));
        // all or none, so what a parent may be refused for is asked before the first is made
        for (Brick b : roots) for (int l = was, x = b.x, y = b.y, z = b.z; l < to; l++) { x >>= 1; z >>= 1; if (ratioUp(l - 1) == 2) y >>= 1; if (solid(l, x, y, z)) return false; }
        boolean sides = this.great && need(roots, to, true) <= freeCount;      // the old smoke's neighbours only where there is room: without them the great cloud got no levels at all, and lost its cap
        if (!sides && need(roots, to, false) > freeCount) return false;
        boolean now = this.great; this.great = sides; deep = to; for (Brick b : roots) under(b, make_(was, b.x >> 1, ratioUp(was - 1) == 2 ? b.y >> 1 : b.y, b.z >> 1));
        if (sides) for (int l = 4; l < was; l++) for (Brick b : List.copyOf(levels.get(l))) if (b.parent != null) beside(l, b.x, b.y, b.z, b.parent);
        this.great = now; return true;
    }

    /**
     * The same where the store is too full for all the parents at once: they are made in what slots there are, their bricks that nothing finer holds give them all they have and go, and the next parents have those slots. {@code settle} brings the card
     * up to each round. The bricks that {@code last} says least of go first. False: not even so.
     */
    boolean hand(Runnable settle, java.util.function.ToDoubleFunction<Brick> last) {
        int was = deep; if (was == LEVELS) return true;
        java.util.Map<Long, List<Brick>> by = new java.util.LinkedHashMap<>(); List<Brick> roots = new ArrayList<>(levels.get(was - 1)); roots.sort(java.util.Comparator.comparingDouble(last));
        for (Brick b : roots) { for (int l = was, x = b.x, y = b.y, z = b.z; l < LEVELS; l++) { x >>= 1; z >>= 1; if (ratioUp(l - 1) == 2) y >>= 1; if (solid(l, x, y, z)) return false; } by.computeIfAbsent(key(b.x >> 1, over(b), b.z >> 1), k -> new ArrayList<>()).add(b); }
        List<List<Brick>> groups = new ArrayList<>(by.values()); groups.sort(java.util.Comparator.comparingLong(g -> -g.stream().filter(this::loose).count()));      // those that give most room first
        // all or none here too
        List<LongOpenHashSet> met = new ArrayList<>(); for (int l = 0; l < LEVELS; l++) met.add(new LongOpenHashSet()); boolean now = great; great = false; int room = freeCount;
        for (List<Brick> g : groups) { Brick b = g.getFirst(); room -= need(was, b.x >> 1, over(b), b.z >> 1, LEVELS, met); if (room < 0) { great = now; return false; } room += (int) g.stream().filter(this::loose).count(); }
        deep = LEVELS; java.util.ArrayDeque<List<Brick>> left = new java.util.ArrayDeque<>(groups); List<Brick> held = new ArrayList<>();
        while (true) {
            while (!left.isEmpty()) {
                Brick b = left.peek().getFirst(); met.forEach(LongOpenHashSet::clear); if (need(was, b.x >> 1, over(b), b.z >> 1, LEVELS, met) > freeCount) break;
                Brick over = make_(was, b.x >> 1, over(b), b.z >> 1); for (Brick k : left.poll()) { under(k, over); held.add(k); }
            }
            settle.run(); if (left.isEmpty()) break;
            int had = freeCount; held.sort(java.util.Comparator.comparingDouble(last)); held.removeIf(k -> { if (freeCount >= slots / 4 || !loose(k)) return false; drop(k); return true; });
            if (freeCount == had) break;      // the count above rules it out; one left without a parent is a root as before
        }
        great = now; return true;
    }

    /** Whether what the blocks of all the levels over these roots let through is known, asked of {@code ready} till it says no: read within the step it was a frame of tens of milliseconds. */
    boolean known(java.util.function.Predicate<int[]> ready) {
        List<LongOpenHashSet> met = new ArrayList<>(); for (int l = 0; l < LEVELS; l++) met.add(new LongOpenHashSet());
        for (Brick b : levels.get(deep - 1)) for (int l = deep, x = b.x, y = b.y, z = b.z; l < LEVELS; l++) { x >>= 1; z >>= 1; if (ratioUp(l - 1) == 2) y >>= 1; if (met.get(l).add(key(x, y, z)) && !ready.test(new int[]{l, x, y, z})) return false; }
        return true;
    }

    private static int over(Brick b) { return ratioUp(b.level) == 2 ? b.y >> 1 : b.y; }

    /** Bricks that levels up to {@code to} over these take, with neighbours on every side or without. */
    private int need(List<Brick> roots, int to, boolean sides) {
        int was = deep, need = 0; List<LongOpenHashSet> met = new ArrayList<>(); for (int l = 0; l < to; l++) met.add(new LongOpenHashSet()); boolean now = great; great = sides;
        for (Brick b : roots) { int py = ratioUp(was - 1) == 2 ? b.y >> 1 : b.y; need += need(was, b.x >> 1, py, b.z >> 1, to, met) + (sides ? around(was - 1, b.x, b.y, b.z, to, met) : 0); }
        great = now; return need;
    }

    /** Bricks that {@link #make_} would make for this place with levels up to {@code to}, those already {@code met} left out. */
    private int need(int level, int x, int y, int z, int to, List<LongOpenHashSet> met) {
        if (get(level, x, y, z) != null || solid(level, x, y, z) || !met.get(level).add(key(x, y, z))) return 0;
        return level + 1 < to ? 1 + need(level + 1, x >> 1, ratioUp(level) == 2 ? y >> 1 : y, z >> 1, to, met) + (great ? around(level, x, y, z, to, met) : 0) : 1;
    }

    /** The same for the coarser neighbours that {@link #beside} asks for. */
    private int around(int level, int x, int y, int z, int to, List<LongOpenHashSet> met) {
        int n = 0, up = ratioUp(level), py = up == 2 ? y >> 1 : y;
        n += need(level + 1, (x >> 1) + ((x & 1) == 0 ? -1 : 1), py, z >> 1, to, met) + need(level + 1, x >> 1, py, (z >> 1) + ((z & 1) == 0 ? -1 : 1), to, met);
        if (up == 2) return n + need(level + 1, x >> 1, py + ((y & 1) == 0 ? -1 : 1), z >> 1, to, met);
        return n + need(level + 1, x >> 1, py - 1, z >> 1, to, met) + need(level + 1, x >> 1, py + 1, z >> 1, to, met);
    }

    /**
     * Those of the bricks that are still there, each once, then the bricks beside them. One named earlier in a step may have gone since and its slot be another's:
     * listed with those there can be more bricks than slots, and the card refuses the whole list (GL_INVALID_VALUE).
     */
    java.util.LinkedHashSet<Brick> round(java.util.Collection<Brick> named) {
        java.util.LinkedHashSet<Brick> all = new java.util.LinkedHashSet<>(named); all.removeIf(b -> at[b.slot] != b);
        for (Brick b : List.copyOf(all)) for (Brick n : b.near) if (n != null) all.add(n);
        return all;
    }

    /** Whether nothing finer lies in it or right beside it. A finer one beside does not count where neither holds matter: there is nothing the step between their cells could blur, and by such pairs every empty brick held a coarser one on each level above it. */
    boolean loose(Brick b) { return loose(b, java.util.Set.of()); }

    /** The same once those of {@code gone} are away. */
    private boolean loose(Brick b, java.util.Set<Brick> gone) {
        if (b.known && b.parent != null && !b.parent.known) return false;       // it could give what it holds to nobody yet: old smoke that went in the step its first parents were made in was lost
        if (b.kids > 0) { if (gone.isEmpty()) return false; for (Brick k : b.child) if (k != null && !gone.contains(k)) return false; }
        for (int i : FACES) { Brick n = b.near[i]; if (n != null && n.kids > 0) for (Brick k : n.child) if (k != null && !gone.contains(k) && (great || !b.bare() || !k.bare()) && touches(k, b)) return false; }
        return true;
    }

    /** Of the bricks told to go those that can: nothing that stays lies in them or holds them from beside. The rest are no bricks to count on, however long they are waited for. */
    java.util.Set<Brick> going(java.util.Collection<Brick> told) {
        List<Brick> l = new ArrayList<>(told); l.sort(java.util.Comparator.comparingInt(b -> b.level)); java.util.Set<Brick> go = new java.util.HashSet<>();
        for (Brick b : l) if (loose(b, go)) go.add(b);
        return go;
    }

    /** Place in {@link Brick#near} of the neighbour on each side, in the order of {@link Brick#sides}. */
    static final int[] FACES = {12, 14, 10, 16, 4, 22};

    private static boolean touches(Brick k, Brick b) {
        int up = ratioUp(k.level), x0 = b.x * 2, y0 = b.y * up, z0 = b.z * 2;
        int dx = Math.max(x0 - k.x, k.x - x0 - 1), dy = Math.max(y0 - k.y, k.y - y0 - (up - 1)), dz = Math.max(z0 - k.z, k.z - z0 - 1);
        return Math.max(dx, 0) + Math.max(dy, 0) + Math.max(dz, 0) == 1;
    }

    void drop(Brick b) {
        if (b.kids > 0) throw new IllegalStateException("a brick with children");
        for (int i = 0; i < 27; i++) if (i != 13 && b.near[i] != null) { b.near[i].near[26 - i] = null; dirty[b.near[i].slot] = true; }
        if (b.parent == null) { leftSoot += b.soot; leftDust += b.dust; }
        if (b.parent != null) { b.parent.child[b.octant] = null; b.parent.kids--; dirty[b.parent.slot] = true; if (b.idle <= 0) b.parent.idle = Math.min(b.parent.idle, 0); }      // it takes the matter: a room its averages leave out is news to it
        byPlace.get(b.level).remove(key(b.x, b.y, b.z)); levels.get(b.level).remove(b); if (!fresh.remove(b)) gone.add(b);
        at[b.slot] = null; free[freeCount++] = b.slot; changed = true;
        if (b.full) full.get(b.level).put(key(b.x, b.y, b.z), new Full(b.x, b.y, b.z, round + REMEMBERED)); else blocks.release(b.level, b.x, b.y, b.z);
    }

    /** Bricks the card still knows that go with this change: what they hold is their parents'. */
    final List<Brick> gone = new ArrayList<>();

    void settle() { for (Brick b : fresh) b.known = true; fresh.clear(); gone.clear(); changed = false; Arrays.fill(dirty, false); }

    /** Puts back the bricks of a saved state, each in its slot (the lab). */
    void restore(List<Brick> bricks) {
        boolean[] used = new boolean[slots];
        for (int l = 0; l < LEVELS; l++) { byPlace.get(l).clear(); levels.get(l).clear(); }
        Arrays.fill(at, null); fresh.clear(); gone.clear(); forget();
        deep = SHALLOW; for (Brick b : bricks) if (b.level >= SHALLOW) deep = LEVELS; great = deep == LEVELS;
        for (Brick b : bricks) { b.known = true; at[b.slot] = b; used[b.slot] = true; byPlace.get(b.level).put(key(b.x, b.y, b.z), b); levels.get(b.level).add(b); births = Math.max(births, b.born); }
        for (Brick b : bricks) {
            for (int i = 0; i < 27; i++) if (i != 13) b.near[i] = get(b.level, b.x + i % 3 - 1, b.y + i / 3 % 3 - 1, b.z + i / 9 - 1);
            if (b.level + 1 == deep) continue;
            int r = ratioUp(b.level); b.parent = get(b.level + 1, b.x >> 1, r == 2 ? b.y >> 1 : b.y, b.z >> 1);
            b.octant = (b.x & 1) | (r == 2 ? (b.y & 1) << 1 : 0) | (b.z & 1) << 2; b.parent.child[b.octant] = b; b.parent.kids++;
        }
        freeCount = 0; for (int i = slots - 1; i >= 0; i--) if (!used[i]) free[freeCount++] = i;
        settle();
    }
}
