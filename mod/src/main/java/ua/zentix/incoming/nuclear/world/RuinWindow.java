package ua.zentix.incoming.nuclear.world;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Original world around a chunk — chunk and 8 neighbors (48×48 columns), as before this burst: ruined neighbors use
 * old blocks at plan positions; fire and flowing water absent originally count as air. Missing neighbors are solid,
 * unbreakable mass. Window coordinates: {@code wx, wz} 0 to 47, world y.
 * <p>
 * Built from chunk snapshots ({@link ChunkShot}) on any thread: window does not read the world. Remembers source
 * snapshots ({@link #stamp}).
 */
final class RuinWindow {
    static final int SIDE = 48;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Missing window data: unbreakable, supporting mass. */
    static final BlockState MASS = Blocks.BEDROCK.defaultBlockState();

    final ChunkPos centre;
    final int minY, maxY, x0, z0;
    final Blast.PropsView view;
    private final Blast.Props airProps, massProps;
    private final ChunkShot[] shots;
    /** Position properties by window chunk sections: {@code k * sections + section} (from snapshots, populated as read). */
    private final ChunkShot.Sec[] props;
    private final int sections;
    /** Original column top (highest non-air) and support top (as {@code MOTION_BLOCKING_NO_LEAVES} − 1); MIN — empty. */
    private final int[] top = new int[SIDE * SIDE], solid = new int[SIDE * SIDE];
    /**
     * Original blocks the snapshots no longer hold (a conventional strike's removals, {@link #restoring}) by window key
     * {@code (y − minY) << 12 | wz << 6 | wx}; null — snapshots are the original world.
     */
    @org.jetbrains.annotations.Nullable
    private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<BlockState> restored;
    /** Distinct restored states per section slot ({@code k * sections + section}); null — none there. */
    @org.jetbrains.annotations.Nullable
    private final java.util.List<BlockState>[] restoredStates;

    /**
     * @param shots chunk and neighbor snapshots (index {@code k = (dz + 1) * 3 + dx + 1}); null — missing chunk
     */
    RuinWindow(ChunkPos centre, int minY, int maxY, ChunkShot[] shots, Blast.PropsView view) {
        this(centre, minY, maxY, shots, view, null);
    }

    /**
     * Window of live snapshots where {@code removed} (world {@link net.minecraft.core.BlockPos#asLong} → state before
     * removal) puts back what a conventional strike took out: the world as it stood. Snapshot heightmaps rise over put-back
     * blocks. Missing chunks stay mass.
     */
    static RuinWindow restoring(ChunkPos centre, int minY, int maxY, ChunkShot[] shots, Blast.PropsView view,
                                it.unimi.dsi.fastutil.longs.Long2ObjectMap<BlockState> removed) {
        return new RuinWindow(centre, minY, maxY, shots, view, removed);
    }

    @SuppressWarnings("unchecked")
    private RuinWindow(ChunkPos centre, int minY, int maxY, ChunkShot[] shots, Blast.PropsView view,
                       @org.jetbrains.annotations.Nullable it.unimi.dsi.fastutil.longs.Long2ObjectMap<BlockState> removed) {
        this.centre = centre;
        this.x0 = centre.getMinBlockX() - 16;
        this.z0 = centre.getMinBlockZ() - 16;
        this.minY = minY;
        this.maxY = maxY;
        this.shots = shots;
        this.view = view;
        this.airProps = view.get(AIR);
        this.massProps = view.get(MASS);
        this.sections = (maxY - minY) >> 4;
        this.props = new ChunkShot.Sec[9 * sections];
        for (int k = 0; k < 9; k++) {
            ChunkShot c = shots[k];
            int bx = (k % 3) << 4, bz = (k / 3) << 4;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int i = (bz + lz) * SIDE + bx + lx;
                    if (c == null) {
                        top[i] = solid[i] = maxY - 1;
                        continue;
                    }
                    int t = c.surface[lz << 4 | lx], s = c.solid[lz << 4 | lx];
                    if (c.ruined) {
                        // ruins below original: top from old plan-position blocks; above original (fire, rubble in former air) — descend
                        // to an original block
                        if (c.oldTops != null) {
                            t = Math.max(t, c.oldTops[lz << 4 | lx]);
                            s = Math.max(s, c.oldTops[256 + (lz << 4 | lx)]);
                        }
                        int wx = bx + lx, wz = bz + lz;
                        while (t >= minY && get(wx, t, wz).isAir()) t--;
                        while (s >= minY && !Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(get(wx, s, wz))) s--;
                    }
                    top[i] = t < minY ? Integer.MIN_VALUE : t;
                    solid[i] = s < minY ? Integer.MIN_VALUE : s;
                }
            }
        }
        it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<BlockState> back = null;
        java.util.List<BlockState>[] states = null;
        if (removed != null) {
            for (var e : removed.long2ObjectEntrySet()) {
                long at = e.getLongKey();
                int wx = net.minecraft.core.BlockPos.getX(at) - x0, y = net.minecraft.core.BlockPos.getY(at), wz = net.minecraft.core.BlockPos.getZ(at) - z0;
                if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE || y < minY || y >= maxY) continue;
                int k = (wz >> 4) * 3 + (wx >> 4);
                if (shots[k] == null) continue;
                BlockState st = e.getValue();
                if (back == null) {
                    back = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
                    states = (java.util.List<BlockState>[]) new java.util.List<?>[9 * sections];
                }
                back.put((y - minY) << 12 | wz << 6 | wx, st);
                int slot = k * sections + ((y - minY) >> 4);
                if (states[slot] == null) states[slot] = new java.util.ArrayList<>(2);
                if (!states[slot].contains(st)) states[slot].add(st);
                int i = wz * SIDE + wx;
                if (!st.isAir() && (top[i] == Integer.MIN_VALUE || y > top[i])) top[i] = y;
                if (Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(st) && (solid[i] == Integer.MIN_VALUE || y > solid[i])) solid[i] = y;
            }
        }
        this.restored = back;
        this.restoredStates = states;
    }

    /** Original state at window position. */
    BlockState get(int wx, int y, int wz) {
        if (y < minY || y >= maxY) return AIR;
        if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return MASS;
        ChunkShot s = shots[(wz >> 4) * 3 + (wx >> 4)];
        if (s == null) return MASS;
        if (restored != null) {
            BlockState was = restored.get((y - minY) << 12 | wz << 6 | wx);
            if (was != null) return was;
        }
        return s.get(wx & 15, y, wz & 15);
    }

    /**
     * Properties of the layers a solver works in ({@link #spread}), by {@code ((y − from) * SIDE + wz) * SIDE + wx}. A solver
     * asks each position dozens of times, and through section, palette and bit storage that was half of a ruin plan's price.
     */
    @org.jetbrains.annotations.Nullable
    private Blast.Props[] cells;
    private int from, layers;
    /**
     * This thread's buffer for {@link #cells} while no window has it (one is enough: fractures are solved before the plan's own
     * window). Softly: scratch memory the collector takes back when the heap runs short, outside the ruins' memory cap.
     */
    private static final ThreadLocal<java.lang.ref.SoftReference<Blast.Props[]>> SPARE = new ThreadLocal<>();

    /**
     * Spread layers {@code low}…{@code high} out for a solver; until {@link #fold} the window belongs to this thread.
     * False: a solver around this one already did, and the layers outside its own are read the long way.
     */
    boolean spread(int low, int high) {
        if (cells != null) return false;
        from = Math.max(minY, low);
        layers = Math.min(maxY - 1, high) - from + 1;
        int n = Math.max(0, layers) * SIDE * SIDE;
        var spare = SPARE.get();
        Blast.Props[] out = spare == null ? null : spare.get();
        SPARE.remove();
        if (out == null || out.length < n) out = new Blast.Props[n];
        for (int y = from; y < from + layers; ) {
            int sec = (y - minY) >> 4, end = Math.min(from + layers, minY + (sec + 1 << 4));
            for (int k = 0; k < 9; k++) {
                int bx = (k % 3) << 4, bz = (k / 3) << 4;
                ChunkShot.Sec p = shots[k] == null ? null : section(k, sec);
                for (int yy = y; yy < end; yy++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int to = ((yy - from) * SIDE + bz + lz) * SIDE + bx;
                        if (p == null) java.util.Arrays.fill(out, to, to + 16, massProps);
                        else p.row((yy - minY & 15) << 8 | lz << 4, out, to);
                    }
                }
            }
            y = end;
        }
        cells = out;
        return true;
    }

    /** The solver is done: its buffer goes back to the thread. */
    void fold() {
        SPARE.set(new java.lang.ref.SoftReference<>(cells));
        cells = null;
    }

    /** Ruin queues empty: this thread's buffers no longer needed. */
    static void releaseBuffers() {
        SPARE.remove();
    }

    private ChunkShot.Sec section(int k, int sec) {
        int slot = k * sections + sec;
        ChunkShot.Sec p = props[slot];
        if (p == null) p = props[slot] = restoredStates != null && restoredStates[slot] != null ? restoredSection(k, sec) : shots[k].props(sec, view);
        return p;
    }

    /** Original block properties at window position. */
    Blast.Props props(int wx, int y, int wz) {
        Blast.Props[] near = cells;
        if (near != null && (wx | wz) >= 0 && wx < SIDE && wz < SIDE && y >= from && y < from + layers) return near[((y - from) * SIDE + wz) * SIDE + wx];
        if (y < minY || y >= maxY) return airProps;
        if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return massProps;
        int k = (wz >> 4) * 3 + (wx >> 4);
        ChunkShot s = shots[k];
        if (s == null) return massProps;
        return section(k, (y - minY) >> 4).get((y & 15) << 8 | (wz & 15) << 4 | wx & 15);
    }

    /** Properties of a section holding put-back blocks: by position, as a ruined chunk's section ({@link ChunkShot#props}). */
    private ChunkShot.Sec restoredSection(int k, int sec) {
        Blast.Props[] full = new Blast.Props[4096];
        int bx = (k % 3) << 4, bz = (k / 3) << 4, y0 = minY + (sec << 4);
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) full[y << 8 | z << 4 | x] = view.get(get(bx + x, y0 + y, bz + z));
            }
        }
        return new ChunkShot.Sec(null, null, full);
    }

    /** Original block at position is air. */
    boolean air(int wx, int y, int wz) {
        return props(wx, y, wz).air();
    }

    /** Whether section {@code section} (index from world bottom) of window chunk {@code k} may contain a state matching {@code test}. */
    boolean mayHave(int k, int section, java.util.function.Predicate<BlockState> test) {
        ChunkShot s = shots[k];
        if (s == null) return false;
        if (restoredStates != null && section >= 0 && section < sections && restoredStates[k * sections + section] != null) {
            for (BlockState st : restoredStates[k * sections + section]) if (test.test(st)) return true;
        }
        return s.mayHave(section, test);
    }

    boolean has(int wx, int wz) {
        return wx >= 0 && wx < SIDE && wz >= 0 && wz < SIDE && shots[(wz >> 4) * 3 + (wx >> 4)] != null;
    }

    /** Original column top (highest non-air), {@code Integer.MIN_VALUE} — empty column; outside window, up to sky. */
    int top(int wx, int wz) {
        if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return maxY - 1;
        return top[wz * SIDE + wx];
    }

    /** Original support top excluding leaves. */
    int solid(int wx, int wz) {
        return solid[wz * SIDE + wx];
    }

    /** Whether chunk {@code k} is in the window. */
    boolean present(int k) {
        return shots[k] != null;
    }

    /** Snapshots used to build the window. */
    Stamp stamp() {
        return Stamp.of(shots);
    }

    /** Window snapshots used to build a fracture or plan: their numbers ({@link ChunkShot#serial}; 0 — chunk absent). */
    record Stamp(long[] serials) {
        static Stamp of(ChunkShot[] shots) {
            long[] serials = new long[9];
            for (int k = 0; k < 9; k++) if (shots[k] != null) serials[k] = shots[k].serial;
            return new Stamp(serials);
        }

        /** Built from the same snapshots. */
        boolean same(Stamp o) {
            return java.util.Arrays.equals(serials, o.serials);
        }
    }
}
