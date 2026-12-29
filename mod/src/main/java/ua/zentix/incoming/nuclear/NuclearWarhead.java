package ua.zentix.incoming.nuclear;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Trace;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.api.NuclearDetonationEvent;
import ua.zentix.incoming.strike.Orders;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.model.BurnInjury;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.PromptRadiationModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.Yield;
import ua.zentix.incoming.nuclear.radiation.FlashBurns;
import ua.zentix.incoming.nuclear.radiation.FlashEyes;
import ua.zentix.incoming.nuclear.radiation.RadiationTicker;
import ua.zentix.incoming.nuclear.radiation.Shielding;
import ua.zentix.incoming.nuclear.radiation.WornShielding;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.nuclear.world.NukeSeen;
import ua.zentix.incoming.nuclear.world.ThermalShadow;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.strike.StrikeOwner;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.base.api.Wind;

import java.util.UUID;

/**
 * Nuclear warhead: detonation (DESIGN-nuke §0, §4). Server records event and sends it to everyone in dimension
 * in one packet. Everything else runs by ticks under the budget ({@link NuclearWorld}): light pulse and prompt
 * radiation on entities (nearest first), shock wave, destruction and crater.
 */
public final class NuclearWarhead {
    /**
     * Client scenario ({@code tools/client_scenario.sh}, server in same JVM): wind and detonation seed derive from its number rather than
     * {@code level.random}, so pall and mushroom frames compare across runs. In game, unchanged.
     */
    private static final boolean SCENARIO = System.getProperty("incoming.scenario") != null;
    /** Distance from eye (blocks) where terrain between it and fireball is densely checked by heightmap, and step size. */
    private static final double NEAR_TERRAIN = 512, TERRAIN_STEP = 8;
    private static final long SCENARIO_SEED = 0x5CE7A510L;

    private NuclearWarhead() {}

    /**
     * @param target   aim point (ground beneath epicenter from heightmap)
     * @param airBurst airburst at optimal height; otherwise surface burst
     */
    public static Detonation detonate(ServerLevel level, Vec3 target, double yieldKt, boolean airBurst, @Nullable UUID owner) {
        return detonate(level, target, yieldKt, airBurst, owner, (RoundRef) null);
    }

    /** Same, as order round {@code round} ({@link NuclearDetonationEvent} carries its ids; the caller ends the round). */
    public static Detonation detonate(ServerLevel level, Vec3 target, double yieldKt, boolean airBurst, @Nullable UUID owner, @Nullable RoundRef round) {
        return detonate(level, target, yieldKt, airBurst, owner, (float) IncomingConfig.SERVER.effectsScale(), null, -1, round);
    }

    /** @param scale radius scale (1 is real life); usually from effects_scale setting, GameTest supplies its own */
    public static Detonation detonate(ServerLevel level, Vec3 target, double yieldKt, boolean airBurst, @Nullable UUID owner, float scale) {
        return detonate(level, target, yieldKt, airBurst, owner, scale, null, -1, null);
    }

