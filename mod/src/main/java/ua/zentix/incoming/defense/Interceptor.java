package ua.zentix.incoming.defense;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Sea;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.guidance.FlightController;
import ua.zentix.incoming.guidance.Homing;
import ua.zentix.incoming.target.Sides;
import ua.zentix.incoming.util.Terrain;

import java.util.UUID;

/**
 * Interceptor missile flight: our own game model (not physical). Rail exit is upward at the spec's angle
 * (vertically from a canister for the SAM); acceleration and pursuit aim the nose at the predicted intercept point
 * every tick ({@link #aimPoint}), the nose easing into and out of each turn within the body's rate and the lateral
 * acceleration ({@link InterceptorSpec#turnLimit}), the path following the nose under power. The proximity
 * fuze bursts it at closest approach if within fuze radius ({@link #fuze}): a burst shoots the target down. There
 * is no die roll: a miss passes outside that radius; the target keeps flying and the missile turns after it while
 * fuel lasts. If the target disappears, gains a rider, becomes friendly to the SAM's owner, or fuel runs out, the missile
 * self-destructs in the air. A target that drops decoys may send it after a flare ({@link StrikeProjectile#lures}).
 * Targets are only mod projectiles ({@link StrikeProjectile}), identified by UUID.
 * <p>
 * {@link DefenseWorld} runs flight with the same code inside and outside the loaded world: in ticking chunks
 * flight has a visual entity ({@link InterceptorEntity}); elsewhere it does not. Blocks are read only in ready
 * chunks ({@link Terrain#readyUntil}); beyond them, only ready-chunk heightmaps count as ground ({@link
 * Terrain#estimate}). Flight takes no tickets and loads no chunks.
 */
public final class Interceptor {
    /** How flight ended. */
    public enum End {
        /** Burst near the target within fuze radius and shot it down. */
        KILL,
        /** Target disappeared (detonation, abort, left the world) or gained a rider: self-destruct. */
        LOST,
        /** Target became friendly to the SAM's owner (a side change mid-flight): self-destruct. */
        FRIENDLY,
        /** Fuel ran out: self-destruct. */
        FUEL,
        /** Fooled by a decoy flare: burst at it, or by itself once it burnt out. */
        DECOYED,
        /** Hit ground or a structure. */
        GROUND
    }

    /**
     * Persistent visual UUID: the entity may disappear and reappear at ticking chunks, but the smoke track stays
     * the same.
     */
    private final UUID id = UUID.randomUUID();
    private final InterceptorSpec spec;
    private final UUID target;
    @Nullable
    private final UUID owner;
    /** Launch location (for the log). */
    private final String launcher;
    /** SAM block it left; null in flight tests without one. */
    @Nullable
    private final BlockPos site;
    /** Position; flight path heading and nose (body axis), unit vectors: the nose turns first, the path follows it. */
    private Vec3 pos, dir, nose;
    /** Where it left the canister or rail. */
    private final Vec3 start;
    private double speed;
    /**
     * Nose angular velocity: axis times rate, °/tick; changes by at most {@link InterceptorSpec#tipAccel} a tick while coasting
     * (only under a tip-over jet), {@link InterceptorSpec#bodyAccel} under power.
     */
    private Vec3 spin = Vec3.ZERO;
    /** Coast turn rate between the tip-over jets' pulses, °/tick, planned when the missile clears the canister; negative before. */
    private double tipRate = -1;
    /**
     * This tick's tip-over jet: the direction its products blow out (opposite the push on the nose), times its share of full
     * thrust; zero when no jet fires.
     */
    private Vec3 jet = Vec3.ZERO;
    private int age;
    /** The decoy flare it went after instead of its target: where it falls and its velocity; null while it pursues the target. */
    @Nullable
    private Vec3 flare;
    private Vec3 flareVelocity = Vec3.ZERO;
    private int flareAge;
    @Nullable
    private End end;
    @Nullable
    private InterceptorEntity view;

    Interceptor(InterceptorSpec spec, UUID target, @Nullable UUID owner, String launcher, Vec3 rail, Vec3 dir) {
        this(spec, target, owner, launcher, null, rail, dir);
    }

