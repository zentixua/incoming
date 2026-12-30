package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.SableTerrain;
import ua.zentix.incoming.grid.GridLights;
import ua.zentix.incoming.net.S2C;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.List;

/**
 * One chunk's prebuilt ruins ({@link RuinPlanner}), applied to world at once when wave reaches
 * chunk: not block-by-block ({@code setBlock} with heightmaps, light, neighbors, Sable costs ≈10 µs/block, thousands
 * per city chunk), but plan positions directly into sections and {@code setBlock} work once per chunk.
 * <p>
 * Plan stores delta only: changed positions (4 bytes each, and 2 for the old block: section position, section, new plan-palette state,
 * “check light”, “through world”), fires, changed-column heightmaps/lower sky sources (before/after). No section copies retained. All other section blocks remain as at wave arrival,
 * including blackout-darkened lamps (changed directly in palette) and blocks placed after plan.
 * <p>
 * Plan stale if its positions changed afterward (player, explosion, other mod): each changed section stores hash
 * of old states at plan positions (lamp/darkened twin identical). Mismatch rebuilds plan
 * from current chunk. Other blocks checked at replacement against snapshot section fingerprints
 * ({@link #sameBlocks}); mod does not listen for chunk changes.
 * <p>
 * Replacement repeats {@code LevelChunk.setBlockState} work once per chunk instead of per block: positions into
 * sections in place (like {@code setBlock}; never replace by reading into section, see pitfalls); column heightmaps and
 * sky sources from plan (different live “before” value means column changed since plan: rescan entire chunk),
 * section emptiness to light engine; light checks (highest changed column point, new/removed blocks beneath
 * surviving top, new/removed light sources) in one light-engine task. Chunk viewers receive same-tick section
 * packets for small writes ({@code ChunkHolder.blockChanged}, like {@code setBlock}), or a whole chunk after the
 * latest write's light checks when a whole delivery is pending ({@link ChunkDelivery}). Distant Horizons LODs are
 * queued in the same tick ({@link DhUpdates}). Block entities/POIs change through the world afterward
 * ({@link ColumnScar#replace}: {@code onRemove} and consequences, no inventory drops, deferred data removed).
 * Queue places trunks in neighboring chunks after their ruins. What the light set burning is handed to the library of
 * fires ({@link NukeFires}), block by block, after the blocks are written: a plan holds the places, never fire blocks.
 */
public final class RuinPlan {
    /** Server chunk heightmaps; index is map type in {@link #heights}. */
    public static final Heightmap.Types[] HEIGHTMAP_TYPES = {Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};
    /** Type in {@link #heights}: column lower sky source. */
    static final int SKY = HEIGHTMAP_TYPES.length;
    private static final int SURFACE = List.of(HEIGHTMAP_TYPES).indexOf(Heightmap.Types.WORLD_SURFACE);

    /** Position packing: 12 bits section position (y, z, x), 8 section index, 10 palette state, flags. */
    static final int SECTION_SHIFT = 12, STATE_SHIFT = 20, STATE_MASK = 0x3FF;
    /** Position flag: check light after replacement. */
    static final int LIGHT = 1 << 30;
    /** Fire flag: the wave blows it out, so it is no part of the detonation's count. */
    static final int BLOWN = 1 << 29;
    /** Position flag: block entity/POI, changed through world. */
    static final int SLOW = 1 << 31;
    /** Distinct states fitting plan palette. */
    static final int MAX_STATES = STATE_MASK + 1;

    /** Fluid ticks per second per chunk (rest in later seconds). */
    private static final int FLUID_TICKS = 64;
    private static final int[] NONE = new int[0];
    private static final short[] NO_HEIGHTS = new short[0];
    private static final long[] NO_LONGS = new long[0];
    private static final BlockState[] NO_STATES = new BlockState[0];

    /** Unchanged plan: wave has nothing to change (field, water, zone-edge chunk). */
    public static final RuinPlan EMPTY = new RuinPlan(NONE, NO_LONGS, NO_STATES, Olds.NONE, NONE, NO_HEIGHTS, null, null, null, null, null, NO_LONGS, null);

    /**
     * No blocks change, but chunk ruins “applied”: neighbors read original chunk (already original), counters at
     * replacement; {@code biomes} means light still singed biome.
     */
    static RuinPlan nothing(@Nullable RuinContext ctx, @Nullable ScorchedBiomes.Cells biomes) {
        return ctx == null && biomes == null ? EMPTY : new RuinPlan(NONE, NO_LONGS, NO_STATES, Olds.NONE, NONE, NO_HEIGHTS, null, null, null, null, ctx, NO_LONGS, biomes);
    }

    /**
     * Log: replacement-stage times, ns, plan check, positions/fires in sections (plus section emptiness to light
     * engine), heightmaps/sky sources, light/player packets, world-path block entities.
     */
    static final long[] PHASES = new long[5];
    /** Log: longest world-path part, time (ns), chunk, world-path position count (since previous line). */
    static long slowestWorldNanos, slowestWorldChunk;
    static int slowestWorldCells;
    /** This chunk: longest world-path block replacement and Distant Horizons LOD call, ns. */
    @Nullable
    static BlockState slowestWorldBlock;
    static long slowestWorldBlockNanos, slowestWorldDhNanos;

    /**
     * Planned heightmaps/sky sources of changed columns: triples (column {@code << 3} | type,
     * index in {@link #HEIGHTMAP_TYPES} or {@link #SKY}; pre-ruin value; post-ruin value). Changed values only.
     */
    private final short[] heights;
    /** {@link #lowered()}: asked for of every plan of the zone again and again while the missile flies ({@link FarAhead}). */
    private final int lowered;
    /**
     * Plan snapshot section fingerprints: raw ({@link ChunkShot#rawPrint}) and normalized for
     * darkened lamps ({@link ChunkShot#normalPrint}); null without comparison data (no-position plan).
     */
    @Nullable
    private final long[] prints, normals;
    /** Plan positions by section (ascending section index). */
    private final int[] cells;
    /** Per section: hash of old states at its positions (no positions means 0, unchecked). */
    private final long[] oldHashes;
    private final BlockState[] states;
    /** Old plan-position states ({@link #cells} order): neighbors read original chunk while these ruins stand. */
    private final Olds olds;
    /** All-chunk detonation ruins (records replacement: old blocks are neighbors' original world); null outside detonation. */
    @Nullable
    private final RuinContext ctx;
    /** Fluid beside changes: position ({@link BlockPos#asLong}) to tick, flowing into breach or draining. */
    private final long[] fluidTicks;
    /** What the light sets burning: place (as {@link #cells}); {@link #BLOWN} where the wave will blow it out (flash layer). */
    private final int[] fires;
    /** Toppled-tree logs in neighboring chunks: position (height by surface at replacement), state. */
    private final LongArrayList outside;
    private final List<BlockState> outsideState;
    /** Scorched-biome tiers per chunk cell ({@link ScorchedBiomes}); null unchanged. */
    @Nullable
    private final ScorchedBiomes.Cells biomes;
    /**
     * Flash-charred faces of surviving chunk blocks ({@link ua.zentix.incoming.nuclear.flash.FlashChar#mark}): applied
     * to chunk marks with ruins ({@link ua.zentix.incoming.nuclear.flash.FlashSync#chars}); null uncomputed.
     */
    @Nullable
    private int[] flash;
    /** Sections with plan positions (bit per section); computed on first request (server thread). */
    @Nullable
    private long[] sectionBits;

    RuinPlan(int[] cells, long[] oldHashes, BlockState[] states, Olds olds, int[] fires, short[] heights, @Nullable long[] prints,
            @Nullable long[] normals, LongArrayList outside, List<BlockState> outsideState, @Nullable RuinContext ctx, long[] fluidTicks,
            @Nullable ScorchedBiomes.Cells biomes) {
        this.biomes = biomes;
        this.olds = olds;
        this.ctx = ctx;
        this.fluidTicks = fluidTicks;
        this.prints = prints;
        this.normals = normals;
        this.heights = heights;
        this.lowered = lowered(heights);
        this.cells = cells;
        this.oldHashes = oldHashes;
        this.states = states;
        this.fires = fires;
        this.outside = outside;
        this.outsideState = outsideState;
    }

    /** Old states of a plan's positions, in their order: a place in a palette each, a quarter of a plan less than a reference each. */
    record Olds(BlockState[] states, short[] at) {
        static final Olds NONE = new Olds(new BlockState[0], new short[0]);

        /** @param each the first {@code n} of them, by position */
        static Olds of(BlockState[] each, int n) {
            var places = new it.unimi.dsi.fastutil.objects.Reference2IntLinkedOpenHashMap<BlockState>();
            short[] at = new short[n];
            for (int k = 0; k < n; k++) at[k] = (short) places.computeIfAbsent(each[k], s -> places.size());
            return new Olds(places.keySet().toArray(new BlockState[0]), at);
        }

        BlockState get(int k) {
            return states[at[k] & 0xFFFF];
        }
    }

    /** Plan flash scorch (plan-building thread, before handoff). */
    void flash(int[] marks) {
        this.flash = marks;
    }

    /** Plan flash scorch: face marks; empty if uncomputed or no charring. */
    public int[] flash() {
        return flash == null ? NONE : flash;
    }