    /** A committed arrival consumes its exact endpoint; terrain edits cannot move a visible head's destination. */
    static Detonation detonate(ServerLevel level, Vec3 target, double yieldKt, boolean airBurst, @Nullable UUID owner,
                               float scale, @Nullable Detonation committed, int strikeId, @Nullable RoundRef round) {
        long started = System.nanoTime();
        // yield limit also applies to strikes from old saves and other mods' commands
        yieldKt = Math.min(yieldKt, ua.zentix.incoming.strike.Loadout.Nuke.MAX_YIELD);
        NuclearEvents events = NuclearEvents.get(level);
        // prepared for this detonation: location, ground and visibility match the prebuilt ruins
        Detonation g = committed != null ? committed : NuclearWorld.get(level).planned(geometry(level, target, yieldKt, airBurst, scale));
        int id = events.nextId();
        RandomSource random = SCENARIO ? RandomSource.create(SCENARIO_SEED + id) : level.random;
        // wind is world wind (same as client smoke and trails)
        Wind wind = Wind.at(level.getGameTime());
        Detonation d = new Detonation(id, g.burst(), g.groundY(), yieldKt, g.surface(),
                level.getGameTime(), (float) wind.direction(), (float) wind.speed(),
                g.visibility(), random.nextLong(), scale, IncomingConfig.SERVER.nukeFallout.get(),
                (float) IncomingConfig.SERVER.waveSpeed(), level.getDayTime(),
                IncomingConfig.SERVER.nukeFires.get() && IncomingConfig.SERVER.nukeMaxFires.get() > 0,
                IncomingConfig.SERVER.nukeBlackRain.get(), ua.zentix.incoming.strike.StrikeRules.fireBurnsOut(level));
        events.add(d, level);
        if (Trace.on()) Trace.write("nuclear.burst", d.burst(), yieldKt, scale, "kt, scale: #%d, %s", d.id(), d.surface() ? "on the ground" : "in the air");
        if (!IncomingConfig.SERVER.nukeBlockDamage.get() && !IncomingConfig.SERVER.nukeFires.get()) events.spare(d.id());
        if (round != null) events.impact(d.id(), round, owner);
        // grid.enabled as the order was made (a strike without one: the config now)
        boolean grid = (round != null ? round.rules() : ua.zentix.incoming.strike.StrikeRules.live()).grid();
        // ruins forbidden while it flew: those the players were given ahead must not fall with the wave
        if (strikeId >= 0 && !IncomingConfig.SERVER.nukeBlockDamage.get()) PacketDistributor.sendToPlayersInDimension(level, new S2C.NukeCancelled(java.util.List.of(strikeId)));
        PacketDistributor.sendToPlayersInDimension(level, new S2C.NukeDetonation(d, (float) Blackouts.nukeRadius(d, grid), strikeId,
                java.util.UUID.randomUUID()));
        Orders.queue(level, new NuclearDetonationEvent(level.dimension(), d.id(), d.burst(), yieldKt, !d.surface(), owner,
                round == null ? null : round.order(), round == null ? null : round.round(), round == null ? null : round.tag()));

        ua.zentix.incoming.progress.Progress.witness(level, d);

        long w0 = System.nanoTime();
        NuclearWorld.get(level).onDetonation(level, d, owner);
        long w1 = System.nanoTime();
        Blackouts.nuke(level, d, grid);
        if (ua.zentix.incoming.nuclear.world.NukeDiag.ON) Incoming.LOG.info("DIAG detonation #{}: before world {} ms, world {} ms, blackout {} ms", d.id(),
                (w0 - started) / 100_000 / 10.0, (w1 - w0) / 100_000 / 10.0, (System.nanoTime() - w1) / 100_000 / 10.0);
        Incoming.LOG.info("Nuclear detonation #{}: {} kt, {}, {} {} {}, scale {}, {} ms", d.id(), Math.round(yieldKt), d.surface() ? "ground burst" : "air burst",
                Mth.floor(d.burst().x), Mth.floor(d.burst().y), Mth.floor(d.burst().z), scale, (System.nanoTime() - started) / 1_000_000);
        return d;
    }

    /**
     * Detonation geometry without number, time or random detail: burst point, ground beneath, surface status, visibility.
     * Also used to prebuild ruins ({@link ua.zentix.incoming.nuclear.world.NuclearPrep}) matching the actual detonation.
     */
    public static Detonation geometry(ServerLevel level, Vec3 target, double yieldKt, boolean airBurst, float scale) {
        Terrain.Surface under = ground(level, Mth.floor(target.x), Mth.floor(target.z));
        double ground = under != null ? Math.min(under.y(), target.y) : target.y;
        if (ground <= level.getMinBuildHeight()) ground = target.y;
        double hob = airBurst ? Yield.optimalBurstHeight(yieldKt) * scale : 0;
        boolean surface = hob / scale < FireballModel.maxRadius(yieldKt, true);
        float visibility = (float) (level.isThundering() ? ThermalModel.VISIBILITY_THUNDER : level.isRaining() ? ThermalModel.VISIBILITY_RAIN : ThermalModel.VISIBILITY_CLEAR);
        return new Detonation(-1, new Vec3(target.x, ground + hob, target.z), ground, yieldKt, surface, 0, 0, 0, visibility, 0, scale, false,
                (float) IncomingConfig.SERVER.waveSpeed());
    }

