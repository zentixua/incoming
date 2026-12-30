package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import ua.zentix.incoming.nuclear.Detonation;

/**
 * Chunk ruins after fracture ({@link Blast}): second physics process, <b>what lost support falls</b>, and its
 * consequences: leaves without trunks, water without bottom, attachments without their support.
 * <ul>
 * <li>Support distance to ground: 0-1 traversal from window bottom (up 0, sideways/down +1, up to {@link #C}); block holds while
 * distance within span ({@link Blast.Props#span}); structural ground (unreinforced masonry) only if support
 * path did not lengthen, and hanging masonry formerly held by a row between supports on both sides only while still held by
 * such row ({@link #unspanned}). Only wave-deprived support falls: {@code after > L}
 * and ({@code before ≤ L}, or {@code after ≥ before + 3}, avoiding slits around floor holes, or unsupported before strike
 * and touching broken block); already “hanging” arches/overhangs of a ground mass ({@link #MASS}) stand.</li>
 * <li>Computed only if wave broke load-bearing block with survivors above or beside it; uses chunk
 * window (±16 blocks), falls within chunk (exact within 8 blocks around it: support paths shorter than {@link #C}).</li>
 * <li>Leaves attach to trunks (like game: no farther than 6 leaves); fall without trunk.</li>
 * <li>Small water bodies (pool, fountain: up to {@link #MAX_DRAIN} positions and 16 blocks wide) with breached bottom or
 * wall drain entirely; large ones (river, sea) flow into breach through fluid ticks.</li>
 * </ul>
 */
final class Collapse {
    private static final Direction[] DIRECTIONS = Direction.values();
    static final int C = 8, INF = C + 1;
    private static final int SIDE = RuinWindow.SIDE, LO = 16, HI = 32;
    private static final int MAX_DRAIN = 4096, DRAIN_WIDTH = 16, LEAF_REACH = 6;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Traversal buffers per thread (no reentry): grow and reuse. */
    private static final class Buffers {
        byte[] before = new byte[0], after = new byte[0];
        /** Cells of the support distance being walked and of the next one. */
        IntArrayList level = new IntArrayList(), next = new IntArrayList();
    }

    private static final ThreadLocal<Buffers> BUFFERS = ThreadLocal.withInitial(Buffers::new);
    private byte[] before, after;
    /** Load-bearing original cells ({@link #bearingCells}), during the support traversals. */
    @org.jetbrains.annotations.Nullable
    private long[] bear;

    final RuinWindow w;
    final Blast[] blasts = new Blast[9];
    final int yb, yt, h;
    /**
     * Ground of each of the window's nine chunks: the lowest original surface (column support top) of the chunk and the eight around it, below every
     * break; all load-bearing blocks of the chunk at or below it are ground/support. By the chunk and not by the window: over a floating platform a
     * window that reaches past its edge finds the land below, the next one does not, and what one lets fall held up what the other left standing.
     */
    private final int[] surface = new int[9];
    final long[] gone;
    /** Logs of trunks felled whole ({@link #markFelled()}), null none. */
    @org.jetbrains.annotations.Nullable
    private long[] felled;
    /** Drained water. */
    final long[] drained;

    /** Chunk result: new state at position (key {@link BlockPos#asLong}). */
    final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState> changes = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    /** Per chunk column: post-ruin ground (MIN absent). */
    final int[] ground = new int[256];
    /**
     * Material landing in this chunk ({@link Debris}): entries {@code column << 40 | order << 16 | palette index}, sorted
     * by column then order (bottom of the pile first: lower source blocks land first, material from upstream last).
     */
    final LongArrayList landed = new LongArrayList();
    /** States of {@link #landed}. */
    final java.util.List<BlockState> landedStates = new java.util.ArrayList<>();
    private final it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<BlockState> landedIndex = new it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<>();
    /** Fluid beside changed positions: tick it (including neighboring chunks beside this chunk's positions). */
    final LongArrayList fluidTicks = new LongArrayList();

    private final Detonation d;
    private final boolean blockDamage;

    private Collapse(RuinContext.Grid g) {
        this.w = g.windowOf(0, 0);
        this.d = g.ctx().d;
        this.blockDamage = g.blockDamage();
        for (int k = 0; k < 9; k++) if (w.present(k)) blasts[k] = g.blast(k % 3 - 1, k / 3 - 1);
        int low = Integer.MAX_VALUE, high = w.minY;
        for (int wz = 0; wz < SIDE; wz++) {
            for (int wx = 0; wx < SIDE; wx++) {
                int s = w.solid(wx, wz), t = w.top(wx, wz);
                if (s != Integer.MIN_VALUE) low = Math.min(low, s);
                if (t != Integer.MIN_VALUE) high = Math.max(high, t);
            }
        }
        // fracture may extend below lowest support (underwater breach, leaves above ravine)
        int broken = Integer.MAX_VALUE;
        for (int k = 0; k < 9; k++) {
            if (blasts[k] == null || blasts[k].removed().length == 0) continue;
            int c = blasts[k].removed()[0];
            broken = Math.min(broken, w.minY + ((c >>> RuinPlan.SECTION_SHIFT) << 4) + ((c >> 8) & 15));
        }
        low = Math.min(low, broken);
        if (low == Integer.MAX_VALUE) low = high;
        // never at or above a break: under a roof wider than the window the lowest column top is the roof, and the
        // stories below it, taken for ground, could not fall (Zearth 250 kt, 07.11.2026: skyscraper walls hung in
        // one-block bands up to 180 blocks above the rubble)
        // the lowest surface of each chunk of the plan's window, five by five: four windows of three cover it
        int[] lows = new int[25];
        for (int q = 0; q < 4; q++) {
            int wx = 2 * (q & 1), wz = q & 2;
            RuinWindow corner = g.windowOf(wx - 1, wz - 1);
            for (int k = 0; k < 9; k++) lows[(wz + k / 3) * 5 + wx + k % 3] = corner.low(k);
        }
        for (int k = 0; k < 9; k++) {
            int ground = Integer.MAX_VALUE;
            for (int n = 0; n < 9; n++) ground = Math.min(ground, lows[(k / 3 + n / 3) * 5 + k % 3 + n % 3]);
            if (broken != Integer.MAX_VALUE) ground = Math.min(ground, broken - 1);
            surface[k] = ground == Integer.MAX_VALUE ? w.minY - 1 : ground;
        }
        this.yb = Math.max(w.minY, low - 16);
        this.yt = Math.min(w.maxY - 1, Math.max(high, yb) + 1);
        this.h = yt - yb + 1;
        this.gone = new long[(SIDE * SIDE * h + 63) >> 6];
        this.drained = new long[gone.length];
        for (int k = 0; k < 9; k++) {
            if (blasts[k] == null) continue;
            int bx = (k % 3) << 4, bz = (k / 3) << 4;
            for (int c : blasts[k].removed()) {
                int y = w.minY + ((c >>> RuinPlan.SECTION_SHIFT) << 4) + ((c >> 8) & 15);
                if (y < yb || y > yt) continue;
                set(gone, idx(bx + (c & 15), y, bz + ((c >> 4) & 15)));
            }
        }
    }

