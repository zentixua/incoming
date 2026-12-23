package ua.zentix.incoming.guidance;

import ua.zentix.base.api.Sightline;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.util.Nbt;
import ua.zentix.incoming.util.Relief;
import java.util.Arrays;

/**
 * Shared guided-flight behaviors, defined once for all laws ({@link DroneAutopilot}, {@link MissileAutopilot},
 * B-2): point inside the turn circle, reapproach, waypoint heading. Pure code without a Minecraft world.
 */
public final class Autopilot {
    private Autopilot() {}

    /**
     * Heading turn for a flight phase: the heading loop's time constant and the airframe envelope.
     *
     * @param ticks heading loop time constant, ticks: turn rate = heading error / ticks ({@link FlightController#COURSE}
     *              response times)
     * @param envelope airframe limits ({@link WeaponSpec.Handling#cruise})
     */
    public record Turn(double ticks, WeaponSpec.Envelope envelope) {
        /** Route turns: the heading loop {@link FlightController#COURSE} response times. */
        public static Turn cruise(WeaponSpec.Handling h) {
            WeaponSpec.Envelope e = h.cruise();
            return new Turn(FlightController.COURSE * e.lag(), e);
        }
    }

    /** Keep heading inside this horizontal point distance: directly overhead the bearing jumps. */
    private static final double HOLD_COURSE = 8;
    /**
     * Near-vertical nose, °: a heading change turns it by cos(pitch) of itself, here a tenth or less (acos 0.1), so
     * turning toward a point just passed moves the nose a few degrees. In a shallower dive the same turn is a full
     * turn and carries a missile past a house at its target into the house ({@code MissileSightlineTest}: 75° fails,
     * 80–85° pass; 88.5° leaves the Shahed drifting before it reaches the stop).
     */
    static final double NEAR_VERTICAL = Math.toDegrees(Math.acos(0.1));

    /**
     * Point inside the turn circle: at the envelope's acceleration {@code e} the projectile cannot turn to it and would
     * circle until range ran out (a target moving sideways during attack remains inside). Such a projectile first flies
     * straight until the point leaves the circle, then reapproaches. The circle is the sustained turn (radius v²/a)
     * entered after the roll-in from the turn flown ({@link FlightController#turnBank},
     * {@link WeaponSpec.Envelope#onset(double, double)}): its centre
     * lies that far ahead, so a craft rolling into the turn sees the same circle it will fly.
     */
    public static boolean insideTurn(Vec3 pos, FlightController f, double speed, Vec3 point, WeaponSpec.Envelope e) {
        return insideTurn(pos, f, speed, point, e, 0);
    }

    /** {@link #insideTurn} by more than {@code margin} blocks. */
    static boolean insideTurn(Vec3 pos, FlightController f, double speed, Vec3 point, WeaponSpec.Envelope e, double margin) {
        Vec3 forward = f.forward();
        double fl = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
        if (fl < 1e-6 || speed <= 0) return false;
        double fx = forward.x / fl, fz = forward.z / fl;
        double px = point.x - pos.x, pz = point.z - pos.z;
        // Turn side toward the point: (−fz, fx) is the side of increasing yaw, where a positive bank turns.
        double side = -fz * px + fx * pz >= 0 ? 1 : -1;
        double vh = speed * fl, ahead = e.onset(vh, side * f.turnBank(vh)), r = e.radius(vh);
        double cx = px - fx * ahead + side * fz * r, cz = pz - fz * ahead - side * fx * r;
        double inner = Math.max(0, r - margin);
        return cx * cx + cz * cz < inner * inner;
    }

    /**
     * Farthest point of the turn circle from the projectile, blocks: its centre lies {@link WeaponSpec.Envelope#onset}
     * ahead and one radius aside. Beyond it no heading puts a point inside the circle.
     */
    public static double turnReach(double horizontalSpeed, WeaponSpec.Envelope e) {
        double r = e.radius(horizontalSpeed), ahead = e.onset(horizontalSpeed);
        return Math.hypot(ahead, r) + r;
    }

