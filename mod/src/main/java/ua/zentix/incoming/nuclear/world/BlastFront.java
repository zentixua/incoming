package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.Craft;
import ua.zentix.base.api.WorkClock;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.WaveLoad;
import ua.zentix.incoming.progress.Progress;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.registry.ModParticles;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.strike.StrikeOwner;
import ua.zentix.incoming.warhead.Warheads;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;

/**
 * Shock front on entities and craft (DESIGN-nuke §4): ring between previous and current radii hits
 * body ({@link BlastBody}: lungs, throw/impact, glass); after positive phase, slight reverse wind toward center
 * (only bodies reached by direct wind: absent in house without blast-facing window or bunker); bodies buried by chunk
 * ruins receive burial injury (also {@link BlastBody}). Objects (items, boats, minecarts, mod vehicles) take the same wind
 * by their own size ({@link BlastBody#blow}), at once: no injury, so nothing to queue. Chunk ruins appear one tick before front: nearby bodies remember window and wall
 * as front will find them ({@link #remember}).
 * <p>
 * Front position computed each tick (entity snapshot in circle takes fractions of a millisecond); hits on those
 * caught are queued under shared budget ({@link WorkClock}), nearest first. Hit means damage, damage means death,
 * loot and every pack mod's death handlers: near epicenter wave catches hundreds of mobs in one tick, costing
 * a hundred milliseconds at once (host: 84 ms on detonation tick). Queue waits until this detonation's light
 * pulse passes: light precedes wave, so wave-killed bodies already received burns and dose.
 * <p>
 * Create Aeronautics craft (DESIGN §3.6) receive vanilla explosion at craft point nearest epicenter:
 * Sable carries explosion rays through craft blocks, breaking hull and pushing body. Explosion also queued
 * under budget (no light needed, so no wait), breaking only craft blocks (ground handled by {@link ScarQueue}
 * by pressure), ignoring entities (wave hits them directly by pressure), honoring {@code block_damage}.
 */
final class BlastFront {
    /** Minimum pressure for wave hit on craft. */
    private static final double AIRCRAFT_PSI = 3;
    /**
     * Maximum explosion strength against craft (DESIGN §3.6). Near epicenter craft must break apart: strength 16 breaks
     * less than half as much of a 17×3×17 plank hull as 26 (97 blocks versus 224). Explosion breaks only craft
     * blocks, so cost is hull rays; one budget unit per craft.
     */
    private static final float MAX_AIRCRAFT_POWER = 60;

    /**
     * @param owner  launcher (credited for damage), null if unknown
     * @param buried burial: ruins buried body ({@link BlastBody#bury}), otherwise front hit
     * @param before pre-ruin window and wall, adjusted for body movement by front arrival; null if not remembered
     */
    private record Hit(Detonation d, LivingEntity entity, @Nullable UUID owner, boolean buried, BlastBody.@Nullable Before before) {}

    /** Craft explosion: nearest point to epicenter when front catches craft. */
    private record AircraftHit(Detonation d, Vec3 at, float power) {}

    /** A travelling front. Unsaved: after a restart (or in a new {@code BlastFront}) during the wave it starts from the previous tick's front, and those already inside are not hit again. */
    private static final class Wave {
        /** Launcher, credited for damage; null: unknown, as after a restart. */
        @Nullable
        final UUID owner;
        /** Radii already processed: direct front and reverse wind. NaN until the first tick. */
        double front = Double.NaN, back;
        /** Bodies' window and wall (by entity ID) as the front finds them: before chunk ruins. */
        final Int2ObjectMap<BlastBody.Before> before = new Int2ObjectOpenHashMap<>();
        /** Entities reached by the wind (IDs): only these receive reverse wind. */
        final IntSet windy = new IntOpenHashSet();
        /** Entities already caught (IDs), never hit twice: a thrown body can overtake the slow front and end up ahead again. */
        final IntSet struck = new IntOpenHashSet();

        Wave(@Nullable UUID owner) {
            this.owner = owner;
        }
    }

    /** Travelling fronts by detonation ID. */
    private final Int2ObjectMap<Wave> waves = new Int2ObjectOpenHashMap<>();
    /** Queued front hits: detonation and entity ID ({@link #key}). */
    private final LongOpenHashSet queued = new LongOpenHashSet();
    /** Entities caught by front awaiting hit: by arrival tick, nearest first within tick. */
    private final ArrayDeque<Hit> hits = new ArrayDeque<>();
    /** Craft caught by front awaiting explosion: by arrival tick. */
    private final ArrayDeque<AircraftHit> aircraft = new ArrayDeque<>();

