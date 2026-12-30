package ua.zentix.incoming.warhead;

import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.claim.StrikeClaims;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.strike.ImpactWork;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.Terrain;

import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/**
 * Chunks reached by explosion (or entire explosion timeline): vanilla region ticket ({@link AreaLoader}, ticking
 * only with ready neighbors) keeps them fully loaded and loads unready ones in background. Needed because
 * detonating projectile releases its own/target-area tickets: neighbors immediately drop below “ready”, so
 * secondary detonation a few ticks later would read synchronously, waiting inside tick. Ticket unsaved; each area
 * has its own key, so neighboring salvo explosions do not release each other's tickets. Also crater-fall area
 * ({@link CraterFalls}).
 * <p>
 * Multiple holders possible: timeline and its queued impact work units (debris, fragments, fuel), which
 * large salvos finish later than timeline. Last holder releases area ({@link #retain}).
 * <p>
 * Impact units record measurements here ({@link #record}); last holder logs summary: units, debris,
 * elapsed ticks, longest unit.
 */
final class BlastArea {
    private static final TicketType<UUID> TYPE = TicketType.create("incoming_blast", Comparator.<UUID>naturalOrder());

    private final Vec3 centre;
    private final double reach;
    private final ChunkPos chunk;
    /** Ticket level 33 − distance: fully loaded square ±distance chunks around {@link #chunk}. */
    private final int distance;
    private final UUID key = UUID.randomUUID();
    /** Holders not yet releasing area. */
    private int holders = 1;

    /** Strike work summary: units, time, longest, completion by kind, explosion ray steps. */
    private long heldAt;
    private long lastUnitAt;
    private int units;
    private long nanos;
    private long maxUnit;
    private ImpactCost.Kind maxKind = ImpactCost.Kind.DEBRIS;
    private final int[] done = new int[ImpactCost.Kind.values().length];
    /** The order round whose impact this area is ({@link ImpactWork}); null without one (tests, crashes). */
    private final ImpactWork.@Nullable Impact impact;
    /** World rules every job of this strike changes the world under: its round's, or the config's when the area opened. */
    private final StrikeRules rules;

    /** Game time the strike's show ends ({@link StrikeShow}); {@link Long#MIN_VALUE} — none (tests, explosions that are no strike). */
    private long show = Long.MIN_VALUE;

    /** The projectile of a strike whose charge the explosions library sets off. */
    @Nullable
    private Entity direct;
    /** Claim decisions of this strike's writers ({@link StrikeClaims}). */
    private final StrikeClaims claims = new StrikeClaims(this::claimQuery);

    private BlastArea(Vec3 centre, double reach, ImpactWork.@Nullable Impact impact) {
        this.centre = centre;
        this.impact = impact;
        this.rules = impact != null ? impact.round().rules() : StrikeRules.live();
        this.reach = reach;
        this.chunk = new ChunkPos(Mth.floor(centre.x) >> 4, Mth.floor(centre.z) >> 4);
        int west = chunk.x - (Mth.floor(centre.x - reach) >> 4);
        int east = (Mth.floor(centre.x + reach) >> 4) - chunk.x;
        int north = chunk.z - (Mth.floor(centre.z - reach) >> 4);
        int south = (Mth.floor(centre.z + reach) >> 4) - chunk.z;
        this.distance = Math.max(Math.max(west, east), Math.max(north, south));
    }

    /** Acquire area: everything within {@code reach} of {@code centre} loads/stays ready until {@link #release}. */
    static BlastArea hold(ServerLevel level, Vec3 centre, double reach) {
        return hold(level, centre, reach, null);
    }

