package ua.zentix.incoming.nuclear.world;

import net.minecraft.util.BitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Original chunk blocks for ruins — server-thread snapshot: section palette copies ({@code PalettedContainer.copy},
 * live sections only read), heightmaps and skylight sources; for an already ruined chunk, old blocks at its plan
 * positions. Snapshots also come from disk ({@link DiskShots}): a chunk absent from memory read from a region file in
 * the background. A chunk window ({@link RuinWindow}) and plan ({@link RuinPlanner#finish}) can be built from snapshots
 * on any thread: the snapshot no longer reads the world and is immutable.
 * <p>
 * Block properties ({@link Blast.Props}) at section positions use its palette: a copied palette (up to 256 states) has a
 * property array by palette index; a position reads its index from section storage, no extra memory per position.
 * The server thread publishes all palette states into the table ({@link Blast#ensure}) when taking the snapshot.
 * <p>
 * Snapshot origin: chunk {@code identityHashCode}, blocks ({@link #prints}: section fingerprints), and whether ruins
 * were applied. Valid while chunk, blocks (a blackout-darkened lamp counts as the same lamp), ruins and property table
 * generation remain the same ({@link #current}). The mod does not listen for chunk changes: the snapshot checks itself
 * against the chunk. A disk snapshot has no chunk (number 0): its plan checks against the chunk at application using
 * the same section fingerprints.
 * <p>
 * Snapshot number ({@link #serial}) tells the fracture and plan which snapshots built them ({@link RuinWindow.Stamp}):
 * a new snapshot is taken only when the old one is invalid.
 */
public final class ChunkShot {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static final java.util.concurrent.atomic.AtomicLong SERIALS = new java.util.concurrent.atomic.AtomicLong();
    /** Fingerprint of an all-air section (absent from the snapshot). */
    private static final long AIR_PRINT = 0x5DEECE66DL;

    final int x, z;
    final int id;
    /** Snapshot number (from 1): fracture and plan built from this snapshot ({@link RuinWindow.Stamp}). */
    final long serial = SERIALS.incrementAndGet();
    /**
     * Section fingerprints by index ({@link #rawPrint}): compare snapshot to live chunk. A fingerprint with identical blocks
     * up to unlit lamp counterparts ({@link #normalPrint}) is replaced by the live one (server thread).
     */
    final long[] prints;
    /** Property table reset after which this snapshot was taken ({@link Blast#generation}). */
    private final int generation = Blast.generation;
    /** Chunk already ruined: original blocks are old plan-position blocks ({@link #old}); fire and flowing water count as air. */
    final boolean ruined;
    @Nullable
    private final RuinPlan old;
    /** Column tops from old plan blocks ({@link RuinPlan#oldTops}): computed here on the server thread. */
    @Nullable
    final int[] oldTops;
    final int minY, sections;
    /** Section copies; null — all-air section. */
    private final PalettedContainer<BlockState>[] states;
    /** Top block ({@code getHeight}) of {@code WORLD_SURFACE} and {@code MOTION_BLOCKING_NO_LEAVES} maps (index {@code lz << 4 | lx}). */
    final int[] surface = new int[256], solid = new int[256];
    /** First free position from {@link RuinPlan#HEIGHTMAP_TYPES}: {@code type * 256 + column}. */
    final int[] heights;
    /** Lowest column skylight source ({@code ChunkSkyLightSources}); null — compute from blocks (disk snapshot). */
    @Nullable
    final int[] sky;
    /** Section position properties, populated as read. */
    private final AtomicReferenceArray<Sec> props;
    /** Bytes occupied by palette copies and maps (detonation memory). */
    final long bytes;

    /** Properties of one section's positions: by index into its own palette ({@code local}), from the snapshot's storage or, where that is not the chunk's own (ruins, global palette), from {@code own}. */
    record Sec(@Nullable BitStorage storage, @Nullable short[] own, Blast.Props[] local) {
        /** This thread's palette indices of the section being laid out. */
        private static final ThreadLocal<int[]> INDICES = ThreadLocal.withInitial(() -> new int[4096]);

        /** Section position properties ({@code y << 8 | z << 4 | x}). */
        Blast.Props get(int i) {
            return local[own != null ? own[i] : storage.get(i)];
        }

        /** {@code n} layers from layer {@code y} on into the solver's {@code out}, the first row at {@code to} ({@link RuinWindow#at}); {@code kind}: its number for a property. */
        void layers(int y, int n, java.util.function.ToIntFunction<Blast.Props> kind, short[] out, int to) {
            short[] kinds = new short[local.length];
            for (int k = 0; k < kinds.length; k++) kinds[k] = (short) kind.applyAsInt(local[k]);
            int[] indices = own != null || kinds.length == 1 ? null : INDICES.get();
            if (indices != null) storage.unpack(indices);
            for (int row = 0; row < n << 4; row++) {
                int from = (y << 8) + (row << 4), at = RuinWindow.at(to, row);
                if (kinds.length == 1) java.util.Arrays.fill(out, at, at + 16, kinds[0]);
                else if (indices == null) for (int k = 0; k < 16; k++) out[at + k] = kinds[own[from + k]];
                else for (int k = 0; k < 16; k++) out[at + k] = kinds[indices[from + k]];
            }
        }
    }

    /**
     * Pre-flash world snapshot for a chunk with the detonation's flash layer ({@link RuinPlan#unflash}): live section fingerprints normalized for unlit lamps in sections changed by snapshot
     * adjustment ({@link #liveKnown}) — compare against those, not snapshot blocks; elsewhere snapshot and chunk are
     * identical. null — unmodified snapshot.
     */
    @Nullable
    private long[] liveNormals;
    @Nullable
    private boolean[] liveKnown;

    /** Ruins applied to the chunk of this snapshot ({@link #ruinedBy}): it stays the world before them. */
    private boolean outlived;

    /** Biome cells whose surface biome cures grass ({@link Kindling#curedCells}: bit {@code qz << 2 | qx}). */
    final int cured;

    private ChunkShot(int x, int z, int id, @Nullable RuinPlan old, boolean ruined, int minY,
                      PalettedContainer<BlockState>[] states, int[] heights, @Nullable int[] sky, @Nullable long[] livePrints,
                      @Nullable long[] liveNormals, @Nullable boolean[] liveKnown, int cured, boolean publish) {
        this.cured = cured;
        this.x = x;
        this.z = z;
        this.id = id;
        this.ruined = ruined;
        this.old = old;
        this.minY = minY;
        this.states = states;
        this.sections = states.length;
        this.heights = heights;
        this.sky = sky;
        this.prints = new long[states.length];
        for (int i = 0; i < states.length; i++) prints[i] = livePrints != null ? livePrints[i] : rawPrint(states[i]);
        this.liveNormals = liveNormals;
        this.liveKnown = liveKnown;
        long size = 0;
        for (PalettedContainer<BlockState> c : states) {
            if (c == null) continue;
            size += c.getSerializedSize();
            if (publish) states(c, ChunkShot::ensure);
        }
        int surfaceType = type(Heightmap.Types.WORLD_SURFACE), solidType = type(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        for (int c = 0; c < 256; c++) {
            surface[c] = heights[surfaceType * 256 + c] - 1;
            solid[c] = heights[solidType * 256 + c] - 1;
        }
        if (old != null) {
            this.oldTops = old.oldTops(minY);
            old.forEachOld(ChunkShot::ensure);
        } else {
            this.oldTops = null;
        }
        this.props = new AtomicReferenceArray<>(sections);
        this.bytes = size + 4L * (heights.length + 512 + (sky == null ? 0 : 256)) + 64L * sections + 256;
    }

    /** Whether the original block bears ({@code MOTION_BLOCKING_NO_LEAVES}). */
    private boolean bears(int c, int y) {
        return Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(get(c & 15, y, c >> 4));
    }

    /** Original support top of column {@code c}, leaves aside; below {@link #minY} — empty. */
    int support(int c) {
        int s = solid[c];
        if (!ruined) return s;
        if (oldTops != null) s = Math.max(s, oldTops[256 + c]);
        while (s >= minY && !bears(c, s)) s--;
        return s;
    }

    /** Blocks without a gap, or fewer down to the bottom of the world, that are solid ground and no roof. */
    private static final int SOLID = 16;

    /** Lowest support top ({@link #support}), once asked for (any thread: all find the same); 0 — not yet, else one more than the height above {@link #minY}. */
    private int low;

    /** Lowest support top of the chunk, empty columns aside; {@link Integer#MAX_VALUE} — empty chunk. */
    private int low() {
        int known = low;
        if (known == 0) {
            int least = Integer.MAX_VALUE;
            for (int c = 0; c < 256; c++) {
                int s = support(c);
                if (s >= minY) least = Math.min(least, s);
            }
            low = known = least == Integer.MAX_VALUE ? least : least - minY + 1;
        }
        return known == Integer.MAX_VALUE ? known : known + minY - 1;
    }

    /** What is under a height: columns that are {@code solid} there ({@link #SOLID}), and the lowest solid ground {@code under} the air below the others; MAX — none. */
    private record Land(int height, int solid, int under) {}

    /** Answers of {@link #land} (any thread: all find the same). The chunks around ask for the heights of their own surroundings, a few in all. */
    private volatile Land[] lands = {};

    private Land land(int height) {
        for (Land l : lands) if (l.height == height) return l;
        int solid = 0, under = Integer.MAX_VALUE;
        for (int c = 0; c < 256; c++) {
            int y = height, run = 0;
            for (; y >= minY && run < SOLID; y--) run = bears(c, y) ? run + 1 : 0;
            if (y + run == height) solid++;
            else if (run > 0) under = Math.min(under, y + run);
        }
        Land l = new Land(height, solid, under);
        Land[] had = lands, more = java.util.Arrays.copyOf(had, had.length + 1);
        more[had.length] = l;
        lands = more;
        return l;
    }

    /**
     * Ground of a chunk among the eight around it ({@code around}, null — absent), {@link Integer#MAX_VALUE} for empty ones: the lowest top among them, if at that
     * height at least half of all their columns are solid ground. If not, it is a roof or a platform and no land, and the ground is what lies under the air
     * below it (over the void there is none, and the platform is the land). By the half: caves and halls take the ground from under a part of the land, and
     * walls and stairs stand under a part of a roof. (not physical: under a cave wider than that the land is taken for a roof)
     */
    static int ground(ChunkShot... around) {
        int top = Integer.MAX_VALUE;
        for (ChunkShot c : around) if (c != null) top = Math.min(top, c.low());
        if (top == Integer.MAX_VALUE) return top;
        int columns = 0, solid = 0, under = Integer.MAX_VALUE;
        for (ChunkShot c : around) {
            if (c == null || c.low() == Integer.MAX_VALUE) continue;
            Land l = c.land(top);
            columns += 256;
            solid += l.solid;
            under = Math.min(under, l.under);
        }
        return 2 * solid >= columns || under == Integer.MAX_VALUE ? top : under;
    }

    static int type(Heightmap.Types t) {
        for (int i = 0; i < RuinPlan.HEIGHTMAP_TYPES.length; i++) if (RuinPlan.HEIGHTMAP_TYPES[i] == t) return i;
        throw new IllegalStateException(t.name());
    }

    /**
     * Each distinct state of a section copy once (any thread: reads the copy only): the palette's entries, or for the
     * global palette (over 256 states per section, cannot be enumerated) every position's id seen once. Vanilla's
     * {@code PalettedContainer.getAll} collects those ids in an {@code IntArraySet}, a linear search per position:
     * 1.6–6.6 ms a section of 1024–4096 distinct states; a hash set visits each position once (0.07–0.28 ms).
     */
    static void states(PalettedContainer<BlockState> c, java.util.function.Consumer<BlockState> out) {
        var data = c.data;
        Palette<BlockState> palette = data.palette();
        if (!(palette instanceof GlobalPalette)) {
            for (int k = 0; k < palette.getSize(); k++) out.accept(palette.valueFor(k));
            return;
        }
        BitStorage storage = data.storage();
        it.unimi.dsi.fastutil.ints.IntOpenHashSet seen = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        for (int i = 0; i < storage.getSize(); i++) {
            int id = storage.get(i);
            if (seen.add(id)) out.accept(palette.valueFor(id));
        }
    }

    /** Publish one snapshot state, with its log axes and lone-chest form (server thread). */
    static void ensure(BlockState st) {
        Blast.ensure(st);
        if (st.hasProperty(BlockStateProperties.AXIS)) {
            for (var axis : BlockStateProperties.AXIS.getPossibleValues()) Blast.ensure(st.setValue(BlockStateProperties.AXIS, axis));
        }
        // a container lands in rubble as a lone block (Collapse#landedState)
        if (st.hasProperty(BlockStateProperties.CHEST_TYPE)) Blast.ensure(Collapse.landedState(st));
    }

    /**
     * In-memory chunk snapshot (server thread): {@code applied} — chunk ruins already applied (their plan, or null if
     * released); {@code flash} — detonation flash layer present ({@link RuinPlan#applyFlash}): snapshot is pre-flash world
     * ({@link RuinPlan#unflash}), chunk comparison uses live sections.
     */
    static ChunkShot take(LevelChunk chunk, @Nullable RuinContext.Applied applied, @Nullable RuinPlan flash) {
        return take(chunk, applied, flash, true);
    }

    /**
     * The same; {@code publish} false leaves the states unpublished: the caller publishes them in its own time portions
     * ({@link #ensure}) before a background reader gets the property table.
     */
    @SuppressWarnings("unchecked")
    static ChunkShot take(LevelChunk chunk, @Nullable RuinContext.Applied applied, @Nullable RuinPlan flash, boolean publish) {
        LevelChunkSection[] live = chunk.getSections();
        PalettedContainer<BlockState>[] states = (PalettedContainer<BlockState>[]) new PalettedContainer<?>[live.length];
        boolean[] own = flash != null ? new boolean[live.length] : null;
        for (int i = 0; i < live.length; i++) {
            if (live[i].hasOnlyAir()) continue;
            // own copy for flash layer edits (copy() retains the live section's palette resize handler)
            boolean edit = flash != null && flash.touches(i);
            states[i] = edit ? RuinPlan.copyStates(live[i].getStates()) : live[i].getStates().copy();
            if (own != null) own[i] = edit;
        }
        int[] heights = new int[RuinPlan.HEIGHTMAP_TYPES.length * 256];
        for (int t = 0; t < RuinPlan.HEIGHTMAP_TYPES.length; t++) {
            Heightmap map = chunk.getOrCreateHeightmapUnprimed(RuinPlan.HEIGHTMAP_TYPES[t]);
            for (int c = 0; c < 256; c++) heights[t * 256 + c] = map.getFirstAvailable(c & 15, c >> 4);
        }
        int[] sky = new int[256];
        var sources = chunk.getSkyLightSources();
        for (int c = 0; c < 256; c++) sky[c] = sources.get(c);
        long[] livePrints = null, liveNormals = null;
        if (own != null) {
            // fingerprints from live sections; normalize lamps only in modified sections (elsewhere snapshot is the chunk)
            livePrints = new long[live.length];
            liveNormals = new long[live.length];
            for (int i = 0; i < live.length; i++) {
                livePrints[i] = rawPrint(live[i]);
                if (own[i]) liveNormals[i] = normalPrint(live[i]);
            }
            flash.unflash(states, chunk.getMinBuildHeight(), heights, sky);
        }
        ChunkPos pos = chunk.getPos();
        int motion = type(Heightmap.Types.MOTION_BLOCKING);
        int cured = Kindling.curedCells(chunk.getMinBuildHeight(), c -> heights[motion * 256 + c],
                (lx, y, lz) -> chunk.getNoiseBiome(QuartPos.fromBlock(pos.getMinBlockX() + lx), QuartPos.fromBlock(y), QuartPos.fromBlock(pos.getMinBlockZ() + lz)));
        return new ChunkShot(pos.x, pos.z, System.identityHashCode(chunk), applied == null ? null : applied.plan(),
                applied != null, chunk.getMinBuildHeight(), states, heights, sky, livePrints, liveNormals, own, cured, publish);
    }

    /**
     * Disk chunk snapshot (server thread: publish its states), see {@link DiskShots}; {@code applied} — ruins already stood
     * (chunk was in memory after detonation and dropped below full loading): original world at plan positions comes from
     * the plan, as in a memory snapshot; {@code flash} — flash layer stood while chunk was in memory: pre-flash world.
     */
    static ChunkShot fromDisk(DiskShots.Read read, @Nullable RuinContext.Applied applied, @Nullable RuinPlan flash) {
        PalettedContainer<BlockState>[] states = read.states();
        int[] heights = read.heights();
        if (flash != null) {
            states = states.clone();
            for (int i = 0; i < states.length; i++) if (states[i] != null && flash.touches(i)) states[i] = RuinPlan.copyStates(states[i]);
            heights = heights.clone();
            flash.unflash(states, read.minY(), heights, null);
        }
        return new ChunkShot(read.pos().x, read.pos().z, 0, applied == null ? null : applied.plan(), applied != null,
                read.minY(), states, heights, null, null, null, null, read.cured(), true);
    }

    /**
     * Flash layer {@code flash} applied to this snapshot's chunk (server thread; snapshot valid before it): snapshot remains
     * pre-flash world, but layer sections compare against their post-layer state (other sections untouched). Same snapshot
     * number: fractures and plans built from it remain valid.
     */
    void relive(LevelChunk chunk, RuinPlan flash) {
        LevelChunkSection[] live = chunk.getSections();
        if (liveNormals == null) {
            liveNormals = new long[sections];
            liveKnown = new boolean[sections];
        }
        for (int i = 0; i < sections; i++) {
            if (!flash.touches(i)) continue;
            prints[i] = rawPrint(live[i]);
            liveNormals[i] = normalPrint(live[i]);
            liveKnown[i] = true;
        }
    }

    /**
     * Ruins applied to this snapshot's chunk (server thread; snapshot valid before them): it already is the original world
     * the neighbors' windows need. Same snapshot number: the fractures around stay valid. With a new number for every
     * applied chunk no fracture outlived the wave's first pass, and each plan solved all nine of its window anew.
     */
    void ruinedBy() {
        outlived = true;
    }

    boolean outlived() {
        return outlived;
    }

    /**
     * Snapshot from the same chunk and ruins as now (server thread). Without ruins, same blocks too; with ruins, ruins
     * themselves keep changing blocks (fire, flowing water, logs), but original world at plan positions comes from the plan.
     */
    boolean current(LevelChunk chunk, @Nullable RuinContext.Applied applied) {
        if (System.identityHashCode(chunk) != id || !fresh() || (ruined || outlived) != (applied != null)) return false;
        if (outlived) return true;
        return applied != null ? applied.plan() == old : sameBlocks(chunk);
    }

    /**
     * Live chunk blocks match the snapshot: section fingerprints, then where they differ, blocks normalized for unlit
     * lamps (blackout changes them directly in sections); replace such a fingerprint with the live one, making the next
     * comparison cheap again.
     */
    private boolean sameBlocks(LevelChunk chunk) {
        LevelChunkSection[] live = chunk.getSections();
        if (live.length != sections) return false;
        long[] normals = liveNormals;
        boolean[] known = liveKnown;
        for (int i = 0; i < sections; i++) {
            long p = rawPrint(live[i]);
            if (p == prints[i]) continue;
            if (normalPrint(live[i]) != (normals != null && known[i] ? normals[i] : normalPrint(states[i], RuinPlan::normal))) return false;
            prints[i] = p;
        }
        return true;
    }

    /** Snapshot section fingerprints normalized for unlit lamps (any thread: states through the property table). */
    long[] normalPrints(Blast.PropsView view) {
        long[] out = new long[sections];
        for (int i = 0; i < sections; i++) out[i] = normalPrint(states[i], st -> view.get(st).normal());
        return out;
    }

    /** World section fingerprint as is ({@link #rawPrint(PalettedContainer)}). */
    static long rawPrint(LevelChunkSection s) {
        return rawPrint(s.hasOnlyAir() ? null : s.getStates());
    }

    /**
     * Section fingerprint as is: indexed palette states and index storage (hundreds of {@code long}, cheap). Identical
     * blocks give a different fingerprint after palette rebuild or lamp darkening; {@link #normalPrint} then decides.
     */
    public static long rawPrint(@Nullable PalettedContainer<?> c) {
        if (c == null) return AIR_PRINT;
        var data = c.data;
        long h = data.storage().getBits();
        Palette<?> palette = data.palette();
        // a global palette reports the whole registry's size: its storage already holds global ids
        if (!(palette instanceof GlobalPalette)) {
            for (int k = 0; k < palette.getSize(); k++) h = mix(h, System.identityHashCode(palette.valueFor(k)));
        }
        for (long v : data.storage().getRaw()) h = mix(h, v);
        return h;
    }

    /** World section fingerprint by position, normalized for unlit lamps (server thread). */
    static long normalPrint(LevelChunkSection s) {
        return normalPrint(s.hasOnlyAir() ? null : s.getStates(), RuinPlan::normal);
    }

    /**
     * Section fingerprint by position: each position's state transformed by {@code normal} (lamp and counterpart identical).
     * State uses {@code identityHashCode} (states are singletons), not {@code Block.getId}: background ruin threads also
     * compute fingerprints and cannot call block code ({@code backgroundSolversCallNoWorld}).
     */
    static long normalPrint(@Nullable PalettedContainer<BlockState> c, java.util.function.Function<BlockState, BlockState> normal) {
        if (c == null) return AIR_PRINT;
        var data = c.data;
        Palette<BlockState> palette = data.palette();
        BitStorage storage = data.storage();
        long h = 0;
        if (palette instanceof GlobalPalette) {
            it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap seen = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
            for (int i = 0; i < storage.getSize(); i++) {
                h = mix(h, seen.computeIfAbsent(storage.get(i), id -> System.identityHashCode(normal.apply(palette.valueFor(id)))));
            }
        } else {
            int[] norm = new int[palette.getSize()];
            for (int k = 0; k < norm.length; k++) norm[k] = System.identityHashCode(normal.apply(palette.valueFor(k)));
            for (int i = 0; i < storage.getSize(); i++) h = mix(h, norm[storage.get(i)]);
        }
        return h;
    }

    private static long mix(long h, long v) {
        return (h ^ v) * 0x9E3779B97F4A7C15L + 1;
    }

    /** Snapshot from disk, not memory. */
    boolean fromDisk() {
        return id == 0;
    }

    /** Property table has not reset since the snapshot. */
    boolean fresh() {
        return generation == Blast.generation;
    }

    ChunkPos pos() {
        return new ChunkPos(x, z);
    }

    int maxY() {
        return minY + (sections << 4);
    }

    /** Original state at a position (y in world coordinates, within world height). */
    BlockState get(int lx, int y, int lz) {
        if (ruined) {
            if (old != null) {
                BlockState o = old.oldState(lx, y, lz, minY);
                if (o != null) return o;
            }
            BlockState now = raw(lx, y, lz);
            // ruin aftermath: spread water and what still burns there occupy former air
            if (now.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock || !now.getFluidState().isEmpty() && !now.getFluidState().isSource()) return AIR;
            return now;
        }
        return raw(lx, y, lz);
    }

    /** State at a chunk position when snapshotted (including ruins if present). */
    BlockState raw(int lx, int y, int lz) {
        int i = (y - minY) >> 4;
        if (i < 0 || i >= sections) return AIR;
        return states[i] == null ? AIR : states[i].get(lx, y & 15, lz);
    }

    /** Position properties of section {@code i} (index from world bottom). */
    Sec props(int i, Blast.PropsView view) {
        Sec p = props.get(i);
        if (p != null) return p;
        PalettedContainer<BlockState> c = states[i];
        if (ruined || c != null && c.data.palette() instanceof GlobalPalette) {
            // by position: old plan blocks overlaid on section, or global palette (index in the whole registry)
            short[] own = new short[4096];
            var palette = new it.unimi.dsi.fastutil.objects.Reference2ShortLinkedOpenHashMap<Blast.Props>();
            palette.defaultReturnValue((short) -1);
            int y0 = minY + (i << 4);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        Blast.Props at = view.get(get(x, y0 + y, z));
                        short index = palette.putIfAbsent(at, (short) palette.size());
                        own[y << 8 | z << 4 | x] = index < 0 ? (short) (palette.size() - 1) : index;
                    }
                }
            }
            p = new Sec(null, own, palette.keySet().toArray(new Blast.Props[0]));
        } else if (c == null) {
            p = new Sec(new ZeroBitStorage(4096), null, new Blast.Props[]{view.get(AIR)});
        } else {
            Palette<BlockState> palette = c.data.palette();
            Blast.Props[] local = new Blast.Props[palette.getSize()];
            for (int k = 0; k < local.length; k++) local[k] = view.get(palette.valueFor(k));
            p = new Sec(c.data.storage(), null, local);
        }
        return props.compareAndSet(i, null, p) ? p : props.get(i);
    }

    /** Whether the section may contain a state matching {@code test} (from copied palette). */
    boolean mayHave(int i, java.util.function.Predicate<BlockState> test) {
        if (i < 0 || i >= sections) return false;
        if (ruined && old != null && old.anyOld(i, test)) return true;
        return states[i] == null ? test.test(AIR) : states[i].maybeHas(test);
    }
}