    /** Ruins of central snapshot chunk (any thread): window fractures cached per detonation or computed anew. */
    static Collapse solve(RuinContext.Grid g) {
        Collapse c = new Collapse(g);
        c.run();
        return c;
    }

    Blast blast() {
        return blasts[4];
    }

    // ---------------------------------------------------------------- positions

    /** Top of the ground in the column ({@link #surface}). */
    private int surface(int wx, int wz) {
        return surface[(wz >> 4) * 3 + (wx >> 4)];
    }

    int idx(int wx, int y, int wz) {
        return ((y - yb) * SIDE + wz) * SIDE + wx;
    }

    boolean inside(int wx, int y, int wz) {
        return wx >= 0 && wx < SIDE && wz >= 0 && wz < SIDE && y >= yb && y <= yt;
    }

    static boolean bit(long[] b, int i) {
        return (b[i >> 6] & 1L << (i & 63)) != 0;
    }

    static void set(long[] b, int i) {
        b[i >> 6] |= 1L << (i & 63);
    }

    boolean isGone(int wx, int y, int wz) {
        return inside(wx, y, wz) && bit(gone, idx(wx, y, wz));
    }

    Blast.Props props(int wx, int y, int wz) {
        return w.props(wx, y, wz);
    }

    // ---------------------------------------------------------------- solution

    private void run() {
        w.spread(yb, yt);
        try {
            solve();
        } finally {
            w.fold();
        }
    }

    private void solve() {
        // third wave round: survivors near neighbors' breaches (exact within 9 blocks around chunk, support read reach)
        int all = 0;
        for (Blast b : blasts) if (b != null) all += b.removed().length;
        IntArrayList breaks = new IntArrayList(all + 1024);
        for (int k = 0; k < 9; k++) {
            Blast b = blasts[k];
            if (b == null) continue;
            int bx = (k % 3) << 4, bz = (k / 3) << 4;
            for (int c : b.removed()) {
                int wx = bx + (c & 15), wz = bz + ((c >> 4) & 15), y = w.minY + ((c >>> RuinPlan.SECTION_SHIFT) << 4) + ((c >> 8) & 15);
                if (inside(wx, y, wz)) breaks.add(idx(wx, y, wz));
            }
        }
        if (!breaks.isEmpty()) {
            for (int e : Blast.remnants(w, d, blasts, C + 1, blockDamage)) {
                int wx = e & 63, wz = (e >> 6) & 63, y = w.minY + (e >>> 12);
                if (!inside(wx, y, wz) || isGone(wx, y, wz)) continue;
                set(gone, idx(wx, y, wz));
                breaks.add(idx(wx, y, wz));
            }
        }
        markFelled();
        boolean logs = false, support = false;
        for (int q = 0; q < breaks.size(); q++) {
            int i = breaks.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            Blast.Props p = props(wx, y, wz);
            if (p.log()) logs = true;
            // survivors above/beside broken blocks may have lost support (a cut stilt, pillar or branch too: what it
            // carried, logs included, falls); a felled trunk falls whole (Blast#trunks, RuinPlanner#lay) and needs no pass
            if (support || !p.bearing() || p.log() && felled(i)) continue;
            if (standing(wx, y + 1, wz) || standing(wx + 1, y, wz) || standing(wx - 1, y, wz) || standing(wx, y, wz + 1) || standing(wx, y, wz - 1)) support = true;
        }
        if (!logs) for (int k = 0; k < 9 && !logs; k++) logs = blasts[k] != null && !blasts[k].trees().isEmpty();
        if (support) support();
        if (logs) leaves();
        boolean fluid = fluid();
        if (fluid && !breaks.isEmpty()) drain();
        attachments();
        collect(fluid);
    }

    private boolean standing(int wx, int y, int wz) {
        return inside(wx, y, wz) && !isGone(wx, y, wz) && props(wx, y, wz).bearing();
    }

    private boolean felled(int i) {
        return felled != null && bit(felled, i);
    }

    /** Marks the logs of trunks felled whole this round ({@link Blast#trees}): they leave as a lying trunk, not as rubble. */
    private void markFelled() {
        for (Blast b : blasts) {
            if (b == null) continue;
            for (long[] t : b.trees()) {
                if (felled == null) felled = new long[gone.length];
                int wx = BlockPos.getX(t[0]) - w.x0, y = BlockPos.getY(t[0]), wz = BlockPos.getZ(t[0]) - w.z0;
                for (int k = 0; k < t[1]; k++) if (inside(wx, y + k, wz)) set(felled, idx(wx, y + k, wz));
            }
        }
    }

    // ---------------------------------------------------------------- support

    private void support() {
        int n = SIDE * SIDE * h;
        buffers(n);
        bear = bearingCells(n);
        long[] fixed = fixedCells();
        distances(before, false, bear, fixed);
        long[] standing = bear.clone();
        for (int wd = 0; wd < standing.length; wd++) standing[wd] &= ~gone[wd];
        distances(after, true, standing, fixed);
        long[] down = new long[gone.length];
        IntArrayList fall = new IntArrayList(), masonry = new IntArrayList();
        for (int y = yb; y <= yt; y++) {
            for (int wz = LO - C; wz < HI + C; wz++) {
                for (int wx = LO - C; wx < HI + C; wx++) {
                    int i = idx(wx, y, wz);
                    // what stands on the ground neither falls nor hangs
                    if (!bit(standing, i) || after[i] == 0) continue;
                    Blast.Props p = props(wx, y, wz);
                    if (falls(i, after[i], p)) {
                        fall.add(i);
                        set(down, i);
                    } else if (after[i] > 0 && p.span() > 0 && !p.fixed() && p.response().kind() == BlockResponse.Kind.GROUND
                            && spanned(wx, y, wz, false, down)) {
                        masonry.add(i);
                    }
                }
            }
        }
        // masonry made cantilever ({@link #unspanned}) falls, lengthening others' support paths; repair distances
        // where support passed through it ({@link #reroute}), let new unsupported blocks fall; repeat to fixed point
        for (int was = fall.size(); unspanned(masonry, down, fall); was = fall.size()) {
            IntArrayList lost = reroute(fall, was, down);
            for (int q = 0; q < lost.size(); q++) {
                int i = lost.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                if (wx < LO - C || wx >= HI + C || wz < LO - C || wz >= HI + C || bit(down, i)) continue;
                if (falls(i, after[i], props(wx, y, wz))) {
                    fall.add(i);
                    set(down, i);
                }
            }
        }
        // structure unsupported even before strike within {@link #C} (hall wider than 2C, blocks on floating
        // platform): everything touching broken/falling blocks falls, cascading through connections to fixed point.
        // A mass of ground does not fall this way: preexisting natural “hanging” arches/overhangs stand
        IntArrayList queue = new IntArrayList();
        for (int y = yb; y <= yt; y++) {
            for (int wz = LO - C; wz < HI + C; wz++) {
                for (int wx = LO - C; wx < HI + C; wx++) {
                    int i = idx(wx, y, wz);
                    if (before[i] < INF || after[i] < INF || !bit(bear, i)) continue;
                    if ((touches(wx, y, wz, gone) || touches(wx, y, wz, down)) && unsupported(i, wx, y, wz, down)) {
                        set(down, i);
                        queue.add(i);
                    }
                }
            }
        }
        for (int q = 0; q < queue.size(); q++) {
            int i = queue.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            fall.add(i);
            for (Direction dir : DIRECTIONS) {
                int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                if (nx < LO - C || nx >= HI + C || nz < LO - C || nz >= HI + C || !inside(nx, ny, nz)) continue;
                int m = idx(nx, ny, nz);
                if (!unsupported(m, nx, ny, nz, down)) continue;
                set(down, m);
                queue.add(m);
            }
        }
        for (int i = 0; i < fall.size(); i++) set(gone, fall.getInt(i));
        alone();
    }

