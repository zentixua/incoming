package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * Cruise missile post-launch flight law: turbine accelerates to cruise, descends to terrain-hugging flight above
 * terrain and at least spec height above target; final leg has popup (long approach) and arcing dive accelerating
 * to dive speed. If terrain blocks the target line (behind a hill, quarry floor), the missile does not dive but
 * climbs in popup until clear ({@link Autopilot.Sightline}). Launcher start, target, nuclear airburst, and flight
 * step belong to the entity; here only control commands ({@link Craft}).
 */
public final class MissileAutopilot {
    /** During climb after booster, at least this many blocks above terrain ahead. */
    private static final double CLIMB_ABOVE_RELIEF = 25;

    private final WeaponSpec.Airframe air;
    private final Autopilot.Turn climbTurn;
    private final Autopilot.Turn cruiseTurn;
    private final Autopilot.Turn diveTurn;
    /** Terrain ahead. */
    private final Autopilot.ReliefSensor relief = new Autopilot.ReliefSensor();
    /** Line to target on approach. */
    private final Autopilot.Sightline sight = new Autopilot.Sightline();
    private final Autopilot.Reapproach reapproach = new Autopilot.Reapproach();

    /** Flying past the target to come back to it ({@link Autopilot.Reapproach}), held from the last tick. */
    public boolean extending() {
        return reapproach.extending();
    }
    /** Pre-dive popup only on a long approach. */
    private boolean popUp = true;

    public MissileAutopilot(WeaponSpec.Airframe air) {
        this.air = air;
        this.climbTurn = Autopilot.Turn.climb(air.handling());
        this.cruiseTurn = Autopilot.Turn.cruise(air.handling());
        this.diveTurn = new Autopilot.Turn(cruiseTurn.ticks(), air.handling().dive());
    }

    public boolean popUp() {
        return popUp;
    }

    public void setPopUp(boolean popUp) {
        this.popUp = popUp;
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

    /** Approach {@code target} from {@code horizontal} horizontal blocks: popup only if there is room. */
    public void approach(double horizontal) {
        popUp = horizontal >= air.attack().popUpMinRange();
    }

    /** Retargeted to {@code aim}: restart attack; popup depends on new approach. */
    public void retarget(Craft c, Vec3 aim) {
        approach(Bearing.of(c.position(), aim).horizontal());
        sight.forget();
        reapproach.reset();
        if (c.phase() == FlightPhase.TERMINAL || c.phase() == FlightPhase.POP_UP) c.setPhase(FlightPhase.CRUISE);
    }

    /**
     * Post-launch flight tick. The attack follows from the airframe: the pop-up starts where a pull-up to the climb
     * angle and the dive from it reach the target at its dive angle ({@link WeaponSpec.Airframe#attack}), and the dive
     * begins once it cannot wait ({@link Autopilot#withinTurn}: proportional navigation at dive speed would need the
     * whole dive envelope), so its arc always fits the dive envelope and never loops over the target.
     *
     * @param aim target point
     * @param nav heading destination: waypoint or target
     * @param finalLeg route complete: final leg toward target
     */
    public void fly(Craft c, Vec3 aim, Vec3 nav, boolean finalLeg) {
        Bearing b = Bearing.of(c.position(), aim);
        Bearing n = Bearing.of(c.position(), nav);
        WeaponSpec.Handling h = air.handling();
        if (c.phase() == FlightPhase.CLIMB) {
            // Turbine gains thrust; missile transitions from ascent to terrain-hugging descent.
            c.throttle(air, air.cruiseSpeed());
            double terrain = relief.reliefAhead(c, nav, climbTurn, air, reapproach.extending());
            c.holdAltitude(Math.max(terrain + CLIMB_ABOVE_RELIEF, aim.y + air.cruiseHeight()), h, h.cruise());
            // Turbine at cruise: climb speed is slightly lower (altitude/speed exchange); allow 5% for it.
            if (c.speed() >= air.cruiseSpeed() * 0.95 && c.phaseAge() > 40) c.setPhase(FlightPhase.CRUISE);
        }
        // Target inside turning circle (moved sideways during attack, retargeted, player teleported): cancel
        // attack, continue straight until target leaves the circle, then approach again. A dive judges by its own envelope.
        boolean diving = c.phase() == FlightPhase.TERMINAL;
        Autopilot.Turn turn = c.phase() == FlightPhase.CLIMB ? climbTurn : diving ? diveTurn : cruiseTurn;
        WeaponSpec.Attack attack = air.attack();
        boolean outOfTurn = reapproach.update(c, nav, n, attack.reattackMin(), air.reachPad(), turn.envelope(), finalLeg);
        if (outOfTurn && (c.phase() == FlightPhase.TERMINAL || c.phase() == FlightPhase.POP_UP)) c.setPhase(FlightPhase.CRUISE);
        boolean due = Autopilot.withinTurn(c, aim, b, h.dive(), air.diveSpeed());
        // The attack is flown in the vertical plane: it starts once the turn onto the target is done (a pop-up pulls
        // with the whole limit and would leave the turn none). A missile still turning at the pop-up range pops up
        // later and steeper, once on course.
        boolean approach = c.phase() == FlightPhase.CRUISE && finalLeg && !outOfTurn && b.horizontal() <= attack.terminalRange()
                && Autopilot.onCourse(c, n, cruiseTurn);
        if (approach) {
            if (popUp) c.setPhase(FlightPhase.POP_UP);
            else if (due) c.setPhase(FlightPhase.TERMINAL);
        }
        // Target line blocked on approach: popup until clear (including exiting a dive into popup). A short approach
        // (no planned popup) watches the line from the popup range too, so a house before the target is climbed over
        // in time.
        boolean attacking = approach || c.phase() == FlightPhase.POP_UP || c.phase() == FlightPhase.TERMINAL;
        boolean masked = attacking && sight.masked(c, aim, b, air.reachPad(), h.dive(), air.diveSpeed());
        if (!attacking) sight.forget();
        if (masked) {
            c.setPhase(FlightPhase.POP_UP);
        } else if (c.phase() == FlightPhase.POP_UP && (sight.forced() || due || !popUp)) {
            // Popup ends: the dive cannot wait; forced attack or short approach (popup only due to blocked line), at once.
            c.setPhase(FlightPhase.TERMINAL);
        }
        // The phase may have changed above (reapproach, pop-up, dive): steer within the envelope the pitch plane uses.
        turn = c.phase() == FlightPhase.CLIMB ? climbTurn : c.phase() == FlightPhase.TERMINAL ? diveTurn : cruiseTurn;

        switch (c.phase()) {
            case CRUISE -> {
                c.throttle(air, air.cruiseSpeed());
                double terrain = relief.reliefAhead(c, nav, turn, air, reapproach.extending());
                c.holdAltitude(Math.max(terrain + air.cruiseHeight(), aim.y + air.cruiseHeight()), h, h.cruise());
            }
            case POP_UP -> {
                // Popup: spec maximum climb angle (negative nose-up pitch), turbine at cruise; climbing reduces speed.
                c.throttle(air, air.cruiseSpeed());
                c.flight().holdPitch(-h.climbAngle(), c.speed(), h.cruise());
            }
            case TERMINAL -> {
                // Speed first: the arc is steered with the speed it is flown at.
                c.throttle(air, air.diveSpeed());
                c.flight().arcPitch(b.pitch(), c.speed(), b.distance(), h.dive(), sight.overObstacle());
            }
            default -> {}
        }
        Autopilot.steer(c, outOfTurn, n, turn);
    }
}