    /**
     * Reapproach ("extend and come back"): waypoint {@code nav} inside the turn circle (dive miss, target moved
     * sideways, airborne point where the target disappeared) cannot be reached by turning: cancel the attack, fly
     * straight with level wings until the point lies beyond the circle's reach ({@link #turnReach}), then turn back.
     * Within {@code reattackMin} horizontally the dive's own turn swings onto the point, unless it is a dive from cruise
     * not yet committed that cannot reach it ({@link #next}, {@link #diveReaches}). Nor for a point inside the circle
     * by no more than the craft's reach ({@code reach}, {@link WeaponSpec.Airframe#reachPad}): the turn passes within
     * reach of it. A point dead ahead at the roll-in distance lies on the circle, and a hair of sideways offset would
     * otherwise cancel a dive for a tick and cost the pull it needed.
     * <p>
     * The extension is held until then, not dropped at the circle's edge: a point on the edge is reached only by the
     * ideal sustained turn, and the real one (bank building with the response lag) runs a little wider, so turning at
     * the edge brings the point back inside, and a projectile switching there banks back and forth around the target at
     * twice its turn radius. Saved with the flight ({@link #save}).
     */
    public static final class Reapproach {
        private boolean extending;
        private Vec3 point;

        /**
         * Whether to keep straight this tick toward {@code nav}; updates the held extension. Only toward the target
         * ({@code target}): a waypoint is flown by, never extended for, and counts as passed once its perpendicular is
         * crossed nearby ({@link Route#update}). {@code fromCruise}: the attack is a dive from cruise ({@link
         * #divesFromCruise}), which takes a point within {@code reattackMin} only where it reaches it ({@link #next}).
         */
        public boolean update(Craft c, Vec3 nav, Bearing toNav, WeaponSpec.Attack attack, double reach, WeaponSpec.Envelope e, boolean target,
                              boolean fromCruise) {
            if (!target) {
                reset();
                return false;
            }
            // Another point (next waypoint, retarget): a moving target shifts by less than the projectile flies in a tick.
            if (point != null && point.distanceToSqr(nav) > c.speed() * c.speed()) extending = false;
            point = nav;
            extending = next(extending, c.position(), c.flight(), c.speed(), nav, toNav, attack, reach, e,
                    !fromCruise || c.phase() == FlightPhase.TERMINAL);
            return extending;
        }

        /** Extension held from the last tick (terrain path prediction before this tick's decision). */
        public boolean extending() {
            return extending;
        }

        public void reset() {
            extending = false;
            point = null;
        }

        /**
         * Saved with the flight: the latch is a decision of this approach, and an off-world flight continues as a copy made
         * from the save ({@code VirtualFlights.park}) every time it crosses the edge of ticking chunks; a copy without it
         * tests the circle per tick, turns back at its edge and orbits at 2R until its range runs out
         * ({@code ParkedFlightTest}).
         */
        public void save(CompoundTag tag) {
            tag.putBoolean("extending", extending);
            if (point != null) Nbt.putVec(tag, "point", point);
        }

        public void load(CompoundTag tag) {
            extending = tag.getBoolean("extending");
            point = Nbt.getVec(tag, "point");
        }
    }