    /** Widest column, blocks, that {@link #alone} takes for a slender one. */
    private static final int SLENDER = 3;

    /**
     * A tower's core or a pier whose floors and walls have fallen: with nothing beside it or on it, taller than masonry of its
     * thickness stands ({@link ua.zentix.incoming.nuclear.model.WaveLoad#standsAlone}), it buckles and falls whole from
     * where it became free. What stood so before the wave stands on, and so does a pillar with something on its top.
     */
    private void alone() {
        Slender at = new Slender();
        IntArrayList fallen = new IntArrayList();
        for (int wz = LO - C; wz < HI + C; wz++) {
            for (int wx = LO - C; wx < HI + C; wx++) {
                // free: height without a neighbour now; was: the longest part of it that had none before
                int foot = 0, free = 0, bare = 0, was = 0;
                double thick = Double.MAX_VALUE;
                for (int y = Math.max(yb, surface(wx, wz) + 1); y <= yt + 1; y++) {
                    if (y <= yt && standing(wx, y, wz) && slender(wx, y, wz, at)) {
                        if (free++ == 0) foot = y;
                        thick = Math.min(thick, at.thick);
                        bare = at.lost ? 0 : bare + 1;
                        was = Math.max(was, bare);
                        continue;
                    }
                    double stands = free == 0 ? 0 : ua.zentix.incoming.nuclear.model.WaveLoad.standsAlone(thick);
                    if (free > stands && was <= stands && !standing(wx, y, wz)) {
                        for (int k = foot; k < y; k++) {
                            if (props(wx, k, wz).anchored()) continue;
                            set(gone, idx(wx, k, wz));
                            fallen.add(idx(wx, k, wz));
                        }
                    }
                    free = bare = was = 0;
                    thick = Double.MAX_VALUE;
                }
            }
        }
        if (!fallen.isEmpty()) scraps(fallen);
    }

    /** The most blocks a scrap has that goes with the pier it hung on ({@link #scraps}); more are no scrap, and stand as they are. */
    private static final int SCRAP = 32;

    /** What hung on a pier that fell ({@link #alone}) and on nothing else goes with it: the ends of its lintels and floors. */
    private void scraps(IntArrayList fallen) {
        it.unimi.dsi.fastutil.ints.IntOpenHashSet held = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        IntArrayList part = new IntArrayList();
        for (int q = 0; q < fallen.size(); q++) {
            for (Direction dir : DIRECTIONS) {
                part.clear();
                it.unimi.dsi.fastutil.ints.IntOpenHashSet own = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
                boolean stands = !join(fallen.getInt(q), dir, part, own, held);
                for (int k = 0; !stands && k < part.size(); k++) {
                    for (Direction to : DIRECTIONS) if (!join(part.getInt(k), to, part, own, held)) stands = true;
                }
                if (stands) held.addAll(own);
                else for (int k = 0; k < part.size(); k++) set(gone, part.getInt(k));
            }
        }
    }

    /** Adds the block beside {@code i} to the scrap; false: it holds the scrap up, or the scrap is none. */
    private boolean join(int i, Direction dir, IntArrayList part, it.unimi.dsi.fastutil.ints.IntOpenHashSet own, it.unimi.dsi.fastutil.ints.IntOpenHashSet held) {
        int wx = i % SIDE + dir.getStepX(), wz = (i / SIDE) % SIDE + dir.getStepZ(), y = i / (SIDE * SIDE) + yb + dir.getStepY();
        if (!standing(wx, y, wz)) return true;
        int m = idx(wx, y, wz);
        if (held.contains(m) || y <= surface(wx, wz) || y == yb || props(wx, y, wz).anchored() || wx < LO - C || wx >= HI + C || wz < LO - C || wz >= HI + C) return false;
        if (own.add(m)) part.add(m);
        return part.size() <= SCRAP;
    }

    /** The narrow thing a block is part of ({@link #slender}). */
    private static final class Slender {
        /** Its thickness, m. */
        double thick;
        /** Something that stood against it at this height is gone. */
        boolean lost;
    }

    /** Whether the block is part of a narrow thing, and of what; wide on some side, or natural mass: no. */
    private boolean slender(int wx, int y, int wz, Slender to) {
        int[] ends = new int[4];
        to.thick = Double.MAX_VALUE;
        to.lost = false;
        for (int axis = 0; axis < 2; axis++) {
            int dx = 1 - axis, n = 1;
            double t = props(wx, y, wz).stuff().thickness();
            for (int side = -1; side <= 1; side += 2) {
                int k = 1;
                for (; standing(wx + dx * side * k, y, wz + axis * side * k); k++) {
                    if (++n > SLENDER) return false;
                    t += props(wx + dx * side * k, y, wz + axis * side * k).stuff().thickness();
                }
                ends[axis * 2 + (side + 1) / 2] = k;
            }
            to.thick = Math.min(to.thick, t);
        }
        for (int z = wz - ends[2]; z <= wz + ends[3]; z++) {
            for (int x = wx - ends[0]; x <= wx + ends[1]; x++) {
                if (isGone(x, y, z) && props(x, y, z).bearing() && !felled(idx(x, y, z))) to.lost = true;
            }
        }
        return true;
    }

    /**
     * Load-bearing block unsupported within {@link #C} before/after strike, not yet falling. Ground counts when it is laid
     * as a slab or a wall (the floors of a tower that leans are stone and terracotta too), not as part of a {@link #mass}.
     */
    private boolean unsupported(int i, int wx, int y, int wz, long[] down) {
        if (bit(gone, i) || bit(down, i) || before[i] < INF || after[i] < INF) return false;
        Blast.Props p = props(wx, y, wz);
        return p.bearing() && !p.anchored() && (p.response().kind() != BlockResponse.Kind.GROUND || !mass(wx, y, wz));
    }