    /** Containers landed in the rubble: pairs of source and landing position; contents move with them ({@link #write}). */
    private long[] moves = NO_LONGS;

    /** Containers landed in the rubble (plan-building thread). */
    void moves(long[] pairs) {
        this.moves = pairs;
    }

    /** Plan position (without state/flags): index in {@link #cells}, otherwise negative. */
    private int find(int key) {
        int lo = 0, hi = cells.length - 1;
        while (lo <= hi) {
            int m = (lo + hi) >>> 1, k = cells[m] & KEY_MASK;
            if (k < key) lo = m + 1;
            else if (k > key) hi = m - 1;
            else return m;
        }
        return -1;
    }

    /** Section position/index without state/flags. */
    static final int KEY_MASK = (1 << STATE_SHIFT) - 1;

    /**
     * Pre-flash state from {@code live} in chunk bearing this layer: layer
     * new state restores old; otherwise unchanged (post-flash edits stale ruin plan there).
     */
    BlockState beforeFlash(int key, BlockState live) {
        int k = find(key);
        return k >= 0 && live == states[(cells[k] >>> STATE_SHIFT) & STATE_MASK] ? olds.get(k) : live;
    }

    /** Whether layer has positions in section {@code i} (server thread). */
    boolean touches(int i) {
        long[] bits = sectionBits;
        if (bits == null) {
            int top = 0;
            for (int c : cells) top = Math.max(top, section(c));
            bits = new long[(top >> 6) + 1];
            for (int c : cells) set(bits, section(c));
            sectionBits = bits;
        }
        return i >= 0 && (i >> 6) < bits.length && bit(bits, i);
    }