    /**
     * Next extension state for {@code pos}, nose {@code forward}, speed {@code speed} ({@link Reapproach}, {@link #track}).
     * Within {@code reattackMin} the dive swings onto the point unless the attack is not yet {@code committed} and the
     * dive cannot reach a point ahead ({@link #diveReaches}): then the craft flies past and comes back as for a point
     * inside the turn circle. A point behind is turned toward (an overshot dive's second pass).
     */
    static boolean next(boolean extending, Vec3 pos, FlightController f, double speed, Vec3 nav, Bearing toNav, WeaponSpec.Attack attack,
                        double reach, WeaponSpec.Envelope e, boolean committed) {
        double range = toNav.horizontal(), reattackMin = attack.reattackMin();
        if (committed && range <= reattackMin) return false;
        // A dive from cruise not yet committed answers one response on (Attack.diveLead): within that much more it
        // commits only where it reaches the point, else flies past and comes back.
        if (!committed && range <= reattackMin + attack.diveLead()) {
            Vec3 ahead = f.forward();
            // A point behind is turned toward, as one beside: only a dive ahead overshoots it.
            boolean behind = (nav.x - pos.x) * ahead.x + (nav.z - pos.z) * ahead.z < 0;
            if (!behind && !diveReaches(range, pos.y - nav.y, f.pitch(), reattackMin, attack.diveLead(), reach)) return true;
            if (range <= reattackMin) return false;
        }
        if (insideTurn(pos, f, speed, nav, e, reach)) return true;
        Vec3 forward = f.forward();
        double fl = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
        return extending && toNav.horizontal() < turnReach(speed * fl, e);
    }

    /**
     * Whether a dive committed now reaches a point ahead, {@code range} blocks away horizontally and {@code below}
     * blocks below, within {@code reach}. The radius is the dive load's at the speed the dive commits at (cruise:
     * {@link WeaponSpec.Attack#reattackMin}); the turn to vertical takes the first part of the dive, while the speed
     * is still building. The dive takes its whole load in the pitch plane ({@link FlightController}: the turn
     * gets what is left), pulling the path down on an arc of radius {@code radius} (v²/a at the dive load) from path
     * angle γ ({@code pitch}, degrees, positive down), and holds it vertical once there ({@link
     * FlightController#MAX_PITCH}); turning to vertical takes R·(1 − sin γ) of horizontal travel. A point at least that
     * far is reached (by this arc or a gentler one), and so is one above the arc (a gentler pull reaches it); a nearer
     * point below the arc is overflown: the dive comes down beside it. A Shahed routed through its own aim
     * starts its final leg some 45 blocks over the aim with the aim nearly below; a dive committed there comes down
     * 25–28 blocks past it ({@code DiveOverOwnAimTest}).
     */
    static boolean diveReaches(double range, double below, double pitch, double radius, double lead, double reach) {
        double sine = Math.sin(Math.toRadians(pitch)), turn = radius * (1 - sine);
        // the arc starts one response on: lead blocks along the path, lead·cos γ of them horizontal and lead·sin γ down
        below -= lead * sine;
        range = Math.max(0, range - lead * Math.cos(Math.toRadians(pitch)));
        if (range >= turn - reach) return true;
        // Depth of the arc at that range: its centre lies R·(−sin γ, cos γ) from here in (range, below).
        double x = radius * sine + range;
        double arc = radius * Math.cos(Math.toRadians(pitch)) - Math.sqrt(Math.max(0, radius * radius - x * x));
        return below <= arc + reach;
    }

    /**
     * The airframe attacks by a dive from cruise, committed when the dive window opens (the Shahed), rather than by a
     * pop-up whose climb and arrival line are planned to reach the target ({@link WeaponSpec.Attack#terminalRange}, the
     * missile's {@code MissileAutopilot.commit}): only such a dive needs {@link #diveReaches} before it commits.
     */
    public static boolean divesFromCruise(WeaponSpec.Airframe air) {
        return air.attack().terminalRange() <= 0;
    }

    /**
     * Heading: straight while damping the turn on reapproach; otherwise toward waypoint (unchanged directly overhead).
     * A near-vertical dive steers as the Lancet's does ({@link Dive#steerOverhead}): from the 2 km real flight level a
     * Shahed over its target pitches to the 89° stop, where a heading held pointing away drifts it tens of blocks off
     * ({@code DroneDiveTest#realScaleDiveOverTarget}).
     */
    public static void steer(Craft c, boolean outOfTurn, Bearing toNav, Turn turn) {
        steer(c.flight(), c.speed(), outOfTurn, toNav, turn, c.phase() == FlightPhase.TERMINAL && c.flight().pitch() >= NEAR_VERTICAL);
    }

