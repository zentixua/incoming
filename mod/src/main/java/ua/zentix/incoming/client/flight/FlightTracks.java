package ua.zentix.incoming.client.flight;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.entity.ArrivalQueue;
import ua.zentix.incoming.entity.BomberEntity;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.Hearing;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Client projectile paths by UUID ({@link FlightTrack}): entity while client has it, otherwise server packets
 * {@link S2C.FarFlights} played out by the same clock ({@link FarPath}); one path switches seamlessly between them. Used by projectile sound
 * ({@code ClientSounds}) and far view ({@code client.far.FarFlightRenderer}). Time is own client ticks
 * ({@link #now}), stopped while paused.
 */
public final class FlightTracks {
    static {
        LeftWorld.session(FlightTracks::logout);
    }

    private static final Map<UUID, FlightTrack> TRACKS = new HashMap<>();
    /** SAM missile paths from client view, separate: no weapon assigned ({@link FlightTrack#interceptor}). */
    private static final Map<UUID, FlightTrack> INTERCEPTORS = new HashMap<>();
    /** Flights that go by the server's packets, of either kind. */
    private static final Map<UUID, FarPath> FAR = new LinkedHashMap<>();

    /** What is shown as these flights come to their ends. */
    private record Waiting(Set<UUID> flights, Runnable show) {}

    private static final List<Waiting> WAITING = new ArrayList<>();
    /**
     * No new data for this many ticks (entity gone, no packets) ends flight. Sound falls silent and distant
     * projectile vanishes sooner, as soon as required time lacks data ({@link FlightTrack#covers}); this timeout
     * prevents a server pausing a second from cutting distant sound.
     */
    static final int STALE = 40;
    /**
     * Ended flight retained this long: sound travels no longer to ear ({@link Hearing#MAX_DELAY}), distant trail
     * fades in that time.
     */
    public static final int RINGOUT = Hearing.MAX_DELAY;
    private static long tick;
    /** World where paths were recorded: dimension change gives new world; old paths do not fly there. */
    private static ClientLevel world;

    private FlightTracks() {}

    /** Current path time, client ticks. */
    public static long now() {
        return tick;
    }

    /** Once per client tick (unpaused): entity samples, end flights with no recent data. */
    public static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            reset();
            world = null;
            return;
        }
        if (level != world) {
            reset();
            world = level;
        }
        due();
        tick++;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof StrikeProjectile p && p.isActive()) {
                track(p.getUUID(), p.weapon(), p instanceof BomberEntity).record(tick, p);
                came(p.getUUID());
            } else if (e instanceof InterceptorEntity i && !i.isRemoved()) {
                FlightTrack t = INTERCEPTORS.get(i.getUUID());
                if (t != null && t.confirmedEnd()) continue;
                if (t == null || t.isDead()) INTERCEPTORS.put(i.getUUID(), t = FlightTrack.interceptor(i.getUUID()));
                t.record(tick, i);
                came(i.getUUID());
            }
        }
        play(level.tickRateManager().runsNormally());
        expire(TRACKS, tick);
        expire(INTERCEPTORS, tick);
    }

    /** What waited for flights that came to their ends in the last tick and have been drawn there. */
    static void due() {
        for (Waiting w : List.copyOf(WAITING)) {
            if (w.flights.stream().anyMatch(FAR::containsKey)) continue;
            WAITING.remove(w);
            w.show.run();
        }
    }

    /** No data beyond {@link #STALE} ends flight; ended flights forgotten after {@link #RINGOUT}. */
    static void expire(Map<UUID, FlightTrack> tracks, long tick) {
        tracks.values().removeIf(t -> {
            // Entity gone: a distant path may arrive with a packet yet; not ended.
            if (!t.isDead() && tick - t.lastTick() > STALE) t.die(tick);
            return t.isDead() && tick - t.deathTick() > RINGOUT;
        });
    }

    /** Projectiles absent on client but already audible or visible: path from server data. */
    public static void received(S2C.FarFlights packet) {
        if (Minecraft.getInstance().level == null) return;
        hear(packet);
    }

    /** A packet's flights, each to its path; separate from world to test entity → distant path transition. */
    static void hear(S2C.FarFlights packet) {
        double at = packet.tick() == S2C.FarFlights.NO_TICK ? tick : packet.tick();
        // what was drawn already first: a new one goes by the clock of what is beside it
        for (boolean fresh : new boolean[]{false, true}) {
            for (S2C.FarFlight f : packet.flights()) {
                FlightTrack t = (f.interceptor() ? INTERCEPTORS : TRACKS).get(f.id());
                boolean drawn = t != null && !t.isDead() && t.arrivals() != null && tick - t.lastTick() <= 1;
                if ((FAR.containsKey(f.id()) || drawn) == fresh) continue;
                FarPath p = FAR.get(f.id());
                if (p != null) p.hear(at, f);
                // its end, told with the entity still there or never drawn: at once
                else if (f.ended()) receive(f, tick);
                else if (t == null || !t.confirmedEnd())
                    FAR.put(f.id(), drawn ? FarPath.of(at, f, t.arrivals(), t.drawn(f, tick), tick - t.lastTick()) : FarPath.of(at, f, beside(f.pos())));
            }
        }
        // a recording made before does not tell who is gone
        if (packet.tick() == S2C.FarFlights.NO_TICK) for (S2C.FarFlight f : packet.flights()) if (FAR.get(f.id()) != null) FAR.get(f.id()).untold();
        if (!packet.whole()) return;
        Set<UUID> here = packet.flights().stream().map(S2C.FarFlight::id).collect(Collectors.toSet());
        FAR.forEach((id, p) -> {
            if (!here.contains(id) && p.heard() < at) p.gone();
        });
    }

    /** The far flight drawn nearest to {@code at}; null: none. */
    @Nullable
    private static FarPath beside(Vec3 at) {
        FarPath nearest = null;
        double best = Double.MAX_VALUE;
        for (FarPath p : FAR.values()) {
            double d = p.drawn() == null ? Double.MAX_VALUE : p.drawn().pos().distanceToSqr(at);
            if (d < best) {
                best = d;
                nearest = p;
            }
        }
        return nearest;
    }

    /** How the flight drawn at {@code drawn} has gone till now, for its entity that came at {@code at}. */
    public static ArrivalQueue.Way way(UUID id, Vec3 at, float yRot, float xRot, Vec3 step, Vec3 drawn) {
        FarPath p = FAR.get(id);
        ArrivalQueue.Way way = p == null ? null : p.way(at, yRot, xRot, step);
        return way != null ? way : ArrivalQueue.Way.straight(at, yRot, xRot, step, drawn);
    }

    /** The client's entity of it draws it from now on. */
    static void came(UUID id) {
        FAR.remove(id);
    }

    /** Every far flight's place in this client tick; {@code runs}: the world is not frozen. */
    static void play(boolean runs) {
        FAR.entrySet().removeIf(e -> {
            FarPath p = e.getValue();
            boolean stands = !runs && p.drawn() != null;
            // no word of anything for so long: the connection is gone
            S2C.FarFlight f = stands ? p.drawn() : p.quiet() > p.patience() ? null : p.next();
            if (f == null) return true;
            receive(f, tick);
            return f.ended();
        });
    }

    /** One path sample. */
    static void receive(S2C.FarFlight f, long tick) {
        FlightTrack t;
        if (f.interceptor()) {
            t = INTERCEPTORS.get(f.id());
            if (t != null && t.confirmedEnd()) return;
            if (t == null || t.isDead()) INTERCEPTORS.put(f.id(), t = FlightTrack.interceptor(f.id()));
        } else t = track(f.id(), WeaponType.byId(f.weapon()), f.bomber());
        t.record(tick, f);
        if (f.ended()) t.impact(tick, f.pos());
    }

    /** Path of a projectile or a SAM missile, or {@code null}. */
    @Nullable
    public static FlightTrack any(UUID id) {
        FlightTrack t = TRACKS.get(id);
        return t != null ? t : INTERCEPTORS.get(id);
    }

    /** Projectile path: ongoing or new (previous flight with same UUID ended). */
    static FlightTrack track(UUID id, WeaponType weapon, boolean bomber) {
        FlightTrack t = TRACKS.get(id);
        if (t == null || t.isDead()) {
            t = new FlightTrack(id, weapon, bomber);
            TRACKS.put(id, t);
        }
        return t;
    }

    /** Current projectile path or {@code null}. */
    public static FlightTrack get(UUID id) {
        return TRACKS.get(id);
    }

    public static Collection<FlightTrack> all() {
        return Collections.unmodifiableCollection(TRACKS.values());
    }

    /** SAM missile paths (engine sound, trail and launch cloud). */
    public static Collection<FlightTrack> interceptors() {
        return Collections.unmodifiableCollection(INTERCEPTORS.values());
    }

    /** Checks: {@code t} is that SAM missile's path. */
    static void interceptorForTest(FlightTrack t) {
        INTERCEPTORS.put(t.id, t);
    }

    /** Current SAM missile path or {@code null}. */
    public static FlightTrack interceptor(UUID id) {
        return INTERCEPTORS.get(id);
    }

    /**
     * Projectile {@code id} exploded at {@code at}: its flight ends there, and {@code show}, what is seen and heard of that, comes as it is drawn there. An entity's, whose
     * clock has no lag left at the end of a dive, ends this tick ({@link FlightTrack#impact(long, Vec3)}); a far flight a tick or two later, by its own clock.
     */
    public static void landed(UUID id, Vec3 at, Runnable show) {
        FarPath p = FAR.get(id);
        if (p != null && p.end(at, true)) {
            WAITING.add(new Waiting(Set.of(id), show));
            return;
        }
        FAR.remove(id);
        FlightTrack t = TRACKS.get(id);
        if (t != null) t.impact(tick, at);
        show.run();
    }

    /**
     * An interceptor burst at {@code at}, and hit {@code target} (null: none): {@code show} comes as those of the two that are far flights are drawn there. Where a target the
     * client has as an entity was hit, its wreck stands already: at once.
     */
    public static void intercepted(@Nullable UUID target, Vec3 at, Runnable show) {
        Set<UUID> flights = new HashSet<>();
        FarPath hit = target == null ? null : FAR.get(target);
        if (hit != null && hit.end(at, false)) flights.add(target);
        else if (target != null) {
            FAR.remove(target);
            FlightTrack t = TRACKS.get(target);
            if (t != null) t.impact(tick);
        }
        if (target == null || hit != null) FAR.forEach((id, p) -> {
            if (p.endsAt(at)) flights.add(id);
        });
        if (flights.isEmpty()) show.run();
        else WAITING.add(new Waiting(flights, show));
    }

    /** Conventional all-clear: these flights ended immediately (no explosion, no fading trail). */
    public static void cancelled(Collection<UUID> projectiles) {
        projectiles.forEach(TRACKS::remove);
        projectiles.forEach(FAR::remove);
    }

    /** All-clear including nuclear. */
    public static void reset() {
        TRACKS.clear();
        INTERCEPTORS.clear();
        FAR.clear();
        WAITING.clear();
    }

    /**
     * World exit: clear client-world reference too; without world {@link #tick} does not run, so it would retain
     * old world with chunks and entities in menu until next world entry.
     */
    public static void logout() {
        reset();
        world = null;
    }
}
