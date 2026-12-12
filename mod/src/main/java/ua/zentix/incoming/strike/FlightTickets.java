package ua.zentix.incoming.strike;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Projectile target area: chunks load (and generate) in background during approach, so entities tick by arrival
 * and the projectile (in-world or materializing from virtual flight) hits normally. Preload area, but start
 * ticking (mobs, block entities, spawning) only in final approach seconds ({@code TargetAreaHold}) and as ready
 * ({@link AreaLoader}). Each projectile has its own ticket (UUID key): same-point salvos do not remove each
 * other's tickets. Missile approach strips are shared ({@link #holdApproach}). Tickets are unsaved: after
 * restart, projectile reacquires its own.
 */
public final class FlightTickets {
    private static final TicketType<UUID> TYPE = TicketType.create("incoming_flight", Comparator.<UUID>naturalOrder());
    /**
     * Ticket level 33 − 4 = 29: entities tick in 5×5 chunks around target (±40 blocks), 9×9 loaded; projectile
     * appears before target, neighbors ready for explosion and debris.
     */
    public static final int DISTANCE = 4;
    /** Lancet target area ({@code LoiterEntity.targetArea}): level 27, entire orbit in ticking chunks. */
    public static final int LOITER_DISTANCE = 6;

    /**
     * Blocks from any point of the centre chunk that entities surely tick for an area held at {@code distance}: level
     * 33 − distance at the centre, entity ticking to level 31, so distance − 2 chunks around the centre chunk.
     */
    public static int tickingReach(int distance) {
        return (distance - 2) * 16;
    }
    /**
     * Approach strip ({@link #approach}): level 33 − 3 = 30 areas, entities tick in 3×3 chunks around center
     * (vanilla allows them once 5×5 ready; 7×7 loaded).
     */
    public static final int APPROACH_DISTANCE = 3;
    /** Approach-strip center spacing, blocks: two chunks, so adjacent 3×3 squares overlap even diagonally. */
    private static final double APPROACH_STEP = 32;
    /**
     * Approach-strip cap per strip length and fan ({@link #approachCap}): computed once, a pure function of its key.
     */
    private static final Map<Fan, Integer> CAPS = new ConcurrentHashMap<>();
    /** Shared strip-area key for all projectiles; holders tracked in {@link StrikeWorld#approach}. */
    private static final UUID APPROACH_KEY = UUID.nameUUIDFromBytes("incoming:approach".getBytes(StandardCharsets.UTF_8));

    private FlightTickets() {}

    /**
     * Approach strip: {@link #APPROACH_DISTANCE} area centers along {@code length} blocks backward from target
     * over projectile path ({@code path}: target, waypoints last to nearest, then projectile), forming a
     * continuous 3-chunk-wide entity-ticking strip. Virtual projectile materializes at strip edge rather than
     * target area: approach is visible to a player at the target even with simulation distance below render
     * distance. Excludes target itself, held by target area.
     */
    public static List<ChunkPos> approach(List<Vec3> path, double length) {
        if (path.size() < 2) return List.of();
        ChunkPos target = new ChunkPos(BlockPos.containing(path.getFirst()));
        Set<ChunkPos> centres = new LinkedHashSet<>();
        double s = APPROACH_STEP, walked = 0;
        for (int i = 1; i < path.size() && s <= length; i++) {
            Vec3 a = path.get(i - 1), b = path.get(i);
            double dx = b.x - a.x, dz = b.z - a.z, d = Math.sqrt(dx * dx + dz * dz);
            // Centers on this path segment: every APPROACH_STEP along the path arc from target.
            for (; s <= length && s <= walked + d; s += APPROACH_STEP) {
                double t = (s - walked) / d;
                ChunkPos c = new ChunkPos(BlockPos.containing(a.x + dx * t, a.y, a.z + dz * t));
                if (!c.equals(target)) centres.add(c);
            }
            walked += d;
        }
        return List.copyOf(centres);
    }

