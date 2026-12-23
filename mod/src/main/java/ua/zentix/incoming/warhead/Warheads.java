package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.strike.StrikeRules;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.claim.Writes;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.FuelFireball;
import ua.zentix.incoming.nuclear.model.GroundShock;
import ua.zentix.incoming.nuclear.model.HearingModel;
import ua.zentix.incoming.nuclear.world.ColumnScar;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.registry.ModDataMaps;
import ua.zentix.incoming.registry.ModParticles;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.strike.StrikeClouds;
import ua.zentix.incoming.strike.StrikeOwner;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.Timeline;
import ua.zentix.incoming.strike.ImpactWork;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.nuclear.world.CraterJob;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.base.api.UnitQueue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Warheads. Server timeline handles destruction/damage: main vanilla {@link Explosion} (claims respected, Sable
 * pushes craft itself), crater, crater fuel, glass, debris, casing fragments, sonic-speed blast wave. Client builds all
 * visuals/sound from {@link S2C.Blast}: particles, flash, distance-delayed sound, shake.
 */
public final class Warheads {
    /** Sound/blast front: 343 m/s = 17.15 blocks/tick. */
    public static final double FRONT_SPEED = BlastModel.SOUND_SPEED / 20;

    /** Whose wiring a strike's consequences follow ({@code Consequences}). */
    public static final net.minecraft.resources.ResourceLocation ORIGIN = Incoming.id("strike");

    private Warheads() {}

    // ---------------------------------------------------------------- entry

    public static void detonate(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity projectile, @Nullable UUID owner) {
        detonate(level, weapon, pos, projectile, owner, null);
    }

    /** Same, as order round {@code round}'s impact: its impact work lasts while this blast's jobs run ({@link ImpactWork}). */
    public static void detonate(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity projectile, @Nullable UUID owner, @Nullable RoundRef round) {
        detonate(level, weapon, pos, projectile, owner, round, List.of());
    }

    /**
     * Same, after the body punched through {@code holed} blocks on its way from first contact to the burst ({@link
     * ContactPath}): they break with the explosion.
     */
    public static void detonate(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity projectile, @Nullable UUID owner, @Nullable RoundRef round,
                                List<BlockPos> holed) {
        long t0 = System.nanoTime();
        StrikeWorld world = StrikeWorld.get(level);
        world.add(new SurfaceBlast(level, weapon, pos, projectile, owner, level.random.nextLong(), impact(round, owner, weapon), holed, null));
        world.impactCost().step(System.nanoTime() - t0);
    }

    /** Same complete surface impact with a fixed source seed, for reproducible fixtures; no world RNG reseeding. */
    public static void testDetonate(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity projectile, long seed) {
        testDetonate(level, weapon, pos, projectile, seed, List.of());
    }

    /** Same, after the body punched through {@code holed} blocks ({@link ContactPath}). */
    public static void testDetonate(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity projectile, long seed, List<BlockPos> holed) {
        StrikeWorld.get(level).add(new SurfaceBlast(level, weapon, pos, projectile, null, seed, null, holed, null));
    }

    /**
     * Tests and the dev hit command: a body's contact burst at {@code pos} after {@code holed} ({@link ContactPath#burst}),
     * with no projectile entity, its {@code heading} as the warhead axis a projectile supplies ({@link #axis}).
     */
    public static void detonateHeading(ServerLevel level, WeaponType weapon, Vec3 pos, List<BlockPos> holed, Vec3 heading) {
        StrikeWorld.get(level).add(new SurfaceBlast(level, weapon, pos, null, null, level.random.nextLong(), null, holed, heading));
    }

    /**
     * Bunker-buster entered ground at {@code speed} m/s: no explosion (delay fuze), body-ground impact. Clients
     * get entry ejecta dust/impact sound; nearby players get ground impulse from impact energy.
     */
    public static void bunkerEntry(ServerLevel level, Vec3 point, double speed, @Nullable Entity bomb, @Nullable UUID owner) {
        long t0 = System.nanoTime();
        GroundMaterial mat = GroundMaterial.sample(level, BlockPos.containing(point));
        double hit = BunkerImpact.equivalentTnt(WeaponSpec.BUNKER.payload().article().dryMass(), speed);
        double reach = Math.max(IncomingConfig.SERVER.farRange.get(), Math.min(IncomingConfig.FAR_RANGE_MAX,
                HearingModel.audibleRangeM(BunkerImpact.airTnt(hit))));
        StrikeClouds.send(level, point, reach, new S2C.BunkerImpact(point, mat.ordinal(), (float) speed));
        // Estimate: use equal TNT energy for the kinetic contact pulse; this is not a measured impact spectrum.
        // TM coupling is applied once to the full source energy, not again after subtracting its airborne share.
        quake(level, new S2C.Quake(point, hit, 0, mat.ordinal(), level.getGameTime()));
        StrikeWorld.get(level).impactCost().step(System.nanoTime() - t0);
    }

    /**
     * Ground source, not a command to shake now. GroundShock decides the perceptible recipient range; the client
     * computes arrival and motion for its own position. In loose ground it may arrive AFTER the air front.
     */
    static void quake(ServerLevel level, S2C.Quake event) {
        S2C.Quake.Ground source = event.source().orElseThrow();
        double reach = GroundShock.feltRangeM(source.model());
        if (!(reach > 0)) return;
        for (ServerPlayer p : level.players()) {
            if (p.position().distanceTo(source.pos()) <= reach) PacketDistributor.sendToPlayer(p, event);
        }
    }

    /** Underground bunker-buster detonation. */
    public static void bunker(ServerLevel level, Vec3 pos, Vec3 entry, @Nullable Entity bomb, @Nullable UUID owner) {
        bunker(level, pos, entry, bomb, owner, null);
    }

    /** Same, as order round {@code round}'s impact ({@link ImpactWork}). */
    public static void bunker(ServerLevel level, Vec3 pos, Vec3 entry, @Nullable Entity bomb, @Nullable UUID owner, @Nullable RoundRef round) {
        long t0 = System.nanoTime();
        StrikeWorld world = StrikeWorld.get(level);
        world.add(new BunkerBlast(level, pos, entry, bomb, owner, impact(round, owner, WeaponType.BUNKER)));
        world.impactCost().step(System.nanoTime() - t0);
    }

    // ---------------------------------------------------------------- shared helpers

    private static ImpactWork.@Nullable Impact impact(@Nullable RoundRef round, @Nullable UUID owner, WeaponType weapon) {
        return round == null ? null : new ImpactWork.Impact(round, owner, weapon);
    }

    /**
     * World read reach of vanilla {@code power} blast: rays attenuate within 1.3·power / 0.225 steps of 0.3
     * blocks (≈1.73·power); damage searches entities within 2·power, visibility ray to each.
     */
    public static double reach(float power) {
        return power * 2 + 1;
    }