    /** Missile from the SAM at {@code site}. */
    Interceptor(InterceptorSpec spec, UUID target, @Nullable UUID owner, BlockPos site, Vec3 rail, Vec3 dir) {
        this(spec, target, owner, site.toShortString(), site, rail, dir);
    }

    private Interceptor(InterceptorSpec spec, UUID target, @Nullable UUID owner, String launcher, @Nullable BlockPos site, Vec3 rail, Vec3 dir) {
        this.spec = spec;
        this.target = target;
        this.owner = owner;
        this.launcher = launcher;
        this.site = site;
        this.pos = rail;
        this.start = rail;
        this.dir = dir.normalize();
        this.nose = this.dir;
        this.speed = spec.ejectSpeed();
    }

    public UUID id() {
        return id;
    }

    public Vec3 position() {
        return pos;
    }

    /** Flight path heading, unit vector. */
    public Vec3 direction() {
        return dir;
    }

    /** Nose (body axis), unit vector: what the model and its flame point along; ahead of the path only while it pitches over. */
    public Vec3 nose() {
        return nose;
    }

    /**
     * The tip-over jet that fired this tick: the world direction its products leave the nose in, times its share of full thrust
     * (0–1); zero when none fired (in the canister, between pulses, under power).
     */
    public Vec3 jet() {
        return jet;
    }

    /** Model yaw and pitch, degrees: along the nose, never the path ({@link InterceptorEntity}, far flight samples). */
    public float[] viewAngles() {
        return FlightController.anglesTo(Vec3.ZERO, nose);
    }

    /** Speed, blocks/tick. */
    public double speed() {
        return speed;
    }

    public int age() {
        return age;
    }