    /** Side of the largest solid cube ending at a cell (its low corner away), up to {@link #MASS}; null until asked. */
    @org.jetbrains.annotations.Nullable
    private byte[] cubes;
    /** Side of the solid cube, blocks, from which ground is a mass and not a plate: thicker than the wave's law breaks through. */
    private static final int MASS = Blast.THICK + 1;

    /** Whether the block was part of a solid mass before the wave: some cube of {@link #MASS} blocks holds it. */
    private boolean mass(int wx, int y, int wz) {
        if (cubes == null) cubes = cubes();
        for (int dy = 0; dy < MASS; dy++) {
            for (int dz = 0; dz < MASS; dz++) {
                for (int dx = 0; dx < MASS; dx++) {
                    if (inside(wx + dx, y + dy, wz + dz) && cubes[idx(wx + dx, y + dy, wz + dz)] == MASS) return true;
                }
            }
        }
        return false;
    }

    private byte[] cubes() {
        byte[] out = new byte[SIDE * SIDE * h];
        for (int y = yb; y <= yt; y++) {
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    int i = idx(wx, y, wz);
                    if (!bit(bear, i)) continue;
                    int least = y == yb || wz == 0 || wx == 0 ? 0 : MASS - 1;
                    for (int k = 1; k < 8 && least > 0; k++) {
                        least = Math.min(least, out[i - (k & 1) - (k >> 1 & 1) * SIDE - (k >> 2) * SIDE * SIDE]);
                    }
                    out[i] = (byte) (least + 1);
                }
            }
        }
        return out;
    }

    /**
     * Touches broken/falling load-bearing block (nearby flower, torch, leaves do not start cascade; a tree felled whole does
     * not bring down the ground it stood on).
     */
    private boolean touches(int wx, int y, int wz, long[] bits) {
        boolean ground = props(wx, y, wz).response().kind() == BlockResponse.Kind.GROUND;
        for (Direction dir : DIRECTIONS) {
            int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
            if (inside(nx, ny, nz) && bit(bits, idx(nx, ny, nz)) && props(nx, ny, nz).bearing()
                    && !(ground && felled(idx(nx, ny, nz)))) return true;
        }
        return false;
    }

    /**
     * Whether block with post-strike support {@code a} falls: beyond its span and wave removed support (closer before,
     * or lengthened by 3 or more; no farther than {@link #INF}). Unsupported before strike ({@code INF}) handled separately
     * ({@link #support}). Bedrock and its like never fall; obsidian, which no wave breaks, needs support as any block.
     */
    private boolean falls(int i, int a, Blast.Props p) {
        if (p.anchored()) return false;
        int b = before[i];
        // structural ground (terracotta, calcite, stone) is unreinforced masonry: once cracked it holds only as
        // before strike; cantilever whose support path lengthened falls
        if (a <= p.span()) return a > b && p.response().kind() == BlockResponse.Kind.GROUND;
        return b <= p.span() || b < INF && a >= Math.min(b + 3, INF);
    }

    /**
     * Structural ground, unreinforced masonry, holds as slab, lintel or arch: row between supports on both
     * sides. Hanging masonry (not on load-bearing block, support sideways), formerly held by such row on at least one axis
     * ({@code masonry}: {@link #spanned} before strike) but now on none, became cantilever and falls even if nearest support
     * unchanged (slab beside surviving core after walls fall: nearest positions keep same core distance). Cascade:
     * fall breaks neighbors' rows and support beneath blocks on it. Natural overhang/ledge was supported on one side
     * already and stands; holed floor can hold along other axis. New falls into {@code down}
     * and {@code fall}; order-independent: rows and supports below only disappear.
     *
     * @return whether anything fell
     */
    private boolean unspanned(IntArrayList masonry, long[] down, IntArrayList fall) {
        boolean any = false, changed = true;
        while (changed) {
            changed = false;
            for (int q = 0; q < masonry.size(); q++) {
                int i = masonry.getInt(q);
                if (bit(down, i)) continue;
                int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                if (standingAfter(wx, y - 1, wz, down) || spanned(wx, y, wz, true, down)) continue;
                set(down, i);
                fall.add(i);
                changed = any = true;
            }
        }
        return any;
    }

    /**
     * Post-strike support without fallen masonry ({@code fall} from {@code from}) recalculated only where paths passed through it,
     * not over whole window (same result: distances only increase). Position loses distance if no
     * supporting neighbor remains one step closer to support (same distance below): process ascending
     * distance, bottom-up, so supporting neighbors already resolved. Lost positions receive distance
     * from surviving neighbors by distance-bucket traversal ({@code after}).
     *
     * @return positions whose distance increased (may now fall, {@link #falls})
     */
    private IntArrayList reroute(IntArrayList fall, int from, long[] down) {
        long[] seen = new long[gone.length], lost = new long[gone.length];
        LongHeapPriorityQueue queue = new LongHeapPriorityQueue();
        IntArrayList out = new IntArrayList();
        for (int q = from; q < fall.size(); q++) successors(fall.getInt(q), queue, down, lost);
        while (!queue.isEmpty()) {
            int i = (int) queue.dequeueLong();
            if (bit(seen, i)) continue;
            set(seen, i);
            int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            boolean held = false;
            for (Direction dir : DIRECTIONS) {
                int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                if (!standingAfter(nx, ny, nz, down)) continue;
                int m = idx(nx, ny, nz);
                // neighbor below supports at same distance (up 0), others one step closer
                if (!bit(lost, m) && after[m] + (dir == Direction.DOWN ? 0 : 1) == after[i] && leads(m, nx, ny, nz)) {
                    held = true;
                    break;
                }
            }
            if (held) continue;
            set(lost, i);
            out.add(i);
            if (leads(i, wx, y, wz)) successors(i, queue, down, lost);
        }
        IntArrayList[] buckets = new IntArrayList[C + 1];
        for (int q = 0; q < out.size(); q++) after[out.getInt(q)] = INF;
        for (int q = 0; q < out.size(); q++) {
            int i = out.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb, best = INF;
            for (Direction dir : DIRECTIONS) {
                int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                if (!standingAfter(nx, ny, nz, down)) continue;
                int m = idx(nx, ny, nz);
                if (bit(lost, m) || !leads(m, nx, ny, nz)) continue;
                best = Math.min(best, after[m] + (dir == Direction.DOWN ? 0 : 1));
            }
            if (best > C) continue;
            after[i] = (byte) best;
            (buckets[best] == null ? buckets[best] = new IntArrayList() : buckets[best]).add(i);
        }
        for (int d = 1; d <= C; d++) {
            IntArrayList b = buckets[d];
            for (int q = 0; b != null && q < b.size(); q++) {
                int i = b.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                if (after[i] != d || !leads(i, wx, y, wz)) continue;
                for (Direction dir : DIRECTIONS) {
                    int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                    if (!standingAfter(nx, ny, nz, down)) continue;
                    int m = idx(nx, ny, nz), nd = d + (dir == Direction.UP ? 0 : 1);
                    if (!bit(lost, m) || nd > C || after[m] <= nd) continue;
                    after[m] = (byte) nd;
                    (buckets[nd] == null ? buckets[nd] = new IntArrayList() : buckets[nd]).add(m);
                }
            }
        }
        return out;
    }

    /** Queue standing neighbors for {@link #reroute} whose support may pass through {@code i} (one step farther, above same distance). */
    private void successors(int i, LongHeapPriorityQueue queue, long[] down, long[] lost) {
        int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb, di = after[i];
        for (Direction dir : DIRECTIONS) {
            int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
            if (!standingAfter(nx, ny, nz, down)) continue;
            int m = idx(nx, ny, nz), nd = di + (dir == Direction.UP ? 0 : 1);
            if (bit(lost, m) || nd > C || after[m] != nd) continue;
            // distance then bottom-up: supporting positions resolved first
            queue.enqueue((long) (nd * h + ny - yb) << 32 | m);
        }
    }

    /** Support passes onward through position, as in {@link #distances}: own support or supported and not falling. */
    private boolean leads(int i, int wx, int y, int wz) {
        return after[i] == 0 || after[i] < INF && !falls(i, after[i], props(wx, y, wz));
    }

    /** Load-bearing position stands after strike: not broken or falling. */
    private boolean standingAfter(int wx, int y, int wz, long[] down) {
        if (!inside(wx, y, wz)) return false;
        int i = idx(wx, y, wz);
        return !bit(gone, i) && !bit(down, i) && props(wx, y, wz).bearing();
    }

    /**
     * Load-bearing row through position (x or z, same height) reaches ground-supported blocks on both sides (support
     * distance 0 with span: wall, column, core; not glass) within position's span, before or after strike.
     */
    private boolean spanned(int wx, int y, int wz, boolean afterBlast, long[] down) {
        int reach = props(wx, y, wz).span();
        return reaches(wx, y, wz, 1, 0, reach, afterBlast, down) && reaches(wx, y, wz, -1, 0, reach, afterBlast, down)
                || reaches(wx, y, wz, 0, 1, reach, afterBlast, down) && reaches(wx, y, wz, 0, -1, reach, afterBlast, down);
    }

    private boolean reaches(int wx, int y, int wz, int sx, int sz, int reach, boolean afterBlast, long[] down) {
        byte[] dist = afterBlast ? after : before;
        for (int k = 1; k <= reach; k++) {
            int x = wx + sx * k, z = wz + sz * k;
            if (!inside(x, y, z)) return false;
            int m = idx(x, y, z);
            Blast.Props p = props(x, y, z);
            // after strike must also not be falling from support loss: beyond fall-solving band ({@code down} absent there), falling
            // blocks would appear standing, making neighboring windows solve chunk-edge slab differently
            if (afterBlast ? !standingAfter(x, y, z, down) || !leads(m, x, y, z) : !p.bearing()) return false;
            // no span (glass, sand) means row end provides no support: windows break at 0.8 psi, so floor between core and
            // glass wall was already cantilevered from core, not a slab
            if (dist[m] == 0 && p.span() > 0) return true;
        }
        return false;
    }

    /**
     * Load-bearing original blocks of the window as bits: the support traversals test each cell's neighbours twice
     * (before and after the strike), and a bit costs far less than the property lookup through section snapshots.
     */
    private long[] bearingCells(int n) {
        long[] out = new long[(n + 63) >> 6];
        for (int y = yb; y <= yt; y++) {
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    if (props(wx, y, wz).bearing()) set(out, idx(wx, y, wz));
                }
            }
        }
        return out;
    }

    /** Bedrock and its like in window (only sections whose palettes know them), support like ground. */
    private long[] fixedCells() {
        long[] out = new long[gone.length];
        for (int k = 0; k < 9; k++) {
            if (!w.present(k)) continue;
            int bx = (k % 3) << 4, bz = (k / 3) << 4;
            for (int sec = (yb - w.minY) >> 4; sec <= (yt - w.minY) >> 4; sec++) {
                if (!w.mayHave(k, sec, st -> w.view.get(st).anchored() && w.view.get(st).bearing())) continue;
                for (int y = Math.max(yb, w.minY + (sec << 4)); y <= Math.min(yt, w.minY + (sec << 4) + 15); y++) {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int lx = 0; lx < 16; lx++) {
                            Blast.Props p = props(bx + lx, y, bz + lz);
                            if (p.anchored() && p.bearing()) set(out, idx(bx + lx, y, bz + lz));
                        }
                    }
                }
            }
        }
        return out;
    }

    /**
     * Traversal from supports by distance (up 0, sideways/down +1, up to {@link #C}; beyond {@link #INF}). Ground supports: all
     * load-bearing blocks at window bottom no higher than their chunk's ground ({@link #surface}), plus indestructible blocks. After
     * strike falling block ({@link #falls}) supports nobody: traversal never passes through it; collapse cascades in one
     * traversal (positions are taken by ascending distance, the first distance is final).
     *
     * @param standing load-bearing blocks there are, by {@link #idx}
     */
    private void distances(byte[] dist, boolean afterBlast, long[] standing, long[] fixed) {
        java.util.Arrays.fill(dist, 0, SIDE * SIDE * h, (byte) INF);
        Buffers buffers = BUFFERS.get();
        IntArrayList level = buffers.level, next = buffers.next;
        level.clear();
        next.clear();
        int least = Integer.MAX_VALUE, most = yb;
        for (int k : surface) {
            least = Math.min(least, k);
            most = Math.max(most, k);
        }
        // ground supports below the top layer that is ground in every chunk only reach other ground supports: marked, not traversed
        int top = SIDE * SIDE * (Math.max(yb, Math.min(least, yt)) - yb), all = top + SIDE * SIDE, ground = SIDE * SIDE * (Math.min(most, yt) - yb + 1);
        for (int wd = 0; wd < standing.length; wd++) {
            long bits = standing[wd] & (wd << 6 < ground ? -1L : fixed[wd]);
            for (; bits != 0; bits &= bits - 1) {
                int i = wd << 6 | Long.numberOfTrailingZeros(bits);
                if (i >= all && i / (SIDE * SIDE) + yb > surface(i % SIDE, (i / SIDE) % SIDE) && !bit(fixed, i)) continue;
                dist[i] = 0;
                if (i >= top || bit(fixed, i)) level.add(i);
            }
        }
        for (int d = 0; d <= C && !level.isEmpty(); d++) {
            // what stands on a cell is as far as the cell: it joins the same level
            for (int q = 0; q < level.size(); q++) {
                int i = level.getInt(q);
                if (dist[i] != d) continue;
                int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                if (afterBlast && d > 0 && falls(i, d, props(wx, y, wz))) continue;
                if (y < yt) reach(i + SIDE * SIDE, d, dist, standing, level);
                if (d == C) continue;
                if (y > yb) reach(i - SIDE * SIDE, d + 1, dist, standing, next);
                if (wz > 0) reach(i - SIDE, d + 1, dist, standing, next);
                if (wz < SIDE - 1) reach(i + SIDE, d + 1, dist, standing, next);
                if (wx > 0) reach(i - 1, d + 1, dist, standing, next);
                if (wx < SIDE - 1) reach(i + 1, d + 1, dist, standing, next);
            }
            IntArrayList done = level;
            level = next;
            next = done;
            next.clear();
        }
    }

    private static void reach(int i, int d, byte[] dist, long[] standing, IntArrayList to) {
        if (dist[i] <= d || !bit(standing, i)) return;
        dist[i] = (byte) d;
        to.add(i);
    }

    private void buffers(int n) {
        Buffers b = BUFFERS.get();
        if (b.before.length < n) {
            b.before = new byte[n];
            b.after = new byte[n];
        }
        before = b.before;
        after = b.after;
    }

    /** Ruin queues empty: this thread's traversal buffers no longer needed (tall city window tens of MB). */
    static void releaseBuffers() {
        Buffers b = BUFFERS.get();
        b.before = b.after = new byte[0];
        b.level = new IntArrayList();
        b.next = new IntArrayList();
    }

    // ---------------------------------------------------------------- leaves

    /**
     * Leaves farther than {@link #LEAF_REACH} from surviving trunk (through leaves), formerly closer, fall.
     * Only leaves within {@link #LEAF_REACH} of broken log/leaf could change, so traversal
     * stays around those (trunks within double reach), not entire window.
     */
    private void leaves() {
        // broken wood positions are seeds
        IntArrayList seeds = new IntArrayList();
        for (int wd = 0; wd < gone.length; wd++) {
            long bits = gone[wd];
            while (bits != 0) {
                int i = wd << 6 | Long.numberOfTrailingZeros(bits);
                bits &= bits - 1;
                int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                Blast.Props p = props(wx, y, wz);
                if (p.leaves() || p.log()) seeds.add(i);
            }
        }
        if (seeds.isEmpty()) return;
        // area: leaves within 2·LEAF_REACH + 1 steps of seeds (and adjacent logs); nearest LEAF_REACH are candidates
        it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap reach = new it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap();
        IntArrayList logs = new IntArrayList(), queue = new IntArrayList();
        for (int i : seeds) {
            reach.put(i, (byte) 0);
            queue.add(i);
        }
        for (int q = 0; q < queue.size(); q++) {
            int i = queue.getInt(q), di = reach.get(i);
            if (di > 2 * LEAF_REACH) continue;
            int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            for (Direction dir : DIRECTIONS) {
                int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                if (!inside(nx, ny, nz)) continue;
                int m = idx(nx, ny, nz);
                if (reach.containsKey(m)) continue;
                Blast.Props p = props(nx, ny, nz);
                if (p.log()) {
                    reach.put(m, (byte) (di + 1));
                    logs.add(m);
                } else if (p.leaves()) {
                    reach.put(m, (byte) (di + 1));
                    queue.add(m);
                }
            }
        }
        for (int i : seeds) if (props(i % SIDE, i / (SIDE * SIDE) + yb, (i / SIDE) % SIDE).log()) logs.add(i);
        it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap was = leafDistances(reach, logs, false), now = leafDistances(reach, logs, true);
        for (var e : reach.int2ByteEntrySet()) {
            int i = e.getIntKey();
            if (e.getByteValue() > LEAF_REACH || bit(gone, i)) continue;
            int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            if (wx < LO - C || wx >= HI + C || wz < LO - C || wz >= HI + C || !props(wx, y, wz).leaves()) continue;
            if (was.getOrDefault(i, (byte) (LEAF_REACH + 1)) <= LEAF_REACH && now.getOrDefault(i, (byte) (LEAF_REACH + 1)) > LEAF_REACH) set(gone, i);
        }
    }

    /** Leaf-path distance within area to trunk (before/after strike), no farther than {@link #LEAF_REACH}. */
    private it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap leafDistances(it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap reach, IntArrayList logs, boolean afterBlast) {
        it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap dist = new it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap();
        IntArrayList queue = new IntArrayList();
        for (int i : logs) {
            if (afterBlast && bit(gone, i) || dist.containsKey(i)) continue;
            dist.put(i, (byte) 0);
            queue.add(i);
        }
        for (int q = 0; q < queue.size(); q++) {
            int i = queue.getInt(q), di = dist.get(i);
            if (di >= LEAF_REACH) continue;
            int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
            for (Direction dir : DIRECTIONS) {
                int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                if (!inside(nx, ny, nz)) continue;
                int m = idx(nx, ny, nz);
                if (!reach.containsKey(m) || dist.containsKey(m) || afterBlast && bit(gone, m) || !props(nx, ny, nz).leaves()) continue;
                dist.put(m, (byte) (di + 1));
                queue.add(m);
            }
        }
        return dist;
    }

    // ---------------------------------------------------------------- water

    /** Whether any fluid may stand in the window's layers, by the palettes. */
    private boolean fluid() {
        for (int k = 0; k < 9; k++) {
            for (int sec = (yb - w.minY) >> 4; sec <= (yt - w.minY) >> 4; sec++) if (w.mayHave(k, sec, st -> w.view.get(st).fluid())) return true;
        }
        return false;
    }

    /**
     * Small water beside broken blocks (breached bottom/wall), with positions in chunk, drains entirely. Water-body traversal
     * stops once large ({@link #MAX_DRAIN} positions, {@link #DRAIN_WIDTH} wide) or at window edge:
     * never traverse entire sea.
     */
    private void drain() {
        long[] seen = new long[gone.length], big = new long[gone.length];
        IntArrayList body = new IntArrayList();
        for (int y = yb; y <= yt; y++) {
            for (int wz = LO; wz < HI; wz++) {
                for (int wx = LO; wx < HI; wx++) {
                    int start = idx(wx, y, wz);
                    if (bit(seen, start) || bit(gone, start) || !props(wx, y, wz).fluid()) continue;
                    body.clear();
                    body.add(start);
                    set(seen, start);
                    boolean stop = false, touches = false;
                    int x0 = wx, x1 = wx, z0 = wz, z1 = wz;
                    for (int q = 0; q < body.size() && !stop; q++) {
                        int i = body.getInt(q), bx = i % SIDE, bz = (i / SIDE) % SIDE, by = i / (SIDE * SIDE) + yb;
                        for (Direction dir : DIRECTIONS) {
                            int nx = bx + dir.getStepX(), ny = by + dir.getStepY(), nz = bz + dir.getStepZ();
                            if (!inside(nx, ny, nz)) {
                                if (ny <= yt && props(nx, ny, nz).fluid()) stop = true;
                                continue;
                            }
                            int m = idx(nx, ny, nz);
                            if (bit(gone, m)) {
                                touches = true;
                                continue;
                            }
                            if (!props(nx, ny, nz).fluid()) continue;
                            // part of large water body whose traversal already abandoned
                            if (bit(big, m)) stop = true;
                            if (bit(seen, m)) continue;
                            set(seen, m);
                            body.add(m);
                            x0 = Math.min(x0, nx);
                            x1 = Math.max(x1, nx);
                            z0 = Math.min(z0, nz);
                            z1 = Math.max(z1, nz);
                        }
                        if (body.size() > MAX_DRAIN || x1 - x0 >= DRAIN_WIDTH || z1 - z0 >= DRAIN_WIDTH) stop = true;
                    }
                    if (stop) {
                        for (int q = 0; q < body.size(); q++) set(big, body.getInt(q));
                        continue;
                    }
                    if (!touches) continue;
                    for (int q = 0; q < body.size(); q++) {
                        set(drained, body.getInt(q));
                        set(gone, body.getInt(q));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- attachments

    /** Blocks attached to neighbors rather than self-supporting removed with support (two passes: door on torch). */
    private void attachments() {
        for (int pass = 0; pass < 2; pass++) {
            for (int y = Math.max(yb, w.minY + 1); y <= yt; y++) {
                for (int wz = LO; wz < HI; wz++) {
                    for (int wx = LO; wx < HI; wx++) {
                        int i = idx(wx, y, wz);
                        if (bit(gone, i)) continue;
                        Blast.Props p = props(wx, y, wz);
                        if (p.air() || p.fluid() || p.fixed()) continue;
                        // load-bearing blocks stand independently (support traversal drops them); leaves attach to trunk
                        if ((p.bearing() || p.leaves()) && !p.is(Blast.Props.ATTACHED)) continue;
                        if (detached(wx, y, wz, w.get(wx, y, wz), p)) set(gone, i);
                    }
                }
            }
        }
    }

    /** Attached to neighbor by type (door, bed, button, wall-mounted), not self-supporting. */
    static boolean attached(BlockState st) {
        Block b = st.getBlock();
        return b instanceof DoorBlock || b instanceof DoublePlantBlock || b instanceof BedBlock || b instanceof FaceAttachedHorizontalDirectionalBlock
                || b instanceof WallTorchBlock || b instanceof WallSignBlock || b instanceof WallBannerBlock || b instanceof LadderBlock;
    }

    private boolean detached(int wx, int y, int wz, BlockState st, Blast.Props p) {
        if (p.fixed()) return false;
        Block b = st.getBlock();
        if ((b instanceof DoorBlock || b instanceof DoublePlantBlock) && st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean lower = st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            return isGone(wx, lower ? y + 1 : y - 1, wz) || lower && isGone(wx, y - 1, wz);
        }
        if (b instanceof BedBlock) {
            Direction f = st.getValue(BedBlock.FACING);
            Direction other = st.getValue(BedBlock.PART) == BedPart.FOOT ? f : f.getOpposite();
            return isGone(wx + other.getStepX(), y, wz + other.getStepZ()) || isGone(wx, y - 1, wz);
        }
        if (b instanceof FaceAttachedHorizontalDirectionalBlock) {
            AttachFace face = st.getValue(BlockStateProperties.ATTACH_FACE);
            if (face == AttachFace.FLOOR) return isGone(wx, y - 1, wz);
            if (face == AttachFace.CEILING) return isGone(wx, y + 1, wz);
            Direction back = st.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
            return isGone(wx + back.getStepX(), y, wz + back.getStepZ());
        }
        if (b instanceof WallTorchBlock || b instanceof WallSignBlock || b instanceof WallBannerBlock || b instanceof LadderBlock) {
            Direction back = st.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
            return isGone(wx + back.getStepX(), y, wz + back.getStepZ());
        }
        // load-bearing blocks stand independently (support traversal drops them); other non-colliding blocks (carpet, torch, rail, dust, plant) rest on
        // block beneath
        if (p.bearing() || p.leaves()) return false;
        return isGone(wx, y - 1, wz);
    }

    // ---------------------------------------------------------------- output

    private void collect(boolean fluid) {
        java.util.Arrays.fill(ground, Integer.MIN_VALUE);
        for (int wz = LO; wz < HI; wz++) {
            for (int wx = LO; wx < HI; wx++) {
                int column = (wz - LO) << 4 | (wx - LO);
                for (int y = yt; y >= yb; y--) {
                    int i = idx(wx, y, wz);
                    Blast.Props p = props(wx, y, wz);
                    if (bit(gone, i)) {
                        if (p.air()) continue;
                        changes.put(BlockPos.asLong(w.x0 + wx, y, w.z0 + wz), p.waterlogged() && wet(wx, y, wz) ? Blocks.WATER.defaultBlockState() : AIR);
                        continue;
                    }
                    if (ground[column] == Integer.MIN_VALUE && p.bearing() && !p.log()) ground[column] = y;
                }
            }
        }
        land();
        if (!fluid) return;
        // fluid ticks: beside this chunk's broken blocks, including neighboring chunks; this chunk's fluid beside neighbors' broken blocks
        for (int y = yb; y <= yt; y++) {
            for (int wz = LO - 1; wz <= HI; wz++) {
                for (int wx = LO - 1; wx <= HI; wx++) {
                    int i = idx(wx, y, wz);
                    if (bit(gone, i) || !props(wx, y, wz).fluid()) continue;
                    boolean mine = wx >= LO && wx < HI && wz >= LO && wz < HI;
                    boolean near = false;
                    for (Direction dir : DIRECTIONS) {
                        int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
                        if (!isGone(nx, ny, nz)) continue;
                        if (mine || nx >= LO && nx < HI && nz >= LO && nz < HI) near = true;
                    }
                    if (near) fluidTicks.add(BlockPos.asLong(w.x0 + wx, y, w.z0 + wz));
                }
            }
        }
    }

    /**
     * Debris landing in this chunk ({@link Debris}): every removed rubble-producing block of the chunk and of the exact
     * ring {@link Debris#REACH} around it falls from its height above the support below it, drifts away from the burst
     * and spreads; what lands in this chunk is kept as the same block (non-full and block-entity blocks as rubble).
     * Each block lands in exactly one chunk, whichever chunk computes it: same hashes, same exact collapse. Material
     * drifting farther than the ring leaves; the chunk receives the upstream share ({@link Debris#importFraction}).
     */
    private void land() {
        if (!blockDamage) return;
        double bx = d.burst().x, bz = d.burst().z;
        double[] wind = new double[9], phase = new double[9];
        for (int k = 0; k < 9; k++) {
            net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(w.x0 + ((k % 3) << 4) + 8, d.groundY() + 1, w.z0 + ((k / 3) << 4) + 8);
            wind[k] = d.blastWind(at);
            phase[k] = d.positivePhaseSeconds(at);
        }
        int r = Debris.REACH;
        // drift by window chunk, density and fall height: blocks, computed once (NaN: not yet)
        double[][] drifts = new double[18][h + 1];
        for (double[] row : drifts) java.util.Arrays.fill(row, Double.NaN);
        LongArrayList out = new LongArrayList();
        it.unimi.dsi.fastutil.doubles.DoubleArrayList outDrift = new it.unimi.dsi.fastutil.doubles.DoubleArrayList();
        for (int wz = LO - r; wz < HI + r; wz++) {
            for (int wx = LO - r; wx < HI + r; wx++) {
                int k = (wz >> 4) * 3 + (wx >> 4);
                int x = w.x0 + wx, z = w.z0 + wz;
                double ox = x + 0.5 - bx, oz = z + 0.5 - bz, len = Math.hypot(ox, oz);
                double ux = len > 1 ? ox / len : 0, uz = len > 1 ? oz / len : 0;
                boolean own = wx >= LO && wx < HI && wz >= LO && wz < HI;
                int below = yb - 1;
                for (int y = yb; y <= yt; y++) {
                    int i = idx(wx, y, wz);
                    Blast.Props p = props(wx, y, wz);
                    if (!bit(gone, i)) {
                        if (p.bearing() && !p.log()) below = y;
                        continue;
                    }
                    if (p.air() || p.fluid() || p.leaves() || p.log() && felled(i) || !p.rubble()) continue;
                    if (p.is(Blast.Props.CONTAINER)) {
                        // chest, barrel, furnace: heavy and whole, falls into the pile at its own column with its
                        // contents (RuinPlan moves the block entity) and rolls off it like the rest (Debris#repose), so it
                        // always lands in its own chunk
                        if (own) landed.add((long) ((wz - LO) << 4 | (wx - LO)) << 40 | (long) (y - yb) << 16 | paletteOf(landedState(w.get(wx, y, wz))));
                        continue;
                    }
                    // what nothing breaks comes down whole
                    if (!p.fixed() && RuinPlanner.hash(x, y, z, 71) >= p.stuff().rubble()) continue;
                    int fall = Math.min(h, y - below);
                    double[] row = drifts[k * 2 + (p.wood() ? 1 : 0)];
                    double drift = row[fall];
                    if (Double.isNaN(drift)) row[fall] = drift = d.blocks(Debris.driftMetres(d.metres(fall), wind[k], phase[k], p.wood() ? Debris.WOOD : Debris.MASONRY));
                    double spread = Debris.spread(fall);
                    int tx = net.minecraft.util.Mth.floor(x + 0.5 + ux * drift + RuinPlanner.grain(x, y, z, 61) * spread);
                    int tz = net.minecraft.util.Mth.floor(z + 0.5 + uz * drift + RuinPlanner.grain(x, y, z, 67) * spread);
                    BlockState st = rubbleOf(w.get(wx, y, wz), p, x, y, z);
                    if (Math.max(Math.abs(tx - x), Math.abs(tz - z)) > r) {
                        if (own) {
                            out.add((long) (Math.floorMod(tz - w.z0 - LO, 16) << 4 | Math.floorMod(tx - w.x0 - LO, 16)) << 40 | paletteOf(st));
                            outDrift.add(drift);
                        }
                        continue;
                    }
                    int lx = tx - w.x0 - LO, lz = tz - w.z0 - LO;
                    if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16) continue;
                    landed.add((long) (lz << 4 | lx) << 40 | (long) (y - yb) << 16 | paletteOf(st));
                }
            }
        }
        // upstream share of exported material, on top (arrives last): it lands where this chunk's own exported material
        // lands relative to its chunk, so it keeps the drifted footprints of the buildings it stands in for (piles, not
        // single scattered blocks)
        double cr = Math.hypot(w.x0 + LO + 8 - bx, w.z0 + LO + 8 - bz);
        int cx = w.x0 + LO, cz = w.z0 + LO;
        for (int n = 0; n < out.size(); n++) {
            if (RuinPlanner.hash(cx, n, cz, 73) >= Debris.importFraction(cr, outDrift.getDouble(n))) continue;
            long e = out.getLong(n);
            landed.add(e & ~0xFFFFFFFFFFL | (long) (0x8000 + n) << 16 | e & 0xFFFF);
        }
        landed.sort(null);
    }

    private long paletteOf(BlockState st) {
        int i = landedIndex.getOrDefault(st, -1);
        if (i < 0) {
            i = landedStates.size();
            landedStates.add(st);
            landedIndex.put(st, i);
        }
        return i;
    }

    /** Container landing in the rubble: a chest half as a lone chest (its other half lands on its own). */
    static BlockState landedState(BlockState st) {
        return st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.CHEST_TYPE)
                ? st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.CHEST_TYPE, net.minecraft.world.level.block.state.properties.ChestType.SINGLE)
                : st;
    }

    /** Source height of a landed container entry ({@link #landed}), or {@link Integer#MIN_VALUE} for imported material. */
    int sourceY(long entry) {
        int order = (int) (entry >>> 16 & 0xFFFFFF);
        return order < 0x8000 ? yb + order : Integer.MIN_VALUE;
    }

    /** Landing block: full load-bearing blocks as themselves; other rubble-producing blocks (stairs, fences, block entities) as rubble. */
    static BlockState rubbleOf(BlockState st, Blast.Props p, int x, int y, int z) {
        if (p.full() && p.bearing() && !p.is(Blast.Props.SLOW) && !p.waterlogged()) return st;
        BlockState[] kind = p.wood() ? RuinPlanner.WOOD_RUBBLE : RuinPlanner.STONE_RUBBLE;
        return kind[(int) (RuinPlanner.hash(x, y, z, 17) * kind.length)];
    }

    /** Waterlogged block broken beside remaining water (river pier) becomes water; isolated high block becomes air. */
    private boolean wet(int wx, int y, int wz) {
        for (Direction dir : DIRECTIONS) {
            if (dir == Direction.DOWN) continue;
            int nx = wx + dir.getStepX(), ny = y + dir.getStepY(), nz = wz + dir.getStepZ();
            if (!inside(nx, ny, nz) || bit(drained, idx(nx, ny, nz))) continue;
            Blast.Props n = props(nx, ny, nz);
            if ((n.fluid() || n.waterlogged()) && !isGone(nx, ny, nz)) return true;
        }
        return false;
    }
}
