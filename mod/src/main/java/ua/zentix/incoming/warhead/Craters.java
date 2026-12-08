package ua.zentix.incoming.warhead;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.claim.BlockGate;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.FuelFireball;
import ua.zentix.incoming.nuclear.model.PulseIgnition;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.nuclear.world.CraterJob;
import ua.zentix.incoming.util.Air;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.UnitQueue;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Ground effects after charge wave: conventional crater ({@link CraterModel#chargeRadius}) and tank-fuel fireball
 * ignition ({@link FuelFireball}). Each is a separate impact-queue work unit after main explosion; crater fuel is
 * {@link FuelFires}.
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
     * Crater of {@code tntKg} kg TNT at {@code pos}: same bowl/rim as nuclear ({@link CraterJob#digColumn}),
     * ground only; wave breaks structures above. Sub-block bowl uses randomly added whole blocks (mean volume
     * follows law: Lancet/Grad yield a one-block hole or none). No crater if burst is higher above ground than
     * crater depth (roof, floor). Returns columns checked.
     */
    static int dig(ServerLevel level, BlockGate gate, Vec3 pos, double tntKg, GroundMaterial mat, long seed) {
        CraterModel.Soil soil = mat.soil();
        return dig(level, gate, pos, CraterModel.chargeRadius(tntKg, soil), CraterModel.chargeDepth(tntKg, soil), mat, RandomSource.create(seed));
    }

    /**
     * Crater at {@code pos}, {@code rc} radius/{@code depth} depth in blocks (same bowl/rim). Returns columns
     * checked.
     */
    static int dig(ServerLevel level, BlockGate gate, Vec3 pos, double rc, double depth, GroundMaterial mat) {
        return dig(level, gate, pos, rc, depth, mat, level.random);
    }

    private static int dig(ServerLevel level, BlockGate gate, Vec3 pos, double rc, double depth, GroundMaterial mat, RandomSource random) {
        if (depth <= 0) return 0;
        int cx = Mth.floor(pos.x), cz = Mth.floor(pos.z);
        if (!Terrain.neighbourhoodReady(level, cx >> 4, cz >> 4)) return 0;
        int top = Terrain.height(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        int ground = CraterJob.naturalSurface(level, cx, cz, top);
        ground = SurfaceBlocks.excavationTop(level, cx, cz, ground, top, pos.y);
        if (!CraterModel.digs(depth, pos.y - ground)) return 0;
        double outer = 2 * rc + 1;
        CraterJob.Profile profile = new CraterJob.Profile() {
            @Override
            public double depth(double r) {
                return CraterModel.bowl(r, rc, depth);
            }

            @Override
            public double rim(double r) {
                return CraterModel.rim(r, rc, depth);
            }
        };
        double phase = random.nextDouble() * Math.PI * 2;
        int n = Mth.ceil(outer), columns = 0;
        for (int x = cx - n; x <= cx + n; x++) {
            for (int z = cz - n; z <= cz + n; z++) {
                if (!Terrain.neighbourhoodReady(level, x >> 4, z >> 4)) continue;
                CraterJob.digColumn(level, x, z, pos, outer, phase, profile, mat.debris(), null, CraterJob.Mode.DIG, random, gate);
                columns++;
            }
        }
        return columns;
    }

    /**
     * Fuel-fireball fire: {@code fuelKg} kg at impact, {@link FuelFireball#ballKg} burning as 5.8·M^⅓ m diameter
     * ball, same visible ball ({@link FuelFireball.Sweep}: grows from ground, rises to 0.75·D, drifts with world
     * wind). Exposure at site integrates ball over entire burn ({@link FuelFireball.Sweep#exposure}): full
     * surface flux inside, lower outside. Former server ball was a stationary D/2 hemisphere at impact with full
     * exposure inside: ignored canopy above risen ball, burned all grass left early in burn (BLASTSEQ D18). Air
     * traversal from impact while exposure ≥ {@link PulseIgnition#FLOOR} (no ball behind surviving wall); each
     * fuel face reached gets one decision per block: exposure ignites thin fuels by threshold share ({@link
     * PulseIgnition#share}: leaves, paper, grass, fabric via {@code pulse_*}; untagged mod blocks readily ignited
     * by vanilla, spread ≥ {@link #THIN_SPREAD}, as grass, ⚠ approximation); fuel rain falls on is wet and does not ignite
     * ({@link Warheads#soaked}). Thick wood does not ignite: seconds
     * heat less than a millimeter. Crater fuel ({@link FuelFireball#POOL_SHARE}) burns on blocks where it settles
     * ({@link FuelFires}); wood it flows to ignites by game rules.
     * <p>
     * Fire on fuel itself ({@link #light}): shapeless plants (grass/flowers) burn in place; solid fuel has flame
     * in adjacent air if vanilla fire attaches to it (above its top or without solid floor), rather than standing
     * on nearby stone/sand. At Shahed impact, one fifth dry grass and three quarters foliage ignite, less toward
     * edge; missile almost all grass/leaves inside, leaves also at 1.5 radii (quarter) and canopy above ball;
     * fabric rarely ({@code FuelFireballTest}). Queue traversal ({@link Ignition}) after {@code after} explosions
     * if explosion {@code happened}. The caller holds the strike's {@code world.fire} ({@link BlastArea#rules}); none with
     * {@code doFireTick} off ({@link ua.zentix.incoming.strike.StrikeRules#fireBurnsOut}).
     */
    static void ignite(ServerLevel level, BlastArea area, List<StagedExplosion> after, BooleanSupplier happened, Vec3 pos, double fuelKg) {
        // the ball lights ordinary game fire: with doFireTick off it would stand forever
        if (FuelFireball.ballKg(fuelKg) <= 0 || !ua.zentix.incoming.strike.StrikeRules.fireBurnsOut(level)) return;
        StrikeWorld.get(level).impacts().add(level, new Ignition(area.retain(), after, happened, pos, FuelFireball.ballKg(fuelKg)));
    }

    /**
     * Fuel-fireball traversal ({@link #ignite}) in {@link #PORTION}-cell work units: missile takes up to {@link
     * #FIREBALL_CELLS}, ~0.2 s server thread all at once. Portions span ticks under budget: missile fire appears
     * over tens of ticks, not one.
     */
    static final class Ignition implements UnitQueue.Job {
        private final BlastArea area;
        private final List<StagedExplosion> after;
        private final BooleanSupplier happened;
        private final Vec3 pos;
        private final double ballKg;
        /** Ball path calculated in first work unit when world wind matches visible ball. */
        private FuelFireball.Sweep ball;
        /** Air-cell exposure calculated once on traversal insertion. */
        private final Long2DoubleOpenHashMap pulse = new Long2DoubleOpenHashMap();
        private final LongOpenHashSet seen = new LongOpenHashSet();
        /** Fuel-block decision: ignition (once per block), whether fire already placed. */
        private final Long2BooleanOpenHashMap burns = new Long2BooleanOpenHashMap();
        private final LongOpenHashSet lit = new LongOpenHashSet();
        /** Near-to-far by air distance ({@link #FIREBALL_CELLS}). */
        private final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        /** Starting cell height: below it traversal runs even above column ceilings ({@link #ceiling}). */
        private int startY;
        /** Column traversal ceiling ({@link #ceiling}). */
        private final Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
        private int cells;

        Ignition(BlastArea area, List<StagedExplosion> after, BooleanSupplier happened, Vec3 pos, double ballKg) {
            this.area = area;
            this.after = after;
            this.happened = happened;
            this.pos = pos;
            this.ballKg = ballKg;
        }

        @Override
        public boolean ready(ServerLevel level) {
            return area.ready(level);
        }

        @Override
        public boolean blocked() {
            return Warheads.pending(after);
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
            ball = FuelFireball.Sweep.of(ballKg, 0, u * air.wind().x(), u * air.wind().z(), alpha);
            BlockPos start = BlockPos.containing(pos);
            if (!happened.getAsBoolean() || !Terrain.ready(level, start)) return 0;
            if (!passes(level, start, level.getBlockState(start))) start = start.above();
            startY = start.getY();
            seen.add(start.asLong());
            pulse.put(start.asLong(), exposure(ball, pos, start));
            queue.enqueue(start.asLong());
            return portion(level);
        }

        /** Traverse up to {@link #PORTION} cells; return count. */
        private int portion(ServerLevel level) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
            int done = 0;
            while (!queue.isEmpty() && cells < FIREBALL_CELLS && done < PORTION) {
                p.set(queue.dequeueLong());
                if (!level.isInWorldBounds(p) || !Terrain.ready(level, p)) continue;
                BlockState here = level.getBlockState(p);
                if (!passes(level, p, here)) continue;
                cells++;
                done++;
                double q = pulse.get(p.asLong());
                for (Direction dir : DIRECTIONS) {
                    n.setWithOffset(p, dir);
                    if (!Terrain.ready(level, n)) continue;
                    BlockState s = level.getBlockState(n);
                    if (s.isFlammable(level, n, dir.getOpposite())) {
                        long key = n.asLong();
                        if (!burns.containsKey(key)) {
                            double share = Warheads.soaked(level, n) ? 0 : PulseIgnition.share(q, fuel(level, n, s, dir.getOpposite()));
                            burns.put(key, share > 0 && level.random.nextDouble() < share);
                        }
                        if (burns.get(key) && !lit.contains(key) && light(level, area.claims(), p, here, n.immutable(), s, dir)) lit.add(key);
                    }
                    if (seen.add(n.asLong())) {
                        if (n.getY() > startY && n.getY() > ceiling(level, n.getX(), n.getZ())) continue;
                        double qn = exposure(ball, pos, n);
                        if (qn < PulseIgnition.FLOOR) continue;
                        pulse.put(n.asLong(), qn);
                        queue.enqueue(n.asLong());
                    }
                }
            }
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

    /** Exposure of {@code ball} from blast {@code pos} at cell {@code at} center, cal/cm². */
    private static double exposure(FuelFireball.Sweep ball, Vec3 pos, BlockPos at) {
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

    /**
     * Fire on {@code fuel} ({@code s}) whose face meets fireball air {@code air} ({@code here}) from {@code dir}:
     * no collision shape means fire in place (vanilla also burns it this way); otherwise fire in air cell only if
     * attached to fuel beneath or with no floor (wall fire). No fire over stone, sand, rails beside fuel: vanilla
     * fire with solid floor renders on floor and would burn sand. Returns whether placed.
     */
    private static boolean light(ServerLevel level, BlockGate gate, BlockPos air, BlockState here, BlockPos fuel, BlockState s, Direction dir) {
        // Shapeless plant (grass, flowers, crops, sugar cane): vanilla-style fire in place.
        if (s.getCollisionShape(level, fuel).isEmpty() && s.getFluidState().isEmpty()) return gate.allows(level, fuel) && Warheads.igniteIn(level, fuel);
        if (!here.isAir()) return false;
        BlockPos below = air.below();
        if (dir != Direction.DOWN && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) return false;
        BlockPos at = air.immutable();
        return gate.allows(level, at) && Warheads.igniteAt(level, at);
    }

    private static boolean passes(ServerLevel level, BlockPos p, BlockState s) {
        return s.isAir() || s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }
}