    /**
     * Someone to see approach to {@code aim}: player in this world within server render distance and {@code leg}
     * horizontally. Otherwise no strip needed: projectile enters at target area like others.
     */
    public static boolean watched(ServerLevel level, Vec3 aim, double leg) {
        double r = level.getServer().getPlayerList().getViewDistance() * 16.0 + leg;
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - aim.x, dz = p.getZ() - aim.z;
            if (dx * dx + dz * dz <= r * r) return true;
        }
        return false;
    }

    /**
     * Acquire approach strip for {@code flight}. World strip areas are shared (one key): the strips of a salvo at one
     * point share their areas near the aim and wherever their headings run together; release an area when no
     * projectile holds it. At most {@code cap} chunks ({@link #approachCap}) loaded by all strip areas together: reject entire
     * strip if it does not fit (false); projectile enters at target area instead. Each strip area loads 7×7 chunks; in
     * ungenerated terrain this shares players' generation queue.
     */
    public static boolean holdApproach(ServerLevel level, List<ChunkPos> centres, UUID flight, int cap) {
        StrikeWorld world = StrikeWorld.get(level);
        Map<ChunkPos, Set<UUID>> refs = world.approach();
        if (centres.stream().anyMatch(c -> !refs.containsKey(c))) {
            Set<ChunkPos> all = new HashSet<>(refs.keySet());
            all.addAll(centres);
            if (loaded(all) > cap) return false;
        }
        take(level, centres, flight);
        return true;
    }

    /**
     * Move {@code flight}'s strip from {@code held} to {@code centres} where they fit {@code cap} without the part
     * only it holds; the shared and new areas are held before the old ones go, so no chunk drops a level between.
     * False: no room, the old strip stays.
     */
    public static boolean moveApproach(ServerLevel level, List<ChunkPos> held, List<ChunkPos> centres, UUID flight, int cap) {
        Map<ChunkPos, Set<UUID>> refs = StrikeWorld.get(level).approach();
        Set<ChunkPos> all = new HashSet<>(centres);
        for (Map.Entry<ChunkPos, Set<UUID>> e : refs.entrySet()) {
            Set<UUID> by = e.getValue();
            if (!(by.size() == 1 && by.contains(flight))) all.add(e.getKey());
        }
        if (loaded(all) > cap) return false;
        take(level, centres, flight);
        List<ChunkPos> left = new ArrayList<>(held);
        left.removeAll(centres);
        releaseApproach(level, left, flight);
        return true;
    }

    private static void take(ServerLevel level, List<ChunkPos> centres, UUID flight) {
        StrikeWorld world = StrikeWorld.get(level);
        Map<ChunkPos, Set<UUID>> refs = world.approach();
        for (ChunkPos c : centres) {
            Set<UUID> by = refs.computeIfAbsent(c, k -> new HashSet<>());
            if (by.isEmpty()) world.areas().hold(level, approachArea(c));
            by.add(flight);
        }
    }

    /**
     * Most chunks the world's approach strips may load together, for strips of {@code spec}'s visible leg: as many as
     * one salvo of it can load at one point however its rounds come in. A round flies its final leg on its own heading
     * (salvo scatter {@link SalvoData#HEADING_SCATTER}) and lane ({@link WeaponSpec.Lanes}: up to halfWidth aside,
     * converging over the last {@code converge} blocks), so its strip runs from the aim within that many degrees of the
     * salvo's heading plus the lane's angle, atan(halfWidth / converge): the strips of every bearing in that fan load at
     * most this many (sampled over headings and aim positions within the chunk; {@code ApproachCapTest} plans salvos
     * with the launch's routes against it). A smaller cap, such as two strips (620 chunks), leaves a round of a watched four-round
     * salvo to enter partway along a neighbour's strip, 250–390 blocks out, in about one salvo of three ({@code
     * missileSalvoEntersWorldAtApproachEdge}). A salvo spread around its point, a moving target or waypoints within the
     * leg can load more than the fan: a strip that does not fit is refused. Another strike's strips fit beside a salvo
     * only while it spreads narrower. 0 without a visible leg. Worked out for every weapon at server start ({@link
     * #onServerStarted}); a flight scale changed in play works out its own on first use.
     */
    public static int approachCap(WeaponSpec spec) {
        double leg = spec.airframe().visibleLeg();
        if (leg <= 0) return 0;
        WeaponSpec.Lanes lanes = spec.lanes();
        double lane = lanes.halfWidth() > 0 && lanes.converge() > 0 ? Math.toDegrees(Math.atan2(lanes.halfWidth(), lanes.converge())) : 0;
        return CAPS.computeIfAbsent(new Fan(leg, SalvoData.HEADING_SCATTER + lane), FlightTickets::fanChunks);
    }

    private record Fan(double leg, double half) {}

    /** Approach caps worked out before the first strike: sampling the fan takes tens of milliseconds. */
    public static void onServerStarted(ServerStartedEvent e) {
        for (WeaponType w : WeaponType.values()) approachCap(w.spec());
    }

    /** Chunks loaded by strips of {@code f.leg} from one aim on every bearing within ±{@code f.half} degrees of a heading, worst case. */
    private static int fanChunks(Fan f) {
        // Bearings two blocks apart at the strip's end: a strip between two of them meets no chunk both miss.
        double step = Math.toDegrees(2 / f.leg());
        int worst = 0;
        for (int heading = 0; heading < 90; heading += 5) {
            for (double[] at : new double[][] {{0.5, 0.5}, {8, 8}, {15.5, 15.5}, {0.5, 15.5}}) {
                Vec3 aim = new Vec3(at[0], 0, at[1]);
                Set<ChunkPos> centres = new HashSet<>();
                for (double b = heading - f.half(); b <= heading + f.half() + 1e-9; b += step) {
                    double a = Math.toRadians(b);
                    centres.addAll(approach(List.of(aim, aim.add(2 * f.leg() * Math.cos(a), 0, 2 * f.leg() * Math.sin(a))), f.leg()));
                }
                worst = Math.max(worst, loaded(centres));
            }
        }
        return worst;
    }

    /** Chunks loaded by strip areas centred at {@code centres}: their squares of radius {@link #APPROACH_DISTANCE}. */
    static int loaded(Collection<ChunkPos> centres) {
        LongOpenHashSet chunks = new LongOpenHashSet();
        int r = APPROACH_DISTANCE;
        for (ChunkPos c : centres) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) chunks.add(ChunkPos.asLong(c.x + dx, c.z + dz));
        }
        return chunks.size();
    }

    /** Release {@code flight}'s approach strip: release areas nobody else holds. */
    public static void releaseApproach(ServerLevel level, List<ChunkPos> centres, UUID flight) {
        StrikeWorld world = StrikeWorld.get(level);
        Map<ChunkPos, Set<UUID>> refs = world.approach();
        for (ChunkPos c : centres) {
            Set<UUID> by = refs.get(c);
            if (by == null || !by.remove(flight) || !by.isEmpty()) continue;
            refs.remove(c);
            world.areas().release(level, approachArea(c));
        }
    }

    /** World approach-strip areas acquired (tests). */
    public static int approachAreas(ServerLevel level) {
        return StrikeWorld.get(level).areas().count(TYPE, APPROACH_KEY);
    }

    /** Chunks the world's approach strips load together (tests). */
    public static int approachChunks(ServerLevel level) {
        return loaded(StrikeWorld.get(level).approach().keySet());
    }

    private static AreaLoader.Area approachArea(ChunkPos c) {
        return new AreaLoader.Area(TYPE, c, APPROACH_DISTANCE, APPROACH_KEY);
    }

    /** Ticking target areas held by {@code flight}, excluding approach strip (tests). */
    public static int ticking(ServerLevel level, UUID flight) {
        return StrikeWorld.get(level).areas().count(TYPE, flight, true);
    }

    /** Areas held by {@code flight}: target area plus approach-strip areas shared with others (tests). */
    public static int held(ServerLevel level, UUID flight) {
        StrikeWorld world = StrikeWorld.get(level);
        int approach = (int) world.approach().values().stream().filter(by -> by.contains(flight)).count();
        return world.areas().count(TYPE, flight) + approach;
    }

    /** {@code distance} is ticket level: default {@link #DISTANCE}; 6 entity-ticks a 9×9 square. */
    public static void hold(ServerLevel level, ChunkPos pos, int distance, UUID flight, boolean hold) {
        hold(level, pos, distance, flight, true, hold);
    }

    /**
     * Same; {@code ticks} false means loading only ({@link AreaLoader.Area#ticks}); ticking starts when
     * projectile acquires it as ticking ({@code TargetAreaHold}).
     */
    public static void hold(ServerLevel level, ChunkPos pos, int distance, UUID flight, boolean ticks, boolean hold) {
        AreaLoader.Area area = new AreaLoader.Area(TYPE, pos, distance, flight, ticks);
        if (hold) StrikeWorld.get(level).areas().hold(level, area);
        else StrikeWorld.get(level).areas().release(level, area);
    }
}