    /**
     * Run world-reading action within {@code reach} of {@code centre} (vanilla blast) once ready: immediately if
     * ready, otherwise after {@link BlastArea} background load. Unready reads load synchronously in tick;
     * secondary salvo burst at loaded-world edge stalled 1.2 s.
     */
    public static void whenReady(ServerLevel level, Vec3 centre, double reach, Consumer<ServerLevel> action) {
        whenReady(level, centre, reach, action, null);
    }

    /** Same, as part of round {@code impact}'s impact work while it waits ({@link ImpactWork}). */
    public static void whenReady(ServerLevel level, Vec3 centre, double reach, Consumer<ServerLevel> action, ImpactWork.@Nullable Impact impact) {
        if (Terrain.readyAround(level, centre, reach)) {
            action.accept(level);
        } else {
            StrikeWorld.get(level).add(new Deferred(BlastArea.hold(level, centre, reach, impact), action));
        }
    }

    /**
     * Vanilla blast without sound/particles (client supplies delayed sound/visual): TNT destruction rules, custom
     * damage type (“airstrike victim”), claims/Sable normal. Impact-queue work units ({@link StagedExplosion})
     * under shared tick budget, ready chunks only.
     *
     * @param area timeline area covering this explosion, or null to acquire own
     * @param after explosions required to finish first (main strike); remove blocks once same-area/same-tick
     * explosions selected rays/damaged entities ({@link BlastArea#peersPicking})
     */
    static StagedExplosion explode(ServerLevel level, @Nullable BlastArea area, List<StagedExplosion> after, Vec3 at, float power,
                                   boolean fire, @Nullable Entity direct, @Nullable UUID owner, @Nullable ExplosionDamageCalculator calculator) {
        BlastArea held = area != null ? area.retain() : BlastArea.hold(level, at, reach(power));
        boolean blocks = held.rules().blockDamage();
        boolean burns = fire && held.rules().fire();
        StagedExplosion job = new StagedExplosion(held, after, at, power, burns, blocks, direct, owner, calculator);
        held.queued(job, level.getGameTime());
        StrikeWorld.get(level).impacts().add(level, job);
        return job;
    }

    /**
     * Tests: nondestructive blast (ray selection visible in {@code ExplosionEvent.Detonate}), {@code
     * level.random} seeded {@code seed} before rays, vanilla {@code explode()} or own {@code raysPerUnit} loop.
     */
    public static Probe testRays(ServerLevel level, Vec3 at, float power, @Nullable ExplosionDamageCalculator calculator, long seed,
                                 boolean vanilla, int raysPerUnit) {
        StagedExplosion job = new StagedExplosion(BlastArea.hold(level, at, reach(power)), List.of(), at, power, false, false, null, null, calculator);
        job.seed = seed;
        job.forceVanilla = vanilla;
        job.raysPerUnit = raysPerUnit;
        StrikeWorld.get(level).impacts().add(level, job);
        return new Probe(job);
    }

    /**
     * Tests: blast (destruction {@code blocks}), vanilla {@code explode()} ({@code vanilla}, like craft) or own
     * loop, block portions on {@code clock} with {@code portionNanos} deadline.
     */
    public static Probe testBlast(ServerLevel level, Vec3 at, float power, boolean blocks, boolean vanilla, LongSupplier clock,
                                  long portionNanos) {
        StagedExplosion job = new StagedExplosion(BlastArea.hold(level, at, reach(power)), List.of(), at, power, false, blocks, null, null, null);
        job.forceVanilla = vanilla;
        job.clock = clock;
        job.portionNanos = portionNanos;
        StrikeWorld.get(level).impacts().add(level, job);
        return new Probe(job);
    }

    /**
     * Tests: collapse ({@link StrikeCollapse}) after removals the test made itself ({@code removedAt}: {@link BlockPos#asLong},
     * {@code removedWas}: states before), fall portions on {@code clock}.
     */
    public static CollapseProbe testCollapse(ServerLevel level, Vec3 centre, double reach, it.unimi.dsi.fastutil.longs.LongArrayList removedAt,
                                             List<BlockState> removedWas, LongSupplier clock) {
        BlastArea area = BlastArea.hold(level, centre, reach);
        area.trackCollapse(level, List.of(), centre);
        for (int i = 0; i < removedAt.size(); i++) area.recordRemoved(removedAt.getLong(i), removedWas.get(i));
        StrikeCollapse job = new StrikeCollapse(area, List.of(), centre);
        area.release(level);
        job.clock = clock;
        StrikeWorld.get(level).impacts().add(level, job);
        return new CollapseProbe(job);
    }

    /** Tests: result of {@link #testCollapse}. */
    public static final class CollapseProbe {
        private final StrikeCollapse job;

        private CollapseProbe(StrikeCollapse job) {
            this.job = job;
        }

        public boolean done() {
            return job.stats.finished;
        }

        /** Blocks the collapse dropped. */
        public int fell() {
            return job.stats.dropped;
        }

        public int liveRubble() {
            return job.stats.live;
        }

        public int directRubble() {
            return job.stats.direct;
        }

        public int portions() {
            return job.stats.portions;
        }

        public int largestPortion() {
            return job.stats.largestPortion;
        }

        /** Plans made again after the world changed under one. */
        public int replans() {
            return job.stats.replans;
        }

        /** Blocks a plan had already dropped when it was found stale. */
        public int droppedByStalePlans() {
            return job.stats.droppedByStale;
        }

        /** Run {@code r} on the server thread when the solve is in and before anything falls (tests: change the world then). */
        public void beforeFall(Runnable r) {
            job.beforeFall = r;
        }
    }

    /** Tests: result of {@link #testBlast} or {@link #testRays}. */
    public static final class Probe {
        private final StagedExplosion job;

        private Probe(StagedExplosion job) {
            this.job = job;
        }

        public boolean done() {
            return job.done();
        }

        /** Used vanilla {@code explode()} (craft nearby or requested). */
        public boolean vanilla() {
            return job.vanilla();
        }

        /** Still selecting rays/damaging entities (not removing world blocks). */
        public boolean picking() {
            return job.picking();
        }

        /** Vanilla path handed damage to mod: own units hit {@code Detonate} entities, not {@code explode()} loop. */
        public boolean handedDamage() {
            return job.handedDamage();
        }

        /** World block portions. */
        public int portions() {
            return job.portions;
        }

        /** Largest portion, blocks. */
        public int largestPortion() {
            return job.largestPortion;
        }

        /** Blocks exceeding {@code SLOW_BLOCK_NANOS} per blast. */
        public int slowBlocks() {
            return job.slowBlocks();
        }

        /** Obstacle-breach removals ({@link SlabBreach}). */
        public int breached() {
            return job.breached;
        }

        /** Share of the charge's gases in its room: 1 around the charge, the breaching rays' share behind a breach; 0 none. */
        public double roomGasShare() {
            return job.roomGasShare();
        }
    }