    /**
     * Pre-flash world in chunk copy (ruin snapshot, {@link ChunkShot}): positions matching layer's new
     * state restore old; layer-column heightmaps/sky sources rescanned from copy ({@link #rescanCopy}): layer plan's
     * “after” values are invalid if the chunk was edited since layer snapshot. Touched sections ({@link #touches}) get own
     * copies ({@link #copyStates}); null
     * means air section. Server thread.
     */
    void unflash(PalettedContainer<BlockState>[] sections, int minY, int[] shotHeights, @Nullable int[] sky) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int[] top = new int[256];
        java.util.Arrays.fill(top, Integer.MIN_VALUE);
        for (int k = 0; k < cells.length; k++) {
            int c = cells[k], i = section(c), column = c & 0xFF;
            top[column] = Math.max(top[column], minY + (i << 4) + ((c >> 8) & 15));
            PalettedContainer<BlockState> s = sections[i];
            BlockState now = s == null ? air : s.get(c & 15, (c >> 8) & 15, (c >> 4) & 15);
            if (now != states[(c >>> STATE_SHIFT) & STATE_MASK]) continue;
            if (s == null) {
                if (olds.get(k).isAir()) continue;
                sections[i] = s = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, air, PalettedContainer.Strategy.SECTION_STATES);
            }
            s.getAndSetUnchecked(c & 15, (c >> 8) & 15, (c >> 4) & 15, olds.get(k));
        }
        rescanCopy(sections, minY, shotHeights, sky, top);
    }

    /**
     * Heightmaps ({@code type * 256 + column}: first free) and lower sky sources of edited section-copy columns
     * computed from copy blocks, same rule as plan ({@code RuinPlanner.Sections.heights}): {@code top} is highest
     * edited column position ({@code Integer.MIN_VALUE} unedited). Copy unchanged above, so values
     * above remain, others searched downward from it. Server-thread property table ({@link Blast#SERVER}).
     */
    private static void rescanCopy(PalettedContainer<BlockState>[] sections, int minY, int[] heights, @Nullable int[] sky, int[] top) {
        for (int column = 0; column < 256; column++) {
            int t = top[column];
            if (t == Integer.MIN_VALUE) continue;
            int lx = column & 15, lz = column >> 4;
            for (int type = 0; type < HEIGHTMAP_TYPES.length; type++) {
                int i = type * 256 + column;
                if (heights[i] - 1 > t) continue;
                int y = t;
                while (y >= minY && !Blast.SERVER.get(copyState(sections, minY, lx, y, lz)).opaque(type)) y--;
                heights[i] = y + 1;
            }
            if (sky == null || sky[column] > t + 1) continue;
            int source = minY - 1;
            BlockState upper = copyState(sections, minY, lx, t + 1, lz);
            for (int y = t; y >= minY - 1; y--) {
                BlockState lower = copyState(sections, minY, lx, y, lz);
                Blast.Props below = Blast.SERVER.get(lower);
                if (below.lightBlock() != 0 || Shapes.faceShapeOccludes(Blast.SERVER.get(upper).occludeDown(), below.occludeUp())) {
                    source = y + 1;
                    break;
                }
                upper = lower;
            }
            sky[column] = source;
        }
    }

    /** Section-copy position state (world y); air outside world height. */
    private static BlockState copyState(PalettedContainer<BlockState>[] sections, int minY, int lx, int y, int lz) {
        int i = (y - minY) >> 4;
        if (y < minY || i >= sections.length || sections[i] == null) return Blocks.AIR.defaultBlockState();
        return sections[i].get(lx, y & 15, lz);
    }

    /**
     * State normalized for old-state comparison: blackout-darkened lamp is same lamp; a daylight detector at any power is
     * the same detector (its power follows the sky every second, so plans built during the flight went stale across a city
     * lit by detectors, and ruins near players came seconds after the wave at 1 Mt; the detector recomputes its power on
     * its next update).
     */
    static BlockState normal(BlockState s) {
        if (s.getBlock() instanceof net.minecraft.world.level.block.DaylightDetectorBlock) return saved(s);
        BlockState lit = GridLights.lit(s);
        return lit != null ? lit : s;
    }

    /** {@link #normal} of a state read from disk, on any thread: the only part of it that saved chunks need (they hold no darkened lamps). */
    private static BlockState saved(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.DaylightDetectorBlock ? s.setValue(net.minecraft.world.level.block.DaylightDetectorBlock.POWER, 0) : s;
    }

    /** Add old position state to section hash (plan position order). */
    static long mix(long h, BlockState old) {
        return mixNormal(h, normal(old));
    }

    /** Same with normalized state ({@link Blast.Props#normal}: background plan never calls {@code GridLights}). */
    static long mixNormal(long h, BlockState normal) {
        return (h ^ System.identityHashCode(normal)) * 0x9E3779B97F4A7C15L + 1;
    }

    /** For tests: differences from another plan (same positions, new/old states, fires); null if none. */
    @Nullable
    public String differs(RuinPlan o) {
        int mask = (1 << STATE_SHIFT) - 1;
        java.util.TreeMap<Integer, String> a = new java.util.TreeMap<>(), b = new java.util.TreeMap<>();
        for (int k = 0; k < cells.length; k++) a.put(cells[k] & mask, olds.get(k) + "→" + states[(cells[k] >>> STATE_SHIFT) & STATE_MASK]);
        for (int k = 0; k < o.cells.length; k++) b.put(o.cells[k] & mask, o.olds.get(k) + "→" + o.states[(o.cells[k] >>> STATE_SHIFT) & STATE_MASK]);
        int n = 0;
        StringBuilder out = new StringBuilder();
        java.util.TreeSet<Integer> keys = new java.util.TreeSet<>(a.keySet());
        keys.addAll(b.keySet());
        for (int c : keys) {
            if (java.util.Objects.equals(a.get(c), b.get(c))) continue;
            if (n++ < 4) out.append(" [x ").append(c & 15).append(" y ").append((section(c) << 4) + ((c >> 8) & 15)).append(" z ").append((c >> 4) & 15)
                    .append(": ").append(a.get(c)).append(" | ").append(b.get(c)).append(']');
        }
        // fires by position: light-pulse shadow from ruined neighbor same as before ruins
        java.util.TreeSet<Integer> fa = new java.util.TreeSet<>(), fb = new java.util.TreeSet<>();
        for (int c : fires) fa.add(c & mask);
        for (int c : o.fires) fb.add(c & mask);
        java.util.TreeSet<Integer> onlyA = new java.util.TreeSet<>(fa), onlyB = new java.util.TreeSet<>(fb);
        onlyA.removeAll(fb);
        onlyB.removeAll(fa);
        if (!onlyA.isEmpty() || !onlyB.isEmpty()) {
            out.append(" fires ").append(fa.size()).append(" | ").append(fb.size()).append(", only left ").append(onlyA.size())
                    .append(", only right ").append(onlyB.size());
        }
        // heightmaps/lower sky sources for changed columns (disk-snapshot sky sources computed from blocks)
        boolean heightsDiffer = !java.util.Arrays.equals(heights, o.heights);
        if (heightsDiffer) out.append(" heightmaps differ (").append(heights.length).append(" | ").append(o.heights.length).append(')');
        boolean biomesDiffer = biomes == null ? o.biomes != null : !biomes.same(o.biomes);
        if (biomesDiffer) out.append(" biomes ").append(biomes).append(" | ").append(o.biomes);
        return n == 0 && onlyA.isEmpty() && onlyB.isEmpty() && !heightsDiffer && !biomesDiffer ? null : n + " cells" + out;
    }

    /**
     * Neighbors replacement requires loaded (0 chunk alone). Radius 1 when changing block entity/POI
     * through world ({@code SLOW}) near chunk edge: chest/comparator {@code onRemove} reads neighbors
     * ({@link #EDGE} from edge; Sable block change {@link NuclearTickets#SABLE_REACH}), or chunk has
     * Sable craft ({@code SableTerrain}: neighbors read per position). Radius {@link RuinPlanner#REACH}
     * for any non-vanilla block entity removed through world: {@code onRemove} follows chains
     * (Create belt removes up to 20 blocks via {@code getBlockState}, shaft network traversed via
     * {@code getBlockEntity}), which would synchronously load neighbor.
     * Other positions written in own sections; no fluid ticks scheduled in unloaded neighbors ({@link #write}).
     */
    public int neighbourRadius(ServerLevel level, LevelChunk chunk) {
        int r = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), minY = chunk.getMinBuildHeight();
        for (int c : cells) {
            if ((c & SLOW) == 0) continue;
            BlockState old = chunk.getBlockState(at(m, c, x0, z0, minY));
            if (old.hasBlockEntity() && !"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(old.getBlock()).getNamespace())) {
                return RuinPlanner.REACH;
            }
            int x = c & 15, z = (c >> 4) & 15;
            if (x < EDGE || x > 15 - EDGE || z < EDGE || z > 15 - EDGE) r = 1;
        }
        return r > 0 || SableTerrain.watched(level, chunk) ? 1 : 0;
    }

    /** Replacement needs neighbors ({@link #neighbourRadius}). */
    public boolean needsNeighbours(ServerLevel level, LevelChunk chunk) {
        return neighbourRadius(level, chunk) > 0;
    }

    /** Replacement needs unloaded neighbors ({@link #neighbourRadius}): awaited radius, otherwise 0. */
    public int waitsNeighbours(ServerLevel level, LevelChunk chunk) {
        int r = neighbourRadius(level, chunk);
        return r > 0 && !NuclearTickets.neighbourhoodLoaded(level, chunk.getPos(), r) ? r : 0;
    }

    /** Block-entity {@code onRemove} neighbor-read reach from chunk edge (comparator reads through block). */
    static final int EDGE = 2;

    /** Fluid ticks scheduled by plan. */
    public int fluidTickCount() {
        return fluidTicks.length;
    }

    /** Maximum fluid ticks in any scheduled second (tests): at most {@link #FLUID_TICKS}. */
    public int maxFluidTicksPerSecond() {
        it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap at = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
        int most = 0;
        for (int k = 0; k < fluidTicks.length; k++) {
            long p = fluidTicks[k];
            int second = (fluidDelay(k, BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)) - FLUID_DELAY) / 20;
            most = Math.max(most, at.addTo(second, 1) + 1);
        }
        return most;
    }

    /** First fluid-tick delay after replacement, ticks. */
    private static final int FLUID_DELAY = 5;

    /**
     * Delay to plan fluid tick {@code k}: {@link #FLUID_TICKS} per second in order, within second
     * staggered by position hash.
     */
    private static int fluidDelay(int k, int x, int y, int z) {
        return FLUID_DELAY + 20 * (k / FLUID_TICKS) + (int) (RuinPlanner.hash(x, y, z, 37) * 20);
    }

    /** Plan fire count (tests). */
    public int fireCount() {
        return fires.length;
    }

    /** Plan changed-block count (excluding fires). */
    public int changedBlocks() {
        return cells.length;
    }

    /** Whether plan singes chunk biome (tests). */
    public boolean recolours() {
        return biomes != null;
    }

    /**
     * Up to {@code max} positions fully removed by wave (modeled block became air), with original block:
     * their pieces scatter for chunk viewers ({@code S2C.NukeDebris}). Chosen by smallest position hashes,
     * not plan order: spread throughout chunk, same positions for same plan. Positions already changed by flash
     * layer (flash-burned plants) do not scatter. Server thread, scans all plan positions, per position only
     * comparisons and integer mixing.
     */
    public List<S2C.NukeDebris.Piece> thrown(LevelChunk chunk, int max) {
        return debris(chunk, max).pieces();
    }

    /** Removed positions ({@link #thrown}) and total chunk count sampled from. */
    public record Debris(List<S2C.NukeDebris.Piece> pieces, int removed) {
        static final Debris NONE = new Debris(List.of(), 0);
    }

    /** {@link #thrown} with total fully wave-removed positions; returned positions sample these. */
    public Debris debris(LevelChunk chunk, int max) {
        if (cells.length == 0 || max <= 0) return Debris.NONE;
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX(), z0 = pos.getMinBlockZ(), minY = chunk.getMinBuildHeight();
        long salt = pos.toLong() * 0x9E3779B97F4A7C15L;
        int local = (1 << STATE_SHIFT) - 1;
        RuinPlan flash = flashOf(chunk);
        // best ascending hashes: plan position index and hash
        int[] best = new int[max];
        long[] keys = new long[max];
        int n = 0, removed = 0;
        for (int k = 0; k < cells.length; k++) {
            int c = cells[k];
            if (!states[(c >>> STATE_SHIFT) & STATE_MASK].isAir() || olds.get(k).isAir() || olds.get(k).getRenderShape() != RenderShape.MODEL) continue;
            if (flash != null && flash.find(c & KEY_MASK) >= 0) continue;
            removed++;
            long key = HashCommon.mix(salt + (c & local)) >>> 1;
            if (n == max && key >= keys[n - 1]) continue;
            int i = n < max ? n++ : n - 1;
            while (i > 0 && keys[i - 1] > key) {
                keys[i] = keys[i - 1];
                best[i] = best[i - 1];
                i--;
            }
            keys[i] = key;
            best[i] = k;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        List<S2C.NukeDebris.Piece> out = new java.util.ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(new S2C.NukeDebris.Piece(at(m, cells[best[i]], x0, z0, minY).immutable(), olds.get(best[i])));
        return new Debris(out, removed);
    }

    /**
     * World positions ({@link BlockPos#asLong}) this plan changes in {@code chunk}, for claim protection: block
     * positions, fires, each scorched biome column cell at its lowest changed block, flash-charred faces.
     */
    public long[] writes(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX(), z0 = pos.getMinBlockZ(), minY = chunk.getMinBuildHeight();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int[] marks = flash == null ? NONE : flash;
        LongArrayList at = new LongArrayList(cells.length + fires.length + marks.length + 16);
        for (int c : cells) at.add(at(m, c, x0, z0, minY).asLong());
        for (int c : fires) at.add(at(m, c, x0, z0, minY).asLong());
        if (biomes != null) {
            for (int column = 0; column < 16; column++) {
                if (biomes.levels()[column] > 0) at.add(BlockPos.asLong(x0 + ((column & 3) << 2), Math.max(minY, biomes.from()[column]), z0 + ((column >> 2) << 2)));
            }
        }
        for (int mark : marks) at.add(FlashChar.pos(mark, pos.x, pos.z).asLong());
        return at.toLongArray();
    }

    /** Changed positions in the plan ({@link RuinCost}). */
    int cells() {
        return cells.length;
    }

    /** The chunk's flash layer, planned in flight from the same window ({@link RuinContext#submit}); null: it is planned at the burst ({@link FlashScorch}). */
    @Nullable
    RuinPlan layer;

    /** Approximate plan memory, bytes (for log). */
    public long bytes() {
        if (this == EMPTY) return 0;
        return 128 + 6L * cells.length + 8L * fluidTicks.length + 8L * oldHashes.length + 8L * (states.length + olds.states.length) + 4L * fires.length + 2L * heights.length
                + (prints == null ? 0 : 16L * prints.length) + (outside == null ? 0 : 16L * outside.size()) + (biomes == null ? 0 : 96)
                + (flash == null ? 0 : 4L * flash.length) + (layer == null ? 0 : layer.bytes());
    }

    private static int section(int cell) {
        return (cell >>> SECTION_SHIFT) & 0xFF;
    }

    /**
     * Detonation {@code d} plan positions still same as at planning. Plan uses pre-flash world:
     * where detonation flash layer present ({@link RuinContext#flashed}), compare pre-layer world
     * ({@link #beforeFlash}). What fire has burnt away since passes ({@link #unburnt}).
     */
    boolean current(LevelChunk chunk, Detonation d) {
        return current(chunk, flashOf(chunk));
    }

    /** Chunk flash layer for checking this ruin plan (null for layer itself). */
    @Nullable
    RuinPlan flashOf(LevelChunk chunk) {
        RuinPlan f = ctx == null ? null : ctx.flashed(chunk.getPos().toLong());
        return f == this ? null : f;
    }

    private boolean current(LevelChunk chunk, @Nullable RuinPlan flash) {
        return current(chunk.getSections(), flash, lit(chunk));
    }

    /** Fire may have burnt blocks away here; a block a player removed changes the plan. */
    static boolean lit(LevelChunk chunk) {
        return Fires.touched(chunk) && !broken(chunk);
    }

    private boolean current(LevelChunkSection[] now, @Nullable RuinPlan flash, boolean lit) {
        int k = 0;
        while (k < cells.length) {
            int i = section(cells[k]);
            if (i >= now.length) return false;
            LevelChunkSection s = now[i];
            long h = 0;
            for (; k < cells.length && section(cells[k]) == i; k++) {
                int c = cells[k];
                BlockState live = s.getBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15);
                if (flash != null) live = flash.beforeFlash(c & KEY_MASK, live);
                h = mix(h, lit ? unburnt(live, olds.get(k)) : live);
            }
            if (h != oldHashes[i]) return false;
        }
        return true;
    }

    /** For {@link NukeDiag}: changed plan positions since the snapshot, “old→live” counts (null when current). */
    @Nullable
    String staleCells(LevelChunk chunk, Detonation d) {
        RuinPlan flash = flashOf(chunk);
        boolean lit = lit(chunk);
        LevelChunkSection[] now = chunk.getSections();
        java.util.Map<String, Integer> diff = new java.util.TreeMap<>();
        for (int k = 0; k < cells.length; k++) {
            int c = cells[k], i = section(c);
            if (i >= now.length) return "section out of range";
            BlockState live = now[i].getBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15);
            if (flash != null) live = flash.beforeFlash(c & KEY_MASK, live);
            if (lit) live = unburnt(live, olds.get(k));
            if (normal(live) != normal(olds.get(k))) diff.merge(olds.get(k).getBlock().getDescriptionId() + "→" + live.getBlock().getDescriptionId(), 1, Integer::sum);
        }
        return diff.isEmpty() ? null : diff.toString();
    }

    /**
     * Fire between the flash and the wave still matches the plan: a block fire consumes, now fire or air, burned, an air cell now
     * fire caught. A block burns away in tens of seconds, while a real building does not burn through in the
     * seconds to a minute before the blast wave; the wave overwrites these cells anyway. Without this, the fires the flash
     * lights near a player kept turning ready plans stale and their ruins came up to 2 s after the wave (1 Mt).
     */
    static BlockState unburnt(BlockState live, BlockState old) {
        return unburnt(live, old, Fires::consumes);
    }

    /** The same by another answer to what fire consumes. */
    static BlockState unburnt(BlockState live, BlockState old, java.util.function.Predicate<BlockState> consumes) {
        if (live == old) return live;
        if (fire(live) ? old.isAir() || consumes.test(old) : live.isAir() && consumes.test(old)) return old;
        return live;
    }

    private static boolean broken(LevelChunk chunk) {
        return chunk.getExistingData(ua.zentix.incoming.registry.ModAttachments.PLAYER_BROKE).orElse(false);
    }

    /** A player broke a block: in that chunk a removed flammable block no longer passes for burned out ({@link #unburnt}). */
    public static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) {
        if (!e.isCanceled() && e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            level.getChunkAt(e.getPos()).setData(ua.zentix.incoming.registry.ModAttachments.PLAYER_BROKE, true);
        }
    }

    private static boolean fire(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock;
    }

    /**
     * Ruins in outside-world disk chunk copy for distant Distant Horizons LODs ({@link FarLods}): all plan positions
     * (including world-path, copy has nothing to wake); nothing burns in a copy. Any thread, calling
     * only copy sections. No darkened lamp twins on disk ({@code ChunkSaves}), so old-state hash needs
     * only {@link #saved}: a city saved by day has a power in every daylight detector, and a chunk with one stayed whole
     * in the distance until the world behind the wave loaded it.
     *
     * @return biome cells changed ({@link ScorchedBiomes#write}); −1 if plan positions differ (chunk
     *          edited since plan), copy invalid
     */
    int applyToCopy(LevelChunkSection[] sections, net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomeRegistry,
                        int minSection) {
        int k = 0;
        while (k < cells.length) {
            int i = section(cells[k]);
            if (i >= sections.length) return -1;
            LevelChunkSection s = sections[i];
            long h = 0;
            for (; k < cells.length && section(cells[k]) == i; k++) {
                int c = cells[k];
                h = mixNormal(h, saved(s.getBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15)));
            }
            if (h != oldHashes[i]) return -1;
        }
        for (int c : cells) sections[section(c)].setBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15, states[(c >>> STATE_SHIFT) & STATE_MASK], false);
        return biomes == null ? 0 : ScorchedBiomes.write(biomeRegistry, sections, minSection, biomes);
    }

    /**
     * These ruins in a copy of the live chunk ({@link AheadChunks}); what the flash has already done to it is no difference, as for the chunk itself ({@link #current}). Any thread.
     *
     * @param flash the detonation's flash layer in the chunk ({@link #flashOf}), null: none
     * @param lit   fire has touched the chunk and no player broke a block in it
     * @return false where the copy is not what the plan was made for; the copy is then untouched
     */
    boolean foresee(LevelChunkSection[] copy, @Nullable RuinPlan flash, boolean lit, net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomeRegistry, int minSection) {
        if (!current(copy, flash, lit)) return false;
        for (int c : cells) copy[section(c)].setBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15, states[(c >>> STATE_SHIFT) & STATE_MASK], false);
        if (biomes != null) ScorchedBiomes.write(biomeRegistry, copy, minSection, biomes);
        return true;
    }

    /**
     * For tests: chunk section copies (with biomes) as this plan alone would produce, all positions ({@link #applyToCopy}).
     */
    public LevelChunkSection[] testAppliedCopy(ServerLevel level, LevelChunk chunk) {
        LevelChunkSection[] live = chunk.getSections(), out = new LevelChunkSection[live.length];
        for (int i = 0; i < live.length; i++) out[i] = copyOf(live[i]);
        if (this != EMPTY && applyToCopy(out, level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME), chunk.getMinSection()) < 0) {
            throw new IllegalStateException("plan does not fit chunk " + chunk.getPos());
        }
        return out;
    }

    /**
     * All chunk blocks match plan snapshot (server thread): per section compare raw fingerprint; where
     * different (rebuilt palette, blackout-darkened lamp), compare positions allowing darkened lamps. If true,
     * plan heightmaps/sky sources valid; otherwise rescan plan columns from chunk ({@link #rescanColumns}).
     */
    public boolean sameBlocks(LevelChunk chunk) {
        if (prints == null || normals == null) return false;
        LevelChunkSection[] live = chunk.getSections();
        if (live.length != prints.length) return false;
        for (int i = 0; i < live.length; i++) {
            if (ChunkShot.rawPrint(live[i]) != prints[i] && ChunkShot.normalPrint(live[i]) != normals[i]) return false;
        }
        return true;
    }

    /**
     * Old chunk state before these ruins (world y), null outside plan. For neighbors planning
     * from original world while this chunk's ruins stand.
     */
    @Nullable
    BlockState oldState(int lx, int y, int lz, int minY) {
        int i = (y - minY) >> 4;
        if (i < 0 || i >= oldHashes.length || oldHashes[i] == 0) return null;
        int key = i << SECTION_SHIFT | (y & 15) << 8 | lz << 4 | lx;
        int lo = 0, hi = cells.length - 1;
        while (lo <= hi) {
            int m = (lo + hi) >>> 1, k = cells[m] & (1 << STATE_SHIFT) - 1;
            if (k < key) lo = m + 1;
            else if (k > key) hi = m - 1;
            else return olds.get(m);
        }
        return null;
    }

    /**
     * What an applied plan's neighbors still need: positions and their old states ({@link #oldState}, {@link #anyOld},
     * {@link #oldTops}, {@link #forEachOld}), nothing for replacement, light, fire or fingerprints; null without positions
     * (the chunk then reads as itself). Positions and old states are most of a plan (~0.9 of its bytes in a dense city); a settlement ring keeps one for every applied chunk whose 5×5 square is not settled yet, a band of
     * about three times the ring's circumference ({@link NuclearWorld#KEPT_CAP}).
     */
    @Nullable
    RuinPlan oldBlocks() {
        if (cells.length == 0) return null;
        return new RuinPlan(cells, oldHashes, NO_STATES, olds, NONE, NO_HEIGHTS, null, null, null, null, null, NO_LONGS, null);
    }

    /** The most a column of the chunk loses in height, blocks: how much of a skyline goes with these ruins. */
    public int lowered() {
        return lowered;
    }

    private static int lowered(short[] heights) {
        int most = 0;
        for (int k = 0; k < heights.length; k += 3) if ((heights[k] & 7) == SURFACE) most = Math.max(most, heights[k + 1] - heights[k + 2]);
        return most;
    }

    /** Each old plan-position state. */
    void forEachOld(java.util.function.Consumer<BlockState> each) {
        for (BlockState o : olds.states) each.accept(o);
    }

    /** Whether old states of {@code section} plan positions include one satisfying {@code test}. */
    boolean anyOld(int section, java.util.function.Predicate<BlockState> test) {
        if (section < 0 || section >= oldHashes.length || oldHashes[section] == 0) return false;
        for (int k = 0; k < cells.length; k++) if (section(cells[k]) == section && test.test(olds.get(k))) return true;
        return false;
    }

    /** Column tops from old plan blocks: [0..255] non-air, [256..511] support without leaves (or liquid); MIN absent. */
    int[] oldTops(int minY) {
        int[] t = oldTops;
        if (t != null) return t;
        t = new int[512];
        java.util.Arrays.fill(t, Integer.MIN_VALUE);
        for (int k = 0; k < cells.length; k++) {
            int c = cells[k], column = c & 0xFF, y = minY + (section(c) << 4) + ((c >> 8) & 15);
            BlockState o = olds.get(k);
            if (!o.isAir()) t[column] = Math.max(t[column], y);
            if (Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(o)) t[256 + column] = Math.max(t[256 + column], y);
        }
        return oldTops = t;
    }

    @Nullable
    private int[] oldTops;

    /**
     * Apply ruins (chunk/neighbors fully loaded, caller checks). Stale plan not applied. Where detonation
     * flash layer present ({@link FlashScorch}), overwrite with ruins ({@link #write}). The wave blows out a share of what
     * burns in the chunk ({@link NukeFires#wave}).
     *
     * @param d detonation owning ruins: flash scorch uses its layer. Not {@code ctx.d}: prebuilt ruins
     *           use geometry without ID/time ({@code NuclearWarhead.geometry}), while scorch layer must match
     *           detonation silhouettes and flash time
     * @return false if stale, nothing changed
     */
    public boolean apply(ServerLevel level, LevelChunk chunk, Detonation d, ColumnScar.Budget budget) {
        if (this == EMPTY) {
            RuinContext kept = NuclearWorld.get(level).ruinsIfKept(d.id());
            NukeFires.wave(level, chunk, d);
            if (kept != null) kept.finished(chunk.getPos());
            return true;
        }
        long t = System.nanoTime();
        RuinPlan flash = flashOf(chunk);
        if (!current(chunk, flash)) return false;
        try {
            return applyCurrent(level, chunk, d, budget, t, flash);
        } finally {
            RuinCost.swap(RuinCost.band(d, chunk.getPos()), System.nanoTime() - t);
        }
    }

    private boolean applyCurrent(ServerLevel level, LevelChunk chunk, Detonation d, ColumnScar.Budget budget, long t, @Nullable RuinPlan flash) {
        short[] motion = new short[256];
        for (int column = 0; column < 256; column++) motion[column] = (short) (chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, column & 15, column >> 4) + 1);
        ChunkShot before = ctx == null ? null : ctx.validShot(chunk);
        // biome before blocks: Distant Horizons LOD reads chunk with biome after position writes
        boolean recoloured = biomes != null && ScorchedBiomes.write(level, chunk, biomes);
        Int2IntOpenHashMap standing = null;
        if (cells.length > 0 || outside != null || fluidTicks.length > 0 || flash != null) {
            // blocks outside plan positions checked before writes: afterward chunk different. Flash layer makes chunk differ
            // from pre-flash plan snapshot, so rescan plan columns from chunk
            standing = standing(level, chunk, budget);
            write(level, chunk, t, flash == null && cells.length > 0 && standing == null && sameBlocks(chunk), standing, level.getGameTime(), false);
        } else if (recoloured) {
            DhUpdates.mark(level, chunk.getPos(), level.getGameTime());
        }
        if (recoloured) ScorchedBiomes.send(level, chunk);
        NukeFires.wave(level, chunk, d);
        light(level, chunk, d, budget);
        if (standing != null) unlit(level, chunk, standing);
        if (before != null) before.ruinedBy();
        if (ctx != null) ctx.applied(chunk, this, motion);
        // flash scorch with ruins (layer already applied: replace with surviving scorch); old flash traces
        // on changed blocks removed
        if (ctx != null) ua.zentix.incoming.nuclear.flash.FlashSync.chars(level, chunk, d, flash());
        return true;
    }

    /** How long after the wave a chunk's flash alone goes to the distant terrain where no ruins take it along, ticks: more than the ruins may lag. */
    private static final int FAR_WAITS = 40;

    /**
     * Apply flash layer ({@link RuinPlanner#flash}) at flash, before wave ({@link FlashScorch}; server
     * thread, chunk fully loaded, neighbors too near Sable craft): positions directly into sections like ruins; players
     * get same-tick section packets, Distant Horizons LODs updated, face scorch in {@code d} layer. What the light sets
     * burning burns at once ({@link NukeFires}). Layer recorded in detonation
     * ruins ({@link RuinContext#flashed}) for chunk validation/pre-flash snapshots.
     *
     * @return fires ignited (including wave-blown); −1 stale layer (positions changed since snapshot): nothing
     *          changed
     */
    int applyFlash(ServerLevel level, LevelChunk chunk, Detonation d, ColumnScar.Budget budget) {
        if (this == EMPTY || ctx == null) return 0;
        long t = System.nanoTime();
        if (!current(chunk, (RuinPlan) null)) return -1;
        boolean shotCurrent = ctx.beforeFlash(level, chunk);
        boolean recoloured = biomes != null && ScorchedBiomes.write(level, chunk, biomes);
        Int2IntOpenHashMap standing = standing(level, chunk, budget);
        // the distant terrain gets the chunk once, with its ruins: given with the light's marks too, a city's thousands of chunks were built twice within seconds
        long far = Math.max(level.getGameTime(), FlashScorch.deadline(d, chunk.getPos()) + FAR_WAITS);
        // to who holds the chunk all of it goes in one packet, unless the chunk itself is about to
        List<ServerPlayer> viewers = burntFor(level, chunk);
        boolean one = !viewers.isEmpty();
        if (cells.length > 0) {
            write(level, chunk, t, standing == null && sameBlocks(chunk), standing, far, one);
        } else if (recoloured) {
            DhUpdates.markUnlessMore(level, chunk.getPos(), far);
        }
        if (recoloured && !one) ScorchedBiomes.send(level, chunk);
        ctx.flashed(chunk, this, shotCurrent);
        ua.zentix.incoming.nuclear.flash.FlashSync.chars(level, chunk, d, flash(), !one);
        if (one) {
            S2C.FlashBurnt packet = burnt(chunk, standing, recoloured);
            toldWhole = standing == null && packet.cells().length == cells.length;
            for (ServerPlayer p : viewers) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, packet);
        }
        int lit = light(level, chunk, d, budget);
        if (standing != null) unlit(level, chunk, standing);
        return lit;
    }

    /** All of this layer went to who holds the chunk as it was written: nothing of it waits for the world's next tick. */
    boolean toldWhole;

    /** Who gets the burnt land as one packet: all who have the chunk, where it ticks and does not go to them whole anyway. */
    private static List<ServerPlayer> burntFor(ServerLevel level, LevelChunk chunk) {
        ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(chunk.getPos().toLong());
        return holder == null || holder.getTickingChunk() == null || ChunkDelivery.waiting(level, chunk) ? List.of() : ChunkDelivery.viewers(holder);
    }

    S2C.FlashBurnt burnt(LevelChunk chunk, @Nullable Int2IntOpenHashMap standing, boolean recoloured) {
        return new S2C.FlashBurnt(chunk.getPos().toLong(), burntCells(standing), List.of(states), recoloured ? biomes.levels() : new byte[0], recoloured ? biomes.from() : NONE,
                ua.zentix.incoming.nuclear.flash.FlashSync.of(chunk));
    }

    /**
     * What {@link #applyFlash} will tell the players who hold the chunk, while the missile flies; null: nothing, or the chunk is not what the layer was planned for. Fires are foreseen as if there were
     * room for all of them ({@code nukeMaxFires}). Server thread.
     */
    @Nullable
    S2C.FlashBurnt foreseen(ServerLevel level, LevelChunk chunk, Detonation d) {
        if (this == EMPTY || ctx == null || !current(chunk, (RuinPlan) null)) return null;
        LevelChunkSection[] sections = chunk.getSections();
        boolean recolours = biomes != null && ScorchedBiomes.colours(level.registryAccess().registryOrThrow(Registries.BIOME), i -> sections[i].getBiomes(), sections.length, chunk.getMinSection(), biomes) != null;
        S2C.FlashBurnt now = burnt(chunk, standing(level, chunk, new ColumnScar.Budget(true)), recolours);
        FlashMarks marks = now.marks().pruned(chunk);
        if (flash().length > 0) marks = marks.withChars(d.id(), d.gameTime(), flash());
        if (now.cells().length == 0 && !recolours && marks.isEmpty()) return null;
        return new S2C.FlashBurnt(now.chunk(), now.cells(), now.states(), now.levels(), now.from(), marks);
    }

    /** What {@link #write} puts into the sections by itself; the rest goes through the world, and the world tells of it. */
    private int[] burntCells(@Nullable Int2IntOpenHashMap standing) {
        int[] out = new int[cells.length];
        int n = 0;
        for (int k = 0; k < cells.length; k++) if ((cells[k] & SLOW) == 0 && (standing == null || !standing.containsKey(k))) out[n++] = cells[k] & ~LIGHT;
        return java.util.Arrays.copyOf(out, n);
    }

    /** The state index and the section of a cell as {@link S2C.FlashBurnt} has it; its lower twelve bits are its place there. */
    public static int state(int cell) {
        return cell >>> STATE_SHIFT & STATE_MASK;
    }

    public static int sectionOf(int cell) {
        return section(cell);
    }

    /**
     * Plants the light sets burning now, or that burn since the flash: the plan holds them burnt, and the write leaves them to the
     * fire. Where nothing will be lit (the rule, the cap on fires, a strike long past, a copy for distant terrain) they are written
     * burnt like all the others. Index of the plant's position in {@link #cells} to the key of the place that burns: the top of a
     * tall plant goes with its foot. Null: none.
     */
    @Nullable
    private Int2IntOpenHashMap standing(ServerLevel level, LevelChunk chunk, ColumnScar.Budget budget) {
        if (fires.length == 0 || cells.length == 0 || !budget.ignites || !IncomingConfig.SERVER.nukeFires.get()) return null;
        Int2IntOpenHashMap at = new Int2IntOpenHashMap();
        int most = IncomingConfig.SERVER.nukeMaxFires.get(), count = budget.fires;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int c : fires) {
            if (count >= most) break;
            int foot = c & KEY_MASK;
            if (!Fires.burns(level, at(m, c, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ(), chunk.getMinBuildHeight())) && (c & BLOWN) == 0) count++;
            for (int key = foot, k; (k = find(key)) >= 0 && burntPlant(k); key = above(key)) at.put(k, foot);
        }
        return at.isEmpty() ? null : at;
    }

    /** A plant the plan holds burnt: nothing but its remains is written in its place. */
    private boolean burntPlant(int k) {
        BlockState to = states[(cells[k] >>> STATE_SHIFT) & STATE_MASK];
        return (cells[k] & SLOW) == 0 && (to.isAir() || to.is(Blocks.DEAD_BUSH)) && Blast.SERVER.get(olds.get(k)).is(Blast.Props.PLANT);
    }

    /** Key of the position above ({@link #KEY_MASK}). */
    private static int above(int key) {
        return (key >> 8 & 15) < 15 ? key + (1 << 8) : key - (15 << 8) + (1 << SECTION_SHIFT);
    }

    /** Those of the {@link #standing} plants that did not catch after all (a claim, rain-soaked, not fuel): burnt like the others. */
    private void unlit(ServerLevel level, LevelChunk chunk, Int2IntOpenHashMap standing) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), minY = chunk.getMinBuildHeight();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (var e : standing.int2IntEntrySet()) {
            if (Fires.burns(level, at(m, e.getIntValue(), x0, z0, minY))) continue;
            int c = cells[e.getIntKey()];
            level.setBlock(at(m, c, x0, z0, minY).immutable(), states[(c >>> STATE_SHIFT) & STATE_MASK], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** What the light sets burning, on the blocks as they are written now; what the wave leaves of it counts for the detonation. */
    private int light(ServerLevel level, LevelChunk chunk, Detonation d, ColumnScar.Budget budget) {
        // a chunk that gets its flash or its ruins after all fires were put out stays dark: its fire would have gone with the others
        if (fires.length == 0 || !budget.ignites || !IncomingConfig.SERVER.nukeFires.get() || Fires.outSince(level, d.gameTime())) return 0;
        int most = IncomingConfig.SERVER.nukeMaxFires.get(), lit = 0;
        ua.zentix.base.api.Cause cause = NukeFires.cause(level, d);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int c : fires) {
            if (budget.fires >= most) break;
            BlockPos p = at(m, c, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ(), chunk.getMinBuildHeight()).immutable();
            if (Fires.burns(level, p)) continue;
            Fires.light(level, p, cause);
            if (!Fires.burns(level, p)) continue;
            lit++;
            if ((c & BLOWN) == 0) budget.lit();
        }
        return lit;
    }

    /** Changes worked out from the chunk as it stands, to be written in the same moment ({@link #put}): the crater's ({@link CraterJob}). {@code at}: {@link BlockPos#asLong}, each place once. */
    static RuinPlan of(LevelChunk chunk, LongArrayList at, List<BlockState> was, List<BlockState> with) {
        int n = at.size(), minY = chunk.getMinBuildHeight();
        int[] cells = new int[n];
        List<BlockState> states = new java.util.ArrayList<>();
        LongArrayList lightAt = new LongArrayList(n);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int k = 0; k < n; k++) {
            m.set(at.getLong(k));
            BlockState old = was.get(k), now = with.get(k);
            int idx = states.indexOf(now), y = m.getY() - minY;
            if (idx < 0) {
                idx = states.size();
                states.add(now);
            }
            boolean slow = throughWorld(old, now);
            if (!slow && LightEngine.hasDifferentLightProperties(chunk, m, old, now)) lightAt.add(at.getLong(k));
            cells[k] = idx << STATE_SHIFT | y >> 4 << SECTION_SHIFT | (y & 15) << 8 | (m.getZ() & 15) << 4 | m.getX() & 15 | (slow ? SLOW : 0);
        }
        return new RuinPlan(cells, NO_LONGS, states.toArray(NO_STATES), was.toArray(NO_STATES), NONE, NONE, lightAt.toLongArray(), null, null, null, null, null, NO_LONGS, null);
    }

    /** A block entity or a place of interest: such a change goes through the world. */
    static boolean throughWorld(BlockState old, BlockState now) {
        return Blast.SERVER.get(old).is(Blast.Props.SLOW) || Blast.SERVER.get(now).is(Blast.Props.SLOW);
    }

    /** Write it now. Server thread; the chunk's neighbours are loaded. */
    void put(ServerLevel level, LevelChunk chunk) {
        write(level, chunk, System.nanoTime(), false, null, level.getGameTime(), false);
    }

    /**
     * @param untouched chunk blocks same as plan snapshot ({@link #sameBlocks}) and all of the plan is written
     * @param standing  positions left as they are ({@link #standing})
     * @param far       tick from which the distant terrain gets the chunk
     */
    private void write(ServerLevel level, LevelChunk chunk, long t, boolean untouched, @Nullable Int2IntOpenHashMap standing, long far, boolean told) {
        PHASES[0] += System.nanoTime() - t;
        t = System.nanoTime();
        // One write in phases, each loop its own small method (Write), so a deoptimisation on a branch first taken at the
        // front (a city chunk after field chunks) costs C2 a small recompile: a single write method compiles to 100-135 kB
        // and recompiles on each such branch (1 Mt over a city at 3 km: six recompiles, 3.85 CPU-s in the 4 s of the
        // front, on cores the client's render thread waits for). RuinWriteShapeTest holds the phase sizes.
        Write w = new Write(level, chunk, standing, told);
        w.cells();
        if (w.was != null) w.sable();
        w.sectionStatus();
        PHASES[1] += System.nanoTime() - t;
        t = System.nanoTime();
        // heightmaps/sky sources from plan; chunk edited since plan outside plan positions (block inside house), or
        // column “before” value differs, so rescan all plan columns from chunk
        if (!untouched || !setHeights(chunk)) rescanColumns(chunk);
        PHASES[2] += System.nanoTime() - t;
        t = System.nanoTime();
        w.deltas();
        w.light();
        if (fluidTicks.length > 0) w.fluids();
        PHASES[3] += System.nanoTime() - t;
        t = System.nanoTime();
        chunk.setUnsaved(true);
        w.slowCells();
        // viewed but non-ticking chunk (view edge): send full chunk via vanilla
        if (w.watched && !w.ticking && !w.whole) {
            for (ServerPlayer p : w.players) p.connection.chunkSender.markChunkPendingToSend(chunk);
        }
        // after the block entities: the whole chunk carries them too
        if (w.whole) ChunkDelivery.wholeAfterLight(level, chunk, w.changed, w.anyLight || w.anySlow);
        // Distant Horizons LOD: ruins with wave, not next chunk save
        long dh = System.nanoTime();
        if (far > level.getGameTime()) DhUpdates.markUnlessMore(level, w.pos, far);
        else DhUpdates.markFallen(level, w.pos, far, lowered());
        long took = System.nanoTime() - t;
        dh = System.nanoTime() - dh;
        PHASES[4] += took;
        if (took > slowestWorldNanos) w.slowest(took, dh);
    }

    /** One {@link #write} in its phases; fields carry what a later phase reads. Server thread. */
    private final class Write {
        final ServerLevel level;
        final LevelChunk chunk;
        final ChunkPos pos;
        final int x0, z0, minY;
        final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // plan positions directly in sections like setBlock (also changes section in place while light thread reads
        // chunk), without per-block overhead; block entities/POIs through world afterward (onRemove:
        // contents, chest halves, Create belts)
        final LevelChunkSection[] now;
        // changed sections and previous emptiness (bit per section, can exceed 64 sections)
        final long[] touched, wasEmpty;
        // Sable sees state immediately before write (over layer, not plan's pre-flash world)
        @Nullable
        final BlockState[] was;
        @Nullable
        final Int2IntOpenHashMap standing;
        ChunkHolder holder;
        List<ServerPlayer> players = List.of();
        boolean watched, ticking, whole, sections;
        int changed;
        /** Some blocks change light; some went through the world, which finds theirs itself. */
        boolean anyLight, anySlow;
        BlockState slowBlock;
        long slowBlockNanos;

        /** The caller tells the players of it. */
        final boolean told;

        Write(ServerLevel level, LevelChunk chunk, @Nullable Int2IntOpenHashMap standing, boolean told) {
            this.told = told;
            this.standing = standing;
            this.level = level;
            this.chunk = chunk;
            pos = chunk.getPos();
            x0 = pos.getMinBlockX();
            z0 = pos.getMinBlockZ();
            minY = chunk.getMinBuildHeight();
            now = chunk.getSections();
            touched = new long[(now.length + 63) >> 6];
            wasEmpty = new long[touched.length];
            was = SableTerrain.present() && SableTerrain.watched(level, chunk) ? new BlockState[cells.length] : null;
        }

        /** Plan positions into sections. */
        void cells() {
            for (int k = 0; k < cells.length; k++) {
                int c = cells[k];
                if ((c & SLOW) != 0 || standing != null && standing.containsKey(k)) continue;
                int i = section(c);
                LevelChunkSection s = now[i];
                BlockState state = states[(c >>> STATE_SHIFT) & STATE_MASK];
                BlockState live = s.getBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15);
                touch(touched, wasEmpty, now, i);
                s.setBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15, state, false);
                if (was != null) was[k] = live;
            }
        }

        /** Sable keeps world-block copies near craft, observes only LevelChunk.setBlockState: notify near craft. */
        void sable() {
            for (int k = 0; k < cells.length; k++) {
                if (was[k] == null) continue;
                int c = cells[k];
                at(m, c, x0, z0, minY);
                SableTerrain.changed(level, chunk, m.getX(), m.getY(), m.getZ(), was[k], states[(c >>> STATE_SHIFT) & STATE_MASK]);
            }
        }

        /** Sections that became empty or stopped being empty tell the light engine. */
        void sectionStatus() {
            LevelLightEngine light = level.getChunkSource().getLightEngine();
            for (int i = 0; i < now.length; i++) {
                if (!bit(touched, i)) continue;
                boolean empty = now[i].hasOnlyAir();
                if (bit(wasEmpty, i) != empty) light.updateSectionStatus(SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i)), empty);
            }
        }

        /** Small changes go as section packets unless a pending whole delivery will carry this write too. */
        void deltas() {
            holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos.toLong());
            players = holder == null ? List.of() : ChunkDelivery.viewers(holder);
            watched = !players.isEmpty();
            ticking = watched && holder.getTickingChunk() != null;
            if (ticking) {
                for (int c : cells) if ((c & SLOW) == 0) changed++;
            }
            if (told) return;
            whole = (ticking && ChunkDelivery.whole(changed)) || ChunkDelivery.waiting(level, chunk);
            sections = ticking && !whole;
            if (!sections) return;
            ChunkDelivery.deltas(changed);
            for (int c : cells) if ((c & SLOW) == 0) holder.blockChanged(at(m, c, x0, z0, minY));
        }

        /** Light checks in one engine task. */
        void light() {
            ua.zentix.incoming.work.BlockLighting.changed(level, chunk);
            // the light of what goes through the world is checked there
            LongArrayList at = new LongArrayList();
            for (int c : cells) if ((c & (LIGHT | SLOW)) == LIGHT) at.add(at(m, c, x0, z0, minY).asLong());
            anyLight = !at.isEmpty();
            checkLight(level.getChunkSource().getLightEngine(), pos, at.toLongArray());
        }

        /**
         * Fluid beside breach (neighbors too) gets tick like neighbor setBlock, staggered by position hash, at most
         * FLUID_TICKS per second: replacement wakes no neighbors, unticked water would stand as wall.
         */
        void fluids() {
            for (int k = 0; k < fluidTicks.length; k++) {
                m.set(fluidTicks[k]);
                // neighbor unloaded (ready plan needs no neighbors): no tick; chunk load does not schedule one, so water
                // stands until nearby block update
                if (!Terrain.ready(level, m)) continue;
                BlockState st = level.getBlockState(m);
                if (st.getFluidState().isEmpty()) continue;
                level.scheduleTick(m.immutable(), st.getFluidState().getType(), fluidDelay(k, m.getX(), m.getY(), m.getZ()));
            }
        }

        /**
         * World-path positions (block entities, POIs) and landed containers' contents. Logs the chunk's longest block:
         * onRemove may be costly (entire Create shaft network traversed, belt removes whole chain).
         */
        void slowCells() {
            for (int c : cells) if ((c & SLOW) != 0) {
                anySlow = true;
                break;
            }
            if (!anySlow && moves.length == 0) return;
            int readyBefore = anySlow ? readyMask(level, pos) : 0;
            int radiusBefore = anySlow && slowBlockLines < SLOW_BLOCK_LINES ? neighbourRadius(level, chunk) : 0;
            // landed containers: contents (or unopened loot table) read before the source is cleared, written into the
            // landed block entity after it is placed
            net.minecraft.nbt.CompoundTag[] carried = moves.length == 0 ? null : new net.minecraft.nbt.CompoundTag[moves.length / 2];
            for (int k = 0; carried != null && k < carried.length; k++) {
                net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(m.set(moves[2 * k]));
                if (be instanceof net.minecraft.world.Container) carried[k] = be.saveWithoutMetadata(level.registryAccess());
            }
            BlockPos slowAt = null;
            for (int c : cells) {
                if ((c & SLOW) == 0) continue;
                at(m, c, x0, z0, minY);
                BlockState old = chunk.getBlockState(m);
                long b = System.nanoTime();
                ColumnScar.replace(level, m, old, states[(c >>> STATE_SHIFT) & STATE_MASK]);
                b = System.nanoTime() - b;
                if (b > slowBlockNanos) {
                    slowBlockNanos = b;
                    slowBlock = old;
                    slowAt = m.immutable();
                }
            }
            if (slowBlockNanos > SLOW_BLOCK_NANOS) logSlowBlock(level, chunk, slowAt, slowBlock, slowBlockNanos, readyBefore, radiusBefore);
            for (int k = 0; carried != null && k < carried.length; k++) {
                if (carried[k] == null) continue;
                net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(m.set(moves[2 * k + 1]));
                if (be instanceof net.minecraft.world.Container) {
                    be.loadWithComponents(carried[k], level.registryAccess());
                    changed(level, be);
                }
            }
        }

        /** The slowest world write so far: this one. */
        void slowest(long took, long dh) {
            slowestWorldNanos = took;
            slowestWorldChunk = pos.toLong();
            int slow = 0;
            for (int c : cells) if ((c & SLOW) != 0) slow++;
            slowestWorldCells = slow;
            slowestWorldBlock = slowBlock;
            slowestWorldBlockNanos = slowBlockNanos;
            slowestWorldDhNanos = dh;
        }
    }

    /** A world-path block replacement this long (a tick share) logs where and which neighbour chunks it loaded. */
    private static final long SLOW_BLOCK_NANOS = 20_000_000L;
    /** Slow-block lines logged per game process (first ones: the pattern, not every chunk). */
    private static final int SLOW_BLOCK_LINES = 20;
    private static int slowBlockLines;

    /** Bit {@code (dx + 1) * 3 + (dz + 1)} set for each ready chunk of the 3×3 square around {@code pos}. */
    private static int readyMask(ServerLevel level, ChunkPos pos) {
        int mask = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) if (Terrain.ready(level, pos.x + dx, pos.z + dz)) mask |= 1 << ((dx + 1) * 3 + dz + 1);
        }
        return mask;
    }

    /**
     * Slow world-path replacement: position in the chunk, plan neighbour radius, and chunks of the 3×3 square that became
     * ready during it. Neighbours the queue awaited ({@link #neighbourRadius}) are ready before; a chunk turning ready
     * here was loaded synchronously inside the call (rerun 07.11.2026: Sable reading a shulker box in a neighbour chunk
     * cost up to 170 ms per block).
     */
    private void logSlowBlock(ServerLevel level, LevelChunk chunk, @Nullable BlockPos at, @Nullable BlockState state, long nanos, int before, int radius) {
        if (slowBlockLines >= SLOW_BLOCK_LINES || at == null) return;
        slowBlockLines++;
        ChunkPos pos = chunk.getPos();
        int loaded = readyMask(level, pos) & ~before;
        StringBuilder chunks = new StringBuilder();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((loaded & 1 << ((dx + 1) * 3 + dz + 1)) == 0) continue;
                chunks.append(chunks.isEmpty() ? "" : ", ").append('[').append(pos.x + dx).append(", ").append(pos.z + dz).append(']');
            }
        }
        Incoming.LOG.warn("Slow ruin block {} at {} {} {} (in chunk {} {}) in chunk {}: {} ms; plan neighbour radius {}, own chunk ready {}; "
                        + "chunks loaded during the swap: {}", state, at.getX(), at.getY(), at.getZ(), at.getX() & 15, at.getZ() & 15, pos,
                String.format(java.util.Locale.ROOT, "%.1f", nanos / 1e6), radius,
                level.getChunkSource().getChunkNow(pos.x, pos.z) == chunk, chunks.isEmpty() ? "none" : chunks);
    }

    /** Section {@code i} changes: mark it and pre-write emptiness. */
    private static void touch(long[] touched, long[] wasEmpty, LevelChunkSection[] now, int i) {
        if (bit(touched, i)) return;
        set(touched, i);
        if (now[i].hasOnlyAir()) set(wasEmpty, i);
    }

    /**
     * Chunk light checks in one light-engine task (like {@code LevelLightEngine.checkBlock} on its thread), not
     * one mailbox task per position: hundreds per chunk, thousands of chunks within seconds. Non-vanilla light engine
     * (another mod) uses individual {@code checkBlock} calls.
     */
    private static void checkLight(LevelLightEngine light, ChunkPos pos, long[] at) {
        if (at.length == 0) return;
        // block engine always present; absent means another mod computes light (Starlight, ScalableLux): task would be empty
        if (light instanceof ThreadedLevelLightEngine threaded && light.blockEngine != null && vanilla(light.blockEngine, BlockLightEngine.class)
                && vanilla(light.skyEngine, SkyLightEngine.class)) {
            var block = light.blockEngine;
            var sky = light.skyEngine;
            threaded.addTask(pos.x, pos.z, ThreadedLevelLightEngine.TaskType.PRE_UPDATE, () -> {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (long a : at) {
                    p.set(a);
                    block.checkBlock(p);
                    if (sky != null) sky.checkBlock(p);
                }
            });
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long a : at) light.checkBlock(p.set(a));
    }

    /**
     * Column heightmaps/sky sources from plan. Live pre-ruin value differs (column edited since plan):
     * false, nothing changed; caller rescans plan columns from chunk.
     */
    private boolean setHeights(LevelChunk chunk) {
        ChunkSkyLightSources sky = chunk.getSkyLightSources();
        for (int k = 0; k < heights.length; k += 3) {
            int key = heights[k], column = key >> 3, type = key & 7;
            int was = type == SKY ? sky.get(column) : chunk.getOrCreateHeightmapUnprimed(HEIGHTMAP_TYPES[type]).getFirstAvailable(column & 15, column >> 4);
            if (was != heights[k + 1]) return false;
        }
        for (int k = 0; k < heights.length; k += 3) {
            int key = heights[k], column = key >> 3, type = key & 7;
            if (type == SKY) sky.set(column, heights[k + 2]);
            else chunk.getOrCreateHeightmapUnprimed(HEIGHTMAP_TYPES[type]).setHeight(column & 15, column >> 4, heights[k + 2]);
        }
        return true;
    }

    /**
     * Heightmaps/lower sky sources of all plan-position columns from chunk after writes, like
     * {@code Heightmap.primeHeightmaps} and {@code ChunkSkyLightSources.fillFrom}, one pass per column for all
     * maps/sky, only downward from highest plan position: replacement changed nothing above, live world value
     * there valid. Chunk edited since plan (roof above gutted house broken, lowering height to a floor
     * removed by plan), so plan values may be stale. Columns without plan positions untouched, world
     * maintained them; world-path block entities/POIs changed afterward.
     */
    private void rescanColumns(LevelChunk chunk) {
        int minY = chunk.getMinBuildHeight();
        int[] top = new int[256];
        java.util.Arrays.fill(top, Integer.MIN_VALUE);
        for (int c : cells) {
            if ((c & SLOW) != 0) continue;
            int y = minY + (section(c) << 4) + ((c >> 8) & 15);
            if (y > top[c & 0xFF]) top[c & 0xFF] = y;
        }
        ChunkSkyLightSources sky = chunk.getSkyLightSources();
        Heightmap[] maps = new Heightmap[HEIGHTMAP_TYPES.length];
        for (int i = 0; i < maps.length; i++) maps[i] = chunk.getOrCreateHeightmapUnprimed(HEIGHTMAP_TYPES[i]);
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos upper = new BlockPos.MutableBlockPos(), lower = new BlockPos.MutableBlockPos();
        for (int column = 0; column < 256; column++) {
            int t = top[column];
            if (t == Integer.MIN_VALUE) continue;
            int lx = column & 15, lz = column >> 4, x = x0 + lx, z = z0 + lz;
            // search values at/below highest plan position (above belongs to unchanged block over plan)
            int open = 0;
            for (int i = 0; i < maps.length; i++) if (maps[i].getFirstAvailable(lx, lz) <= t + 1) open |= 1 << i;
            boolean skyOpen = sky.get(column) <= t + 1;
            BlockState above = chunk.getBlockState(upper.set(x, t + 1, z));
            for (int y = t; y >= minY - 1 && (open != 0 || skyOpen); y--) {
                BlockState below = chunk.getBlockState(lower.set(x, y, z));
                for (int i = 0; open != 0 && i < maps.length; i++) {
                    if ((open & 1 << i) != 0 && y >= minY && HEIGHTMAP_TYPES[i].isOpaque().test(below)) {
                        maps[i].setHeight(lx, lz, y + 1);
                        open &= ~(1 << i);
                    }
                }
                if (skyOpen) {
                    upper.set(x, y + 1, z);
                    if (below.getLightBlock(chunk, lower) != 0 || Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(chunk, upper, above, Direction.DOWN),
                            LightEngine.getOcclusionShape(chunk, lower, below, Direction.UP))) {
                        sky.set(column, y + 1);
                        skyOpen = false;
                    }
                }
                above = below;
            }
            for (int i = 0; i < maps.length; i++) if ((open & 1 << i) != 0) maps[i].setHeight(lx, lz, minY);
            if (skyOpen) sky.set(column, minY - 1);
        }
    }

    private static boolean vanilla(@Nullable Object engine, Class<?> type) {
        return engine == null || engine.getClass() == type;
    }

    /** Trunks toppled into neighboring chunks: count. */
    public int outsideCount() {
        return outside == null ? 0 : outside.size();
    }

    public long outsidePos(int k) {
        return outside.getLong(k);
    }

    public BlockState outsideState(int k) {
        return outsideState.get(k);
    }

    /** Toppled-trunk log on neighboring chunk surface (after its ruins), unless structure there. */
    public static void placeLog(ServerLevel level, long at, BlockState log) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos().set(at);
        if (!Terrain.ready(level, m) || !NuclearTickets.aroundLoaded(level, m)) return;
        m.setY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.getX(), m.getZ()));
        BlockState was = level.getBlockState(m);
        if (was.canBeReplaced()) ColumnScar.replace(level, m, was, log);
    }

    private static final ThreadLocal<FriendlyByteBuf> COPY_BUFFER = ThreadLocal.withInitial(() -> new FriendlyByteBuf(Unpooled.buffer(16384)));

    /**
     * Independent section copy. Not {@code PalettedContainer.copy()}: palette retains old container's resize
     * handler (single-color palette even same object), so a new copy state rebuilds old world-section
     * data while writing foreign ID into copy (“The value 1 is not in the specified inclusive range of 0 to 0”).
     * Buffer write/read rebuilds palette with own handler.
     */
    static LevelChunkSection copyOf(LevelChunkSection section) {
        return new LevelChunkSection(copyStates(section.getStates()), section.getBiomes());
    }

    /** The same with biomes of its own: for a copy that is written or packed off the server thread, while the world's own is sent or saved. */
    static LevelChunkSection copyWhole(LevelChunkSection section, net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> registry) {
        FriendlyByteBuf buf = COPY_BUFFER.get();
        buf.clear();
        section.getBiomes().write(buf);
        var biomes = new PalettedContainer<>(registry.asHolderIdMap(), section.getNoiseBiome(0, 0, 0), PalettedContainer.Strategy.SECTION_BIOMES);
        biomes.read(buf);
        return new LevelChunkSection(copyStates(section.getStates()), biomes);
    }

    /** Independent editable section-block copy ({@link #copyOf}): the palette of vanilla's own grows the container it was copied from. */
    public static PalettedContainer<BlockState> copyStates(PalettedContainer<BlockState> source) {
        FriendlyByteBuf buf = COPY_BUFFER.get();
        buf.clear();
        source.write(buf);
        PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
                PalettedContainer.Strategy.SECTION_STATES);
        states.read(buf);
        return states;
    }

    private static boolean bit(long[] bits, int i) {
        return (bits[i >> 6] & 1L << (i & 63)) != 0;
    }

    private static void set(long[] bits, int i) {
        bits[i >> 6] |= 1L << (i & 63);
    }

    private static BlockPos.MutableBlockPos at(BlockPos.MutableBlockPos m, int c, int x0, int z0, int minY) {
        return m.set(x0 + (c & 15), minY + (section(c) << 4) + ((c >> 8) & 15), z0 + ((c >> 4) & 15));
    }

    /**
     * {@link net.minecraft.world.level.block.entity.BlockEntity#setChanged} without loading a neighbour chunk: its
     * comparator update ({@code Level.updateNeighbourForOutputSignal}) reads blocks up to two away (and a comparator it
     * notifies up to two beyond that), the second step
     * (through a redstone conductor) without vanilla's hasChunk guard, and that guard admits a requested chunk still
     * loading; a ready plan's neighbours need not be loaded. A dispenser on a chunk edge loaded one synchronously, the
     * tick stalled 3.7 s (300 kt over Zearth, 08.11). With a neighbour not loaded the comparators there, if any, update
     * on their own next block update; the chunk is marked unsaved either way.
     */
    public static void changed(ServerLevel level, net.minecraft.world.level.block.entity.BlockEntity be) {
        BlockPos p = be.getBlockPos();
        level.blockEntityChanged(p);
        BlockState state = be.getBlockState();
        if (state.isAir()) return;
        // vanilla reads two blocks away, the comparator it notifies two more (its input and side through a block)
        for (int dx = -4; dx <= 4; dx += 8) {
            for (int dz = -4; dz <= 4; dz += 8) {
                if (level.getChunkSource().getChunkNow((p.getX() + dx) >> 4, (p.getZ() + dz) >> 4) == null) return;
            }
        }
        level.updateNeighbourForOutputSignal(p, state.getBlock());
    }

}