    /** Hits awaiting budget. */
    int pending() {
        return hits.size() + aircraft.size();
    }

    /**
     * Last game tick of {@code d}'s front: its arrival at the last hit reach ({@link Detonation#blastReach}) plus the
     * positive phase there, and two ticks for the last ring.
     */
    static long frontEnd(Detonation d) {
        double reach = d.blastReach();
        return d.gameTime() + (long) Math.floor(d.arrivalTicks(reach) + d.positivePhaseTicks(reach)) + 2;
    }

    /** {@code detonation}'s front still travels or its hits wait. */
    boolean pending(int detonation) {
        if (waves.containsKey(detonation)) return true;
        for (Hit h : hits) if (h.d().id() == detonation) return true;
        for (AircraftHit a : aircraft) if (a.d().id() == detonation) return true;
        return false;
    }

    /** Hits of {@code detonation} on bodies and craft waiting for the budget. */
    int queued(int detonation) {
        int n = 0;
        for (Hit h : hits) if (h.d().id() == detonation) n++;
        for (AircraftHit a : aircraft) if (a.d().id() == detonation) n++;
        return n;
    }

    /** Front traveling or hits queued (common-budget NUCLEAR lane). */
    boolean busy() {
        return !waves.isEmpty() || !hits.isEmpty() || !aircraft.isEmpty();
    }

    /** Detonation: remember launcher. */
    void onDetonation(Detonation d, @Nullable UUID owner) {
        waves.put(d.id(), new Wave(owner));
    }

    /** This tick's front: queue caught entities/craft, apply reverse wind immediately (cheap). */
    void advance(ServerLevel level, List<Detonation> detonations, long now) {
        IntSet active = new IntOpenHashSet();
        for (Detonation d : detonations) {
            long since = now - d.gameTime();
            if (since >= 0 && now <= frontEnd(d)) {
                advance(level, d, since);
                active.add(d.id());
            }
        }
        waves.keySet().retainAll(active);
    }

    private void advance(ServerLevel level, Detonation d, long since) {
        Wave w = waves.computeIfAbsent(d.id(), k -> new Wave(null));
        if (Double.isNaN(w.front)) {
            w.front = d.frontRadius(since - 1);
            w.back = d.phaseEndRadius(since - 1);
        }
        double r = d.frontRadius(since);
        double back = d.phaseEndRadius(since);
        if (r <= w.front && back <= w.back) return;
        // snapshot list: hit can kill mob and add loot; never mutate live entity map during iteration. The wave travels for minutes and almost every body is ahead of its two
        // rings or behind them: one look at the distance lets it go
        Vec3 centre = d.burst();
        List<Entity> met = new ArrayList<>();
        for (Entity e : level.getAllEntities()) {
            double dist = e.position().distanceTo(centre);
            if (dist >= w.front && dist < r || dist >= w.back && dist < back) met.add(e);
        }
        List<LivingEntity> ring = new ArrayList<>();
        boolean ruins = ua.zentix.incoming.nuclear.NuclearEvents.breaks(level, d);
        // once per body and detonation: blown faster than the slowed front, it would be caught and blown again
        for (Entity e : met) {
            double dist = e.position().distanceTo(centre);
            boolean direct = dist >= w.front && dist < r;
            if (e instanceof LivingEntity living) {
                if (!living.isAlive() || living.isSpectator() || living.isPassenger() || !ruins && ua.zentix.base.api.Furnishing.is(living)) continue;
                if (!direct) suck(level, d, w, living);
                else if (w.struck.add(living.getId())) ring.add(living);
            } else if (BlastBody.object(e)) {
                // objects (items, boats, minecarts, mod vehicles): wind only, no injury, so no queue
                if (!direct) {
                    if (BlastBody.windAt(level, e.position())) pull(d, e);
                } else if (w.struck.add(e.getId())) BlastBody.blow(level, d, e);
            }
        }
        ring.sort(Comparator.comparingDouble(e -> e.distanceToSqr(d.burst())));
        for (LivingEntity e : ring) {
            // body movement from remembered window/wall position is measured at front arrival, not hit: hit awaits pulse and budget
            BlastBody.Before b = w.before.remove(e.getId());
            hits.add(new Hit(d, e, w.owner, false, b == null ? null : b.drifted(e.position())));
            queued.add(key(d, e));
        }
        sweepAircraft(level, d, w.front, r);
        // a house that is coming down already has no ruins to be: its blocks are in no chunk
        if (ruins) Destruction.gust(level, centre, w.front, r, (x, y, z) -> d.load(new Vec3(x, y, z)).push(WaveLoad.FRONT));
        w.front = Math.max(w.front, r);
        w.back = Math.max(w.back, back);
    }