    public UUID target() {
        return target;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    /** Flight has ended. */
    public boolean done() {
        return end != null;
    }

    /** How flight ended; null while it lasts. */
    @Nullable
    public End end() {
        return end;
    }

    /** Flight visual in the world (null means absent: flight is outside ticking chunks). */
    @Nullable
    public InterceptorEntity view() {
        return view;
    }

    void setView(@Nullable InterceptorEntity view) {
        this.view = view;
    }

    /**
     * Rail exit heading: upward at the spec's angle toward the target (90° is vertical; south if directly over
     * the launcher).
     */
    static Vec3 railDirection(Vec3 rail, Vec3 target, InterceptorSpec spec) {
        Vec3 to = target.subtract(rail);
        Vec3 flat = new Vec3(to.x, 0, to.z);
        flat = flat.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : flat.normalize();
        double e = Math.toRadians(spec.elevation());
        return flat.scale(Math.cos(e)).add(0, Math.sin(e), 0);
    }

    /** A flare burns this long, ticks (est.: decoy flares burn 3–5 s); share of the target's speed it leaves with; its speed kept a tick. */
    private static final int FLARE_TICKS = 80;
    private static final double FLARE_SPEED = 0.35, FLARE_DRAG = 0.96;

    /** Pursuit of the flare it went for: it falls and burns out, the missile bursts at it or when it is gone. */
    private void chaseFlare(ServerLevel level, DefenseWorld world) {
        if (++flareAge > FLARE_TICKS || spec.litAge(age) >= spec.fuelTicks()) {
            world.burst(level, this, pos, null, End.DECOYED);
            return;
        }
        Vec3 was = flare;
        flareVelocity = flareVelocity.scale(FLARE_DRAG).add(0, -Ballistics.GRAVITY, 0);
        flare = was.add(flareVelocity);
        Vec3 next = steer(flare, flareVelocity);
        double s = fuze(next, was, flare, 0);
        Vec3 hit = obstacle(level, pos, next);
        if (s >= 0 && (hit == null || s * pos.distanceTo(next) <= pos.distanceTo(hit))) world.burst(level, this, pos.lerp(next, s), null, End.DECOYED);
        else if (hit != null) world.burst(level, this, hit, null, End.GROUND);
        else moveTo(next);
    }

    /** Flight tick: called by {@link DefenseWorld}. */
    void tick(ServerLevel level, DefenseWorld world) {
        if (flare != null) {
            chaseFlare(level, world);
            return;
        }
        StrikeProjectile t = world.find(level, target);
        if (t == null || !Radar.airborne(t) || t.isVehicle()) {
            world.burst(level, this, pos, null, End.LOST);
            return;
        }
        // Friendly rounds are not targets: sides can change while the missile flies (a party joined, a team changed).
        if (owner != null && Sides.friendly(level.getServer(), owner, t.ownerId())) {
            world.burst(level, this, pos, null, End.FRIENDLY);
            return;
        }
        if (spec.litAge(age) >= spec.fuelTicks()) {
            world.burst(level, this, pos, null, End.FUEL);
            return;
        }
        if (spec.litAge(age) > spec.railTicks() && t.lures(pos)) {
            flare = t.position();
            flareVelocity = t.getDeltaMovement().scale(FLARE_SPEED);
            world.letGo(this);
            chaseFlare(level, world);
            return;
        }
        // The target has already moved this tick (entities and virtual flights tick earlier): its segment starts at its previous position.
        Vec3 tNow = t.position(), tPrev = tNow.subtract(t.getDeltaMovement());
        Vec3 next = steer(tNow, t.getDeltaMovement());
        double s = fuze(next, tPrev, tNow, t.airframe().noseLength());
        Vec3 hit = obstacle(level, pos, next);
        if (s >= 0 && (hit == null || s * pos.distanceTo(next) <= pos.distanceTo(hit))) {
            world.burst(level, this, pos.lerp(next, s), t, End.KILL);
            return;
        }
        if (hit != null) {
            world.burst(level, this, hit, null, End.GROUND);
            return;
        }
        moveTo(next);
        if (pos.y > spec.ceiling(Sea.of(level)) || pos.y < level.getMinBuildHeight()) world.burst(level, this, pos, null, End.FUEL);
    }

    /**
     * World-independent pursuit tick: age; once clear of the canister (and past the rail ticks), the nose turns toward
     * the point where it meets the target flying on at {@code targetVelocity} per tick ({@link #aimPoint}, recomputed
     * each tick), easing in and out ({@link #slew}) within the spec's limit at this speed ({@link
     * InterceptorSpec#turnLimit}: body rate, lateral acceleration). The path follows the nose only under power, as fast
     * as the lateral acceleration allows ({@link InterceptorSpec#pathTurnLimit}): the cold-ejected missile tips its
     * nose over while it coasts up, and from ignition its path curves onto the nose. Speed follows the powered-flight
     * law ({@link InterceptorSpec#speed}: engine and altitude/speed exchange). Returns the missile's end-of-tick
     * position; {@link #moveTo} moves it after obstacle checks.
     */
    Vec3 steer(Vec3 targetNow, Vec3 targetVelocity) {
        age++;
        jet = Vec3.ZERO;
        int lit = spec.litAge(age);
        // the nose holds the launch axis until the missile is clear of the canister and, on a rail, past its rail ticks
        boolean clear = pos.distanceTo(start) >= spec.clearance() && (spec.railTicks() == 0 || lit >= spec.railTicks());
        if (lit < 0) {
            // cold ejection: thrown straight up by the gas generator, unpowered, slowing under gravity until the motor lights
            // (InterceptorSpec.ejectTicks: at 30 m, moving at the rail exit speed); clear of the canister, gas-dynamic control
            // swings the nose toward the meeting point, the path stays vertical (no thrust to bend it)
            speed = Math.max(0, spec.ejectSpeed() - age * Ballistics.GRAVITY);
            Vec3 next = pos.add(dir.scale(speed));
            if (clear) {
                // the side jets near the nose turn it: their pulses are planned once, out of the canister, so that the nose arrives as the
                // motor lights (start pulse, free turn, stop pulse in the T ticks left, InterceptorSpec.tipRate); the angle as seen from
                // where the motor lights, at the top of the vertical coast, as a close aim point drops away below the rising missile
                Vec3 from = ignitionPoint(), aim = aimPoint(from, targetNow, targetVelocity, lit);
                if (tipRate < 0) tipRate = spec.tipRate(angle(nose, aim.subtract(from)), -lit);
                Vec3 nose0 = nose, change = slew(aim.subtract(from), spec.tipAccel(), tipRate);
                // a change of the angular velocity is a jet's impulse: the push at the nose is Δω × r, its products blow the other way
                Vec3 push = change.cross(nose0);
                if (push.lengthSqr() > 1.0e-12) jet = push.normalize().scale(-Math.min(1, change.length() / spec.tipAccel()));
            }
            return next;
        }
        // lit from litAge 0, the tick the client lights the flame (Exhaust, FlightTrack, InterceptorRenderer)
        if (clear) {
            slew(aimPoint(pos, targetNow, targetVelocity, lit).subtract(pos), spec.bodyAccel(), Double.MAX_VALUE);
            dir = Homing.turn(dir, nose, spec.pathTurnLimit(speed));
        }
        speed = spec.speed(speed, lit, dir.y);
        return pos.add(dir.scale(speed));
    }

    /**
     * Predicted meeting point for the missile at {@code from} (coasting: where its motor will light): the first instant at which the distance the motor carries the missile straight on
     * ({@link InterceptorSpec#speed} on a level path: still coasting, accelerating, then at full speed) covers the distance to the target
     * flying straight on, so the aim holds still while the missile coasts and accelerates. Aimed at the target itself, a missile much faster than a crossing target
     * needs an ever sharper turn at the end: at real speeds (50 blocks/tick against 12.5) it passed cruise missiles 10–40 blocks away.
     * A target the missile cannot reach within its fuel is aimed at directly. Lead from the target's tick-start position: the same instant as this missile's
     * position (the fuze compares this tick's segments of both; aiming from the end-of-tick position led one target
     * step too far).
     */
    private Vec3 aimPoint(Vec3 from, Vec3 targetNow, Vec3 targetVelocity, int lit) {
        Vec3 at = targetNow.subtract(targetVelocity);
        double s = lit < 0 ? spec.launchSpeed() : speed, flown = 0, gap = at.distanceTo(from);
        for (int t = 1, l = lit; t <= spec.ejectTicks() + spec.fuelTicks(); t++, l++) {
            double step = 0;
            if (l >= 0) {
                s = spec.speed(s, l, 0);
                step = s;
            }
            double next = at.add(targetVelocity.scale(t)).distanceTo(from);
            if (flown + step >= next) {
                // within this tick the reach passes the target's distance: interpolate both linearly
                double k = (gap - flown) / Math.max(1.0e-9, step - (next - gap));
                return at.add(targetVelocity.scale(t - 1 + Mth.clamp(k, 0, 1)));
            }
            flown += step;
            gap = next;
        }
        return at;
    }

    /**
     * Where the motor lights: the rest of the vertical cold-ejection coast from here, this tick's move included (the
     * same speed law as {@link #steer}). The coasting nose aims from there: the powered flight starts there.
     */
    private Vec3 ignitionPoint() {
        double rise = 0;
        for (int a = age; a < spec.ejectTicks(); a++) rise += Math.max(0, spec.ejectSpeed() - a * Ballistics.GRAVITY);
        return pos.add(dir.scale(rise));
    }

    /** Angle between unit {@code nose} and direction {@code to}, degrees. */
    private static double angle(Vec3 nose, Vec3 to) {
        return to.lengthSqr() < 1.0e-12 ? 0 : Math.toDegrees(Math.acos(Mth.clamp(nose.dot(to.normalize()), -1, 1)));
    }

    /**
     * Turns the nose toward direction {@code to} as a rate- and acceleration-limited body: its angular velocity ({@link #spin})
     * moves by at most {@code accel} a tick toward the rate from which it can still stop on the aim slowing by
     * {@code accel} a tick (r + (r − α) + … = r (r + α) / 2α ≤ θ), never above {@link InterceptorSpec#turnLimit} or {@code
     * cap}. A moving aim is followed without a dead stop or a flip of the turn within a tick. Returns the change of the angular
     * velocity this tick, °/tick (what a jet or the motor's control gave).
     */
    private Vec3 slew(Vec3 to, double accel, double cap) {
        if (to.lengthSqr() < 1.0e-6) return Vec3.ZERO;
        Vec3 want = to.normalize();
        double error = Math.toDegrees(Math.acos(Mth.clamp(nose.dot(want), -1, 1)));
        Vec3 axis = nose.cross(want);
        if (axis.lengthSqr() < 1.0e-12) {
            // aim straight ahead (no turn wanted) or straight behind (turn over the top, as Homing.turn)
            Vec3 up = Math.abs(nose.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            axis = error < 90 ? Vec3.ZERO : nose.cross(up);
        }
        double limit = Math.min(cap, spec.turnLimit(speed));
        // the braking sum holds for r ≥ α; a smaller error is closed in one step, never overshot
        double brake = Math.min(Math.min(limit, error), (Math.sqrt(accel * accel + 8 * accel * error) - accel) / 2);
        Vec3 wanted = axis.lengthSqr() < 1.0e-12 ? Vec3.ZERO : axis.normalize().scale(brake);
        Vec3 current = spin.subtract(nose.scale(spin.dot(nose)));
        Vec3 change = wanted.subtract(current);
        if (change.length() > accel) change = change.scale(accel / change.length());
        Vec3 was = spin;
        spin = current.add(change);
        if (spin.length() > limit) spin = spin.scale(limit / spin.length());
        double turn = spin.length();
        if (turn >= 1.0e-9) {
            Vec3 k = spin.scale(1 / turn);
            double a = Math.toRadians(turn);
            nose = nose.scale(Math.cos(a)).add(k.cross(nose).scale(Math.sin(a))).normalize();
        }
        return spin.subtract(was);
    }

    /**
     * Proximity fuze on the missile's tick segment ({@code position() → next}) against the target segment ({@code
     * tPrev → tNow}): fraction of the missile segment at closest approach if that occurs this tick within fuze
     * radius plus half the target length; otherwise −1. If still closing at tick end (closest segment points are
     * at the end), the fuze waits for the next tick: the missile enters the radius before reaching closest
     * approach. The fuze is not armed on the rail.
     */
    double fuze(Vec3 next, Vec3 tPrev, Vec3 tNow, double targetHalfLength) {
        if (spec.litAge(age) <= spec.railTicks()) return -1;
        double s = Homing.closest(pos, next, tPrev, tNow);
        if (s >= 1) return -1;
        return Homing.distanceAt(pos, next, tPrev, tNow, s) <= spec.fuse() + targetHalfLength ? s : -1;
    }

    void moveTo(Vec3 next) {
        pos = next;
    }

    void finish(End end) {
        this.end = end;
    }

    String launcher() {
        return launcher;
    }

    @Nullable
    BlockPos site() {
        return site;
    }

    /**
     * Where this tick's flight segment hits ground or a structure; null if nowhere. Trace blocks up to the first
     * unready chunk, then use the heightmap if the segment's end chunk is ready. Sea level does not count as
     * ground: it is a guess, and targets can be below it (an unloaded valley); the missile follows its target
     * through air there and will still run out of fuel.
     */
    @Nullable
    static Vec3 obstacle(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 ready = Terrain.readyUntil(level, from, to);
        if (ready.distanceToSqr(from) > 1.0e-8 && Terrain.ready(level, BlockPos.containing(from))) {
            BlockHitResult hit = level.clip(new ClipContext(from, ready, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
        }
        if (ready.distanceToSqr(to) > 1.0e-8) {
            Terrain.Surface ground = Terrain.estimate(level, Heightmap.Types.MOTION_BLOCKING, Mth.floor(to.x), Mth.floor(to.z), Terrain.Allowed.FLIGHT);
            if (ground.source() == Terrain.Source.CHUNK && to.y < ground.y()) return to;
        }
        return null;
    }
}