    /** Surface point above target (surface strike: target is a map position). */
    public static Vec3 surfaceAt(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        Terrain.Surface under = ground(level, p.getX(), p.getZ());
        return under == null ? at : new Vec3(at.x, under.y(), at.z);
    }

    /** Ground in column from ready chunk; Nether ceiling is not ground; null for unready chunk (point remains target). */
    private static Terrain.@Nullable Surface ground(ServerLevel level, int x, int z) {
        Terrain.Surface s = Terrain.estimate(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z, Terrain.Allowed.CHUNK);
        return s.source() == Terrain.Source.CHUNK ? s : null;
    }

    /**
     * Beyond this (blocks), neither light nor prompt radiation affects entities: 1st-degree burns for the most
     * sensitive or 50 rem. Retinal burns reach farther: {@link PulseJob} collects players out to that range itself
     * ({@link FlashEyes#reach}).
     */
    public static double exposureRange(Detonation d) {
        double burnRange = d.blocks(ThermalModel.rangeForFluence(BurnInjury.lowest(d.yieldKt()), d.yieldKt(), d.surface(), d.visibility()));
        double radRange = d.blocks(radiusForDose(d.yieldKt(), 50));
        return Math.max(burnRange, radRange);
    }

    /**
     * Light and prompt radiation on one entity within {@link #exposureRange} (selected by caller).
     * Runs under budget ({@link NuclearWorld}), not on detonation tick.
     *
     * @param owner the detonation's owner; credited when online in any level at this moment ({@link StrikeOwner})
     * @return whether affected (alive and not in creative mode)
     */
    public static boolean expose(ServerLevel level, Detonation d, LivingEntity living, @Nullable UUID owner) {
        return expose(level, d, living, owner, false);
    }