    static void steer(FlightController flight, double speed, boolean outOfTurn, Bearing toNav, Turn turn, boolean nearVertical) {
        if (outOfTurn) {
            flight.settleYaw(speed, turn.envelope());
        } else if (nearVertical) {
            Dive.steerOverhead(flight, speed, toNav.horizontal(), toNav.yaw(), turn.ticks(), turn.envelope());
        } else if (toNav.horizontal() > HOLD_COURSE) {
            flight.steerYaw(toNav.yaw(), turn.ticks(), speed, turn.envelope());
        } else {
            flight.settleYaw(speed, turn.envelope());
        }
    }

    /**
     * The turn toward {@code toNav} is done: the heading loop ({@link Turn}) no longer asks for more than the envelope's
     * turn rate, so what is left of the error eases off within one loop time instead of a sustained turn.
     */
    public static boolean onCourse(Craft c, Bearing toNav, Turn turn) {
        Vec3 f = c.flight().forward();
        double vh = c.speed() * Math.sqrt(f.x * f.x + f.z * f.z);
        // The envelope the turn flies now: a dive still handing over (FlightController.flown) turns by its own.
        WeaponSpec.Envelope e = c.flight().flying(turn.envelope());
        double ticks = turn.ticks() * e.lag() / turn.envelope().lag();
        return Math.abs(Mth.wrapDegrees(toNav.yaw() - c.flight().yaw())) <= ticks * e.rate(vh);
    }

    /** Saves the approach decisions every guided law keeps ({@link Reapproach}, {@link Sightline}) under one layout. */
    static void saveApproach(CompoundTag tag, Reapproach reapproach, Sightline sight) {
        CompoundTag r = new CompoundTag();
        reapproach.save(r);
        tag.put("reapproach", r);
        CompoundTag s = new CompoundTag();
        sight.save(s);
        tag.put("sight", s);
    }

    /** Loads what {@link #saveApproach} saved. */
    static void loadApproach(CompoundTag tag, Reapproach reapproach, Sightline sight) {
        reapproach.load(tag.getCompound("reapproach"));
        sight.load(tag.getCompound("sight"));
    }

    // ---------------------------------------------------------------- straight target approach

    /**
     * Recheck obstructed target line after this many ticks: block-cell ray spans hundreds of blocks, for every projectile
     * in a salvo. The forced attack ({@link #lastChance}) is checked every tick; a line that opens is noticed up to 3
     * ticks late (Shahed ~8 blocks on, missile ~24: a missile then stays in its pop-up that much longer).
     */
    static final int SIGHT_RECHECK = 4;

    /** Angle between the nose and the line to {@code aim}, degrees (0–180). */
    private static double offNose(Craft c, Vec3 aim) {
        Vec3 f = c.flight().forward(), d = aim.subtract(c.position());
        double len = d.length();
        if (len < 1e-6) return 0;
        return Math.toDegrees(Math.atan2(f.cross(d).length(), f.dot(d)));
    }

    /**
     * Ticks for the nose to pitch from its current pitch to the line to {@code aim} within the dive envelope {@code dive}
     * at {@code speed}: the response delay ({@link WeaponSpec.Envelope#delay}), then the turn at the envelope's rate a / v. A target behind (beyond the plane
     * across heading) has a line past vertical: 180° − angle below horizon.
     */
    static double turnTicks(Craft c, Vec3 aim, Bearing toAim, WeaponSpec.Envelope dive) {
        Vec3 pos = c.position(), f = c.flight().forward();
        boolean behind = (aim.x - pos.x) * f.x + (aim.z - pos.z) * f.z < 0;
        double los = behind ? 180 - toAim.pitch() : toAim.pitch();
        double turn = Math.max(0, los - c.flight().pitch());
        return dive.delay(dive.accel()) + turn / dive.rate(c.speed());
    }

