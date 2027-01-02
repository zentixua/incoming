package ua.zentix.incoming.warhead;

import it.unimi.dsi.fastutil.doubles.DoubleArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.incoming.nuclear.model.PulseIgnition;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.base.api.UnitQueue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Ground effects after charge wave: conventional crater ({@link CraterModel.Soil#crater(double)}) and tank-fuel fireball
 * ignition ({@link FuelBall}). Each is a separate impact-queue work unit after main explosion; crater fuel is
 * {@code Warheads}'.
 */
final class Craters {
    /** {@code Direction.values()} copies its array on every call; loops over neighbours read this one. */
    private static final net.minecraft.core.Direction[] DIRECTIONS = net.minecraft.core.Direction.values();
    /**
     * Maximum cells traversed by fuel fireball: Tomahawk flat-ground cells above {@link PulseIgnition#FLOOR}
     * under traversal ceiling ({@link Ignition#ceiling}) ~7 thousand (47 m circle), more in forest/under roof.
     * Traverse by air distance, near to far: excluded far cells have less exposure. Cannot prioritize exposure:
     * risen ball peaks in air above it, exhausting cap before ground at ball edge (review #467: 65×65 canopy, 8
     * cal/cm²; ground leaves 22 m away, 52%).
     */
    static final int FIREBALL_CELLS = 40_000;
    /** Fuel-fireball cells per work unit: cell plus neighbors 3–5 μs (GameTest), unit about 1 ms. */
    static final int PORTION = 256;

    private Craters() {}

    /**
     * Fuel-fireball fire: {@code fuelKg} kg at impact, {@link FuelBall#ballKg} burning as 5.8·M^⅓ m diameter
     * ball, same visible ball ({@link FuelBall.Sweep}: grows from ground, rises to 0.75·D, drifts with world
     * wind). Exposure at site integrates ball over entire burn ({@link FuelBall.Sweep#exposure}): full
     * surface flux inside, lower outside. Former server ball was a stationary D/2 hemisphere at impact with full
     * exposure inside: ignored canopy above risen ball, burned all grass left early in burn (BLASTSEQ D18). Air
     * traversal from impact while exposure ≥ {@link PulseIgnition#FLOOR} (no ball behind surviving wall); each
     * fuel face reached gets one decision per block: exposure ignites thin fuels by threshold share ({@link
     * PulseIgnition#share}: leaves, paper, grass, fabric via {@code pulse_*}; untagged mod blocks readily ignited
     * by vanilla, spread ≥ {@link #THIN_SPREAD}, as grass, ⚠ approximation); fuel rain falls on is wet and does not ignite
     * ({@link Warheads#soaked}). Thick wood does not ignite: seconds
     * heat less than a millimeter. Crater fuel ({@link FuelBall#POOL_SHARE}) burns on blocks where it settles
     * ({@code Warheads}'); wood it flows to ignites by game rules.
     * <p>
     * The fuel block itself burns ({@link Fires}), never the stone or sand beside it. At Shahed impact, one fifth dry grass and three quarters foliage ignite, less toward
     * edge; missile almost all grass/leaves inside, leaves also at 1.5 radii (quarter) and canopy above ball;
     * fabric rarely ({@code FuelBallTest}). Queue traversal ({@link Ignition})
     * if the charge {@code happened}. The caller holds the strike's {@code world.fire} ({@link BlastArea#rules}); none with
     * {@code doFireTick} off ({@link ua.zentix.incoming.strike.StrikeRules#fireBurnsOut}).
     */
    static void ignite(ServerLevel level, BlastArea area, BooleanSupplier happened, Vec3 pos, double fuelKg, Cause cause) {
        // with doFireTick off nothing is lit
        if (FuelBall.ballKg(fuelKg) <= 0 || !ua.zentix.incoming.strike.StrikeRules.fireBurnsOut(level)) return;
        StrikeWorld.get(level).impacts().add(level, new Ignition(area.retain(), happened, pos, FuelBall.ballKg(fuelKg), cause));
    }

    /**
     * Fuel-fireball traversal ({@link #ignite}) in {@link #PORTION}-cell work units: missile takes up to {@link
     * #FIREBALL_CELLS}, ~0.2 s server thread all at once. Portions span ticks under budget: missile fire appears
     * over tens of ticks, not one.
     */
    static final class Ignition implements UnitQueue.Job {
        private final BlastArea area;
        private final BooleanSupplier happened;
        private final Vec3 pos;
        private final double ballKg;
        private final Cause cause;
        /** Ball path calculated in first work unit when world wind matches visible ball. */
        private FuelBall.Sweep ball;
        private final Cells seen = new Cells();
        /** Fuel blocks whose burning is decided: once for each. */
        private final Cells decided = new Cells();
        /** Near-to-far by air distance ({@link #FIREBALL_CELLS}), and beside each cell its exposure. */
        private final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        private final DoubleArrayFIFOQueue pulse = new DoubleArrayFIFOQueue();
        /** Starting cell height: below it traversal runs even above column ceilings ({@link #ceiling}). */
        private int startY;
        /** Column traversal ceiling ({@link #ceiling}). */
        private final Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
        private int cells;

        Ignition(BlastArea area, BooleanSupplier happened, Vec3 pos, double ballKg, Cause cause) {
            this.area = area;
            this.happened = happened;
            this.pos = pos;
            this.ballKg = ballKg;
            this.cause = cause;
        }

        @Override
        public boolean ready(ServerLevel level) {
            return area.ready(level);
        }

        @Override
        public int unitKind() {
            return ImpactCost.Kind.GROUND.ordinal();
        }

        @Override
        public boolean step(ServerLevel level) {
            long t0 = System.nanoTime();
            int done = ball == null ? start(level) : portion(level);
            area.record(level, ImpactCost.Kind.GROUND, System.nanoTime() - t0, done);
            return !queue.isEmpty() && cells < FIREBALL_CELLS;
        }

        /** Ball path and first cell; claim-canceled explosion does not ignite. */
        private int start(ServerLevel level) {
            Air air = Air.of(level);
            double alpha = Stability.alpha(air.stability()), u = air.wind().at(10, alpha);
            ball = FuelBall.Sweep.of(ballKg, 0, u * air.wind().x(), u * air.wind().z(), alpha);
            BlockPos start = BlockPos.containing(pos);
            if (!happened.getAsBoolean() || !Terrain.ready(level, start)) return 0;
            if (!passes(level, start, level.getBlockState(start))) start = start.above();
            startY = start.getY();
            seen.add(start);
            pulse.enqueue(exposure(ball, pos, start));
            queue.enqueue(start.asLong());
            return portion(level);
        }

        /** Traverse up to {@link #PORTION} cells; return count. */
        private int portion(ServerLevel level) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
            List<BlockPos> lights = new ArrayList<>();
            int done = 0;
            while (!queue.isEmpty() && cells < FIREBALL_CELLS && done < PORTION) {
                p.set(queue.dequeueLong());
                double q = pulse.dequeueDouble();
                if (!level.isInWorldBounds(p)) continue;
                LevelChunk chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
                if (chunk == null || !passes(level, p, chunk.getBlockState(p))) continue;
                cells++;
                done++;
                for (Direction dir : DIRECTIONS) {
                    n.setWithOffset(p, dir);
                    // most neighbours lie in the cell's own chunk
                    LevelChunk at = chunk.getPos().x == n.getX() >> 4 && chunk.getPos().z == n.getZ() >> 4 ? chunk
                            : level.getChunkSource().getChunkNow(n.getX() >> 4, n.getZ() >> 4);
                    if (at == null) continue;
                    BlockState s = at.getBlockState(n);
                    if (!s.isAir() && s.isFlammable(level, n, dir.getOpposite()) && decided.add(n)) {
                        double share = Warheads.soaked(level, n) ? 0 : PulseIgnition.share(q, fuel(level, n, s, dir.getOpposite()));
                        if (share > 0 && level.random.nextDouble() < share) lights.add(n.immutable());
                    }
                    if (!seen.add(n) || n.getY() > startY && n.getY() > ceiling(level, n.getX(), n.getZ())) continue;
                    double qn = exposure(ball, pos, n);
                    if (qn < PulseIgnition.FLOOR) continue;
                    pulse.enqueue(qn);
                    queue.enqueue(n.asLong());
                }
            }
            // one question to the claims for all of them
            area.claims().filter(level, lights);
            for (BlockPos at : lights) Fires.light(level, at, cause);
            return done;
        }

        /**
         * Above column/neighbors' highest block ({@link Heightmap.Types#MOTION_BLOCKING}, leaves included), air
         * touches no face; do not traverse there. Missile ball rises 26 m, sky above has hundreds of thousands of
         * cells above {@link PulseIgnition#FLOOR} but no fuel. Air connectivity remains: strip over wall top,
         * down wall into yard/window. At/below burst height include all ({@link #startY}), otherwise airburst
         * over roof hole disconnected from ground below (review #467).
         */
        private int ceiling(ServerLevel level, int x, int z) {
            long key = (long) x << 32 | (z & 0xFFFFFFFFL);
            int known = tops.getOrDefault(key, Integer.MIN_VALUE);
            if (known != Integer.MIN_VALUE) return known;
            int top = Terrain.height(level, Heightmap.Types.MOTION_BLOCKING, x, z);
            for (Direction d : Direction.Plane.HORIZONTAL) top = Math.max(top, Terrain.height(level, Heightmap.Types.MOTION_BLOCKING, x + d.getStepX(), z + d.getStepZ()));
            tops.put(key, top);
            return top;
        }

        @Override
        public void end(ServerLevel level) {
            area.release(level);
        }

        @Override
        public String describe() {
            return "Fuel fireball at " + Mth.floor(pos.x) + " " + Mth.floor(pos.y) + " " + Mth.floor(pos.z);
        }
    }

    /** A set of cells, a bit for each, by sections: a ball looks at a hundred thousand, and the next is mostly in the same section. */
    private static final class Cells {
        private final Long2ObjectOpenHashMap<long[]> sections = new Long2ObjectOpenHashMap<>();
        private long last;
        private long[] bits;

        /** Whether it was not in the set yet. */
        boolean add(BlockPos p) {
            long section = SectionPos.asLong(p);
            if (bits == null || section != last) {
                last = section;
                bits = sections.computeIfAbsent(section, k -> new long[64]);
            }
            int cell = SectionPos.sectionRelativePos(p);
            boolean fresh = (bits[cell >> 6] & 1L << cell) == 0;
            bits[cell >> 6] |= 1L << cell;
            return fresh;
        }
    }

    /** Exposure of {@code ball} from blast {@code pos} at cell {@code at} center, cal/cm². */
    private static double exposure(FuelBall.Sweep ball, Vec3 pos, BlockPos at) {
        return ball.exposure(at.getX() + 0.5 - pos.x, at.getY() + 0.5 - pos.y, at.getZ() + 0.5 - pos.z);
    }

    /** Vanilla ignition spread rate above which untagged fuel counts as thin, like grass. */
    static final int THIN_SPREAD = 60;

    /** How exposure ignites {@code s} at {@code at} ({@code face} toward ball). */
    static PulseIgnition.Fuel fuel(ServerLevel level, BlockPos at, BlockState s, Direction face) {
        if (s.is(ModTags.PULSE_LEAVES)) return PulseIgnition.Fuel.LEAVES;
        if (s.is(ModTags.PULSE_PAPER)) return PulseIgnition.Fuel.PAPER;
        if (s.is(ModTags.PULSE_GRASS)) return PulseIgnition.Fuel.GRASS;
        if (s.is(ModTags.PULSE_FABRIC)) return PulseIgnition.Fuel.FABRIC;
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.PLANKS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_STAIRS)
                || s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS)) {
            return PulseIgnition.Fuel.SOLID;
        }
        return s.getFireSpreadSpeed(level, at, face) >= THIN_SPREAD ? PulseIgnition.Fuel.GRASS : PulseIgnition.Fuel.SOLID;
    }

    private static boolean passes(ServerLevel level, BlockPos p, BlockState s) {
        return s.isAir() || s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }
}