    /**
     * Same; {@code late} — the body was not in memory when the pulse passed and loads now ({@code LateExposure}): it receives
     * the burns and dose of its place, its sickness runs from the detonation, but nothing that happens only at that moment
     * (fleeing the flash).
     */
    public static boolean expose(ServerLevel level, Detonation d, LivingEntity living, @Nullable UUID owner, boolean late) {
        if (!living.isAlive()) return false;
        // once per body and detonation, whichever path comes first: the pulse list or a load after it (LateExposure;
        // players are not caught up, so they carry no mark)
        if (!(living instanceof Player)) {
            NukeSeen seen = living.getData(ModAttachments.NUKE_SEEN);
            if (seen.pulsed(d.id())) return false;
            living.setData(ModAttachments.NUKE_SEEN, seen.withPulse(d.id()));
        }
        // creative and spectator: no burns or dose (as with damage)
        if (living instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        Vec3 eye = living.getEyePosition();
        double share = ua.zentix.incoming.nuclear.fright.Frights.share(level, d, living);
        ServerPlayer attacker = StrikeOwner.online(level, owner);
        if (share > 0) {
            if (living instanceof ServerPlayer player) FlashEyes.flash(level, d, player, attacker);
            FlashBurns.burn(level, d, living, share * d.fluence(eye), owner);
            // saw flash: flee
            if (!late) MobPanic.flash(d, living, level.getGameTime());
        } else if (!late && living instanceof net.minecraft.world.entity.Mob mob) {
            ua.zentix.incoming.nuclear.fright.Frights.noticed(level, d, mob);
        }
        double rem = PromptRadiationModel.doseRem(Math.max(1, d.metres(eye.distanceTo(d.burst()))), d.yieldKt());
        // less than a rem unshielded: no shielding rays needed (players reach retinal-burn range, tens of kilometers)
        if (rem < 1) return true;
        // walls and ground on the way, then what the body wears (both stop new exposure only)
        rem *= Shielding.prompt(level, eye, d.burst()) * WornShielding.transmitted(living);
        if (rem < 1) return true;
        float gy = (float) (rem / PromptRadiationModel.REM_PER_GY);
        if (living instanceof ServerPlayer player) {
            if (IncomingConfig.SERVER.nukeRadiation.get()) RadiationTicker.addDose(player, gy, d);
        } else if (IncomingConfig.SERVER.nukeMobRadiation.get()) {
            // mobs get sick like players (undead and armor stands do not); a mob loaded late was dosed at the burst, as long
            // ago as the detonation's own strike clock says (its body had that one cause then)
            if (RadiationTicker.affectsMob(living)) RadiationTicker.addDose(living, gy, d, late
                    ? NuclearEvents.get(level).seconds(d, level) / ua.zentix.base.api.WorldClock.SECONDS_PER_TICK : 0);
        } else if (ua.zentix.base.api.Furnishing.is(living)) {
            return true;
        } else if (rem >= 1000) {
            StrikeOwner.hurt(living, ModDamageTypes.source(level, ModDamageTypes.RADIATION, null, attacker), Float.MAX_VALUE);
        } else if (rem >= 400) {
            StrikeOwner.hurt(living, ModDamageTypes.source(level, ModDamageTypes.RADIATION, null, attacker), living.getMaxHealth() * 0.5f);
        }
        return true;
    }

    /** Whether entity sees any part of the fireball ({@link #seenShare}). */
    public static boolean sees(Level level, Detonation d, LivingEntity e) {
        return seenShare(level, d, e) > 0;
    }

    /**
     * Visible share of the fireball from the entity's eyes ({@link ThermalShadow}): nearby, actual block ray toward the
     * middle of the ball (walls, roof hide all of it); farther, heightmap terrain line on the ball axis (hills,
     * houses), densely to {@link #NEAR_TERRAIN}, sparse points beyond to avoid kilometer-long rays.
     */
    public static double seenShare(Level level, Detonation d, LivingEntity e) {
        Vec3 eye = e.getEyePosition();
        Vec3 dir = ThermalShadow.aim(d).subtract(eye);
        double len = dir.length();
        Vec3 near = eye.add(dir.scale(Math.min(1, 48 / Math.max(len, 1e-3))));
        // block ray only through loaded chunks: server must not load world for this check
        if (Terrain.readyAlong(level, eye, near) && level.clip(new ClipContext(eye, near, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS) return 0;
        // sparse ThermalShadow points for a distant eye miss nearby terrain (ridge a hundred meters away with fireball
        // 30 km away): from ray end to NEAR_TERRAIN, heightmap every TERRAIN_STEP blocks while chunks ready
        Vec3 until = Terrain.readyUntil(level, near, eye.add(dir.scale(Math.min(1, NEAR_TERRAIN / Math.max(len, 1e-3)))));
        return ThermalShadow.share(d, ThermalShadow.eyeLine(d, eye, near, until, TERRAIN_STEP,
                (x, z) -> Terrain.height(level, Heightmap.Types.MOTION_BLOCKING, x, z)));
    }

    /** Range where prompt-radiation dose falls to {@code rem}, m (bisection of monotonic model). */
    private static double radiusForDose(double yieldKt, double rem) {
        double lo = 1, hi = 100_000;
        for (int i = 0; i < 60; i++) {
            double m = Math.sqrt(lo * hi);
            if (PromptRadiationModel.doseRem(m, yieldKt) > rem) lo = m;
            else hi = m;
        }
        return lo;
    }
}
