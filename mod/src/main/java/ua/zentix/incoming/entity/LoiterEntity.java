package ua.zentix.incoming.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.guidance.Autopilot;
import ua.zentix.incoming.guidance.Bearing;
import ua.zentix.incoming.guidance.ClimbOut;
import ua.zentix.incoming.guidance.Dive;
import ua.zentix.incoming.guidance.Orbit;
import ua.zentix.incoming.strike.FlightTickets;
import ua.zentix.incoming.strike.FlightScale;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.UUID;

/**
 * Lancet loitering munition: small electric drone with two cruciform wing sets. Catapult launch (pneumatic
 * impulse, no booster), wings unfold in air, then straight to the target and circles above it at spec cruise
 * height ({@link FlightPhase#LOITER}) while waiting. The orbit follows a moving target (a sighted target only
 * while held in the operator's camera frame, {@code strike.CameraLink}). Loiter time is {@code loiter_time} from
 * settings (each salvo member ±20%), then a steep dive accelerating to 4 blocks/tick. From the projectile camera
 * (left-click), the operator selects a target: dive immediately if nearby, otherwise fly there and orbit there.
 * With an operator route ({@code Waypoints}), first pass its points, then join the orbit from the final leg.
 * Toward a ridge it cannot out-climb (catapult at the foot of a hill, a ridge above cruise altitude) it circles up
 * first ({@link ClimbOut}).
 */
public class LoiterEntity extends StrikeProjectile {
    /** Spec: speeds (≈115 km/h, dive 4 blocks/tick), turn limits, orbit height above target, catapult. */
    private static final WeaponSpec.Airframe AIR = WeaponSpec.LOITER.airframe();
    private static final WeaponSpec.Handling HANDLING = AIR.handling();
    /** Heading loop and airframe of every turn ({@link Autopilot.Turn}). */
    private static final Autopilot.Turn CRUISE_TURN = Autopilot.Turn.cruise(HANDLING);
    private static final WeaponSpec.Loiter LOITER = HANDLING.loiter();

    private double cruiseAlt;
    /** Ticks to circle above the target (set at launch). */
    private int loiterTicks;
    /** Orbit direction: +1 or −1 (mixed within a salvo). */
    private int orbitSide = 1;
    /** This munition's share of the salvo spread of the orbit radius, 1 to 1 + {@link WeaponSpec.Loiter#orbitSpread}. */
    private double orbitSpread = 1;
    /**
     * Target speed the circle is sized for, blocks/tick ({@link Orbit#easeTargetSpeed}): the target's present speed,
     * eased over the craft's turn time on the circle, so the circle widens for a target that keeps moving and eases
     * back once it stops.
     */
    private double orbitTargetSpeed;
    /** Operator selected a target from camera (or dive missed): dive without waiting for the orbit to end. */
    private boolean strikeNow;
    /** Closest approach to target in this dive, blocks. */
    private double closest = Double.MAX_VALUE;
    /** Terrain on the course before the orbit: circle up first if a straight climb cannot clear it. */
    private final ClimbOut climbOut = new ClimbOut();