    /**
     * The dive cannot wait: proportional navigation from here at full dive speed {@code diveSpeed} would already ask for
     * the whole dive envelope ({@link FlightController#NAVIGATION}·v²·sin ε / D ≥ a, ε the angle off the nose, beyond
     * 90° counted as 90°). Its arc through the aim needs 2/N of that, so committing here reaches the aim with load to
     * spare.
     */
    static boolean withinTurn(Craft c, Vec3 aim, Bearing toAim, WeaponSpec.Envelope dive, double diveSpeed) {
        double off = Math.min(90, offNose(c, aim));
        double v = Math.max(diveSpeed, c.speed());
        return FlightController.NAVIGATION * v * v * Math.sin(Math.toRadians(off)) >= dive.accel() * Math.max(toAim.distance(), 1);
    }

    /**
     * The last moment the dive still reaches the aim: the arc through it, tangent to the path (Park, Deyst and How, "A
     * New Nonlinear Guidance Logic for Trajectory Tracking", 2004: a = 2·v²·sin ε / D), asks for the whole dive
     * envelope at full dive speed {@code diveSpeed}, counted from where the airframe answers, one response lag of
     * travel on. That arc ends turned 2ε from the path; where this carries it past vertical ({@link
     * FlightController#MAX_PITCH}), the path can only turn down to vertical, which takes R·(1 − sin γ) of horizontal
     * travel from path angle γ (R = v²/a), and the deadline is that distance. A blocked line delays the attack until
     * here ({@link Sightline}): waiting for the line to open as long as the aim can still be reached keeps the dive over
     * a house beside the aim instead of into its roof.
     */
    static boolean lastChance(Craft c, Vec3 aim, Bearing toAim, WeaponSpec.Envelope dive, double diveSpeed) {
        double off = Math.min(90, offNose(c, aim));
        double v = Math.max(diveSpeed, c.speed());
        // The airframe answers once the load the deadline's arc (radius v²/a at dive speed) asks at the present speed is
        // built: v_c²/R = a·(v_c/v)² (Envelope.delay; the whole load would count a ramp the slower craft never flies).
        double share = c.speed() / v, lead = v * dive.delay(dive.accel() * share * share);
        if (2 * v * v * Math.sin(Math.toRadians(off)) >= dive.accel() * Math.max(toAim.distance() - lead, 1)) return true;
        double path = c.flight().pitch();
        if (path + 2 * off <= FlightController.MAX_PITCH) return false;
        double sine = Math.sin(Math.toRadians(path));
        return toAim.horizontal() - lead * Math.cos(Math.toRadians(path)) <= dive.radius(v) * (1 - sine);
    }

    /**
     * The craft would pass over the aim before its nose could turn to it (horizontal range against horizontal travel in
     * one turn time, {@link #turnTicks}). High above the aim the slant range shrinks slowly: a pop-up climbing over the
     * aim. This deadline applies only to a covered aim ({@link Craft#covered}): an uncovered aim's line opens at
     * overflight at the latest, so waiting for it reaches the aim, while a covered aim's line never opens.
     */
    static boolean overflight(Craft c, Vec3 aim, Bearing toAim, WeaponSpec.Envelope dive) {
        return toAim.horizontal() <= c.speed() * c.flight().forward().horizontalDistance() * turnTicks(c, aim, toAim, dive);
    }

    /**
     * Game approach rule (shared by Shahed and missile, without moving-target lead): when blocks obstruct the straight line
     * to target ({@link Craft#clearAlong} — ready chunks only), do not attack until it
     * opens. Missile climbs in a pop-up; if line closes during dive (target behind a slope), return
     * to pop-up ({@link MissileAutopilot}); Shahed continues at cruise altitude ({@link DroneAutopilot}: climbing
     * hurts its approach). Commit to the attack even with the obstruction in the way once the dive cannot wait
     * ({@link #lastChance}), or, for a covered aim, at overflight ({@link #overflight}).
     */
    public static final class Sightline {
        private boolean blocked;
        /**
         * Attack already forced: do not measure the line until approach ends, otherwise after turning
         * its nose the projectile would resume climbing.
         */
        private boolean committed;
        /** Ticks before remeasuring the line (unsaved: measure immediately after load). */
        private int wait;
        /** The line was blocked at some measurement of this approach: the dive is committed over an obstacle. */
        private boolean obstructed;

