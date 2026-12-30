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
     * @param shots chunk and neighbor snapshots (index {@code k = (dz + 1) * 3 + dx + 1}); null — missing chunk
     */
    RuinWindow(ChunkPos centre, int minY, int maxY, ChunkShot[] shots, Blast.PropsView view) {
        kindOf.defaultReturnValue(-1);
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
    }

    /** Original state at window position. */
    BlockState get(int wx, int y, int wz) {
        if (y < minY || y >= maxY) return AIR;
        if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return MASS;
        ChunkShot s = shots[(wz >> 4) * 3 + (wx >> 4)];
        if (s == null) return MASS;
        return s.get(wx & 15, y, wz & 15);
    }

    /**
     * What stands in the layers a solver works in ({@link #spread}), by {@code ((y − from) * SIDE + wz) * SIDE + wx}: a place in {@link #kinds}. A solver
     * asks each position dozens of times, and through section, palette and bit storage that was half of a ruin plan's price. Numbers, not the
     * properties themselves: G1 pays for every reference stored into an old array, here some 300,000 a window.
     */
    @org.jetbrains.annotations.Nullable
    private short[] cells;
    private int from, layers;
    private Blast.Props[] kinds = new Blast.Props[64];
    private final it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<Blast.Props> kindOf = new it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<>();
    /**
     * This thread's buffer for {@link #cells} while no window has it (one is enough: fractures are solved before the plan's own
     * window). Softly: scratch memory the collector takes back when the heap runs short, outside the ruins' memory cap.
     */
    private static final ThreadLocal<java.lang.ref.SoftReference<short[]>> SPARE = new ThreadLocal<>();

    /** The place of {@code p} in {@link #kinds}. */
    private short kind(Blast.Props p) {
        int n = kindOf.size(), i = kindOf.putIfAbsent(p, n);
        if (i != kindOf.defaultReturnValue()) return (short) i;
        if (n == kinds.length) kinds = java.util.Arrays.copyOf(kinds, 2 * n);
        kinds[n] = p;
        return (short) n;
    }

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
        short[] out = spare == null ? null : spare.get();
        SPARE.remove();
        if (out == null || out.length < n) out = new short[n];
        short mass = kind(massProps);
        for (int y = from; y < from + layers; ) {
            int sec = (y - minY) >> 4, end = Math.min(from + layers, minY + (sec + 1 << 4));
            for (int k = 0; k < 9; k++) {
                int to = ((y - from) * SIDE + ((k / 3) << 4)) * SIDE + ((k % 3) << 4);
                if (shots[k] != null) section(k, sec).layers(y - minY & 15, end - y, this::kind, out, to);
                else for (int row = 0; row < end - y << 4; row++) java.util.Arrays.fill(out, at(to, row), at(to, row) + 16, mass);
            }
            y = end;
        }
        cells = out;
        return true;
    }

    /** Where row {@code row} (sixteen along z, then up) of a section goes whose first is at {@code to}. */
    static int at(int to, int row) {
        return to + ((row >> 4) * SIDE + (row & 15)) * SIDE;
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
        if (p == null) p = props[slot] = shots[k].props(sec, view);
        return p;
    }

    /** Original block properties at window position. */
    Blast.Props props(int wx, int y, int wz) {
        short[] near = cells;
        if (near != null && (wx | wz) >= 0 && wx < SIDE && wz < SIDE && y >= from && y < from + layers) return kinds[near[((y - from) * SIDE + wz) * SIDE + wx]];
        if (y < minY || y >= maxY) return airProps;
        if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return massProps;
        int k = (wz >> 4) * 3 + (wx >> 4);
        ChunkShot s = shots[k];
        if (s == null) return massProps;
        return section(k, (y - minY) >> 4).get((y & 15) << 8 | (wz & 15) << 4 | wx & 15);
    }

    /** Original block at position is air. */
    boolean air(int wx, int y, int wz) {
        return props(wx, y, wz).air();
    }

    /** Whether section {@code section} (index from world bottom) of window chunk {@code k} may contain a state matching {@code test}. */
    boolean mayHave(int k, int section, java.util.function.Predicate<BlockState> test) {
        return shots[k] != null && shots[k].mayHave(section, test);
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

    /** Lowest support top of chunk {@code k}, empty columns aside; {@code Integer.MAX_VALUE} — none, or the chunk is not in the window. */
    int low(int k) {
        int low = Integer.MAX_VALUE;
        if (!present(k)) return low;
        for (int i = 0; i < 256; i++) {
            int s = solid(((k % 3) << 4) + (i & 15), ((k / 3) << 4) + (i >> 4));
            if (s != Integer.MIN_VALUE) low = Math.min(low, s);
        }
        return low;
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