    public LoiterEntity(EntityType<? extends LoiterEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public WeaponType weapon() {
        return WeaponType.LOITER;
    }

    /** Path ends at target only during the dive: approach and loiter orbit pass by it. */
    @Override
    @Nullable
    protected Vec3 pathEnd() {
        return flightPhase() == FlightPhase.TERMINAL ? super.pathEnd() : null;
    }

    /** Loiter and orbit: each munition has its own (salvo spreads by height and direction, dives in sequence). */
    private void pickOrbit() {
        int seconds = IncomingConfig.SERVER.loiterTime.get();
        loiterTicks = (int) (seconds * 20 * (LOITER.variationMin() + LOITER.variationSpread() * random.nextDouble()));
        orbitSide = random.nextBoolean() ? 1 : -1;
        orbitSpread = 1 + LOITER.orbitSpread() * random.nextDouble();
        orbitTargetSpeed = 0;
    }

    /** Ticks from reaching the orbit to impact when nobody picks a target from the camera (the middle of {@link #pickOrbit}'s range). */
    public static int overTarget() {
        return (int) (IncomingConfig.SERVER.loiterTime.get() * 20 * (LOITER.variationMin() + LOITER.variationSpread() / 2)) + diveTicks();
    }

    /** Already airborne (approach from afar, tests): at orbit height. */
    @Override
    public void launch(Vec3 pos, Target target, Vec3 targetPoint, @Nullable UUID owner) {
        super.launch(pos, target, targetPoint, owner);
        pickOrbit();
        cruiseAlt = Math.max(pos.y, targetPoint.y + AIR.cruiseHeight());
        speed = AIR.cruiseSpeed();
        setPhase(FlightPhase.CRUISE);
    }

    @Override
    public void placeOnLauncher(Vec3 rail, float yaw, float elevation, int readyTicks, int hiddenTicks, Target target, Vec3 targetPoint,
                                @Nullable UUID owner) {
        super.placeOnLauncher(rail, yaw, elevation, readyTicks, hiddenTicks, target, targetPoint, owner);
        cruiseAlt = Math.max(rail.y + LOITER.launchClearance(), targetPoint.y + AIR.cruiseHeight());
    }

    /**
     * Planned dive ticks from orbit: {@link WeaponSpec.Loiter#diveTicks()} from game orbit; flight scale raises the orbit (up to
     * 700 m), increasing time with path length from orbit to target and slower (or faster) dive speed.
     */
    static int diveTicks() {
        double x = FlightScale.x();
        if (x == 0) return LOITER.diveTicks();
        double scaled = AIR.orbitRadius(x, 0, 1), game = AIR.orbitRadius(0, 0, 1);
        double path = Math.hypot(AIR.cruiseHeight(x), scaled) / Math.hypot(AIR.gameHeight(), game);
        return (int) Math.ceil(LOITER.diveTicks() * path * AIR.gameDive() / AIR.diveSpeed(x));
    }

    /**
     * Range also covers the orbit over the target (at cruise speed) and dive from it (at dive speed: over planned
     * {@link WeaponSpec.Loiter#diveTicks()}, faster than orbit, so cruise-speed range would not cover the dive).
     */
    @Override
    protected double extraRange() {
        return loiterTicks * AIR.cruiseSpeed() + diveTicks() * AIR.diveSpeed();
    }

    /** Catapult: pop and vapor cloud; no booster to drop. */
    @Override
    protected void separate(ServerLevel level) {}

    /**
     * The orbit fits in ticking chunks regardless of target position in its chunk: target area is 9×9 ticking chunks
     * (±64 blocks from the target chunk's edge, {@link WeaponSpec.Airframe#orbitRadius}); only the circle the airframe
     * needs about a fast target runs past the edge on the far side.
     */
    @Override
    protected int targetArea() {
        return FlightTickets.LOITER_DISTANCE;
    }

    /**
     * Orbit above target runs in the world; time to impact while circling is the entire loiter time: area ticks
     * as soon as acquired.
     */
    @Override
    protected boolean targetAreaTicks() {
        return true;
    }

    @Override
    public int etaTicks() {
        if (tracker == null) return 0;
        Vec3 aim = tracker.point();
        return switch (flightPhase()) {
            case TERMINAL -> (int) Math.ceil(position().distanceTo(aim) / Math.max(speed, AIR.cruiseSpeed()));
            case LOITER -> strikeNow ? diveTicks() : Math.max(0, loiterTicks - phaseAge()) + diveTicks();
            default -> {
                double toOrbit = Math.max(0, pathTo(aim) - orbitRadius());
                yield (int) Math.ceil(toOrbit / AIR.cruiseSpeed()) + launchTicksLeft() + (strikeNow ? diveTicks() : loiterTicks + diveTicks());
            }
        };
    }

    /**
     * Planned path to impact, as for time to impact ({@link #etaTicks}): to orbit, remaining orbit at cruise,
     * then dive at dive speed. Losing a target on orbit does not cut loitering short: the Lancet finishes
     * circling and approaches its last position.
     */
    @Override
    protected double plannedPathLeft() {
        double dive = diveTicks() * AIR.diveSpeed();
        return switch (flightPhase()) {
            case TERMINAL -> super.plannedPathLeft();
            case LOITER -> (strikeNow ? 0 : Math.max(0, loiterTicks - phaseAge()) * AIR.cruiseSpeed()) + dive;
            default -> {
                double toOrbit = Math.max(0, pathTo(tracker.point()) - orbitRadius());
                yield toOrbit + (strikeNow ? 0 : loiterTicks * AIR.cruiseSpeed()) + dive;
            }
        };
    }

    @Override
    protected void onRetarget() {
        // Nearby: attack immediately; far away: fly there and orbit there.
        Bearing b = bearingTo(tracker.point());
        strikeNow = b.horizontal() < LOITER.strikeNow();
        orbitTargetSpeed = 0;
        if (!strikeNow && flightPhase() == FlightPhase.LOITER) setPhase(FlightPhase.CRUISE);
        cruiseAlt = Math.max(cruiseAlt, tracker.point().y + AIR.cruiseHeight());
    }

    /** The dive goes on to a farther point: that is no miss of the old one. */
    @Override
    protected void flyOn(Vec3 point) {
        super.flyOn(point);
        closest = Double.MAX_VALUE;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        Vec3 aim = updateTarget(level);
        if (launchTick(level)) return;
        if (tracker != null) {
            orbitTargetSpeed = Orbit.easeTargetSpeed(orbitTargetSpeed, tracker.velocity().horizontalDistance(), orbitRadius(), AIR.cruiseSpeed());
        }

        Bearing b = bearingTo(aim);
        FlightPhase ph = flightPhase();
        double terrain = reliefStraightAhead(level, AIR.reliefLookahead());
        double floor = terrain + LOITER.terrainClearance();

        if (ph == FlightPhase.CLIMB) {
            // Wings unfolded, propeller pulling: climb toward the orbit (or operator route waypoint).
            throttle(AIR.cruiseSpeed());
            Vec3 nav = navPoint(aim);
            boolean circle = climbOut(nav, CRUISE_TURN);
            holdAltitude(Math.max(cruiseAlt, floor), HANDLING.cruise());
            if (!circle) flight.steerYaw(bearingTo(nav).yaw(), CRUISE_TURN.ticks(), speed, CRUISE_TURN.envelope());
            if (phaseAge() > LOITER.climbTicks()) setPhase(FlightPhase.CRUISE);
        } else if (ph == FlightPhase.CRUISE) {
            throttle(AIR.cruiseSpeed());
            Vec3 nav = navPoint(aim);
            boolean circle = climbOut(nav, CRUISE_TURN);
            holdAltitude(Math.max(cruiseAlt, floor), HANDLING.cruise());
            if (circle) {
                // Climb-out circle: course and orbit wait until a straight climb clears the ridge.
            } else if (!onFinalLeg()) {
                // Operator route: point by point, then join the orbit from the final leg.
                flight.steerYaw(bearingTo(nav).yaw(), CRUISE_TURN.ticks(), speed, CRUISE_TURN.envelope());
            } else if (strikeNow) {
                flight.steerYaw(b.yaw(), CRUISE_TURN.ticks(), speed, CRUISE_TURN.envelope());
                if (b.pitch() >= LOITER.immediateDivePitch() || b.horizontal() <= orbitRadius() + LOITER.immediateDivePad()) setPhase(FlightPhase.TERMINAL);
            } else {
                // Approach orbit with the same heading field as on orbit: tangential entry without overshoot.
                orbit().steer(flight, position(), aim, tracker.velocity(), speed, CRUISE_TURN);
                if (orbit().captured(position(), aim, tracker.velocity(), speed, flight.yaw())) setPhase(FlightPhase.LOITER);
            }
        } else if (ph == FlightPhase.LOITER) {
            throttle(AIR.cruiseSpeed());
            holdAltitude(Math.max(aim.y + AIR.cruiseHeight(), floor), HANDLING.cruise());
            orbit().steer(flight, position(), aim, tracker.velocity(), speed, CRUISE_TURN);
            // Enter dive when target is under the wing (40°, or the circle's own angle below the wing on a circle widened
            // about a moving target) and time has elapsed.
            boolean due = strikeNow || phaseAge() >= loiterTicks;
            double under = Math.min(LOITER.divePitch(), Math.toDegrees(Math.atan2(AIR.cruiseHeight(), orbitRadius())));
            if (due && b.pitch() >= under) setPhase(FlightPhase.TERMINAL);
        } else if (ph == FlightPhase.TERMINAL) {
            closest = Math.min(closest, b.distance());
            if (b.distance() > closest + LOITER.missedBy()) {
                // Passed by (target dodged, or dive angle insufficient): do not weave around it; like a real
                // Lancet, return to orbit and approach again as soon as the target is under the wing.
                strikeNow = true;
                setPhase(FlightPhase.LOITER);
            } else {
                Dive.steer(flight, position(), speed, aim, tracker.velocity(), HANDLING);
                throttle(AIR.diveSpeed());
            }
        }

        advance(level, aim, AIR.reachPad());
    }

    /**
     * Terrain on the course before the orbit ({@link ClimbOut}): raise cruise altitude to clear the highest terrain on
     * the course by the orbit's terrain clearance; if a straight climb cannot get there in time, circle up at the
     * phase's turn limit, to the orbit side unless only the other side's circle is clear. The course ends at the next
     * route point or at the target (its orbit flies at its own height).
     *
     * @return circling: the caller does not steer toward the course
     */
    private boolean climbOut(Vec3 nav, Autopilot.Turn turn) {
        double reach = Math.min(ClimbOut.REACH, Math.hypot(nav.x - getX(), nav.z - getZ()));
        climbOut.measure(craft, nav, turn, HANDLING.climbAngle(), reach, orbitSide);
        cruiseAlt = Math.max(cruiseAlt, climbOut.ridge() + LOITER.terrainClearance());
        int side = climbOut.circle(position());
        if (side == 0) return false;
        flight.steerYaw(flight.yaw() + side * 90.0, turn.ticks(), speed, turn.envelope());
        return true;
    }

    @Override
    protected void setPhase(FlightPhase phase) {
        super.setPhase(phase);
        if (phase == FlightPhase.TERMINAL) closest = Double.MAX_VALUE;
    }

    private Orbit orbit() {
        return new Orbit(orbitRadius(), orbitSide);
    }

    /**
     * This munition's orbit radius (each salvo member has its own), blocks ({@link WeaponSpec.Airframe#orbitRadius}):
     * about the target at its eased speed ({@link #orbitTargetSpeed}), at the munition's share of the spread.
     */
    public double orbitRadius() {
        return AIR.orbitRadius(orbitTargetSpeed, orbitSpread);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        cruiseAlt = tag.getDouble("cruise_alt");
        loiterTicks = tag.getInt("loiter_ticks");
        orbitSide = tag.getInt("orbit_side") < 0 ? -1 : 1;
        orbitSpread = tag.contains("orbit_spread") ? tag.getDouble("orbit_spread") : 1;
        orbitTargetSpeed = tag.getDouble("orbit_target_speed");
        strikeNow = tag.getBoolean("strike_now");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("cruise_alt", cruiseAlt);
        tag.putInt("loiter_ticks", loiterTicks);
        tag.putInt("orbit_side", orbitSide);
        tag.putDouble("orbit_spread", orbitSpread);
        tag.putDouble("orbit_target_speed", orbitTargetSpeed);
        tag.putBoolean("strike_now", strikeNow);
    }
}
