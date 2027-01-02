package ua.zentix.incoming.strike;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.entity.BomberEntity;
import ua.zentix.incoming.defense.DefenseWorld;
import ua.zentix.incoming.defense.Interceptor;
import ua.zentix.incoming.defense.InterceptorSpec;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.base.api.sound.SoundWeather;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Projectiles absent from the client. Entities reach a client only within its render distance (and their type's
 * tracking range); outside-world flights ({@link VirtualFlights}) have no entity on any client. But missile engines
 * or MLRS projectile howls are audible farther, and exhaust, trails and bodies visible farther still. Each player receives
 * projectiles in their world that they lack and can already hear ({@link Hearing#audible}) or see ({@link #range}): audible ones
 * once per {@link S2C.FarFlights#PERIOD} ticks, visible-only once per {@link S2C.FarFlights#FAR_PERIOD}, at most
 * {@link #LIMIT} nearest. Client uses the same sound as for an entity and draws the distant projectile; when the entity
 * appears, it continues seamlessly from it.
 */
public final class FarFlights {
    /** Maximum projectiles per player packet: nearest (distant ones in large salvos are single-pixel dots). */
    static final int LIMIT = 64;

    private FarFlights() {}

    /** World attachment ({@link ModAttachments#LOST_FLIGHTS}): which flights left which players' view in this tick, and who was sent any. */
    public static final class Lost {
        private final Map<UUID, Set<UUID>> byPlayer = new HashMap<>();
        /** Players whose last whole packet had flights in it, or who were told of one since: the next is sent even if it is empty. */
        private final Set<UUID> told = new HashSet<>();
    }

    /**
     * A player's client loses the entity. If the flight goes on, it is told so in the same tick and not at the next period: with nothing to go by for up to four ticks the
     * projectile, its smoke and its sound were gone for that while. (One that ended is not told of: a client that went on by itself would show it flying on.)
     */
    public static void onStopTracking(PlayerEvent.StopTracking e) {
        UUID id = e.getTarget() instanceof StrikeProjectile p ? p.getUUID() : e.getTarget() instanceof InterceptorEntity i ? i.getUUID() : null;
        if (id != null && e.getTarget().level() instanceof ServerLevel level)
            level.getData(ModAttachments.LOST_FLIGHTS).byPlayer.computeIfAbsent(e.getEntity().getUUID(), k -> new HashSet<>()).add(id);
    }

    public static void onServerTick(ServerTickEvent.Post e) {
        int tick = e.getServer().getTickCount();
        boolean due = tick % S2C.FarFlights.PERIOD == 0, silent = tick % S2C.FarFlights.FAR_PERIOD == 0;
        for (ServerLevel level : e.getServer().getAllLevels()) {
            Map<UUID, Set<UUID>> lost = Map.of();
            Set<UUID> told = Set.of();
            if (level.hasData(ModAttachments.LOST_FLIGHTS)) {
                Map<UUID, Set<UUID>> kept = level.getData(ModAttachments.LOST_FLIGHTS).byPlayer;
                if (!kept.isEmpty()) {
                    lost = Map.copyOf(kept);
                    kept.clear();
                }
                told = level.getData(ModAttachments.LOST_FLIGHTS).told;
                if (silent && !told.isEmpty()) told.removeIf(id -> level.getPlayerByUUID(id) == null);
            }
            if (!due && lost.isEmpty() || level.players().isEmpty()) continue;
            List<StrikeProjectile> flights = flights(level);
            List<Interceptor> interceptors = DefenseWorld.get(level).flights();
            if (flights.isEmpty() && interceptors.isEmpty() && told.isEmpty()) continue;
            for (ServerPlayer player : level.players()) {
                List<S2C.FarFlight> sent = new ArrayList<>();
                if (due) {
                    sent.addAll(sample(level, flights, player.position(), player, silent));
                    sent.addAll(sampleInterceptors(level, interceptors, player.position(), player, silent));
                }
                Set<UUID> gone = silent ? null : lost.get(player.getUUID());
                if (gone != null) {
                    gone.removeIf(id -> sent.stream().anyMatch(f -> f.id().equals(id)));
                    sent.addAll(sample(level, flights.stream().filter(p -> gone.contains(p.getUUID())).toList(), player.position(), player, true));
                    sent.addAll(sampleInterceptors(level, interceptors.stream().filter(f -> gone.contains(f.id())).toList(), player.position(), player, true));
                }
                if (sent.size() > LIMIT) {
                    Vec3 eye = player.position();
                    sent.sort(Comparator.comparingDouble(f -> f.pos().subtract(eye).horizontalDistanceSqr()));
                    sent.subList(LIMIT, sent.size()).clear();
                }
                if (sent.isEmpty() && !(silent && told.contains(player.getUUID()))) continue;
                PacketDistributor.sendToPlayer(player, new S2C.FarFlights(sent, level.getGameTime(), silent));
                // in a frozen world time stands, and the client cannot tell this packet from the one before
                if (sent.isEmpty()) {
                    if (level.tickRateManager().runsNormally()) told.remove(player.getUUID());
                }
                else level.getData(ModAttachments.LOST_FLIGHTS).told.add(player.getUUID());
            }
        }
    }

    /** All flying projectiles in the world and outside it (excluding closed launcher slots). */
    public static List<StrikeProjectile> flights(ServerLevel level) {
        List<StrikeProjectile> flights = StrikeWorld.projectiles(level);
        flights.removeIf(p -> !p.isActive());
        return flights;
    }

    /** Player projectile (horizontal) and explosion visibility distance, blocks (world setting). */
    public static double range() {
        return IncomingConfig.SERVER.farRange.get();
    }

    /**
     * Projectiles audible/visible from {@code eye} that {@code player} lacks (without a player: all), at most
     * {@link #LIMIT} nearest.
     *
     * @param silent include inaudible, visible-only projectiles (sent less often)
     */
    public static List<S2C.FarFlight> sample(ServerLevel level, List<StrikeProjectile> flights, Vec3 eye, @Nullable ServerPlayer player, boolean silent) {
        double sight = silent ? range() : 0;
        Propagation.Weather weather = SoundWeather.of(level);
        List<Candidate> found = new ArrayList<>();
        for (StrikeProjectile p : flights) {
            if (player != null && !p.isVirtual() && seenBy(level, p, player)) continue;
            // Visibility and nearest selection are horizontal, like rendering and entity tracking: flight altitude (B-2 at real
            // 12 km flight level with flight scale 1) does not hide an overhead projectile.
            double d2 = p.position().subtract(eye).horizontalDistanceSqr();
            boolean audible = Hearing.audible(p, eye, weather);
            if (!audible && d2 > sight * sight) continue;
            found.add(new Candidate(p, d2, audible));
        }
        if (found.size() > LIMIT) {
            found.sort(Comparator.comparingDouble(Candidate::d2));
            found = found.subList(0, LIMIT);
        }
        List<S2C.FarFlight> out = new ArrayList<>(found.size());
        for (Candidate c : found) out.add(sample(c.p, c.audible));
        return out;
    }

    /** Distant SAM path also serves smoke after entity leaves render distance; no new chunk loading. */
    public static List<S2C.FarFlight> sampleInterceptors(ServerLevel level, List<Interceptor> flights, Vec3 eye,
                                                       @Nullable ServerPlayer player, boolean silent) {
        List<S2C.FarFlight> out = new ArrayList<>();
        if (!silent) return out;
        double reach2 = range() * range();
        for (Interceptor f : flights) {
            if (f.done() || f.position().subtract(eye).horizontalDistanceSqr() > reach2) continue;
            if (player != null && f.view() != null) {
                ChunkMap.TrackedEntity entity = level.getChunkSource().chunkMap.entityMap.get(f.view().getId());
                if (entity != null && entity.seenBy.contains(player.connection)) continue;
            }
            out.add(interceptor(level, f, f.position(), false));
        }
        if (out.size() > LIMIT) {
            out.sort(Comparator.comparingDouble(f -> f.pos().subtract(eye).horizontalDistanceSqr()));
            return new ArrayList<>(out.subList(0, LIMIT));
        }
        return out;
    }

    /** Final path position before burst message: trail end is not extrapolated past the intercept point. */
    public static void endInterceptor(ServerLevel level, Interceptor f, Vec3 at) {
        S2C.FarFlights packet = new S2C.FarFlights(List.of(interceptor(level, f, at, true)), level.getGameTime(), false);
        double reach2 = range() * range();
        for (ServerPlayer p : level.players()) {
            if (p.position().subtract(at).horizontalDistanceSqr() <= reach2) PacketDistributor.sendToPlayer(p, packet);
        }
    }

    private static S2C.FarFlight interceptor(ServerLevel level, Interceptor f, Vec3 at, boolean ended) {
        // ticks since the motor lit (negative while rising unpowered after the cold ejection: READY, no flame or trail)
        int age = InterceptorSpec.SAM.litAge(f.age()), boost = InterceptorSpec.SAM.boostTicks();
        boolean burning = age >= 0 && age <= boost;
        Vec3 velocity = f.direction().scale(f.speed());
        float[] angles = f.viewAngles();
        Terrain.Surface surface = burning ? Terrain.estimate(level, Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z), Terrain.Allowed.CHUNK) : null;
        float ground = surface != null && surface.source() == Terrain.Source.CHUNK ? surface.y() : Float.NaN;
        return new S2C.FarFlight(f.id(), S2C.FarFlight.INTERCEPTOR, false, false, false, at, velocity, angles[0], angles[1], 0,
                (age < 0 ? FlightPhase.READY : burning ? FlightPhase.BOOST : FlightPhase.CRUISE).ordinal(), age < 0 ? f.age() : burning ? age : age - boost,
                at.add(velocity.scale(Hearing.MAX_DELAY)), ground, ended);
    }

    private record Candidate(StrikeProjectile p, double d2, boolean audible) {}

    /** Player already has the entity and handles its sound and rendering. */
    private static boolean seenBy(ServerLevel level, StrikeProjectile p, ServerPlayer player) {
        ChunkMap.TrackedEntity tracked = level.getChunkSource().chunkMap.entityMap.get(p.getId());
        return tracked != null && tracked.seenBy.contains(player.connection);
    }

    private static S2C.FarFlight sample(StrikeProjectile p, boolean audible) {
        return new S2C.FarFlight(p.getUUID(), p.weapon().id(), p instanceof BomberEntity, p instanceof BunkerBusterEntity b && b.isDrilling(),
                audible, p.seenPosition(), p.velocity(), p.getYRot(), p.getXRot(), p.roll(), p.flightPhase().ordinal(), p.phaseAge(), p.aimPoint(),
                ground(p));
    }

    /**
     * Ground beneath projectile at launch (booster burning — client launch cloud rests here): first air from a ready chunk's
     * {@code MOTION_BLOCKING} heightmap, as on client chunks; not launching or unready chunk: NaN.
     */
    private static float ground(StrikeProjectile p) {
        if (!p.flightPhase().boosterLit()) return Float.NaN;
        Terrain.Surface s = Terrain.estimate(p.level(), Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.getX()), Mth.floor(p.getZ()), Terrain.Allowed.CHUNK);
        return s.source() == Terrain.Source.CHUNK ? s.y() : Float.NaN;
    }
}