    /** Same, as round {@code impact}'s impact: the round's impact work lasts until the last holder releases the area. */
    static BlastArea hold(ServerLevel level, Vec3 centre, double reach, ImpactWork.@Nullable Impact impact) {
        BlastArea area = new BlastArea(centre, reach, impact);
        area.heldAt = level.getGameTime();
        StrikeWorld world = StrikeWorld.get(level);
        world.areas().hold(level, area.area());
        try {
            CraterFalls.get(level).open(level, area.key, centre, reach);
        } catch (RuntimeException e) {
            world.areas().release(level, area.area());
            throw e;
        }
        // last: a failed setup above leaves no round counted with nothing to release it
        if (impact != null) world.impactWork().hold(impact);
        return area;
    }

    /** Claim decisions every writer of this strike follows. */
    StrikeClaims claims() {
        return claims;
    }

    private ClaimQuery claimQuery(ServerLevel level) {
        return new ClaimQuery(level, direct, ModDamageTypes.source(level, ModDamageTypes.STRIKE, direct, null), centre);
    }

    /** Whose name the strike's claim queries carry, and the event the libraries' writers know it by. */
    void struckBy(@Nullable Entity projectile, Cause cause) {
        direct = projectile;
        claims.of(cause);
    }

    /** World rules this strike's jobs change the world under ({@link StrikeRules}). */
    StrikeRules rules() {
        return rules;
    }

    /** The strike's show ends at game time {@code end} ({@link StrikeShow}). */
    void show(long end) {
        show = end;
    }

    /** Game time the strike's show ends; {@link Long#MIN_VALUE} — none. */
    long show() {
        return show;
    }

    /** Another holder (unit may outlive acquirer): release with own {@link #release}. */
    BlastArea retain() {
        if (holders <= 0) throw new IllegalStateException("blast area already released");
        holders++;
        return this;
    }

    /**
     * Strike work {@code kind} took {@code took} ns, completed {@code count} (explosions, blocks, debris): add to
     * world-tick measurement ({@link ImpactCost}) and strike summary.
     */
    void record(ServerLevel level, ImpactCost.Kind kind, long took, int count) {
        record(level, StrikeWorld.get(level).impactCost(), kind, took, count);
    }

    void record(ServerLevel level, ImpactCost cost, ImpactCost.Kind kind, long took, int count) {
        cost.add(kind, took, count);
        units++;
        nanos += took;
        done[kind.ordinal()] += count;
        if (took > maxUnit) {
            maxUnit = took;
            maxKind = kind;
        }
        lastUnitAt = level.getGameTime();
    }

    boolean ready(ServerLevel level) {
        return Terrain.readyAround(level, centre, reach);
    }

    /** Holder releases area; last removes ticket/closes falling. */
    void release(ServerLevel level) {
        if (holders <= 0 || --holders > 0) return;
        StrikeWorld.get(level).areas().release(level, area());
        if (impact != null) StrikeWorld.get(level).impactWork().release(impact);
        CraterFalls.get(level).close(level, key);
        // Distant Horizons LOD: crater now, later falls when area stops falling.
        long now = level.getGameTime();
        DhUpdates.markArea(level, centre, reach, now + DhUpdates.SETTLE);
        DhUpdates.markArea(level, centre, reach, now + CraterFalls.GRACE);
        if (units > 0) {
            if (Incoming.LOG.isDebugEnabled()) Incoming.LOG.debug(summary(level.dimension().location().toString()));
            StrikeWorld.get(level).impactCost().strikeDone();
        }
    }

    /** Strike summary line (for {@code tools/logscan.py}). */
    String summary(String dimension) {
        return String.format(Locale.ROOT, "Strike summary (%s) at %d %d %d: units %d, debris %d, over %d ticks, total %s ms, longest unit %s ms (%s)",
                dimension, Mth.floor(centre.x), Mth.floor(centre.y), Mth.floor(centre.z), units, done[ImpactCost.Kind.DEBRIS.ordinal()],
                lastUnitAt - heldAt + 1, ms(nanos), ms(maxUnit), maxKind.label());
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1e6);
    }

    private AreaLoader.Area area() {
        return new AreaLoader.Area(TYPE, chunk, distance, key);
    }

    Vec3 centre() {
        return centre;
    }
}
