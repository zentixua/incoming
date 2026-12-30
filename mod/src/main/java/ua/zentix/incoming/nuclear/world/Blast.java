package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.model.ForestBlowdown;
import ua.zentix.incoming.nuclear.model.Fragility;
import ua.zentix.incoming.nuclear.model.WaveLoad;
import ua.zentix.incoming.registry.ModTags;

import java.util.ArrayList;
import java.util.List;

/**
 * What shock wave breaks in one chunk, first of two ruin physics processes (second {@link Collapse}):
 * <b>pressure differences break thin elements</b>. Uses only original chunk-window blocks ({@link RuinWindow}), nothing else,
 * so chunk fracture is identical whoever computes it and whenever (cache {@link RuinContext}).
 * <ul>
 * <li>Pressure reaches only faces beside sky-connected air: above column tops and no deeper than
 * {@link #SKY_DEPTH} blocks through openings; beyond breaches (rounds 2 and 3), all window air connected to them:
 * wave flows through floors to core. Bunkers, sealed caves and basements untouched.</li>
 * <li>What breaks is decided by the strength law of the destruction library ({@link Break}), the same for every strike:
 * thickness, weight, span and what holds the plate, from the shared facts of the block. The nuke brings only its load
 * ({@link WaveLoad}): the reflected blow, then the overpressure on closed rooms or the wind on what stands free. The wall
 * angle is horizontal (near the ground the wave travels as a Mach stem), the roof angle vertical. A broken plate goes
 * through its whole thickness; thicker than {@link #THICK} blocks is a mass.</li>
 * <li>Logs are timber like planks (pillars, stilts, log walls); a tree trunk (log column with leaves at its top, up to
 * {@link #MAX_TRUNK}) falls only whole, by the forest blowdown curve of its yield and kind ({@link ForestBlowdown}).</li>
 * <li>Toppling: tall narrow elements (slenderness {@code H/t ≥ 4}, {@code t} ≤ {@link #MAX_TOPPLE} away from
 * blast, sky behind) fail through full cross-section when the wind bends them off at the foot. {@code H} is height above position
 * while air remains behind: floor behind wall pier ends lever arm at that story. Two-brick walls and tower cores fall,
 * while thicker mountains, cliffs and mesas stand.</li>
 * <li>Two rounds: second sees first-round breaches (and air behind; only columns at most
 * {@link #MAX_TOPPLE} wide across topple there). Third uses all neighbors' breaches ({@link #remnants}). Trees topple
 * as whole trunks before per-block wave processing.</li>
 * <li>Indestructible blocks (strength &lt; 0 or ≥ 50: bedrock, obsidian, barrier, light) neither break nor fall,
 * and what nobody can dig supports like ground ({@link Props#anchored}).</li>
 * </ul>
 * Reach: each block decision reads at most 16 blocks away, neighboring-chunk width in window.
 */
record Blast(RuinWindow.Stamp stamp, int[] removed, List<long[]> trees, List<BlockState> treeLogs) {
    /** Steps to the six neighbours, in the order of {@link Direction}: down, up, then along z, along x. */
    static final int[] DX = {0, 0, 0, 0, -1, 1}, DY = {-1, 1, 0, 0, 0, 0}, DZ = {0, 0, -1, 1, 0, 0};
    /** Pressure penetration depth through opening, blocks. */
    static final int SKY_DEPTH = 4;
    /**
     * Columns around chunk solved in first round: chunk's second round reads breaches 5 blocks around and air
     * opened by them another {@link #SKY_DEPTH}, making result identical to any neighbor's calculation.
     */
    private static final int ROUND_ONE = 9;
    /**
     * Columns around the asked block the strength law sees: {@link #ROUND_ONE} plus this is the window's margin, so a block
     * breaks alike whoever plans its chunk. A plate reaching farther counts as held there: no span along the ground is
     * taken longer than 15 blocks.
     */
    private static final int SEEN = 7;
    /** Toppling slenderness threshold and maximum thickness. */
    private static final int SLENDER = 4, MAX_TOPPLE = 6;
    /** Lever arm taken at most, blocks. */
    private static final int TALLEST = 64;
    /** The wave is one over a cell of this many blocks, as a power of two. */
    private static final int GRAIN = 2;
    /** Blocks deep the strength law takes for a plate; thicker is a mass, which the wave does not bend. */
    static final int THICK = 4;

    /** Behind a plate: mass or ground, a closed room, or air the wave has reached too. */
    private enum Behind { MASS, ROOM, WAVE }

    /** Tallest tree trunk recognised (log column with leaves at its top): vanilla mega jungle and spruce trunks reach ~30. */
    static final int MAX_TRUNK = 40;
    /**
     * Maximum ground toppling thickness: natural pillars/mesas thicker than 4 stand (4×4 calcite or
     * terracotta tower core still falls).
     */
    private static final int GROUND_TOPPLE = 4;
    private static final int SIDE = RuinWindow.SIDE, LO = 16, HI = 32;

    // ---------------------------------------------------------------- state properties

