package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Hung;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CraterGround;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.registry.ModBlocks;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Surface-burst crater (DESIGN-nuke §1.7, §3.5): paraboloid with irregular edge, ejecta rim to two radii, trinitite on
 * floor and walls. Depth and rim are measured from the ground under the crater ({@link CraterGround}): first a survey
 * reads the surface of every chunk around the bowl and fits the ground plane through their low parts; then each column
 * standing above that plane is checked for a building ({@link CraterGround#base}), whose ground is the ground under it.
 * Buildings and roof gardens are cut away with the bowl instead of moving it up; hills, knolls and lake beds keep their
 * own surface, and the rim lies on the same ground the bowl is cut from.
 * <p>
 * Visits chunks outward from center, one per step under the shared time budget, the survey too. Chunks load in the background via tickets ({@link NuclearTickets}) — current and several ahead; work waits
 * until ready. Chunk index and ground plane are world-saved, so after restart digging resumes at the same position
 * with the same ground (operations repeatable).
 */
public final class CraterJob {
    /** How many chunks ahead to request loading. */
    private static final int LOOKAHEAD = 4;
    /** Survey reach beyond the bowl, ×radius: the widest edge ({@link CraterGround#edge}) and a margin for the fit. */
    private static final double SURVEY_REACH = 1.15;
    /** How many blocks down to search for natural ground under buildings. */
    private static final int MAX_DEPTH = 96;

    private final Detonation d;
    private final BlockPos gz;
    private final int outer;
    private final List<ChunkPos> chunks = new ArrayList<>();
    private int next;
    @Nullable
    private CraterModel.Soil soil;
    private List<BlockState> rim = List.of();
    /** Ground plane relative to the epicentre ({@link CraterGround#fit}); null — survey not finished. */
    @Nullable
    private double[] ground;
    /** Survey samples: place relative to the epicentre and height, and how many of {@link #chunks} are read. */
    private final DoubleArrayList sx = new DoubleArrayList(), sz = new DoubleArrayList(), sh = new DoubleArrayList();
    private int surveyed;
    /**
     * Chunks are kept loaded in squares of {@link #SQUARE}×{@link #SQUARE} with the chunks around them: each ticket has the game work out the levels of all chunks near it,
     * and one for every chunk cost twice what the digging did. By the square's middle: how many of its chunks are still to be read by the survey, then to be dug; the squares held.
     */
    private final Long2IntOpenHashMap left = new Long2IntOpenHashMap();
    private final LongOpenHashSet held = new LongOpenHashSet();
    private static final int SQUARE = 3;
    /** The survey has just finished and its plane is not saved yet ({@link #surveyedGround}). */
    private boolean unsaved;

    /** @param startChunk chunk to resume from (0 — new crater) */
    public CraterJob(Detonation d, int startChunk) {
        this(d, startChunk, null);
    }

    /**
     * @param startChunk chunk to resume from (0 — new crater)
     * @param ground     saved ground plane ({@link #ground()}); null — survey it, or for a crater half dug by a version
     *                   without the survey, keep measuring from each column's natural ground
     */
    public CraterJob(Detonation d, int startChunk, @Nullable double[] ground) {
        this.d = d;
        this.gz = BlockPos.containing(d.burst().x, d.groundY(), d.burst().z);
        // largest soil multiplier is wet (×1.3): rim reaches two radii
        this.outer = Mth.ceil(d.blocks(CraterModel.radius(d.yieldKt(), CraterModel.Soil.WET)) * 2) + 1;
        ChunkPos c = new ChunkPos(gz);
        int rc = (outer >> 4) + 1;
        for (int cx = c.x - rc; cx <= c.x + rc; cx++) {
            for (int cz = c.z - rc; cz <= c.z + rc; cz++) {
                ChunkPos p = new ChunkPos(cx, cz);
                if (nearest(p) <= outer) chunks.add(p);
            }
        }
        chunks.sort(Comparator.comparingDouble(this::nearest));
        this.next = Mth.clamp(startChunk, 0, chunks.size());
        // a crater half dug before the survey existed: surveying now would read its own pit as the ground
        count(next, chunks.size());
        this.ground = ground != null ? ground.clone() : next > 0 ? new double[] {0, 0, Double.POSITIVE_INFINITY} : null;
    }

    /** Ground plane {@code {a, b, c}} relative to the epicentre; null — survey not finished. */
    @Nullable
    public double[] ground() {
        return ground == null ? null : ground.clone();
    }

    /** The plane once, right after the survey fits it (to save with the progress); null otherwise. */
    @Nullable
    public double[] surveyedGround() {
        if (!unsaved) return null;
        unsaved = false;
        return ground();
    }

    public Detonation detonation() {
        return d;
    }

    /** The crater and its rim lie within so many chunks of the epicentre's (bench). */
    int reachChunks() {
        return (outer >> 4) + 1;
    }

    /** Chunks already dug (for persistence). */
    public int progress() {
        return next;
    }

    /** Soil under the epicenter used for the profile (null — epicenter chunk not loaded yet). */
    @Nullable
    public CraterModel.Soil soil() {
        return soil;
    }

    private double nearest(ChunkPos p) {
        double x = Mth.clamp(gz.getX(), p.getMinBlockX(), p.getMaxBlockX()) - gz.getX();
        double z = Mth.clamp(gz.getZ(), p.getMinBlockZ(), p.getMaxBlockZ()) - gz.getZ();
        return Math.sqrt(x * x + z * z);
    }

    public enum Step { PROGRESS, WAIT, DONE }

    /** One chunk. WAIT — required chunk still loading, resume next tick. */
    public Step step(ServerLevel level, RandomSource random) {
        if (next >= chunks.size()) {
            release(level);
            return Step.DONE;
        }
        if (soil == null && !sampleSoil(level)) return Step.WAIT;
        if (ground == null) return survey(level);
        ChunkPos cp = chunks.get(next);
        hold(level, next);
        if (!NuclearTickets.neighbourhoodLoaded(level, cp)) return Step.WAIT;
        dig(level, level.getChunk(cp.x, cp.z), random);
        next++;
        done(level, cp);
        return Step.PROGRESS;
    }

    /** Chunks {@code from} to {@code to} are the work ahead ({@link #left}). */
    private void count(int from, int to) {
        left.clear();
        for (int i = from; i < to; i++) left.addTo(square(chunks.get(i)), 1);
    }

    /** One chunk of the work is done: its square is given up after the last. */
    private void done(ServerLevel level, ChunkPos p) {
        left.addTo(square(p), -1);
        letGo(level, p);
    }

    /** The middle of the chunk's square ({@link #left}); the epicentre's chunk is one. */
    private long square(ChunkPos p) {
        ChunkPos c = new ChunkPos(gz);
        return ChunkPos.asLong(c.x + Math.floorDiv(p.x - c.x + SQUARE / 2, SQUARE) * SQUARE, c.z + Math.floorDiv(p.z - c.z + SQUARE / 2, SQUARE) * SQUARE);
    }

    /** Ask for the chunk {@code from} and {@link #LOOKAHEAD} − 1 after it. */
    private void hold(ServerLevel level, int from) {
        for (int i = from; i < Math.min(chunks.size(), from + LOOKAHEAD); i++) {
            long square = square(chunks.get(i));
            if (held.add(square)) NuclearTickets.hold(level, new ChunkPos(square), true, SQUARE / 2 + 1);
        }
    }

    /** Give up the chunk's square where nothing is left to do. */
    private void letGo(ServerLevel level, ChunkPos p) {
        long square = square(p);
        if (left.get(square) == 0 && held.remove(square)) NuclearTickets.hold(level, new ChunkPos(square), false, SQUARE / 2 + 1);
    }

    /** Epicenter soil: determines crater radius, depth and rim material. */
    private boolean sampleSoil(ServerLevel level) {
        ChunkPos c = chunks.getFirst();
        hold(level, 0);
        if (!Terrain.ready(level, c.x, c.z)) return false;
        GroundMaterial mat = GroundMaterial.sample(level, gz);
        soil = mat.soil();
        rim = mat.debris();
        // resume after restart: the epicentre may be dug already
        for (int i = 0; i < Math.min(chunks.size(), LOOKAHEAD); i++) letGo(level, chunks.get(i));
        return true;
    }

    /** Survey radius, blocks: the bowl of the sampled soil with its widest edge, where the crater cuts. */
    private double reach() {
        return Math.max(1, d.blocks(CraterModel.radius(d.yieldKt(), soil)) * SURVEY_REACH);
    }

    /**
     * One chunk of the survey: its low surface ({@link CraterGround#lowColumn} of its columns within reach) at that
     * column. After the last chunk, the ground plane.
     */
    private Step survey(ServerLevel level) {
        double bowl = reach();
        if (surveyed == 0) {
            int n = 0;
            while (n < chunks.size() && nearest(chunks.get(n)) <= bowl) n++;
            count(0, n);
        }
        if (surveyed >= chunks.size() || nearest(chunks.get(surveyed)) > bowl) {
            // no ground anywhere in the bowl (void): each column keeps its own, as before the survey
            ground = sh.isEmpty() ? new double[] {0, 0, Double.POSITIVE_INFINITY} : CraterGround.fit(sx.elements(), sz.elements(), sh.elements(), sh.size());
            unsaved = true;
            count(next, chunks.size());
            return Step.PROGRESS;
        }
        hold(level, surveyed);
        ChunkPos cp = chunks.get(surveyed);
        if (!Terrain.ready(level, cp.x, cp.z)) return Step.WAIT;
        int[] heights = new int[256], at = new int[256];
        int n = 0;
        for (int i = 0; i < 256; i++) {
            int x = cp.getMinBlockX() + (i & 15), z = cp.getMinBlockZ() + (i >> 4);
            double dx = x + 0.5 - d.burst().x, dz = z + 0.5 - d.burst().z;
            if (dx * dx + dz * dz > bowl * bowl) continue;
            int h = Terrain.height(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            // an empty column (void) is no ground: a plane at the world bottom would dig the bowl down to it
            if (h <= level.getMinBuildHeight()) continue;
            heights[n] = h;
            at[n++] = i;
        }
        if (n > 0) {
            int k = CraterGround.lowColumn(heights, n), i = at[k];
            sx.add(cp.getMinBlockX() + (i & 15) + 0.5 - d.burst().x);
            sz.add(cp.getMinBlockZ() + (i >> 4) + 0.5 - d.burst().z);
            sh.add(heights[k]);
        }
        surveyed++;
        done(level, cp);
        return Step.PROGRESS;
    }

    /**
     * One chunk of the crater: irregular edge ({@link CraterGround#edge}), depth and rim from each column's ground (its natural ground, or the ground under a building
     * standing on it, {@link CraterGround#base}); everything above the bowl goes, an underwater pit fills with water, ejecta soil forms the rim. The columns are worked
     * out first; the claims are asked about the chunk once, as for its ruins, and it is written at once by the same path ({@link RuinPlan#put}).
     */
    private void dig(ServerLevel level, LevelChunk chunk, RandomSource random) {
        Cut cut = new Cut(chunk);
        for (int column = 0; column < 256; column++) column(level, cut, column & 15, column >> 4, random);
        int n = cut.at.size();
        if (n == 0 || !NuclearClaims.get(level).allows(level, d, chunk.getPos().toLong(), cut.at.elements(), n)) return;
        cut.write(level);
    }

    /** What a chunk of the crater changes; nothing is written until all its columns are known. */
    private static final class Cut {
        final LevelChunk chunk;
        final int minY;
        final LongArrayList at = new LongArrayList();
        final List<BlockState> was = new ArrayList<>(), with = new ArrayList<>();
        final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        Cut(LevelChunk chunk) {
            this.chunk = chunk;
            this.minY = chunk.getMinBuildHeight();
        }

        BlockState get(int x, int y, int z) {
            return chunk.getBlockState(m.set(x, y, z));
        }

        void change(int x, int y, int z, BlockState old, BlockState now) {
            if (old == now) return;
            at.add(BlockPos.asLong(x, y, z));
            was.add(old);
            with.add(now);
        }

        void write(ServerLevel level) {
            RuinPlan.of(chunk, at, was, with).put(level, chunk);
            // what the game's own replacement tells the blocks: water begins to flow, a wire tells its neighbours. Those with a block entity were told by the world
            for (int k = 0; k < at.size(); k++) {
                BlockState old = was.get(k), now = with.get(k);
                if (RuinPlan.throughWorld(old, now)) continue;
                BlockPos p = BlockPos.of(at.getLong(k));
                old.onRemove(level, p, now, false);
                now.onPlace(level, p, old, false);
            }
            Hung.fall(level, chunk.getPos());
        }
    }

    private void column(ServerLevel level, Cut cut, int lx, int lz, RandomSource random) {
        int x = cut.chunk.getPos().getMinBlockX() + lx, z = cut.chunk.getPos().getMinBlockZ() + lz;
        double dx = x + 0.5 - d.burst().x, dz = z + 0.5 - d.burst().z;
        if (dx * dx + dz * dz > (double) outer * outer) return;
        double r = d.metres(Math.hypot(dx, dz) / CraterGround.edge(Math.atan2(dz, dx), d.seed() % 13));
        double depth = d.blocks(CraterModel.profileDepth(r, d.yieldKt(), soil)), lift = d.blocks(CraterModel.rimHeight(r, d.yieldKt(), soil));
        if (depth <= 0 && lift < 1) return;

        // heights as heightmaps: first air above a block
        int top = cut.chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lx, lz) + 1;
        int ground = top;
        for (int y = top - 1; y >= Math.max(cut.minY, top - MAX_DEPTH); y--) {
            if (BlockResponse.of(cut.get(x, y, z)).kind() != BlockResponse.Kind.GROUND) continue;
            ground = y + 1;
            break;
        }
        double plane = CraterGround.at(this.ground, dx, dz);
        // only where the bowl cuts: beyond it the rim is ejecta landing on whatever stands there
        if (Double.isFinite(plane) && depth > lift) ground = CraterGround.base(y -> layer(level, cut.m, cut.get(x, y, z)), ground, plane, cut.minY);
        // resulting surface = natural ground + rim − bowl (overlap near edge)
        double relief = lift - depth;
        if (relief < 0) {
            // everything above bowl profile removed: buildings above soil and soil to profile; underwater pit fills with water
            int floor = Mth.floor(ground + relief);
            BlockState air = Blocks.AIR.defaultBlockState(), fill = cut.get(x, ground, z).getFluidState().isSource() ? Blocks.WATER.defaultBlockState() : air;
            // crowns too: leaves that never wither would hang over the pit
            int over = Math.max(top, cut.chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz) + 1);
            for (int y = over - 1; y >= floor; y--) {
                BlockState s = cut.get(x, y, z);
                if (y >= ground && !s.getFluidState().isEmpty()) continue; // water above the floor itself remains
                if (!s.isAir() && s.getBlock().defaultDestroyTime() >= 0) cut.change(x, y, z, s, y < ground ? fill : air);
            }
            BlockState bottom = cut.get(x, floor - 1, z);
            if (depth > lift && random.nextFloat() < 0.3f && !bottom.isAir() && bottom.getFluidState().isEmpty() && bottom.getBlock().defaultDestroyTime() >= 0) {
                cut.change(x, floor - 1, z, bottom, ModBlocks.TRINITITE.get().defaultBlockState());
            }
        } else if (relief >= 1 && !rim.isEmpty()) {
            // rim: ejected soil lies over natural ground
            int crest = Math.min(Mth.floor(ground + relief), cut.chunk.getMaxBuildHeight());
            for (int y = ground; y < crest; y++) {
                BlockState s = cut.get(x, y, z);
                if (s.canBeReplaced()) cut.change(x, y, z, s, rim.get(random.nextInt(rim.size())));
            }
        }
    }

    /**
     * A block to {@link CraterGround#base}: ground by tag (also bedrock and obsidian, which {@link BlockResponse} leaves to
     * no kind) and any ore (mods' ores in hills); no collision or replaceable (lichen, vines, cobwebs, plants) is air.
     */
    private static CraterGround.Layer layer(ServerLevel level, BlockPos pos, BlockState s) {
        if (s.is(ModTags.NUKE_GROUND) || s.is(Tags.Blocks.ORES)) return CraterGround.Layer.GROUND;
        if (s.getBlock() instanceof LiquidBlock) return CraterGround.Layer.LIQUID;
        if (s.isAir() || s.canBeReplaced() || s.getCollisionShape(level, pos).isEmpty()) return CraterGround.Layer.AIR;
        return CraterGround.Layer.BUILT;
    }

    public void release(ServerLevel level) {
        for (long square : held) NuclearTickets.hold(level, new ChunkPos(square), false, SQUARE / 2 + 1);
        held.clear();
    }
}