        /**
         * Straight line to {@code aim} is blocked except for last {@code margin} blocks at target (fuze reaches them), and
         * the attack can still wait (dive envelope {@code dive} at dive speed {@code diveSpeed}): do not attack.
         * Measure the line once per {@link #SIGHT_RECHECK} ticks.
         */
        public boolean masked(Craft c, Vec3 aim, Bearing toAim, double margin, WeaponSpec.Envelope dive, double diveSpeed) {
            if (committed) return false;
            if (lastChance(c, aim, toAim, dive, diveSpeed)) {
                committed = true;
                return false;
            }
            if (wait > 0) {
                wait--;
            } else {
                blocked = c.clearAlong(aim, margin) != Double.POSITIVE_INFINITY;
                obstructed |= blocked;
                wait = SIGHT_RECHECK - 1;
            }
            if (blocked && overflight(c, aim, toAim, dive) && c.covered(aim, margin)) {
                committed = true;
                return false;
            }
            return blocked;
        }

        /** Attack forced and line obstructed at last measurement: attack immediately. */
        public boolean forced() {
            return committed && blocked;
        }

        /**
         * The dive goes over something that blocked the line on this approach (a roof before the aim), or was forced at
         * its deadline ({@link Autopilot#lastChance}, which times the N = 2 arc): it flies the path that stays highest
         * and ends steepest ({@link FlightController#arcPitch}).
         */
        public boolean overObstacle() {
            return obstructed || committed;
        }

        /** Outside approach or new target: next approach measures the line immediately. */
        public void forget() {
            wait = 0;
            blocked = false;
            obstructed = false;
            committed = false;
        }

        /** Saved with the flight, like {@link Reapproach#save}: a forced attack stays forced in the off-world copy. */
        public void save(CompoundTag tag) {
            tag.putBoolean("blocked", blocked);
            tag.putBoolean("committed", committed);
            tag.putBoolean("obstructed", obstructed);
        }

        public void load(CompoundTag tag) {
            blocked = tag.getBoolean("blocked");
            committed = tag.getBoolean("committed");
            obstructed = tag.getBoolean("obstructed");
            wait = 0;
        }
    }

    // ---------------------------------------------------------------- terrain ahead

    /**
     * Terrain corridor half-width over path, blocks: body (Shahed span ~2.5 blocks) and turn drift; thin
     * columns (fence, mast) within the corridor are not missed ({@link Corridor}).
     */
    static final double CORRIDOR_HALF_WIDTH = 1.5;
    /** Predict turns along path for at most this many ticks, then continue straight on last heading. */
    static final int TRACK_TICKS = 64;
    /** Path point every this many predicted ticks: turn-arc chord (3°/tick) deviates by less than half a block. */
    private static final int TRACK_STEP = 4;
    /** Share of maximum climb angle ({@link WeaponSpec.Handling#climbAngle}) used in {@link #gradient}. */
    static final double CLIMB_SHARE = 0.5;

    /**
     * Climb gradient before an obstacle ahead: tangent of {@link #CLIMB_SHARE} of maximum climb angle {@code climbAngle};
     * the remainder allows for the altitude loop's lag rather than a straight line.
     */
    static double gradient(double climbAngle) {
        return Math.tan(Math.toRadians(climbAngle * CLIMB_SHARE));
    }

