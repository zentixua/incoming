package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.util.Relief;

/**
 * Guided craft as seen by the autopilot ({@link Autopilot}): sensors (position, speed, phase,
 * terrain) and controls (orientation, speed, phase). No Minecraft world: projectile uses its entity,
 * unit tests use a model over model terrain.
 */
public interface Craft {
    Vec3 position();

    FlightController flight();

    /** Speed, blocks/tick. */
    double speed();

    void setSpeed(double speed);

    FlightPhase phase();

    /** Ticks elapsed in current phase. */
    int phaseAge();

    void setPhase(FlightPhase phase);

    /**
     * Surface height (first air above obstacles) at a world column ({@link Relief}), both in-world and off-world:
     * projectiles use ready chunks, then the background disk/generator survey. Unknown terrain returns the world's bottom.
     */
    double relief(int x, int z);

    /** A fresh relief view for one measurement; projectiles reuse chunks and columns only within that measurement. */
    default Relief reliefSurvey() {
        return this::relief;
    }

    /**
     * Blocks of unobstructed straight line to {@code to}: distance to first blocked cell, or
     * {@link Double#POSITIVE_INFINITY} if the whole line is clear except last {@code margin} blocks at the point
     * (fuze reaches the target there). Where blocks cannot be read (outside-world flight, unready chunk along path), use terrain top
     * ({@link #relief}); where that is still unknown, clear: sensor has no reading.
     */
    double clearAlong(Vec3 to, double margin);

    /**
     * Something blocks the column straight above {@code aim}, from {@code margin} blocks over it (the fuze reaches those)
     * up to the craft's height: a roof, a floor or ground over a buried aim. Such an aim is never seen from above, so a
     * blocked line to it never opens; an uncovered aim's line opens at overflight at the latest. Read like
     * {@link #clearAlong}.
     */
    boolean covered(Vec3 aim, double margin);

    /**
     * Hold {@code desired} altitude within the envelope flown ({@link FlightController#flown}): climb angle = height error / (v · altitude loop time),
     * up to the spec climb and descent angles ({@link WeaponSpec.Handling}), the flight-path loop turning the nose to it
     * ({@link FlightController#holdPitch}); altitude loop time {@link FlightController#HEIGHT} flight-path loop times
     * (Beard and McLain, Small Unmanned Aircraft, 9.2: altitude hold through a commanded flight-path angle). A large
     * error asks no steeper than the angle from which a pull-out at {@link Autopilot#PULL_SHARE} of the envelope still
     * levels off at the setpoint (the time-optimal square-root law: height of a pull-out R·(1 − cos γ)), so the
     * craft meets its height without overshoot.
     */
    default void holdAltitude(double desired, WeaponSpec.Handling h, WeaponSpec.Envelope next) {
        WeaponSpec.Envelope e = flight().flown(next);
        double v = Math.max(speed(), WeaponSpec.MIN_SPEED);
        double error = desired - position().y;
        double ticks = FlightController.HEIGHT * FlightController.PATH * e.lag();
        double linear = Math.atan(Math.abs(error) / (v * ticks));
        double pullOut = Math.acos(Math.max(-1, 1 - Math.abs(error) * Autopilot.PULL_SHARE * e.accel() / (v * v)));
        double climb = Math.signum(error) * Math.toDegrees(Math.min(linear, pullOut));
        flight().holdPitch(-Math.max(-h.descentAngle(), Math.min(h.climbAngle(), climb)), speed(), e);
    }

    /**
     * Per-tick speed in our flight model ({@link WeaponSpec.Airframe#airspeed}): motor pulls toward {@code target},
     * climb subtracts speed, descent adds it.
     */
    default void throttle(WeaponSpec.Airframe air, double target) {
        setSpeed(air.airspeed(speed(), target, flight().forward().y));
    }
}