    /** {@code ExplosionEvent.Detonate}, {@code HIGHEST}: a craft blast's block list before claim handlers edit it. */
    public static void onDetonateFirst(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        StagedExplosion.onDetonateFirst(event);
    }

    /** {@code ExplosionEvent.Detonate}, {@code LOWEST}: vanilla craft-blast damage handed to mod units. */
    public static void onDetonate(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        StagedExplosion.onDetonate(event);
    }

    /** Whether all {@code after} explosions finished. */
    static boolean pending(List<StagedExplosion> after) {
        for (StagedExplosion e : after) if (!e.done()) return true;
        return false;
    }

    /**
     * One impact work unit queued after {@code after} explosions (main strike), when {@code area} ready.
     *
     * @param work completed count (blocks/debris) for measurement
     */
    static void unit(ServerLevel level, BlastArea area, List<StagedExplosion> after, ImpactCost.Kind kind, String what,
                     ToIntFunction<ServerLevel> work) {
        StrikeWorld.get(level).impacts().add(level, new Unit(area.retain(), after, kind, what, work));
    }

    private record Unit(BlastArea area, List<StagedExplosion> after, ImpactCost.Kind kind, String what,
                        ToIntFunction<ServerLevel> work) implements UnitQueue.Job {
        @Override
        public boolean ready(ServerLevel level) {
            return area.ready(level);
        }

        @Override
        public boolean blocked() {
            return pending(after);
        }

        @Override
        public int unitKind() {
            return kind.ordinal();
        }

        @Override
        public boolean step(ServerLevel level) {
            long t0 = System.nanoTime();
            int n = work.applyAsInt(level);
            area.record(level, kind, System.nanoTime() - t0, n);
            return false;
        }

        @Override
        public void end(ServerLevel level) {
            area.release(level);
        }

        @Override
        public String describe() {
            Vec3 c = area.centre();
            return what + " at " + Mth.floor(c.x) + " " + Mth.floor(c.y) + " " + Mth.floor(c.z);
        }
    }

    /**
     * Deferred blast ({@link #whenReady}) area wait: ticket loads in seconds; after 5 minutes (world not
     * loading), cancel.
     */
    public static final int DEFERRED_GIVE_UP_TICKS = 6000;

    /** Blast awaiting area readiness ({@link #whenReady}). */
    private static final class Deferred implements Timeline {
        private final BlastArea area;
        private final Consumer<ServerLevel> action;
        private int waited;

        Deferred(BlastArea area, Consumer<ServerLevel> action) {
            this.area = area;
            this.action = action;
        }

        @Override
        public boolean tick(ServerLevel level) {
            if (area.ready(level)) {
                action.accept(level);
                return false;
            }
            if (++waited < DEFERRED_GIVE_UP_TICKS) return true;
            Vec3 c = area.centre();
            Incoming.LOG.warn("Blast at {} {} {} cancelled: area did not load within {} ticks",
                    Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z), DEFERRED_GIVE_UP_TICKS);
            return false;
        }