    /**
     * Process queued hits while budget permits.
     *
     * @param lit light pulse already passed for this detonation ID
     */
    void work(ServerLevel level, WorkClock clock, IntPredicate lit) {
        // craft first: explosion where craft met front before it flies away
        while (!aircraft.isEmpty() && clock.canStart()) {
            long t0 = clock.begin();
            blast(level, aircraft.removeFirst());
            clock.end(t0);
        }
        while (!hits.isEmpty() && lit.test(hits.peekFirst().d().id()) && clock.canStart()) {
            Hit h = hits.removeFirst();
            if (!h.buried()) queued.remove(key(h.d(), h.entity()));
            // mob may have died, unloaded or boarded a boat while queued, same checks as snapshot
            LivingEntity e = h.entity();
            if (!e.isAlive() || e.isSpectator() || e.isPassenger()) continue;
            long t0 = clock.begin();
            Entity owner = StrikeOwner.online(level, h.owner());
            if (h.buried()) BlastBody.bury(level, h.d(), e, owner);
            else if (!e.getData(ModAttachments.NUKE_SEEN).blasted(h.d().id())) {
                // once per body and detonation: loading it later brings no second wave, and a body loaded on the tick the front
                // crosses it and caught up first (LateExposure) is not hit again
                e.setData(ModAttachments.NUKE_SEEN, e.getData(ModAttachments.NUKE_SEEN).withBlast(h.d().id()));
                // ruins appeared while hit waited: remembered after front arrival
                Wave w = waves.get(h.d().id());
                BlastBody.Before late = h.before() != null || w == null ? null : w.before.remove(e.getId());
                BlastBody.Before b = h.before() != null ? h.before() : late == null ? null : late.drifted(e.position());
                if (BlastBody.hit(level, h.d(), e, owner, b) && w != null) w.windy.add(e.getId());
                if (e instanceof ServerPlayer p) Progress.blasted(level, h.d(), p);
            }
            clock.end(t0);
        }
    }

