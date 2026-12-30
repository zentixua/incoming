package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * Cruise missile post-launch flight law: turbine accelerates to cruise, descends to terrain-hugging flight above
 * terrain and at least spec height above target; on the final leg it climbs (pop-up) and dives onto the target at its
 * arrival angle ({@link WeaponSpec.Airframe#impactAngle}), accelerating to dive speed. If terrain blocks the target line
 * (behind a hill, quarry floor), the missile does not dive but keeps climbing until clear ({@link Autopilot.Sightline}). Launcher start, target, nuclear airburst, and flight
 * step belong to the entity; here only control commands ({@link Craft}).
 */
public class MissileAutopilot implements Pilot {
    /** During climb after booster, at least this many blocks above terrain ahead. */
    private static final double CLIMB_ABOVE_RELIEF = 25;

    private final WeaponSpec.Airframe air;
    private final Autopilot.Turn cruiseTurn;
    private final Autopilot.Turn diveTurn;
    /** Terrain ahead. */
    private final Autopilot.ReliefSensor relief = new Autopilot.ReliefSensor();
    /** Line to target on approach. */
    private final Autopilot.Sightline sight = new Autopilot.Sightline();
    private final Autopilot.Reapproach reapproach = new Autopilot.Reapproach();

    /**
     * Arrival angle of the dive in progress, degrees below the horizon: the declared one, or the steepest a short
     * approach still reaches when it commits ({@link #fly}); NaN outside the dive.
     */
    private double arrival = Double.NaN;

    /** Arrival angle of the dive in progress, degrees below the horizon; NaN outside the dive. */
    double arrival() {
        return arrival;
    }

    /** Flying past the target to come back to it ({@link Autopilot.Reapproach}), held from the last tick. */
    public boolean extending() {
        return reapproach.extending();
    }

    /**
     * The decisions of this approach (reapproach latch, sightline, arrival angle): an off-world flight goes on as a copy
     * made from the save at every edge of ticking chunks ({@code VirtualFlights.park}).
     */
    @Override
    public void save(CompoundTag tag) {
        Autopilot.saveApproach(tag, reapproach, sight);
        if (!Double.isNaN(arrival)) tag.putDouble("arrival", arrival);
    }

    @Override
    public void load(CompoundTag tag) {
        Autopilot.loadApproach(tag, reapproach, sight);
        arrival = tag.contains("arrival") ? tag.getDouble("arrival") : Double.NaN;
    }

    public MissileAutopilot(WeaponSpec.Airframe air) {
        this.air = air;
        this.cruiseTurn = Autopilot.Turn.cruise(air.handling());
        this.diveTurn = new Autopilot.Turn(cruiseTurn.ticks(), air.handling().dive());
    }

    /**
     * Already airborne (approach from afar, tests): terrain-hugging at spec height above terrain and at least as
     * high above target.
     *
     * @param surface terrain height under launch
     */
    public double airborneAltitude(Vec3 target, double surface) {
        return Math.max(target.y + air.cruiseHeight(), surface + air.cruiseHeight());
    }

    /**
     * Airborne start at {@code c}'s position toward {@code nav}: at least cruise height above the terrain the terrain law
     * holds it over there ({@link Autopilot#reliefAhead}), as if it had been flying already. Cruise height over the local
     * surface just before a ridge or a roof leaves no room to pull up within the load limit.
     */
    public double clearAhead(Craft c, Vec3 nav) {
        return Math.max(c.position().y, Autopilot.reliefAhead(c, nav, cruiseTurn, air) + air.cruiseHeight());
    }

    /** Retargeted to {@code aim}: restart the attack. */
    public void retarget(Craft c, Vec3 aim) {
        sight.forget();
        reapproach.reset();
        if (c.phase() == FlightPhase.TERMINAL || c.phase() == FlightPhase.POP_UP) c.setPhase(FlightPhase.CRUISE);
    }

    /**
     * Post-launch flight tick. The attack follows from the airframe: the pop-up starts where the climb reaches the dive's
     * commit point ({@link WeaponSpec.Airframe#popUpRange}), and the dive is committed at the top of the climb, where an
     * arc at the dive load turns the path onto the line through the target at the arrival angle ({@link
     * FlightController#arrivalLine}); a closer approach climbs at once and commits while the arc still ends on a line
     * of {@link FlightController#NAVIGATION} response lags of travel, at the steepest angle it reaches.
     *
     * @param aim target point
     * @param nav heading destination: waypoint or target
     * @param finalLeg route complete: final leg toward target
     */
    @Override
    public void fly(Craft c, Vec3 aim, Vec3 nav, boolean finalLeg) {
        Bearing b = Bearing.of(c.position(), aim);
        Bearing n = nav == aim ? b : Bearing.of(c.position(), nav);
        WeaponSpec.Handling h = air.handling();
        if (c.phase() == FlightPhase.CLIMB) {
            // Turbine gains thrust; missile transitions from ascent to terrain-hugging descent.
            c.throttle(air, air.cruiseSpeed());
            double terrain = terrain(c, aim, nav, cruiseTurn, finalLeg);
            c.holdAltitude(Math.max(terrain + CLIMB_ABOVE_RELIEF, aim.y + air.cruiseHeight()), h, cruiseTurn.envelope());
            // Turbine at cruise: climb speed is slightly lower (altitude/speed exchange); allow 5% for it.
            if (c.speed() >= air.cruiseSpeed() * 0.95 && c.phaseAge() > 40) c.setPhase(FlightPhase.CRUISE);
        }
        // Target inside turning circle (moved sideways during attack, retargeted, player teleported): cancel
        // attack, continue straight until target leaves the circle, then approach again. A dive judges by its own envelope,
        // also while it is still flown after the dive ended (FlightController.flown).
        boolean diving = c.phase() == FlightPhase.TERMINAL;
        Autopilot.Turn turn = diving ? diveTurn : cruiseTurn;
        WeaponSpec.Attack attack = air.attack();
        boolean outOfTurn = reapproach.update(c, nav, n, attack, air.reachPad(), c.flight().flown(turn.envelope()), finalLeg);
        if (outOfTurn && (c.phase() == FlightPhase.TERMINAL || c.phase() == FlightPhase.POP_UP)) c.setPhase(FlightPhase.CRUISE);
        // The attack is flown in the vertical plane: it starts once the turn onto the target is done (a pop-up pulls
        // with the whole limit and would leave the turn none). A missile still turning at the pop-up range pops up
        // later and steeper, once on course.
        if (c.phase() == FlightPhase.CRUISE && finalLeg && !outOfTurn && b.horizontal() <= attack.terminalRange()
                && Autopilot.onCourse(c, n, cruiseTurn)) {
            c.setPhase(FlightPhase.POP_UP);
        }
        // Target line blocked in the climb: keep climbing until it opens or the dive cannot wait. The dive's arc turns one
        // way from the path to the target, so it runs above the straight line to it: a line clear at the commit stays
        // clear.
        if (c.phase() == FlightPhase.POP_UP) {
            boolean masked = sight.masked(c, aim, b, air.reachPad(), diveTurn.envelope(), air.diveSpeed());
            double reach = commit(c, aim, b);
            if (sight.forced() || (!masked && !Double.isNaN(reach))) {
                arrival = Double.isNaN(reach) ? Math.min(air.impactAngle(), b.pitch()) : reach;
                c.setPhase(FlightPhase.TERMINAL);
            }
        } else if (c.phase() != FlightPhase.TERMINAL) {
            sight.forget();
        }
        if (c.phase() != FlightPhase.TERMINAL) arrival = Double.NaN;
        // The phase may have changed above (reapproach, pop-up, dive): steer within the envelope the pitch plane uses.
        turn = c.phase() == FlightPhase.TERMINAL ? diveTurn : cruiseTurn;

        switch (c.phase()) {
            case CRUISE -> {
                c.throttle(air, air.cruiseSpeed());
                double terrain = terrain(c, aim, nav, turn, finalLeg);
                c.holdAltitude(Math.max(terrain + air.cruiseHeight(), aim.y + air.cruiseHeight()), h, cruiseTurn.envelope());
            }
            case POP_UP -> {
                // Popup: spec maximum climb angle (negative nose-up pitch), turbine at cruise; climbing reduces speed.
                c.throttle(air, air.cruiseSpeed());
                c.flight().holdPitch(-h.climbAngle(), c.speed(), pull(c, n));
            }
            case TERMINAL -> {
                // Speed first: the arc is steered with the speed it is flown at.
                c.throttle(air, air.diveSpeed());
                if (Double.isNaN(arrival)) arrival = Math.max(c.flight().pitch(), b.pitch());
                c.flight().lineDive(b.horizontal(), c.position().y - aim.y, arrival, b.pitch(), b.distance(), c.speed(), diveTurn.envelope());
            }
            default -> {}
        }
        Autopilot.steer(c, outOfTurn, n, turn);
    }

    /**
     * Cruise envelope the pop-up pulls within: the load the turn onto the target still asks for goes to the turn, down to
     * {@link Autopilot#PULL_SHARE} for the pull. The pitch plane takes its load first, and a pull from a steep descent
     * (off the launch climb) lasts until the dive, which takes the whole load again: the last degrees of the turn were
     * never flown and the dive came down 20 blocks beside the target.
     */
    private WeaponSpec.Envelope pull(Craft c, Bearing toNav) {
        WeaponSpec.Envelope e = cruiseTurn.envelope();
        double off = Math.toRadians(Math.abs(FlightController.wrapDegrees(toNav.yaw() - c.flight().yaw())));
        double turn = c.speed() * c.flight().forward().horizontalDistance() * off / cruiseTurn.ticks();
        double left = Math.max(e.accel() * Autopilot.PULL_SHARE, Math.sqrt(Math.max(0, e.accel() * e.accel() - turn * turn)));
        return new WeaponSpec.Envelope(left, e.roll(), e.lag(), e.jerk(), e.steering(), e.floor(), e.rollOnset());
    }

    @Override
    public Pilot overLevelGround() {
        return new MissileAutopilot(air) {
            @Override
            double terrain(Craft c, Vec3 aim, Vec3 nav, Autopilot.Turn turn, boolean finalLeg) {
                return aim.y;
            }
        };
    }

    /** Terrain height to account for now ({@link Autopilot.ReliefSensor}); a forecast flies over level ground ({@link MissileForecast}). */
    double terrain(Craft c, Vec3 aim, Vec3 nav, Autopilot.Turn turn, boolean finalLeg) {
        return relief.reliefAhead(c, nav, turn, air, reapproach.extending(), finalLeg);
    }

    /**
     * Whether the dive is due from here: the arrival angle to commit to, or NaN to keep climbing. The arc at the dive load
     * and dive speed, started one response lag of travel on, turns the path onto a line through the aim; due once that
     * line is as steep as the declared arrival angle, or once the climb would leave the line shorter than {@link
     * FlightController#NAVIGATION} response lags of travel (the last chance of a short approach, at the steepest angle
     * it still reaches), or once the aim lies inside the arc's circle (proportional navigation from here).
     */
    private double commit(Craft c, Vec3 aim, Bearing b) {
        WeaponSpec.Envelope dive = diveTurn.envelope();
        double v = c.speed(), vd = Math.max(air.diveSpeed(), v), pitch = c.flight().pitch();
        double lead = v * dive.delay(dive.accel()), down = Math.toRadians(pitch);
        double[] line = FlightController.arrivalLine(b.horizontal() - lead * Math.cos(down), c.position().y - aim.y - lead * Math.sin(down),
                pitch, dive.radius(vd));
        if (line == null) return Math.min(air.impactAngle(), b.pitch());
        double finish = FlightController.NAVIGATION * vd * dive.lag();
        if (line[0] >= air.impactAngle()) return air.impactAngle();
        return line[1] - v < finish ? line[0] : Double.NaN;
    }
}