    /**
     * Block behavior in ruin physics. {@code rubble} creates debris on collapse (strength from 1: not grass or
     * glass), {@code wood} creates wooden rubble (axe). {@code flash} is face flash scorch: material
     * ({@link ua.zentix.incoming.nuclear.flash.FlashChar#material}) and block hash above two bits ({@link #flashMaterial},
     * {@link #flashHash}). {@code stuff} is what the block is made of for the shared strength law ({@link Break}).
     */
    record Props(BlockResponse response, boolean air, boolean full, boolean bearing, int span, boolean fluid, boolean waterlogged, boolean leaves,
                 boolean log, boolean fixed, boolean anchored, boolean rubble, boolean wood, int flags, int lightBlock, VoxelShape occludeUp,
                 VoxelShape occludeDown, BlockState normal, int flash, Stuff stuff) {
        /** Opaque to heightmap {@code RuinPlan.HEIGHTMAP_TYPES[i]}: bit {@code 1 << i}. */
        static final int OPAQUE = 1;
        static final int STURDY_UP = 1 << 4, FLAMMABLE = 1 << 5, REPLACEABLE = 1 << 6, SLOW = 1 << 7, SOURCE = 1 << 8,
                SHAPE_LIGHT = 1 << 9, GRASS = 1 << 10, MOSS = 1 << 11, SAND = 1 << 12, DIRT = 1 << 13, SNOW = 1 << 14,
                SOUL_BASE = 1 << 15, FIRE = 1 << 16, NO_FLUID = 1 << 17, PLANT = 1 << 18, SNOW_LAYER = 1 << 19,
                /** Snow for turf beneath ({@code SnowyDirtBlock}: {@code minecraft:snow} tag, layer, block, powder snow). */
                SNOWY_TOP = 1 << 20,
                /** Block entity holds items ({@link net.minecraft.world.Container}): lands in the rubble with its contents. */
                CONTAINER = 1 << 21,
                /** Coniferous trunk ({@link ModTags#NUKE_CONIFERS}): its own blowdown curve ({@link ForestBlowdown}). */
                CONIFER = 1 << 22,
                /** A lamp can have zero live emission while its old disk light still exists. */
                LIGHT_SOURCE = 1 << 23,
                /** The light pulse passes: air, clear glass and panes ({@link #GLAZING}), blocks without collision or light occlusion. */
                TRANSMITS = 1 << 24,
                /** Turf carrying a grass bed ({@link Kindling#turf}): fuel where the biome cures grass. */
                TURF = 1 << 25,
                /** Clear window glass and panes ({@link ModTags#SHATTERS} blocking no light; not tinted): the pulse passes, {@code RuinPlanner.GLASS} of it. */
                GLAZING = 1 << 28,
                /** A falling block passes it ({@link FallingBlock#isFree}: air, fire, liquid, replaceable). */
                FREE = 1 << 29,
                /** Wave-breakable anywhere; a log depends on whether it is a standing tree trunk ({@code Solver#breakable}). */
                BREAKABLE = 1 << 30,
                /** Held by the block beside it, though it bears or is a leaf by its shape ({@link Collapse#attached}). */
                ATTACHED = 1 << 31;
        /** Flash fuel class ({@link Kindling#of}) in two bits from here: 0 none, else {@link #FUELS}[value − 1]. */
        static final int FUEL_SHIFT = 26;
        static final ua.zentix.incoming.nuclear.model.PulseIgnition.Fuel[] FUELS = {ua.zentix.incoming.nuclear.model.PulseIgnition.Fuel.PAPER,
                ua.zentix.incoming.nuclear.model.PulseIgnition.Fuel.GRASS, ua.zentix.incoming.nuclear.model.PulseIgnition.Fuel.FABRIC};

        boolean is(int flag) {
            return (flags & flag) != 0;
        }

        /** Flash fuel class, null if the flash cannot ignite this block ({@link Kindling}). */
        @org.jetbrains.annotations.Nullable
        ua.zentix.incoming.nuclear.model.PulseIgnition.Fuel fuel() {
            int f = flags >>> FUEL_SHIFT & 3;
            return f == 0 ? null : FUELS[f - 1];
        }

        int flashMaterial() {
            return flash & 3;
        }

        int flashHash() {
            return flash >>> 2;
        }

        /** Opaque to heightmap {@code RuinPlan.HEIGHTMAP_TYPES[type]}. */
        boolean opaque(int type) {
            return (flags & OPAQUE << type) != 0;
        }
    }

    /** State properties for ruin solvers: shared table on server thread, published table in background. */
    interface PropsView {
        Props get(BlockState st);
    }

    /** All known properties (server thread only). */
    private static final Reference2ObjectOpenHashMap<BlockState, Props> PROPS = new Reference2ObjectOpenHashMap<>();
    /** Copy of {@link #PROPS} for background threads: immutable, replaced by {@link #publish}. */
    private static volatile Reference2ObjectOpenHashMap<BlockState, Props> published = new Reference2ObjectOpenHashMap<>();
    private static boolean dirty;
    /** Table reset count: snapshot taken before reset republishes its states ({@link ChunkShot#current}). */
    static int generation;

    /** Tags reloaded: thresholds changed (server thread, like all ruin work). */
    static void clearProps() {
        generation++;
        PROPS.clear();
        published = new Reference2ObjectOpenHashMap<>();
        dirty = false;
    }

    /** State properties (server thread). */
    static Props props(BlockState st) {
        Props p = PROPS.get(st);
        if (p == null) {
            PROPS.put(st, p = computeProps(st));
            dirty = true;
        }
        return p;
    }

    /** Snapshot state ({@link ChunkShot}) into table (server thread); background threads receive after {@link #publish}. */
    static void ensure(BlockState st) {
        props(st);
    }

    /** Table for background tasks created after call (server thread): all currently known properties. */
    static PropsView publish() {
        props(AIR);
        props(RuinWindow.MASS);
        props(WATER);
        if (dirty) {
            published = new Reference2ObjectOpenHashMap<>(PROPS);
            dirty = false;
        }
        Reference2ObjectOpenHashMap<BlockState, Props> table = published;
        return st -> {
            Props p = table.get(st);
            if (p == null) throw new IllegalStateException("Ruins: properties of state " + st + " not in the snapshot table");
            return p;
        };
    }

    /** Properties on server thread. */
    static final PropsView SERVER = Blast::props;

    private static final BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
            WATER = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();

    /** Indestructible blocks hold a plate whatever their data say. */
    private static final Stuff FIRM = Stuff.of(Material.FIRM, 1);