    /**
     * Chunk ruins about to appear: bodies in/near it (window out to {@link BlastBody#GLASS_REACH} may be in this
     * chunk), not yet reached by front or with queued hit, remember window and wall. First remembered world
     * is least disturbed.
     */
    void remember(ServerLevel level, Detonation d, LevelChunk chunk) {
        Wave w = waves.get(d.id());
        if (w == null || Double.isNaN(w.front)) return;
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        double r = BlastBody.GLASS_REACH + 1;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(x - r, level.getMinBuildHeight(), z - r, x + 16 + r, level.getMaxBuildHeight(), z + 16 + r))) {
            if (!e.isAlive() || e.isSpectator() || e.isPassenger() || w.before.containsKey(e.getId())) continue;
            // front already passed: hit applied or queued with old world; remembering it now is needed then
            if (e.position().distanceTo(d.burst()) < w.front && !queued.contains(key(d, e))) continue;
            if (d.overpressureKpa(e.position()) < Detonation.HIT_KPA) continue;
            w.before.put(e.getId(), BlastBody.before(level, d, e));
        }
    }

    /** Ruins buried body: queue burial injury after this tick's front hits. */
    void bury(Detonation d, LivingEntity e) {
        Wave w = waves.get(d.id());
        hits.add(new Hit(d, e, w == null ? null : w.owner, true, null));
    }

    /** Cancel: the fronts stop and their queued hits are dropped (server stop). */
    void clear() {
        stopFronts();
        dropHits();
    }

    /**
     * An operator's clear: the fronts travel no farther, but what they already reached still happens. Bodies and craft the
     * front caught before the clear keep their queued hits (and a body the ruins buried its burial injury), worked under
     * the budget as before. Windows and walls remembered for them ({@link BlastBody.Before}) go with the stopped fronts,
     * as when a front ends: a late hit reads the current world.
     */
    void stopFronts() {
        waves.clear();
    }

    /** Clear queued hits; keep front reach (otherwise everyone inside would be hit again). */
    void dropHits() {
        hits.clear();
        queued.clear();
        aircraft.clear();
    }

    private static long key(Detonation d, LivingEntity e) {
        return (long) d.id() << 32 | e.getId() & 0xFFFFFFFFL;
    }

    /**
     * Reverse wind: air returns toward epicenter, drawing bodies reached by direct wind. Hit still
     * queued (awaiting pulse and budget): wind based on sky above body.
     */
    private void suck(ServerLevel level, Detonation d, Wave w, LivingEntity e) {
        double psi = d.psi(e.position());
        if (psi < 1) return;
        boolean wind = w.windy.contains(e.getId())
                || queued.contains(key(d, e)) && BlastBody.windAt(level, e.getEyePosition());
        if (wind) pull(d, e);
    }

    /** Reverse wind on an entity in the wind ({@link #suck}): pulled back toward the epicenter. */
    private static void pull(Detonation d, Entity e) {
        double psi = d.psi(e.position());
        if (psi < 1) return;
        Vec3 to = new Vec3(d.burst().x - e.getX(), 0, d.burst().z - e.getZ());
        if (to.lengthSqr() < 1e-4) return;
        to = to.normalize().scale(Math.min(0.6, 0.08 * psi));
        e.push(to.x, 0.05, to.z);
        e.hurtMarked = true;
    }

    /** Queue craft whose nearest epicenter point is inside this tick's front ring and under at least 3 psi. */
    private void sweepAircraft(ServerLevel level, Detonation d, double from, double to) {
        if (to <= from) return;
        for (SubLevelAccess sub : Craft.near(level, d.burst(), to)) {
            AABB box = sub.boundingBox().toMojang();
            Vec3 nearest = new Vec3(Mth.clamp(d.burst().x, box.minX, box.maxX), Mth.clamp(d.burst().y, box.minY, box.maxY),
                    Mth.clamp(d.burst().z, box.minZ, box.maxZ));
            double dist = nearest.distanceTo(d.burst());
            if (dist < from || dist >= to) continue;
            double psi = d.psi(nearest);
            if (psi < AIRCRAFT_PSI) continue;
            aircraft.add(new AircraftHit(d, nearest, (float) Mth.clamp(6 + (psi - AIRCRAFT_PSI) * 1.15, 6, MAX_AIRCRAFT_POWER)));
        }
    }

    /**
     * Craft explosion. Without {@code block_damage}, no destruction ({@code NONE}): Sable still pushes craft
     * along explosion rays. Vanilla explosion rays read blocks: ready chunks only. Drops decay as for
     * warhead explosions ({@code BLOCK}: {@code blockExplosionDropDecay} rule).
     */
    private static void blast(ServerLevel level, AircraftHit a) {
        boolean blocks = ua.zentix.incoming.nuclear.NuclearEvents.breaks(level, a.d());
        // a blast waiting for its area is still the detonation round's impact work (strike.OrderStatus)
        var round = ua.zentix.incoming.nuclear.NuclearEvents.get(level).impact(a.d().id());
        var impact = round == null ? null : new ua.zentix.incoming.strike.ImpactWork.Impact(round.round(), round.owner().orElse(null),
                ua.zentix.incoming.strike.WeaponType.NUKE);
        Warheads.whenReady(level, a.at(), Warheads.reach(a.power()), l -> l.explode(null,
                ModDamageTypes.source(l, ModDamageTypes.NUCLEAR_BLAST, null, null), new AircraftOnly(l),
                a.at().x, a.at().y, a.at().z, a.power(), false,
                blocks ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE,
                ModParticles.NONE.get(), ModParticles.NONE.get(), ModSounds.SILENT), impact);
    }

    /**
     * Craft explosion breaks only craft blocks (in Sable plots) and leaves entities untouched: no damage
     * or throw; wave already hits entities by pressure ({@link #hit}).
     */
    private static final class AircraftOnly extends ExplosionDamageCalculator {
        private final Level level;

        AircraftOnly(Level level) {
            this.level = level;
        }

        @Override
        public boolean shouldBlockExplode(Explosion explosion, BlockGetter reader, BlockPos pos, BlockState state, float power) {
            return !state.isAir() && Craft.isInPlot(level, pos.getCenter());
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return false;
        }

        @Override
        public float getKnockbackMultiplier(Entity entity) {
            return 0;
        }
    }
}
