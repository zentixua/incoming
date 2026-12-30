package ua.zentix.incoming.guidance;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.strike.WeaponSpec;

/** How the B-2 is flown to its drop and away from it. Pure code without a Minecraft world, like the other autopilots. */
public final class BomberAutopilot {
    private BomberAutopilot() {}

    /**
     * A run whose course passes the target by no more than this needs no more turning, blocks: the bomb steers that far aside in its fall ({@code
     * BombDropTest.releasesFromAnyHeight}). At 240 m/s a turn of a degree in two seconds already takes 15° of bank: chasing the last blocks to the drop,
     * a large aircraft never got its wings level for it.
     */
    private static final double BOMB_ASIDE = 20;

    /**
     * The way in: hold {@code altitude}, turn to {@code nav}, then level the wings and hold the course. A point inside the turning circle (retargeted
     * to the side, overshot) would be circled forever at the full turn: fly straight until it lies outside, then approach again.
     *
     * @param run {@code nav} is the target itself, not a point on the way
     * @param steer false on the last blocks before the drop: no more turning
     */
    public static void approach(Craft c, Vec3 nav, double altitude, boolean run, boolean steer, WeaponSpec.Handling h) {
        FlightController flight = c.flight();
        WeaponSpec.Envelope e = h.cruise();
        c.holdAltitude(altitude, h, e);
        if (!steer || run && onCourse(c, nav, e) || Autopilot.insideTurn(c.position(), flight, c.speed(), nav, e)) flight.settleYaw(c.speed(), e);
        else flight.steerYaw(Bearing.of(c.position(), nav).yaw(), Autopilot.Turn.cruise(h).ticks(), c.speed(), e);
    }

    /**
     * The course flown once the wings are level passes {@code aim}, still ahead, within {@link #BOMB_ASIDE}. Asked from one lead of a turn before
     * it: farther out there is time to bring the course right over it.
     */
    private static boolean onCourse(Craft c, Vec3 aim, WeaponSpec.Envelope e) {
        Bearing b = Bearing.of(c.position(), aim);
        if (b.horizontal() > e.radius(c.speed()) + e.onset(c.speed())) return false;
        double off = Math.toRadians(FlightController.wrapDegrees(b.yaw() - c.flight().headingLevelled(c.speed(), e)));
        return Math.cos(off) > 0 && Math.abs(Math.sin(off)) * b.horizontal() <= BOMB_ASIDE;
    }

    /**
     * The way out, dropped or recalled: a turn off the course to {@code side} (+1 toward increasing yaw) and a climb at the climb angle, at the
     * load of a departure ({@link WeaponSpec.Handling#departure}). Recalled in a harder turn it rolls out of that one first.
     *
     * @param ticks since the drop
     */
    public static void depart(Craft c, int ticks, float side, WeaponSpec.Handling h) {
        FlightController flight = c.flight();
        WeaponSpec.Envelope e = h.departure();
        if (!flight.within(e)) {
            flight.steerPitch(0, c.speed(), h.cruise());
            flight.settleYaw(c.speed(), h.cruise());
            return;
        }
        double pull = Math.toDegrees(h.bombing().egressPull() * Ballistics.GRAVITY / Math.max(c.speed(), WeaponSpec.MIN_SPEED));
        flight.steerPitch(Mth.clamp((-h.climbAngle() - flight.pitch()) / (FlightController.PATH * e.lag()), -pull, pull), c.speed(), e);
        if (ticks < h.bombing().egressTurnTicks()) {
            flight.steerYaw(flight.yaw() + h.bombing().egressYawLead() * side, FlightController.COURSE * e.lag(), c.speed(), e);
        } else flight.settleYaw(c.speed(), e);
    }
}