        @Override
        public void end(ServerLevel level) {
            area.release(level);
        }
    }

    /**
     * Break all {@code tag} in box around {@code center} immediately, without queue ({@link Shatter}: ready
     * chunks only, no neighbor updates at loaded edge). Tests.
     *
     * @return broken blocks
     */
    public static int shatter(ServerLevel level, Vec3 center, int radius, int below, int above, TagKey<Block> tag) {
        return Shatter.now(level, center, Shatter.Box.around(center, radius, below, above, tag));
    }

    /**
     * Immediately shatter glass with surface {@code tntKg} kg TNT wave, no queue ({@link Shatter.Wave}). Tests.
     *
     * @return shattered glass count
     */
    public static int shatterGlass(ServerLevel level, Vec3 center, double tntKg) {
        return shatterGlass(level, center, tntKg, null);
    }

    /** {@link #shatterGlass}, collecting the glass sound sources sent into {@code sent} (tests). */
    public static int shatterGlass(ServerLevel level, Vec3 center, double tntKg, @Nullable List<S2C.Clatter> sent) {
        return Shatter.now(level, center, Shatter.Wave.of(center, tntKg), sent);
    }

    /** Glass-shattering reach of {@code tntKg} kg TNT wave, blocks. */
    public static double glassReach(double tntKg) {
        return Shatter.Wave.of(Vec3.ZERO, tntKg).radius();
    }

    /**
     * Ready-chunk margin around block changed without neighbor updates ({@link #EDGE_FLAGS}): block plus
     * Sable-read neighbors, one-block margin.
     */
    static final int EDGE = 2;
    /** Loaded-edge change: clients, no neighbor shapes/updates. */
    static final int EDGE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /**
     * Fire at block if air and survives. Require block chunk/all neighbors ready: {@code setBlock} updates
     * neighbors and chains farther (nearby door redstone check); Sable reads neighboring blocks ({@code
     * SableCommonEvents.handleBlockChange}), synchronously loading at edge.
     */
    static boolean igniteAt(ServerLevel level, BlockPos pos) {
        if (!Terrain.neighbourhoodReady(level, pos.getX() >> 4, pos.getZ() >> 4)) return false;
        return level.getBlockState(pos).isAir() && igniteIn(level, pos);
    }

    /**
     * Fire replacing {@code pos} contents (air or shapeless plant burned in place like vanilla), if survives;
     * same readiness as {@link #igniteAt}. Returns placed.
     */
    static boolean igniteIn(ServerLevel level, BlockPos pos) {
        if (!Terrain.neighbourhoodReady(level, pos.getX() >> 4, pos.getZ() >> 4)) return false;
        BlockState fire = BaseFireBlock.getState(level, pos);
        if (!fire.canSurvive(level, pos)) return false;
        ua.zentix.incoming.work.BlockLighting.changed(level, pos);
        level.setBlock(pos, fire, 11);
        return true;
    }

    // ================================================================ Shahed, missile, Grad, Lancet

    /**
     * Physical {@code tntKg} kg TNT charge explosion ({@link StagedExplosion}: Kinney–Graham wave, block
     * pressure–impulse curve, room gases, {@code BlastBody}) in impact-queue work units.
     */
    static StagedExplosion charge(ServerLevel level, BlastArea area, Vec3 at, double tntKg, SlabBreach.Placement placement,
                                  @Nullable Vec3 axis, @Nullable Entity direct, @Nullable UUID owner) {
        boolean blocks = area.rules().blockDamage();
        StagedExplosion job = new StagedExplosion(area.retain(), List.of(), at, tntKg, placement, axis, blocks, direct, owner);
        area.queued(job, level.getGameTime());
        StrikeWorld.get(level).impacts().add(level, job);
        return job;
    }

    /** Tests: physical {@code tntKg} kg TNT charge explosion with own area. */
    public static Probe testCharge(ServerLevel level, Vec3 at, double tntKg) {
        BlastArea area = BlastArea.hold(level, at, chargeReach(tntKg, 0));
        Probe probe = new Probe(charge(level, area, at, tntKg, SlabBreach.Placement.NONE, null, null, null));
        area.release(level);
        return probe;
    }

    /**
     * Tests: buried {@code tntKg} kg TNT (ground-penetrating bomb), wave/breach into voids ({@link SlabBreach});
     * area {@code reach} blocks (like bomb, not whole surface-wave reach).
     */
    public static Probe testBuriedCharge(ServerLevel level, Vec3 at, double tntKg, double reach) {
        return testPlaced(level, at, tntKg, SlabBreach.Placement.BURIED, reach);
    }

    /** Tests: {@code tntKg} kg TNT on face (warhead impact), area {@code reach}. */
    public static Probe testSurfaceCharge(ServerLevel level, Vec3 at, double tntKg, double reach) {
        return testSurfaceCharge(level, at, tntKg, reach, S2C.Blast.DOWN);
    }

    /** Tests: same with warhead impact {@code axis} (oblique/side wall hit). */
    public static Probe testSurfaceCharge(ServerLevel level, Vec3 at, double tntKg, double reach, Vec3 axis) {
        return testPlaced(level, at, tntKg, SlabBreach.Placement.SURFACE, reach, axis);
    }

    private static Probe testPlaced(ServerLevel level, Vec3 at, double tntKg, SlabBreach.Placement placement, double reach) {
        return testPlaced(level, at, tntKg, placement, reach, S2C.Blast.DOWN);
    }

    private static Probe testPlaced(ServerLevel level, Vec3 at, double tntKg, SlabBreach.Placement placement, double reach, Vec3 axis) {
        BlastArea area = BlastArea.hold(level, at, reach);
        Probe probe = new Probe(charge(level, area, at, tntKg, placement, axis, null, null));
        area.release(level);
        return probe;
    }

    /**
     * Impact-axis support for {@code tntKg} kg TNT contacting face at {@code at} ({@link SlabBreach#support}):
     * same breach-rule explosion as charge {@link StagedExplosion} (no calculator, power is break reach), but no
     * events, since it breaks nothing.
     */
    public static Optional<S2C.Blast.Support> support(ServerLevel level, Vec3 at, double tntKg, @Nullable Vec3 axis, @Nullable Entity direct) {
        Explosion e = new Explosion(level, direct, null, null, at.x, at.y, at.z, (float) StagedExplosion.breakReach(tntKg), false,
                Explosion.BlockInteraction.KEEP, ModParticles.NONE.get(), ModParticles.NONE.get(), ua.zentix.incoming.registry.ModSounds.SILENT);
        return SlabBreach.support(level, at, tntKg, axis, e, new ExplosionDamageCalculator());
    }

    /** Tests: open-field {@code psi}-threshold break reach of charge (lowest jitter), blocks. */
    public static double breakReach(double psi, double tntKg) {
        return StagedExplosion.reachFor(psi, tntKg);
    }

    /** Physical mod blast charge, kg TNT; 0 vanilla/other ({@code ExplosionEvent} handlers). */
    public static double chargeOf(Explosion e) {
        double kg = StagedExplosion.chargeOf(e);
        return kg > 0 ? kg : OwnExplosions.kg(e);
    }

    /** Game time a mod strike explosion's show ends ({@link StrikeShow}); {@link Long#MIN_VALUE} for vanilla/other explosions. */
    public static long showOf(ServerLevel level, Explosion e) {
        StrikeWorld.Live strike = strikeOf(level, e);
        return strike != null ? strike.show().getAsLong() : StagedExplosion.showOf(e);
    }

    /** World rules a mod strike explosion runs under ({@link ua.zentix.incoming.strike.StrikeRules}); null for vanilla/other explosions. */
    public static ua.zentix.incoming.strike.@Nullable StrikeRules rulesOf(ServerLevel level, Explosion e) {
        StrikeWorld.Live strike = strikeOf(level, e);
        return strike != null ? strike.rules() : StagedExplosion.rulesOf(e);
    }

    /** The strike whose charge the explosions library sets off with {@code e}; null: none of ours. */
    private static StrikeWorld.@Nullable Live strikeOf(ServerLevel level, Explosion e) {
        Cause cause = OwnExplosions.cause(e);
        return cause == null ? null : StrikeWorld.get(level).live().get(cause.event());
    }

    /**
     * Charge strike area: wave rays ({@link StagedExplosion#breakReach}), crater rim, fuel ball; farther bodies
     * damaged where world loaded.
     */
    static double chargeReach(double tntKg, double fuelKg) {
        double crater = 2 * CraterModel.chargeRadius(tntKg, CraterModel.Soil.WET) + 1;
        return Math.max(StagedExplosion.breakReach(tntKg), Math.max(crater, FuelFireball.diameter(FuelFireball.ballKg(fuelKg)) / 2)) + EDGE;
    }

    /**
     * Warhead impact axis: last projectile step; stationary (waiting area), nose direction; no projectile, down.
     */
    static Vec3 axis(@Nullable Entity projectile) {
        if (projectile == null) return S2C.Blast.DOWN;
        Vec3 v = projectile.getDeltaMovement();
        if (v.lengthSqr() < 1e-8) v = projectile.getLookAngle();
        return v.lengthSqr() < 1e-8 ? S2C.Blast.DOWN : v.normalize();
    }

    /** Tests: {@code weapon} warhead fragments from {@code at} with {@code axis}, no explosion/area. */
    public static FragmentStrike testFragments(ServerLevel level, WeaponType weapon, Vec3 at, Vec3 axis, long seed) {
        FragmentModel model = java.util.Objects.requireNonNull(FragmentModel.of(weapon.spec()), "weapon has no fragments");
        return FragmentStrike.queue(level, null, List.of(), () -> true, model, at, axis, seed, null, null,
                IncomingConfig.SERVER.shatterGlass.get(), IncomingConfig.SERVER.blockDamage.get());
    }

    /**
     * Warhead ground explosion: spec charge ({@link WeaponSpec#charge}) wave/gases/bodies (main explosion), then
     * conventional crater, tank-fuel ball ignition ({@link WeaponSpec#fuelAtImpact}), crater fuel as block fire
     * while burning (the fires library), debris, casing fragments ({@link FragmentStrike}), glass. No secondary
     * detonations/fire rings: only fuel/burning debris secondary effects.
     */
    static final class SurfaceBlast implements Timeline {
        private final WeaponType weapon;
        private final Vec3 pos;
        @Nullable
        private final Entity direct;
        /** Owner UUID: each damage names them as attacker while online ({@link StrikeOwner}). */
        @Nullable
        private final UUID owner;
        private final GroundMaterial mat;
        private final BlastArea area;
        /** The charge at a craft, by our own staged explosion; empty: the charge goes by the libraries ({@link #tick}). */
        private final List<StagedExplosion> main;
        private final Cause cause;
        /** The face the warhead stands on or in; null: it hangs in the air. */
        @Nullable
        private final S2C.Blast.Support face;
        private final List<BlockPos> holed;
        private boolean asked;
        /** What became of the charge; null: not known yet. */
        private Detonation.@Nullable Answer answer;
        /** The charge's last block has left the world. */
        private boolean gone;
        private int waited, after;

        SurfaceBlast(ServerLevel level, WeaponType weapon, Vec3 pos, @Nullable Entity direct, @Nullable UUID ownerId, long seed,
                     ImpactWork.@Nullable Impact impact, List<BlockPos> holed, @Nullable Vec3 heading) {
            this.weapon = weapon;
            this.pos = pos;
            WeaponSpec spec = weapon.spec();
            double held = chargeReach(spec.charge(), spec.fuelAtImpact());
            // Craft nearby: vanilla-ray craft explosion reads farther ({@code StagedExplosion.crafts}).
            float craft = StagedExplosion.craftPower(level, pos, spec.charge());
            if (craft > 0) held = Math.max(held, StagedExplosion.craftReach(craft));
            this.area = BlastArea.hold(level, pos, held, impact);
            try {
                this.direct = direct;
                this.owner = ownerId;
                this.mat = GroundMaterial.sample(level, BlockPos.containing(pos));
                int kind = switch (spec.blast()) {
                    case MISSILE -> S2C.Blast.MISSILE;
                    case ROCKET -> S2C.Blast.ROCKET;
                    case DRONE, NONE -> S2C.Blast.DRONE;
                };
                // Visible to far_range, audible while charge blast exceeds quiet-night background (HearingModel), capped
                // at server's far-data range.
                double reach = Math.max(IncomingConfig.SERVER.farRange.get(),
                        Math.min(IncomingConfig.FAR_RANGE_MAX, HearingModel.audibleRangeM(spec.charge())));
                this.reach = reach;
                this.born = level.getGameTime();
                this.seed = seed;
                this.axis = heading != null && heading.lengthSqr() > 1e-8 ? heading.normalize() : axis(direct);
                // Charge on craft: no crater/fuel ball, hull rather than ground. Projectile supplies craft impact point
                // already in world (StrikeProjectile: Craft.toWorld); also check craft whose bounds contain point.
                inPlots = Craft.inPlotGrid(level, new net.minecraft.world.level.ChunkPos(BlockPos.containing(pos)));
                onCraft = inPlots || !Craft.near(level, pos, 1).isEmpty();
                // Struck material and whether slab over void: same breach that will remove slab (client target visual).
                Optional<S2C.Blast.Support> support = onCraft || !(spec.charge() > 0) ? Optional.empty() : support(level, pos, spec.charge(), axis, direct);
                // the strike's show: until the cloud's apex and the end of its crater fuel
                boolean fuel = !onCraft && spec.fuelAtImpact() > 0 && !mat.isWater() && area.rules().fire() && StrikeRules.fireBurnsOut(level);
                int show = Math.max(StrikeShow.apexTicks(level), fuel ? StrikeShow.fuelTicks(spec, spec.pool().cells()) : 0);
                area.show(born + show);
                // the ground under the point before the crater: a late joiner's client builds the cloud over it, not over the crater
                StrikeClouds.send(level, pos, reach,
                        new S2C.Blast(kind, pos, mat.ordinal(), (float) pos.y, seed, Optional.ofNullable(direct).map(Entity::getUUID), weapon.id(), axis,
                                true, support, show, StrikeClouds.around(level, pos)), StrikeClouds.surface(level, pos));
                // Warhead bursts at impact face: breaches slab over void (SlabBreach); craft
                // hull is not world obstacle.
                main = onCraft && spec.charge() > 0 ? List.of(charge(level, area, pos, spec.charge(), SlabBreach.Placement.NONE, axis, direct, owner)) : List.of();
                this.holed = holed;
                this.face = support.orElse(null);
                area.struckBy(direct);
                StrikeRules may = area.rules();
                this.cause = StrikeWiring.cause(may, owner, direct == null ? null : direct.getType());
                StrikeWorld.get(level).live().put(cause.event(), new StrikeWorld.Live(may, area::show));
            } catch (RuntimeException e) {
                // a failed setup releases its own holder; jobs it already queued keep theirs (the round's impact work ends with the last)
                area.release(level);
                throw e;
            }
        }

        /** Explosion on Sable craft. */
        private final boolean onCraft;
        /** Explosion point in Sable plot grid (craft coordinates, not world). */
        private final boolean inPlots;
        /** Blast seed (also in packet): identical server/client fragments. */
        private final long seed;
        /** Blast/crater-fuel packet range, blocks; impact tick. */
        private final double reach;
        private final long born;
        /** Warhead axis, projectile impact heading. */
        private final Vec3 axis;

        /** The charge went off (a claim handler did not cancel it). */
        private boolean happened() {
            return onCraft ? !main.isEmpty() && main.getFirst().happened() : answer == Detonation.Answer.WENT_OFF;
        }

        @Override
        public boolean tick(ServerLevel level) {
            if (onCraft) {
                if (!main.isEmpty()) aftermath(level);
                return false;
            }
            if (!(weapon.spec().charge() > 0)) return false;
            if (!asked && !ask(level)) return ++waited < DEFERRED_GIVE_UP_TICKS;
            // the law of a large charge is counted beside the tick
            if (answer == null) return true;
            if (!happened()) return false;
            // the crater first: fuel runs into it, fragments and glass meet what the wave has left
            if (!gone) return ++waited < DEFERRED_GIVE_UP_TICKS;
            if (++after == 1) aftermath(level);
            // the ground is held until all that lost its support lies: the round's work ends and far terrain is told then
            return after < FALLS_AT_MOST && Destruction.falls(level, BlockPos.containing(pos), Mth.ceil(FALLS_WITHIN));
        }

        /** Sets the charge off once its ground is in memory. */
        private boolean ask(ServerLevel level) {
            if (!area.ready(level)) return false;
            asked = true;
            detonation(level).go(level, a -> answer = a, () -> gone = true);
            return true;
        }

        @Override
        public void stopping(ServerLevel level) {
            if (!asked && !onCraft && weapon.spec().charge() > 0) ask(level);
        }

        /** The charge as the explosions library takes it: on the face it struck, after what the body punched through. */
        private Detonation detonation(ServerLevel level) {
            DamageSource by = ModDamageTypes.source(level, ModDamageTypes.STRIKE, direct, StrikeOwner.online(level, owner));
            // the picture and the sound of a strike are our own ({@link S2C.Blast})
            double kg = weapon.spec().charge();
            // in the hole its own body has punched it is open on both sides
            if (face == null || holed.contains(BlockPos.containing(pos))) return Detonation.of(pos, kg, cause).flying(axis, holed).by(direct, by).unseen();
            Vec3 in = face.normal();
            double deep = Math.max(0, face.lift());
            // the struck point lies on the face, a hair outside it, and the charge so deep behind it
            Vec3 at = deep > 0 ? pos.subtract(in.scale(deep + SKIN)) : pos;
            return Detonation.of(at, kg, cause).flying(axis, holed).on(Direction.getNearest(in), deep).by(direct, by).unseen();
        }

        /** What follows the charge and is ours: fuel, wreck parts, fragments. */
        private void aftermath(ServerLevel level) {
            if (weapon.spec().fuelAtImpact() > 0 && !onCraft && area.rules().fire()) {
                Craters.ignite(level, area, main, this::happened, pos, weapon.spec().fuelAtImpact(), cause);
                // the rest runs into the crater and burns there
                FuelPool pool = weapon.spec().pool();
                if (!mat.isWater()) Consequences.of(cause).heat(level, new Heat.Fall(Heat.Fuel.LIQUID, FUEL_BURNS * pool.cells() * pool.seconds(), pos,
                        Math.sqrt(pool.cells() / Math.PI)), cause);
            }
            unit(level, area, main, ImpactCost.Kind.DEBRIS, "Debris",
                    l -> !happened() ? 0 : DebrisSpawner.blast(l, weapon, pos, mat, onCraft, area.rules(), owner));
            FragmentModel fragments = FragmentModel.of(weapon.spec());
            // In Sable plot grid, rays would hit craft blocks: fragments do not break craft.
            if (fragments != null && !inPlots) FragmentStrike.queue(level, area, main, this::happened, fragments, pos, axis, seed, direct, owner,
                    area.rules().shatterGlass(), area.rules().blockDamage());
            // elsewhere the explosions library breaks the windows its wave reaches
            if (onCraft && area.rules().shatterGlass()) Shatter.queue(level, area, main, pos, Shatter.Wave.of(pos, weapon.spec().charge()));
        }

        @Override
        public void end(ServerLevel level) {
            StrikeWorld.get(level).live().remove(cause.event());
            area.release(level);
        }

        /**
         * Ticks from the charge to its aftermath (est.): by then the wave and the gases of a room have taken their blocks out. Earlier, fragments
         * would crack a wall that is about to go, and a block that has become another one is left standing.
         */
        /** Falls are waited for so long at most, ticks (est.), and so near, blocks. */
        private static final int FALLS_AT_MOST = 1200;
        private static final double FALLS_WITHIN = 32;
        /** Fuel of a pool one block takes a second as the fires library burns it, kg: with it a pool of ours burns as long as its law says. */
        private static final double FUEL_BURNS = .011;
        /** A point on a face lies so far outside it, blocks. */
        private static final double SKIN = .05;
    }

    // ================================================================ bunker-buster bomb

    /**
     * Underground bomb charge ({@link WeaponSpec#warheadTnt}) at scaled depth ({@link BuriedBlast}). Immediately
     * physical charge wave ({@link #charge}) from detonation: nowhere through ground (natural ground casts
     * shadow), but in bunker/cave/cavity voids it damages bodies/walls, room gases sustain pressure. Then work
     * units: cavity/crushing zone, tunnel/cave roofs in fracture zone, shallow ejecta crater (plus surface wave
     * of air-escaped charge share), otherwise bore gases/dust; after ~1 s roof-collapse chimney.
     */
    static final class BunkerBlast implements Timeline {
        /** Cavity roof collapse tick (as before, collapse follows blast by ~1 s, estimate). */
        static final int CHIMNEY_TICK = 22;
        /** Fracture-zone layers per work unit. */
        static final int FRACTURE_SLICES = 1;
        private final Vec3 pos;
        private final Vec3 entry;
        @Nullable
        private final Entity direct;
        @Nullable
        private final UUID owner;
        private final GroundMaterial ventMat;
        /** Material/depth/time sampled before excavation changes the source column. */
        private final S2C.Quake groundShock;
        private boolean groundSent;
        private final BuriedBlast law;
        /** Top above charge, excluding own bore. */
        private final int cover;
        /** Charge in an open void ({@link BunkerCover#inVoid}): a blast in air for a player in that void. */
        private final boolean open;
        /** Bomb bore cross-section, m². */
        private final double hole;
        private final BlastArea area;
        /** Charge wave (underground voids and above ground on breakout): other work waits. */
        private final List<StagedExplosion> main;
        private int t;

        BunkerBlast(ServerLevel level, Vec3 pos, Vec3 entry, @Nullable Entity direct, @Nullable UUID ownerId, ImpactWork.@Nullable Impact impact) {
            this.pos = pos;
            this.entry = entry;
            this.direct = direct;
            this.owner = ownerId;
            BlockPos c = BlockPos.containing(pos);
            GroundMaterial mat = GroundMaterial.sample(level, c);
            this.ventMat = GroundMaterial.sample(level, BlockPos.containing(entry));
            this.cover = surfaceAbove(level, c);
            this.open = inVoid(level, c);
            WeaponSpec.Airframe bomb = WeaponSpec.BUNKER.payload();
            this.law = new BuriedBlast(WeaponSpec.BUNKER.warheadTnt(), BunkerCover.depth(cover, pos.y));
            this.hole = Math.PI * bomb.article().diameter() * bomb.article().diameter() / 4;
            double air = law.airCharge(hole);
            // The TM depth-coupling factor already includes venting: W and scaled depth both use the full charge.
            this.groundShock = new S2C.Quake(pos, law.tnt(), law.depth(), mat.ordinal(), level.getGameTime());
            Vec3 top = new Vec3(pos.x, cover, pos.z);
            // Area covers ground effects (fractures, chimney, crater); breakout surface wave breaks farther
            // where loaded (ray ends in unready chunk): 2.4 t wave reaches ~650 blocks, thousands of chunks;
            // whole strike would wait for their loading.
            double held = Math.max(law.fracture(), Math.max(law.chimney(), 2 * law.craterRadius(CraterModel.Soil.WET) + 1)) + EDGE;
            this.area = BlastArea.hold(level, pos, held, impact);
            try {

                // Visible to far_range, audible to air-escaped charge share's sound range (HearingModel).
                double reach = Math.max(IncomingConfig.SERVER.farRange.get(), Math.min(IncomingConfig.FAR_RANGE_MAX, HearingModel.audibleRangeM(air)));
                // the strike's show: its cloud's apex (no crater fuel)
                int show = StrikeShow.apexTicks(level);
                area.show(level.getGameTime() + show);
                StrikeClouds.send(level, pos, reach,
                        new S2C.Blast(S2C.Blast.BUNKER, pos, mat.ordinal(), cover, level.random.nextLong(), Optional.ofNullable(direct).map(Entity::getUUID),
                                WeaponType.BUNKER.id(), S2C.Blast.DOWN, false, Optional.empty(), show, StrikeClouds.around(level, pos), open));

                // One charge: in voids around charge, fraction not escaped to air; above ground, escaped share (at surface,
                // entire charge as surface wave).
                List<StagedExplosion> blasts = new ArrayList<>(2);
                double below = law.breaches() ? law.tnt() - air : law.tnt();
                // Buried charge tamped: breaches nearby bunker/cave voids (SlabBreach); escaped fraction is wave.
                if (below > 0) blasts.add(charge(level, area, pos, below, SlabBreach.Placement.BURIED, null, direct, owner));
                if (law.breaches() && air > 0) blasts.add(charge(level, area, top.add(0, 0.5, 0), air, SlabBreach.Placement.NONE, null, direct, owner));
                main = List.copyOf(blasts);
                if (law.breaches() && area.rules().collapse()) area.trackCollapse(level, main, pos);
            } catch (RuntimeException e) {
                // a failed setup releases its own holder; jobs it already queued keep theirs (the round's impact work ends with the last)
                area.release(level);
                throw e;
            }
        }

        @Override
        public boolean tick(ServerLevel level) {
            t++;
            if (t == 1) {
                boolean blocks = area.rules().blockDamage();
                // Crushing-zone rock pressure hundreds of MPa: anyone there (bore, void behind wall) cannot survive.
                unit(level, area, main, ImpactCost.Kind.HITS, "Crush zone", l -> {
                    if (!happened()) return 0;
                    return crushBodies(l);
                });
                if (blocks) {
                    // Crater from top before cavity excavates charge column.
                    if (law.breaches()) unit(level, area, main, ImpactCost.Kind.GROUND, "Ejection crater", l -> happened() ? crater(l) : 0);
                    // what the breakout wave above ground left without support falls; underground the bomb has its own
                    // collapse laws (cavity, vaults in the crack zone, roof chimney) and the cavity is dug alongside
                    if (law.breaches()) ThrownRubble.queue(level, area, main, area.rules().collapse() ? StrikeCollapse.queue(level, area, main, pos) : null);
                    int r = Mth.ceil(law.crush());
                    for (int dy = -r; dy <= r; dy++) {
                        int y = dy;
                        unit(level, area, main, ImpactCost.Kind.GROUND, "Cavity", l -> happened() ? cavitySlice(l, y) : 0);
                    }
                }
                if (law.breaches()) {
                    if (area.rules().shatterGlass()) {
                        Vec3 top = new Vec3(pos.x, cover, pos.z);
                        Shatter.queue(level, area, main, top, Shatter.Wave.of(top, law.airCharge(hole)));
                    }
                } else {
                    // Cavity gases exit bomb bore.
                    unit(level, area, main, ImpactCost.Kind.DEBRIS, "Vent", l -> {
                        if (!happened()) return 0;
                        double air = law.airCharge(hole);
                        StrikeClouds.send(l, entry,
                                Math.max(IncomingConfig.SERVER.farRange.get(), Math.min(IncomingConfig.FAR_RANGE_MAX, HearingModel.audibleRangeM(air))),
                                new S2C.Vent(entry, ventMat.ordinal(), (float) air));
                        return 1;
                    });
                }
            }
            if (t == 2 && area.rules().blockDamage()) {
                // Fracture-zone roofs next tick: cavities of all same-tick detonations queue first (salvo crater falls
                // happen together, not sequentially); FRACTURE_SLICES layers per unit (~3 thousand cells/layer; falling rubble/water entering cavity cause neighbor updates).
                int f = Mth.ceil(law.fracture());
                for (int dy = -f; dy <= f; dy += FRACTURE_SLICES) {
                    int lo = dy, hi = Math.min(f, dy + FRACTURE_SLICES - 1);
                    unit(level, area, main, ImpactCost.Kind.GROUND, "Fractures", l -> {
                        int n = 0;
                        for (int y = lo; y <= hi && happened(); y++) n += fractureSlice(l, y);
                        return n;
                    });
                }
            }
            if (t == CHIMNEY_TICK && area.rules().collapse() && area.rules().blockDamage() && !law.breaches()) {
                unit(level, area, main, ImpactCost.Kind.GROUND, "Roof collapse", l -> happened() ? chimney(l) : 0);
            }
            // Send as soon as Start accepted the explosion, not after every damage/front work unit finished.
            // Keep polling if the queue took longer than the chimney timer to start; cancelled/timed-out jobs end it.
            if (!groundSent && happened()) {
                quake(level, groundShock);
                groundSent = true;
            }
            return t < CHIMNEY_TICK || !groundSent && pending(main);
        }

        @Override
        public void end(ServerLevel level) {
            area.release(level);
        }

        /** Charge wave occurred (not claim-canceled): canceled blast neither digs nor collapses. */
        private boolean happened() {
            return !main.isEmpty() && main.getFirst().happened();
        }

        /**
         * Top above charge excluding its bore ({@link BunkerCover}); ignore leaves (canopy not cover). Server
         * only: {@code …_NO_LEAVES} heightmap exists only there.
         */
        private static int surfaceAbove(ServerLevel level, BlockPos c) {
            int[] h = new int[BunkerCover.RING.length];
            for (int i = 0; i < h.length; i++) {
                h[i] = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX() + BunkerCover.RING[i][0], c.getZ() + BunkerCover.RING[i][1]);
            }
            return BunkerCover.surface(h);
        }

        /**
         * Charge in an open void ({@link BunkerCover#inVoid}): the ring at the charge's level open (no collision, no
         * fluid). The ring lies beside the bomb's own column, in chunks the falling bomb kept loaded, as the heightmap
         * read above.
         */
        private static boolean inVoid(ServerLevel level, BlockPos c) {
            boolean[] open = new boolean[BunkerCover.RING.length];
            for (int i = 0; i < open.length; i++) {
                BlockPos p = c.offset(BunkerCover.RING[i][0], 0, BunkerCover.RING[i][1]);
                BlockState state = level.getBlockState(p);
                open[i] = state.getFluidState().isEmpty() && state.getCollisionShape(level, p).isEmpty();
            }
            return BunkerCover.inVoid(open);
        }

        /** Bodies in crushing zone. Returns affected count. */
        private int crushBodies(ServerLevel level) {
            double r = law.crush();
            int n = 0;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(r), LivingEntity::isAlive)) {
                if (e.position().distanceTo(pos) > r) continue;
                StrikeOwner.hurt(e, ModDamageTypes.source(level, ModDamageTypes.SHOCKWAVE, direct, StrikeOwner.online(level, owner)), Float.MAX_VALUE);
                n++;
            }
            return n;
        }

        /**
         * Layer {@code dy} above charge: cavity (everything not {@link Penetration.Kind#STOP} becomes air),
         * crushing zone (rock to cobblestone, concrete/masonry to gravel; soil compacts unchanged). Returns
         * blocks inspected.
         */
        private int cavitySlice(ServerLevel level, int dy) {
            BlockPos c = BlockPos.containing(pos);
            double rc = law.cavity(), rk = law.crush();
            int r = Mth.ceil(rk), n = 0;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            Writes writes = new Writes(Block.UPDATE_ALL);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > rk) continue;
                    p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (!level.isInWorldBounds(p) || !Terrain.ready(level, p)) continue;
                    n++;
                    BlockState s = level.getBlockState(p);
                    if (s.isAir()) continue;
                    ModDataMaps.Penetrability m = ModDataMaps.Penetrability.of(s);
                    if (m.kind() == Penetration.Kind.STOP || m.kind() == Penetration.Kind.FLUID) continue;
                    if (d <= rc) {
                        writes.add(p, s, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    // Crush mapped rock/masonry, not others (chest, mod mechanism).
                    BlockState rubble = rubble(s, ModDataMaps.Penetrability.find(s));
                    if (rubble != null && !s.is(rubble.getBlock())) writes.add(p, s, rubble);
                }
            }
            writes.flush(level, area.claims());
            return n;
        }

        /**
         * Crushing-zone conversion: stone to cobblestone, deepslate to its cobblestone, other
         * rock/concrete/masonry to gravel (rubble); soil compacts unchanged; unmapped unchanged.
         */
        @Nullable
        private static BlockState rubble(BlockState s, @Nullable ModDataMaps.Penetrability m) {
            if (m == null) return null;
            if (s.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
            if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.STONE_ORE_REPLACEABLES)) return Blocks.COBBLESTONE.defaultBlockState();
            return m.kind() == Penetration.Kind.ROCK || m.kind() == Penetration.Kind.CONCRETE ? Blocks.GRAVEL.defaultBlockState() : null;
        }

        /**
         * Fracture-zone {@code dy} layer: tunnel/cave roof (air below natural ground/rock) collapses as
         * self-falling gravel with probability 1 − r/R of fractures (estimate: near almost always, edge rarely).
         * Excludes cavity/crushing zone. Returns inspected blocks.
         */
        private int fractureSlice(ServerLevel level, int dy) {
            BlockPos c = BlockPos.containing(pos);
            double rf = law.fracture(), rk = law.crush();
            int r = Mth.ceil(rf), n = 0;
            RandomSource random = level.random;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), up = new BlockPos.MutableBlockPos();
            Writes writes = new Writes(Block.UPDATE_ALL);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > rf || d <= rk) continue;
                    p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    up.set(p.getX(), p.getY() + 1, p.getZ());
                    if (!level.isInWorldBounds(up) || !Terrain.ready(level, p)) continue;
                    n++;
                    if (!level.getBlockState(p).isAir()) continue;
                    BlockState roof = level.getBlockState(up);
                    if (!roof.is(ModTags.NUKE_GROUND) || random.nextDouble() > 1 - d / rf) continue;
                    ModDataMaps.Penetrability m = ModDataMaps.Penetrability.of(roof);
                    if (m.kind() != Penetration.Kind.ROCK && m.kind() != Penetration.Kind.SOIL) continue;
                    writes.add(up, roof, Blocks.GRAVEL.defaultBlockState());
                }
            }
            writes.flush(level, area.claims());
            return n;
        }

        /**
         * Cavity roof collapses into chimney {@link BuriedBlast#chimney} high (cavity radius): rock above becomes
         * gravel, falls inside; reaching top causes surface subsidence/dust. Returns inspected blocks.
         */
        private int chimney(ServerLevel level) {
            BlockPos c = BlockPos.containing(pos);
            double rc = law.cavity();
            int r = Mth.ceil(rc), top = Math.min(cover, c.getY() + Mth.ceil(law.chimney())), n = 0;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            Writes writes = new Writes(Block.UPDATE_ALL);
            for (int y = c.getY() + 1; y <= top; y++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dz * dz > rc * rc) continue;
                        p.set(c.getX() + dx, y, c.getZ() + dz);
                        if (!level.isInWorldBounds(p) || !Terrain.ready(level, p)) continue;
                        n++;
                        BlockState s = level.getBlockState(p);
                        if (s.isAir()) continue;
                        ModDataMaps.Penetrability m = ModDataMaps.Penetrability.of(s);
                        if (m.kind() == Penetration.Kind.STOP || m.kind() == Penetration.Kind.FLUID || s.is(Blocks.GRAVEL)) continue;
                        writes.add(p, s, Blocks.GRAVEL.defaultBlockState());
                    }
                }
            }
            writes.flush(level, area.claims());
            if (law.subsides()) {
                Vec3 sv = new Vec3(pos.x, cover, pos.z);
                // Subsidence dust: fraction of ground lost into hole (cavity volume), raised by falling (like crater).
                double cavity = 4.0 / 3 * Math.PI * Math.pow(rc, 3);
                StrikeClouds.send(level, sv, IncomingConfig.SERVER.farRange.get(), new S2C.Collapse(sv, ventMat.ordinal(), (float) cavity));
            }
            return n;
        }

        /**
         * Ejecta crater ({@link BuriedBlast#craterRadius} using bore-mouth ground), same bowl/rim as craters
         * ({@link Craters#dig}), down to cavity center. Returns columns inspected.
         */
        private int crater(ServerLevel level) {
            CraterModel.Soil soil = ventMat.soil();
            return Craters.dig(level, area.claims(), new Vec3(pos.x, cover, pos.z), law.craterRadius(soil), law.craterDepth(soil), ventMat);
        }
    }

    /**
     * Rain falls on the fuel at {@code at}: it is raining, the biome rains there and nothing but leaves stands above it
     * ({@code MOTION_BLOCKING_NO_LEAVES}: rain passes through a crown and wets every leaf and the ground beneath it,
     * interception and throughfall). Its surface is wet, and "wet or green leaves are virtually impossible to ignite and
     * even when ignited will not participate in the development of a persistent fire" (Kerr et al. 1971, DNA N2:TR 2-70,
     * p. 4-2; the same for the thin dry fuels of {@code PulseIgnition}: their thresholds are for dry kindling), so the
     * fireball's seconds of light ignite none of it. Fuel under a roof stays dry. A fuel pool burns in rain all the same
     * (the fires library). Ready chunks only (the caller checks); {@code RainCrownGameTests}, {@code fuel_fire_rain}.
     */
    public static boolean soaked(ServerLevel level, BlockPos at) {
        if (!level.isRaining()) return false;
        // first air above the highest non-leaf blocking block: fuel at or above its top is under open sky (leaves aside)
        if (at.getY() + 1 < Terrain.height(level, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()))
            return false;
        return level.getBiome(at).value().getPrecipitationAt(at) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
    }
}