    private static Props computeProps(BlockState st) {
        BlockResponse r = BlockResponse.of(st);
        boolean liquid = st.getBlock() instanceof LiquidBlock;
        var shape = st.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        boolean full = !liquid && Block.isShapeFullBlock(shape);
        boolean leaves = st.is(BlockTags.LEAVES), log = st.is(BlockTags.LOGS);
        // support: anything with collision (glass, chains, fences too); leaves attach to trunk rather than rest on support ({@link Collapse})
        boolean bearing = !liquid && !leaves && !shape.isEmpty();
        // span: blocks sideways (or down) a block holds without support beneath
        int span;
        if (st.getBlock() instanceof FallingBlock || r.thresholdPsi() <= 1) span = 0;
        else if (log || r.kind() == BlockResponse.Kind.NONE || r.kind() == BlockResponse.Kind.GROUND || r.thresholdPsi() >= 12) span = 6;
        else span = 4;
        boolean waterlogged = !liquid && st.hasProperty(BlockStateProperties.WATERLOGGED) && st.getValue(BlockStateProperties.WATERLOGGED);
        // no wave breaks it (bedrock, barrier, light, portal frame, obsidian); of these what nobody can dig hangs by itself and holds the rest
        float destroy = st.getBlock().defaultDestroyTime();
        boolean fixed = !st.isAir() && !liquid && (destroy < 0 || destroy >= 50);
        // for background plan completion ({@code RuinPlanner.finish}): light, fire, heightmaps, ground obtained here on server thread
        int flags = 0;
        for (int t = 0; t < RuinPlan.HEIGHTMAP_TYPES.length; t++) if (RuinPlan.HEIGHTMAP_TYPES[t].isOpaque().test(st)) flags |= Props.OPAQUE << t;
        EmptyBlockGetter at = EmptyBlockGetter.INSTANCE;
        if (st.isFaceSturdy(at, BlockPos.ZERO, Direction.UP)) flags |= Props.STURDY_UP;
        if (st.isFlammable(at, BlockPos.ZERO, Direction.UP)) flags |= Props.FLAMMABLE;
        if (st.canBeReplaced()) flags |= Props.REPLACEABLE;
        if (st.hasBlockEntity() || net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(st).isPresent()) flags |= Props.SLOW;
        if (st.getFluidState().isSource()) flags |= Props.SOURCE;
        if (st.getFluidState().isEmpty()) flags |= Props.NO_FLUID;
        if (st.useShapeForLightOcclusion()) flags |= Props.SHAPE_LIGHT;
        if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.PODZOL) || st.is(Blocks.MYCELIUM)) flags |= Props.GRASS;
        if (st.is(Blocks.MOSS_BLOCK)) flags |= Props.MOSS;
        if (st.is(BlockTags.SAND)) flags |= Props.SAND;
        if (st.is(BlockTags.DIRT)) flags |= Props.DIRT;
        if (st.is(Blocks.SNOW_BLOCK)) flags |= Props.SNOW;
        if (st.is(Blocks.SNOW)) flags |= Props.SNOW_LAYER;
        if (st.is(BlockTags.SNOW)) flags |= Props.SNOWY_TOP;
        // flash burns above-ground plants tagged nuke_plants (same tag defines pressure threshold); dead
        // bush is their remnant
        if (!liquid && st.getFluidState().isEmpty() && !st.is(Blocks.DEAD_BUSH) && st.is(ModTags.NUKE_PLANTS)) flags |= Props.PLANT;
        if (st.is(BlockTags.SOUL_FIRE_BASE_BLOCKS)) flags |= Props.SOUL_BASE;
        if (st.is(Blocks.FIRE)) flags |= Props.FIRE;
        if (container(st)) flags |= Props.CONTAINER;
        if (st.is(ModTags.NUKE_CONIFERS)) flags |= Props.CONIFER;
        if (st.getLightEmission(at, BlockPos.ZERO) > 0 || ua.zentix.incoming.grid.GridLights.isUnlit(st)) flags |= Props.LIGHT_SOURCE;
        // glazing by optics, not by fracture: light-blocking glass (tinted) stops the pulse like a wall
        boolean clear = st.getLightBlock(at, BlockPos.ZERO) == 0, glazing = clear && st.is(ModTags.SHATTERS);
        if (st.isAir() || glazing || clear && !liquid && !leaves && shape.isEmpty() && st.getFluidState().isEmpty()) flags |= Props.TRANSMITS;
        if (Kindling.turf(st)) flags |= Props.TURF;
        if (glazing) flags |= Props.GLAZING;
        if (FallingBlock.isFree(st)) flags |= Props.FREE;
        var fuel = Kindling.of(st);
        if (fuel != null) flags |= (java.util.Arrays.asList(Props.FUELS).indexOf(fuel) + 1) << Props.FUEL_SHIFT;
        Stuff stuff = fixed ? FIRM : Materials.of(st);
        if (!fixed && !log && stuff.form() != Stuff.Form.VOID && stuff.form() != Stuff.Form.FIRM) flags |= Props.BREAKABLE;
        if (Collapse.attached(st)) flags |= Props.ATTACHED;
        return new Props(r, st.isAir(), full, bearing, span, liquid, waterlogged, leaves, log, fixed, fixed && destroy < 0, destroy >= 1, st.is(BlockTags.MINEABLE_WITH_AXE),
                flags, st.getLightBlock(at, BlockPos.ZERO),
                LightEngine.getOcclusionShape(at, BlockPos.ZERO, st, Direction.UP), LightEngine.getOcclusionShape(at, BlockPos.ZERO, st, Direction.DOWN),
                RuinPlan.normal(st), FlashChar.material(st) | FlashChar.hash(st.getBlock()) << 2, stuff);
    }

    /** Block whose block entity holds items: probe a detached instance once per state (constructors take no world). */
    private static boolean container(BlockState st) {
        if (!(st.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb)) return false;
        try {
            return eb.newBlockEntity(BlockPos.ZERO, st) instanceof net.minecraft.world.Container;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- result

    /** Fracture of window {@code w} chunk (any thread: snapshot window). */
    static Blast solve(RuinWindow w, Detonation d, boolean blockDamage, boolean treeFall) {
        Solver s = new Solver(w, d);
        try {
            return s.run(blockDamage, treeFall);
        } finally {
            s.close();
        }
    }

    /** Solver buffers per thread: one solver takes them at a time; nested solver uses its own. */
    private static final class Buffers {
        byte[] air = new byte[0];
        long[] trunk = new long[0];
        WaveLoad[] loads = new WaveLoad[0];
        boolean busy;
    }

    private static final ThreadLocal<Buffers> BUFFERS = ThreadLocal.withInitial(Buffers::new);

    /** Ruin queues empty: this thread's solver buffers no longer needed. */
    static void releaseBuffers() {
        Buffers b = BUFFERS.get();
        if (b.busy) return;
        b.air = new byte[0];
        b.trunk = new long[0];
        b.loads = new WaveLoad[0];
    }

    /**
     * Third round uses fractures of all window chunks (built by {@link Collapse}): remnants near neighboring breaches
     * (house corner, wall beside floor, core behind broken stories) now thinner and exposed from another side, solved
     * again by same rules in chunk columns ± {@code margin}. Window positions: {@code wx | wz << 6 | (y − minY) << 12}.
     */
    static int[] remnants(RuinWindow w, Detonation d, Blast[] blasts, int margin, boolean blockDamage) {
        if (!blockDamage) return new int[0];
        Solver s = new Solver(w, d);
        try {
            return s.remnants(blasts, margin);
        } finally {
            s.close();
        }
    }

    // ---------------------------------------------------------------- solution

    private static final class Solver implements Cells {
        /** Third round ({@link Blast#remnants}): every window chunk's breaches count as breaches. */
        int[] remnants(Blast[] blasts, int margin) {
            skyAir();
            int all = 0;
            for (Blast b : blasts) if (b != null) all += b.removed().length;
            IntArrayList breaks = new IntArrayList(all);
            for (int k = 0; k < 9; k++) {
                if (blasts[k] == null) continue;
                int bx = (k % 3) << 4, bz = (k / 3) << 4;
                for (int c : blasts[k].removed()) {
                    int wx = bx + (c & 15), wz = bz + ((c >> 4) & 15), y = w.minY + ((c >>> RuinPlan.SECTION_SHIFT) << 4) + ((c >> 8) & 15);
                    if (!inside(wx, y, wz)) continue;
                    int i = idx(wx, y, wz);
                    air[i] |= GONE;
                    // farther out nothing beside it is asked about
                    if (wx >= LO - ROUND_ONE - 1 && wx <= HI + ROUND_ONE && wz >= LO - ROUND_ONE - 1 && wz <= HI + ROUND_ONE) breaks.add(i);
                }
            }
            trunks(false);
            IntArrayList out = new IntArrayList();
            if (!breaks.isEmpty()) aroundBreaks(breaks, margin, out);
            int[] res = new int[out.size()];
            for (int q = 0; q < res.length; q++) {
                int i = out.getInt(q), wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                res[q] = wx | wz << 6 | (y - w.minY) << 12;
            }
            return res;
        }

        final RuinWindow w;
        final Detonation d;
        final Vec3 burst;
        final int yb, yt, h;
        /** Lowest top within {@link #SKY_DEPTH} + 1: no sky openings below. */
        final int[] lowTop = new int[SIDE * SIDE];
        /**
         * Air the wave is in, by {@link #idx}: 0 none; from 1 how deep under the sky ({@link #SKY_DEPTH}, then what breaches let in), 1 over the
         * column's top; negative ({@link #GONE}) what is broken.
         */
        final byte[] air;
        static final byte GONE = Byte.MIN_VALUE;
        /** Logs of standing tree trunks ({@link #trunks}): a trunk falls only whole, never block by block. */
        final long[] trunk;
        /** Horizontal distance from the burst by column, blocks, where decisions are made. */
        final double[] away = new double[SIDE * SIDE];
        /** Thread buffers {@link #air}, {@link #trunk} and {@link #loads} ({@link #BUFFERS}). */
        final Buffers pooled;
        private final boolean spread;
        final List<long[]> trees = new ArrayList<>();
        final List<BlockState> treeLogs = new ArrayList<>();
        /** Blowdown of coniferous and other trunks at this yield. */
        final ForestBlowdown.Curve conifers, broadleaves;

        Solver(RuinWindow w, Detonation d) {
            this.w = w;
            this.d = d;
            this.conifers = ForestBlowdown.curve(d.yieldKt(), true);
            this.broadleaves = ForestBlowdown.curve(d.yieldKt(), false);
            this.burst = d.burst();
            int minTop = Integer.MAX_VALUE, maxTop = w.minY;
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    int t = w.top(wx, wz);
                    if (t == Integer.MIN_VALUE) continue;
                    maxTop = Math.max(maxTop, t);
                }
            }
            int r = SKY_DEPTH + 1;
            int[] rows = new int[SIDE * SIDE];
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    int m = Integer.MAX_VALUE;
                    for (int x = Math.max(0, wx - r); x <= Math.min(SIDE - 1, wx + r); x++) m = Math.min(m, topOr(x, wz));
                    rows[wz * SIDE + wx] = m;
                }
            }
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    int m = Integer.MAX_VALUE;
                    for (int z = Math.max(0, wz - r); z <= Math.min(SIDE - 1, wz + r); z++) m = Math.min(m, rows[z * SIDE + wx]);
                    lowTop[wz * SIDE + wx] = m;
                    minTop = Math.min(minTop, m);
                }
            }
            // wave sees nothing below lowest opening minus sky depth
            this.yb = Math.max(w.minY, Math.min(minTop, maxTop) - SKY_DEPTH - 2);
            this.yt = Math.min(w.maxY - 1, maxTop + 1);
            this.h = Math.max(1, yt - yb + 1);
            this.spread = w.spread(yb, yt);
            int n = SIDE * SIDE * h, words = (n + 63) >> 6, cells = LOADS * LOADS * ((yb + h - 1 >> GRAIN) - (yb >> GRAIN) + 1);
            Buffers b = BUFFERS.get();
            // a solver inside another one on this thread has its own
            if (b.busy) b = new Buffers();
            if (b.air.length < n) b.air = new byte[n];
            else java.util.Arrays.fill(b.air, 0, n, (byte) 0);
            if (b.trunk.length < words) b.trunk = new long[words];
            else java.util.Arrays.fill(b.trunk, 0, words, 0L);
            if (b.loads.length < cells) b.loads = new WaveLoad[cells];
            this.air = b.air;
            this.trunk = b.trunk;
            this.loads = b.loads;
            b.busy = true;
            this.pooled = b;
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    if (!w.has(wx, wz)) continue;
                    for (int y = Math.max(yb, topOr(wx, wz) + 1); y < yb + h; y++) air[idx(wx, y, wz)] = 1;
                    if (wx >= LO - ROUND_ONE && wx < HI + ROUND_ONE && wz >= LO - ROUND_ONE && wz < HI + ROUND_ONE) {
                        away[wz * SIDE + wx] = Math.hypot(burst.x - (w.x0 + wx + 0.5), burst.z - (w.z0 + wz + 0.5));
                    }
                }
            }
        }

        /** Return buffers to shared storage. */
        void close() {
            if (spread) w.fold();
            // nothing of this burst stays with the thread
            java.util.Arrays.fill(loads, null);
            pooled.busy = false;
        }

        int topOr(int wx, int wz) {
            int t = w.top(wx, wz);
            return t == Integer.MIN_VALUE ? w.minY - 1 : t;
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
            return inside(wx, y, wz) && air[idx(wx, y, wz)] < 0;
        }

        /** Sky-connected air: above column top, within {@link #SKY_DEPTH} inside, or breach. */
        boolean open(int wx, int y, int wz) {
            if (wx < 0 || wx >= SIDE || wz < 0 || wz >= SIDE) return false;
            if (y >= yb && y < yb + h) return air[idx(wx, y, wz)] != 0;
            return y >= w.maxY || y > w.top(wx, wz) && w.has(wx, wz);
        }

        Blast run(boolean blockDamage, boolean treeFall) {
            if (blockDamage) {
                skyAir();
                trunks(treeFall);
                IntArrayList round = new IntArrayList();
                // layer by layer, as the blocks lie in memory
                for (int y = yt; y >= yb; y--) {
                    for (int wz = LO - ROUND_ONE; wz < HI + ROUND_ONE; wz++) {
                        for (int wx = LO - ROUND_ONE; wx < HI + ROUND_ONE; wx++) {
                            int t = w.top(wx, wz);
                            if (y > t || y < Math.min(t, lowTop[wz * SIDE + wx]) - SKY_DEPTH - 1 || air[idx(wx, y, wz)] != 0 || !w.has(wx, wz)) continue;
                            Props p = w.props(wx, y, wz);
                            if (!p.air() && breakable(p, wx, y, wz)) decide(wx, y, wz, p, round, true);
                        }
                    }
                }
                for (int i = 0; i < round.size(); i++) air[round.getInt(i)] |= GONE;
                // first-round breaches admit wave into all connected air (halls, floors, core behind facade);
                // second round inside chunk: blocks beside breaches and this air
                IntArrayList second = new IntArrayList();
                aroundBreaks(round, 0, second);
                for (int i = 0; i < second.size(); i++) air[second.getInt(i)] |= GONE;
            }
            // broken positions inside chunk use plan keys
            IntArrayList out = new IntArrayList();
            for (int y = yb; y <= yt; y++) {
                for (int wz = LO; wz < HI; wz++) {
                    for (int wx = LO; wx < HI; wx++) {
                        if (air[idx(wx, y, wz)] >= 0) continue;
                        out.add(((y - w.minY) >> 4) << RuinPlan.SECTION_SHIFT | (y & 15) << 8 | (wz - LO) << 4 | (wx - LO));
                    }
                }
            }
            int[] removed = out.toIntArray();
            java.util.Arrays.sort(removed);
            return new Blast(w.stamp(), removed, trees, treeLogs);
        }

        /**
         * Wave enters {@code breaks}: all connected air in chunk columns ± {@link #ROUND_ONE}
         * receives incident-wave pressure (becomes sky air); blocks beside breaches and this air in chunk columns
         * ± {@code margin} solved again into {@code out}. Fill stops at {@link #ROUND_ONE}: decisions beyond
         * are needed by neither chunk nor collapse (shorter support paths); 48×48 tower window costs tens of ms per unit.
         */
        void aroundBreaks(IntArrayList breaks, int margin, IntArrayList out) {
            IntArrayList reach = new IntArrayList(breaks), beside = new IntArrayList();
            long[] seen = new long[(SIDE * SIDE * h + 63) >> 6];
            for (int q = 0; q < reach.size(); q++) {
                int c = reach.getInt(q), wx = c % SIDE, wz = (c / SIDE) % SIDE, y = c / (SIDE * SIDE) + yb;
                int dc = Math.max(0, air[c]);
                for (int k = 0; k < 6; k++) {
                    int nx = wx + DX[k], ny = y + DY[k], nz = wz + DZ[k];
                    if (nx < LO - ROUND_ONE || nx >= HI + ROUND_ONE || nz < LO - ROUND_ONE || nz >= HI + ROUND_ONE || ny < yb || ny > yt) continue;
                    int n = idx(nx, ny, nz);
                    // broken, or air the wave is in already (marked on the first visit)
                    if (air[n] != 0) continue;
                    Props p = w.props(nx, ny, nz);
                    if (p.air()) {
                        air[n] = (byte) Math.min(Byte.MAX_VALUE, dc + 1);
                        reach.add(n);
                    } else if (!bit(seen, n)) {
                        set(seen, n);
                        if (nx >= LO - margin && nx < HI + margin && nz >= LO - margin && nz < HI + margin && breakable(p, nx, ny, nz)) beside.add(n);
                    }
                }
            }
            // only now: each decision sees all of that air
            for (int q = 0; q < beside.size(); q++) {
                int c = beside.getInt(q), wx = c % SIDE, wz = (c / SIDE) % SIDE, y = c / (SIDE * SIDE) + yb;
                decide(wx, y, wz, w.props(wx, y, wz), out, false);
            }
        }

        /**
         * Whether the wave breaks the block, by the strength law every strike shares ({@link Break}), or bends off the
         * tall thing it is part of ({@link #topple}); broken positions into {@code out}. The two loads: {@link WaveLoad}.
         */
        void decide(int wx, int y, int wz, Props p, IntArrayList out, boolean first) {
            int sides = 0;
            for (int k = 0; k < 6; k++) if (open(wx + DX[k], y + DY[k], wz + DZ[k])) sides |= 1 << k;
            if (sides == 0) return; // no wave beside it
            int x = w.x0 + wx, z = w.z0 + wz;
            double ux = burst.x - (x + 0.5), uy = burst.y - (y + 0.5), uz = burst.z - (z + 0.5), len = Math.max(1e-6, Math.sqrt(ux * ux + uy * uy + uz * uz));
            // the front meets walls upright (Mach stem) and roofs at the slope of its ray
            double vy = uy / len, hl = away[wz * SIDE + wx];
            double ex = hl < 1e-6 ? 0 : ux / hl, ez = hl < 1e-6 ? 0 : uz / hl;
            double facing = -2;
            boolean room = false, through = false;
            for (int k = 0; k < 6; k++) {
                if ((sides & 1 << k) == 0) continue;
                facing = Math.max(facing, k < 2 ? DY[k] * vy : DX[k] * ex + DZ[k] * ez);
                if (room && through) continue;
                Behind behind = behind(wx, y, wz, k);
                room |= behind == Behind.ROOM;
                through |= behind == Behind.WAVE;
            }
            // a pane spans its own cell whatever stands behind it: before a mass it closes the air of that cell
            boolean pane = p.stuff().form() == Stuff.Form.PANE;
            if (pane && !through) room = true;
            if (!room && !through && hl < 1e-6) return;
            WaveLoad load = load(wx, y, wz);
            if (room || through) {
                atX = x;
                atZ = z;
                long a = 0;
                double press = room ? load.closed(facing) : load.free();
                if (facing > 0) a = Break.ask(this, x, y, z, load.peak(), load.blow(rise(wx, y, wz), press), -ex, -vy, -ez);
                if (!Break.breaks(a)) {
                    a = Break.ask(this, x, y, z, press, load.held(press), 0, 0, 0);
                }
                if (Break.breaks(a)) {
                    out.add(idx(wx, y, wz));
                    // the plate goes whole through its thickness; behind a pane only more panes
                    // go with it, the rest answers for itself, and none go sideways when the wave came by another face than the way it leaves
                    if (p.stuff().solid() && (!pane || open(wx - Break.wayX(a), y - Break.wayY(a), wz - Break.wayZ(a)))) {
                        for (int k = 1; k < THICK; k++) {
                            Stuff next = at(x + Break.wayX(a) * k, y + Break.wayY(a) * k, z + Break.wayZ(a) * k);
                            if (pane ? next.form() != Stuff.Form.PANE : !next.solid()) break;
                            take(wx + Break.wayX(a) * k, y + Break.wayY(a) * k, wz + Break.wayZ(a) * k, out);
                        }
                    }
                    return;
                }
            }
            if (p.leaves() || hl < 1e-6 || !p.full()) return;
            for (int k = 1; k <= SLENDER; k++) if (w.air(wx, y + k, wz)) return;
            topple(wx, y, wz, p, load, ex, ez, out, first);
        }

        /** Loads by {@link #GRAIN}-block cells of the world, so any chunk's solver takes the same for the same block. */
        private final WaveLoad[] loads;
        private static final int LOADS = SIDE >> GRAIN;

        WaveLoad load(int wx, int y, int wz) {
            int i = (((y >> GRAIN) - (yb >> GRAIN)) * LOADS + (wz >> GRAIN)) * LOADS + (wx >> GRAIN);
            WaveLoad l = loads[i];
            if (l == null) {
                double half = (1 << GRAIN) / 2.0;
                loads[i] = l = d.load(new Vec3(w.x0 + (wx >> GRAIN << GRAIN) + half, (y >> GRAIN << GRAIN) + half, w.z0 + (wz >> GRAIN << GRAIN) + half));
            }
            return l;
        }

        /** What lies behind the plate the wave presses from neighbour {@code from}: nothing thin, a closed room, or the wave again. */
        Behind behind(int wx, int y, int wz, int from) {
            for (int k = 1; k < THICK; k++) {
                int bx = wx - DX[from] * k, by = y - DY[from] * k, bz = wz - DZ[from] * k;
                if (open(bx, by, bz)) return Behind.WAVE;
                if (!isGone(bx, by, bz) && w.props(bx, by, bz).stuff().solid()) continue;
                return Behind.ROOM;
            }
            return Behind.MASS;
        }

        /** Height of what stands in the wave here, m: how soon the reflected pressure clears. */
        double rise(int wx, int y, int wz) {
            return Math.max(1, topOr(wx, wz) - Math.max(yb, Math.min(y - 1, lowTop[wz * SIDE + wx])));
        }

        /** The block the strength law was asked about: {@link #SEEN} counts from it. */
        private int atX, atZ;

        /** Blocks as the strength law sees them, world positions: what is broken already is air. */
        @Override
        public Stuff at(int x, int y, int z) {
            if (Math.abs(x - atX) > SEEN || Math.abs(z - atZ) > SEEN) return Stuff.UNKNOWN;
            int wx = x - w.x0, wz = z - w.z0;
            return y >= yb && y <= yt && air[idx(wx, y, wz)] < 0 ? Stuff.AIR : w.props(wx, y, wz).stuff();
        }

        /** Add position to fracture if breakable (liquid and unbreakable blocks inside element remain). */
        void take(int wx, int y, int wz, IntArrayList out) {
            if (!inside(wx, y, wz)) return;
            Props p = w.props(wx, y, wz);
            if (breakable(p, wx, y, wz)) out.add(idx(wx, y, wz));
        }

        /**
         * Wave-breakable here: a log is timber like planks (pillar, stilt, log wall, beam) unless it is a standing tree
         * trunk, which falls only whole ({@link #trunks}).
         */
        boolean breakable(Props p, int wx, int y, int wz) {
            if (p.is(Props.BREAKABLE)) return true;
            return p.log() && !p.fixed() && !(inside(wx, y, wz) && bit(trunk, idx(wx, y, wz)));
        }

        /**
         * Toppling: full-cube row from blast-facing face along axis away from epicenter (no thicker than {@link #MAX_TOPPLE}, sky
         * both sides) and height {@code H} above position: the entire row breaks when {@code H/t ≥} {@link #SLENDER} and the wind
         * bends it off ({@link WaveLoad#bendsOff}) or it is too tall to stand now that what braced it is gone ({@link WaveLoad#standsAlone}). The strength law sees a plate up to {@link #THICK} deep between its
         * supports; a tower or a free wall as tall as it stands is this.
         */
        void topple(int wx, int y, int wz, Props p, WaveLoad load, double ex, double ez, IntArrayList out, boolean first) {
            boolean alongX = Math.abs(ex) >= Math.abs(ez);
            int step = alongX ? (ex > 0 ? -1 : 1) : (ez > 0 ? -1 : 1);
            double cos = alongX ? Math.abs(ex) : Math.abs(ez);
            int fx = alongX ? wx - step : wx, fz = alongX ? wz : wz - step;
            if (!open(fx, y, fz)) return; // face not beside sky
            // ground (cliffs, pillars, mesas) topples up to GROUND_TOPPLE; structures to MAX_TOPPLE
            int most = p.response().kind() == BlockResponse.Kind.GROUND ? GROUND_TOPPLE : MAX_TOPPLE;
            int run = 0;
            while (run <= most && full(alongX ? wx + step * run : wx, y, alongX ? wz : wz + step * run)) run++;
            if (run == 0 || run > most) return;
            int bx = alongX ? wx + step * run : wx, bz = alongX ? wz : wz + step * run;
            if (!open(bx, y, bz)) return; // no sky behind: mass, slope
            // lever arm only height where element stands alone with air behind: wall pier supports floor above story
            int height = freeHeight(wx, y, wz, bx, bz);
            if (height < SLENDER * run) return;
            // beyond breaches (second/third rounds), only column topples: core, corner, pier; crosswalls and floors
            // support wide walls
            if (!first) {
                int a = 0, b = 0;
                while (a < most && full(alongX ? wx : wx + a + 1, y, alongX ? wz + a + 1 : wz)) a++;
                while (b < most && full(alongX ? wx : wx - b - 1, y, alongX ? wz - b - 1 : wz)) b++;
                if (a + b + 1 > most) return;
            }
            // section of the row: M = f·t²/6, thickness and strength as the strength law adds them up
            double thick = 0, strong = 0;
            for (int i = 0; i < run; i++) {
                Stuff s = w.props(alongX ? wx + step * i : wx, y, alongX ? wz : wz + step * i).stuff();
                if (s.form() == Stuff.Form.FIRM) return;
                thick += s.thickness();
                strong += s.bend() * s.thickness();
            }
            double weak = 0.85 + 0.3 * RuinPlanner.hash(w.x0 + wx, y, w.z0 + wz, 23);
            double stands = WaveLoad.standsAlone(thick) * weak;
            boolean bends = load.bendsOff(height * Math.sqrt(cos), strong * thick / 6 * weak);
            // what stood as tall before the wave stands on: only what lost its brace is too tall
            if (!bends && (height < stands || stoodFree(wx, y, wz, fx, fz, bx, bz, height) >= stands)) return;
            for (int i = 0; i < run; i++) {
                int ax = alongX ? wx + step * i : wx, az = alongX ? wz : wz + step * i;
                if (w.has(ax, az)) take(ax, y, az, out);
            }
        }

        /**
         * Free height above position (at most {@link #TALLEST}): column blocks standing (not removed), with air or breach
         * behind in column {@code bx, bz}. A floor or lintel behind braces it and ends the lever arm, unless the floor itself
         * hangs on this column alone: its far edge, once the front is gone, is free.
         */
        int freeHeight(int wx, int y, int wz, int bx, int bz) {
            int k = 0;
            while (k < TALLEST) {
                int yy = y + k + 1;
                if (isGone(wx, yy, wz) || w.air(wx, yy, wz)) break;
                if (!isGone(bx, yy, bz) && !w.air(bx, yy, bz) && braced(bx, yy, bz, Integer.signum(bx - wx), Integer.signum(bz - wz))) break;
                k++;
            }
            return k;
        }

        /** Of its free height, how much was free before the wave took anything beside it: up to the first thing gone that held it. */
        int stoodFree(int wx, int y, int wz, int fx, int fz, int bx, int bz, int height) {
            int sx = Integer.signum(bz - fz), sz = Integer.signum(bx - fx), dx = Integer.signum(bx - fx), dz = Integer.signum(bz - fz);
            for (int k = 0; k <= height; k++) {
                int yy = y + k;
                if (held(fx, yy, fz) || held(bx, yy, bz) || held(wx + sx, yy, wz + sz) || held(wx - sx, yy, wz - sz)) return k;
                // a floor behind that hangs on the column now: something carried its far end
                if (w.air(bx, yy, bz)) continue;
                for (int j = 1; j <= SEEN && !w.air(bx + dx * j, yy, bz + dz * j); j++) if (held(bx + dx * j, yy, bz + dz * j)) return k;
            }
            return height;
        }

        /** Something that could hold its neighbour stood here, and the wave took it. */
        private boolean held(int wx, int y, int wz) {
            return isGone(wx, y, wz) && w.props(wx, y, wz).bearing();
        }

        /** Whether the floor from here on away from the column ends at anything but the open air. */
        boolean braced(int wx, int y, int wz, int dx, int dz) {
            for (int k = 1; k <= SEEN; k++) {
                int x = wx + dx * k, z = wz + dz * k;
                if (open(x, y, z)) return false;
                if (w.air(x, y, z)) return true;
                // the wall or pillar across the room carries it
                if (!isGone(x, y - 1, z) && !w.air(x, y - 1, z)) return true;
            }
            return true;
        }

        /** Full cube in toppling row: includes liquid (no sky beyond water), excludes round-1 removals. */
        boolean full(int wx, int y, int wz) {
            if (isGone(wx, y, wz)) return false;
            Props p = w.props(wx, y, wz);
            return p.full() || p.fluid();
        }

        /** Air below column tops connected to sky through openings, at most {@link #SKY_DEPTH} deep. */
        void skyAir() {
            IntArrayList queue = new IntArrayList();
            for (int wz = 0; wz < SIDE; wz++) {
                for (int wx = 0; wx < SIDE; wx++) {
                    int t = w.top(wx, wz);
                    if (t == Integer.MIN_VALUE || !w.has(wx, wz)) continue;
                    int low = Math.max(yb, Math.min(t, lowTop[wz * SIDE + wx]) - 1);
                    for (int k = 2; k < 6; k++) {
                        int nx = wx + DX[k], nz = wz + DZ[k];
                        if (nx < 0 || nx >= SIDE || nz < 0 || nz >= SIDE || !w.has(nx, nz)) continue;
                        // column positions above neighbor's top see sky sideways
                        for (int y = Math.max(low, topOr(nx, nz) + 1); y <= Math.min(t, yt); y++) {
                            int i = idx(wx, y, wz);
                            if (air[i] != 0 || !w.air(wx, y, wz)) continue;
                            air[i] = 1;
                            queue.add(i);
                        }
                    }
                    // also below open sky (overhang, arch): air immediately beneath position above neighboring column top is higher
                }
            }
            for (int q = 0; q < queue.size(); q++) {
                int i = queue.getInt(q), depth = air[i];
                if (depth >= SKY_DEPTH) continue;
                int wx = i % SIDE, wz = (i / SIDE) % SIDE, y = i / (SIDE * SIDE) + yb;
                for (int k = 0; k < 6; k++) {
                    int nx = wx + DX[k], ny = y + DY[k], nz = wz + DZ[k];
                    if (!inside(nx, ny, nz)) continue;
                    int n = idx(nx, ny, nz);
                    if (air[n] != 0 || !w.air(nx, ny, nz)) continue;
                    air[n] = (byte) (depth + 1);
                    queue.add(n);
                }
            }
        }

        /**
         * Tree trunks: a log column standing on a support with leaves at its top. With {@code fell}, trunks topple whole
         * away from the epicenter by the blowdown curve ({@link #fells}; before per-block wave;
         * unsupported leaves follow, {@link Collapse}); every other trunk is marked standing, so the wave does not cut it
         * block by block. Logs without leaves at the top are pillars, stilts or walls: timber ({@link #breakable}).
         */
        void trunks(boolean fell) {
            for (int wz = LO - ROUND_ONE; wz < HI + ROUND_ONE; wz++) {
                for (int wx = LO - ROUND_ONE; wx < HI + ROUND_ONE; wx++) {
                    int t = w.top(wx, wz);
                    if (t == Integer.MIN_VALUE || !w.has(wx, wz)) continue;
                    for (int y = Math.min(t, yt); y > yb; y--) {
                        Props p = w.props(wx, y, wz);
                        if (!p.log() || isGone(wx, y, wz)) continue;
                        Props pb = w.props(wx, y - 1, wz);
                        if (pb.log() || pb.leaves() || !pb.bearing()) continue;
                        // trunk only if tree: leaves above (otherwise log wall or pillar); mega trees reach ~30 blocks
                        int height = 0;
                        while (height < MAX_TRUNK && y + height <= yt && w.props(wx, y + height, wz).log()) height++;
                        if (!w.props(wx, y + height, wz).leaves() && !nearLeaves(wx, y + height - 1, wz)) continue;
                        int x = w.x0 + wx, z = w.z0 + wz;
                        BlockState st = w.get(wx, y, wz);
                        if (!fell || !fells(p, x, y, z)) {
                            for (int i = 0; i < height; i++) if (inside(wx, y + i, wz)) set(trunk, idx(wx, y + i, wz));
                            break;
                        }
                        for (int i = 0; i < height; i++) air[idx(wx, y + i, wz)] |= GONE;
                        if (wx >= LO && wx < HI && wz >= LO && wz < HI) {
                            double dx = x - burst.x, dz = z - burst.z;
                            Direction dir = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                            trees.add(new long[]{BlockPos.asLong(x, y, z), height, dir.get3DDataValue()});
                            treeLogs.add(st);
                        }
                        break; // support below trunk base
                    }
                }
            }
        }

        /**
         * Whether the trunk based at {@code x y z} is blown down: incident pressure at its base on the blowdown curve of
         * its kind, with the tree's own randomness from its position (the same tree falls whoever plans the chunk).
         */
        boolean fells(Props log, int x, int y, int z) {
            ForestBlowdown.Curve c = log.is(Props.CONIFER) ? conifers : broadleaves;
            double psi = d.psi(new Vec3(x + 0.5, y + 0.5, z + 0.5));
            if (!Fragility.possible(psi, c.median(), c.beta())) return false;
            long h = it.unimi.dsi.fastutil.HashCommon.mix(BlockPos.asLong(x, y, z) ^ 0x5DEECE66DL);
            return c.falls(psi, Fragility.inverse(((h >>> 40) + 0.5) / (1 << 24)));
        }

        boolean nearLeaves(int wx, int y, int wz) {
            for (int k = 0; k < 6; k++) if (w.props(wx + DX[k], y + DY[k], wz + DZ[k]).leaves()) return true;
            return false;
        }
    }
}