    /**
     * Terrain height to account for now: maximum across the corridor ({@link #CORRIDOR_HALF_WIDTH}) over the path for
     * {@link WeaponSpec.Airframe#reliefLookahead} blocks ahead ({@link #track}), minus height the projectile
     * can gain before the column ({@link #climb}). Without subtraction a long corridor would hold the missile above the
     * highest terrain hundreds of blocks ahead, preventing low flight. Three heading points instead of a corridor would miss a fence
     * mast or narrow house between them; altitude filtering would smooth the short peak: low-flying missile and salvo Shaheds would hit them.
     */
    public static double reliefAhead(Craft c, Vec3 nav, Turn turn, WeaponSpec.Airframe air) {
        return measure(c, nav, turn, air, false)[1];
    }

    /** {@link Corridor#both} over the predicted path: [highest, needed now, column x, z, its top]. */
    private static double[] measure(Craft c, Vec3 nav, Turn turn, WeaponSpec.Airframe air, boolean extending) {
        return Corridor.both(track(c, nav, turn, air.attack(), air.reachPad(), air.reliefLookahead(), extending, divesFromCruise(air)),
                CORRIDOR_HALF_WIDTH,
                climb(c.speed(), air.handling()), c.reliefSurvey());
    }

    /**
     * Altitude from which projectile at {@code speed}, climbing by {@link #climb}, clears corridor terrain
     * ({@link #CORRIDOR_HALF_WIDTH}) over {@code track}: same as {@link #reliefAhead} for a supplied path. Launcher location
     * ({@code LaunchSite}) uses it to check the autopilot can climb after fuze arming.
     */
    public static double climbOver(double[] track, double speed, WeaponSpec.Handling h, Relief relief) {
        return Corridor.highest(track, CORRIDOR_HALF_WIDTH, climb(speed, h), relief);
    }

    /**
     * Projectile climb at {@code speed} with handling {@code h}, the ski-toe profile laid over the terrain ahead: no
     * climb over the reaction distance ({@link #reaction}), then {@link #gradient} of its maximum climb angle.
     */
    static Corridor.Climb climb(double speed, WeaponSpec.Handling h) {
        return new Corridor.Climb(reaction(speed, h), gradient(h.climbAngle()));
    }

    /**
     * Travel before the climb line, blocks: the airframe lag, the flight-path and altitude loops (a first-order loop
     * tracking a rising setpoint trails it by its own time constant) and the pull-up arc onto the climb line. The arc
     * uses {@link #PULL_SHARE} of the sustained load; its tangent at the climb angle γ meets level flight R·tan(γ/2)
     * from the start, and the line from there lies under the arc (conservative).
     */
    static double reaction(double speed, WeaponSpec.Handling h) {
        WeaponSpec.Envelope e = h.cruise();
        double ticks = e.delay(e.accel() * PULL_SHARE) + e.lag() * FlightController.PATH * (1 + FlightController.HEIGHT);
        double radius = e.radius(speed) / PULL_SHARE;
        return speed * ticks + radius * Math.tan(Math.toRadians(h.climbAngle() * CLIMB_SHARE / 2));
    }

    /**
     * Share of the sustained load the altitude hold pulls with to meet its setpoint ({@code Craft#holdAltitude}): the
     * remainder stays for the response lag and a turn at the same time. Chosen value: the pitch plane takes its
     * acceleration first, so a turn flown during the pull keeps √(1 − 0.5²) ≈ 87 % of the load, its radius within 15 % of
     * the one the route planned with ({@link FlightController} pitch plane first).
     */
    public static final double PULL_SHARE = 0.5;

    /**
     * Re-measure the terrain corridor ahead after this many blocks of flight ({@link ReliefSensor}), and no sooner than
     * {@link #SENSE_TICKS} ticks: a missile's corridor (512 blocks ahead, 3 wide) re-read every tick costs ~4.7× the
     * columns of every 4 ticks, for an answer that changes by a few blocks of travel.
     */
    static final double SENSE_STEP = 8;
    /** Fewest ticks between corridor measurements ({@link #SENSE_STEP}). */
    static final int SENSE_TICKS = 4;

    /**
     * One projectile's forward-terrain sensor ({@link #reliefAhead}), measuring every {@link #SENSE_STEP} blocks of flight
     * ({@link #SENSE_TICKS} ticks at least):
     * the corridor spans hundreds of columns, changing little meanwhile. Between measurements the column that set the
     * answer comes closer: while it still lies on the climb line its allowance shrinks by {@link #gradient} per block
     * flown, never below none (a column already within the reaction distance counts in full and does not grow).
     * Unsaved: measure immediately after load.
     */
    public static final class ReliefSensor {
        private double value;
        /** Climb allowance the setting column had at measurement: its top minus {@link #value}. */
        private double allowance;
        private Vec3 at;

        /** @param extending the projectile holds a reapproach extension ({@link Reapproach#extending}) */
        public double reliefAhead(Craft c, Vec3 nav, Turn turn, WeaponSpec.Airframe air, boolean extending) {
            Vec3 pos = c.position();
            double flown = at == null ? 0 : Math.hypot(pos.x - at.x, pos.z - at.z);
            if (at == null || flown >= Math.max(SENSE_STEP, SENSE_TICKS * c.speed())) {
                double[] m = measure(c, nav, turn, air, extending);
                value = m[1];
                allowance = Math.max(0, m[4] - m[1]);
                at = pos;
                flown = 0;
            }
            return value + Math.min(allowance, gradient(air.handling().climbAngle()) * flown);
        }
    }

    /** Maximum terrain height beneath corridor over {@code track}, without gradient (world reentry, Lancet). */
    public static double reliefAlong(double[] track, Relief relief) {
        return Corridor.highest(track, CORRIDOR_HALF_WIDTH, Corridor.Climb.NONE, relief);
    }

    /**
     * Ground path for {@code lookahead} blocks ahead (x0, z0, x1, z1, …): turns toward {@code nav} are simulated using copied
     * controls ({@link FlightController#copy}) with the same heading law ({@link #steer}, reapproach via
     * {@link Reapproach}, starting from {@code extending}) for at most {@link #TRACK_TICKS} ticks, then straight. Current horizontal speed:
     * conservative during climb/descent.
     */
    static double[] track(Craft c, Vec3 nav, Turn turn, WeaponSpec.Attack attack, double reach, double lookahead, boolean extending, boolean fromCruise) {
        Vec3 pos = c.position();
        double[] out = new double[2 * (TRACK_TICKS / TRACK_STEP + 3)];
        int n = 0;
        out[n++] = pos.x;
        out[n++] = pos.z;
        if (lookahead <= 0) return Arrays.copyOf(out, n);
        FlightController f = c.flight().copy();
        boolean committed = !fromCruise || c.phase() == FlightPhase.TERMINAL;
        double step = Math.max(0.5, c.speed()), x = pos.x, z = pos.z, travelled = 0;
        for (int t = 1; t <= TRACK_TICKS && travelled < lookahead; t++) {
            Vec3 here = new Vec3(x, pos.y, z);
            Bearing toNav = Bearing.of(here, nav);
            extending = next(extending, here, f, step, nav, toNav, attack, reach, f.flown(turn.envelope()), committed);
            steer(f, step, extending, toNav, turn, false);
            double yaw = Math.toRadians(f.yaw()), d = Math.min(step, lookahead - travelled);
            x -= Math.sin(yaw) * d;
            z += Math.cos(yaw) * d;
            travelled += d;
            if (t % TRACK_STEP == 0 || travelled >= lookahead) {
                out[n++] = x;
                out[n++] = z;
            }
        }
        if (travelled < lookahead) {
            double yaw = Math.toRadians(f.yaw()), d = lookahead - travelled;
            out[n++] = x - Math.sin(yaw) * d;
            out[n++] = z + Math.cos(yaw) * d;
        }
        return Arrays.copyOf(out, n);
    }
}
