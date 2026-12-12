package ua.zentix.incoming.guidance;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.util.Relief;

import java.util.Arrays;

/**
 * Climb over terrain on the course that the craft cannot out-climb (Lancet catapult at the foot of a ridge between it
 * and the target, a ridge above its cruise altitude). A craft climbing at its maximum angle
 * ({@code WeaponSpec.Handling#climbAngle}) flies a straight climb line; terrain rising faster than that line meets
 * the craft on its slope (a 1:1.5 hillside rises at 34°, the Lancet climbs at 15°). Then the craft circles up at its
 * turn limit, as small unmanned aircraft climb in an orbit to a safe altitude before departure, and leaves as soon as
 * a straight climb from where it is, along its predicted turn back onto the course ({@link Autopilot#track}), clears
 * every corridor column ({@link Corridor}). The circle turns to the side whose own climbing circle clears the terrain
 * (a valley wall beside the launcher), the preferred side first. Pure code without a Minecraft world.
 * <p>
 * Under a roof (terrain top above the craft at its own column: overhang, Nether ceiling) the surface heights say
 * nothing about the air the craft flies in: no circling, no raised altitude.
 * <p>
 * One sensor per craft, measuring every {@link Autopilot#SENSE_STEP} blocks of flight like {@link Autopilot.ReliefSensor}: the
 * corridor spans hundreds of columns. Between measurements the needed altitude grows by the climb gradient times the
 * distance flown since the measurement (columns ahead are closer: upper bound). A new course point or a jump of the
 * craft (return into the world) measures at once. Unsaved: measures right after load.
 */
public final class ClimbOut {
    /**
     * Margin of the flight line over a column top, blocks: the body below the centre line (Lancet: 0.3 m fuselage) and
     * the heightmap rounding to the block top.
     */
    static final double HULL = 1;

    /**
     * Course reach, blocks: the terrain survey reach of the mod's terrain-following craft (Shahed, missile
     * {@code reliefLookahead}). A 15° climb gains 69 blocks over it, so a higher ridge entering it is circled up to
     * with the whole reach to spare; one walk over about 1300 columns per measurement.
     */
    public static final double REACH = 256;

    /** Climbing circle checked for a side: at most one full turn, in steps of {@link #ARC_STEP} ticks. */
    private static final int ARC_TICKS_MAX = 360, ARC_STEP = 4;

    private double ridge, need, gradient;
    /** Column setting {@link #need} and its top + {@link #HULL}: the departure estimate along a simulated circle. */
    private double criticalX, criticalZ, criticalTop;
    private boolean roofed;
    /** Circle side clearing its own circle, or the preferred one if neither does (0: not measured). */
    private int side;
    private Vec3 at, nav;
    private double speed;
    private int age;

    /**
     * Measure the course ahead: path toward {@code nav} with the craft's turns ({@code turn}) for {@code lookahead}
     * blocks ({@link #REACH}, at most to {@code nav}: the course turns there); while the course cannot be cleared,
     * also the climbing circle on each side.
     *
     * @param climbAngle maximum climb angle, degrees: the straight climb line the craft holds while far below its
     *                   altitude
     * @param preferred  circle side to take when both clear (+1 or −1, the yaw sign of the turn)
     */
    public void measure(Craft c, Vec3 nav, Autopilot.Turn turn, double climbAngle, double lookahead, int preferred) {
        Vec3 pos = c.position();
        if (at != null && age * Math.max(speed, 0.5) < Autopilot.SENSE_STEP && sameCourse(pos, nav)) {
            age++;
            return;
        }
        gradient = Math.tan(Math.toRadians(climbAngle));
        Relief relief = c.reliefSurvey();
        roofed = relief.at((int) Math.floor(pos.x), (int) Math.floor(pos.z)) > pos.y;
        double[] highest = Corridor.both(Autopilot.track(c, nav, turn, WeaponSpec.Attack.NONE, 0, lookahead, false, false), Autopilot.CORRIDOR_HALF_WIDTH,
                new Corridor.Climb(0, gradient), relief);
        ridge = highest[0];
        need = highest[1] + HULL;
        criticalX = highest[2];
        criticalZ = highest[3];
        criticalTop = highest[4] + HULL;
        side = 0;
        if (!roofed && need > pos.y) {
            double first = arcNeed(c, turn, preferred, relief);
            side = first <= pos.y ? preferred : arcNeed(c, turn, -preferred, relief) < first ? -preferred : preferred;
        }
        at = pos;
        this.nav = nav;
        speed = c.speed();
        age = 1;
    }

    /** Same course point, and the craft is where its flight since the last measurement can take it. */
    private boolean sameCourse(Vec3 pos, Vec3 nav) {
        double flown = (age + 1) * Math.max(speed, 0.5) + 1;
        return nav.distanceToSqr(this.nav) < 1 && pos.distanceToSqr(at) <= flown * flown;
    }

    /**
     * Altitude needed now to clear the circle turned to {@code side} as it will be flown: at the turn limit, climbing at
     * the climb gradient, until a straight climb from the circle point would clear the column that sets the course's
     * needed altitude (its top less the climb over the straight distance to it: an upper bound, the course to it is no
     * shorter), at most one full turn (later turns repeat it higher). A side is judged by the arc the craft flies, never by terrain on a part of the circle it leaves
     * before reaching: a high wall there must not send it to the other side into a nearer, lower one.
     */
    private double arcNeed(Craft c, Autopilot.Turn turn, int side, Relief relief) {
        FlightController f = c.flight().copy();
        Vec3 pos = c.position();
        double step = Math.max(0.5, c.speed()), x = pos.x, z = pos.z, turned = 0, flown = 0;
        double[] arc = new double[2 * (ARC_TICKS_MAX / ARC_STEP + 2)];
        int n = 0;
        arc[n++] = x;
        arc[n++] = z;
        for (int t = 1; t <= ARC_TICKS_MAX && turned < 360; t++) {
            float before = f.yaw();
            f.steerYaw(before + side * 90.0, turn.ticks(), step, turn.envelope());
            turned += Math.abs(Mth.wrapDegrees(f.yaw() - before));
            double yaw = Math.toRadians(f.yaw());
            x -= Math.sin(yaw) * step;
            z += Math.cos(yaw) * step;
            flown += step;
            boolean departs = criticalTop - gradient * Math.hypot(criticalX - x, criticalZ - z) <= pos.y + gradient * flown;
            if (t % ARC_STEP == 0 || departs) {
                arc[n++] = x;
                arc[n++] = z;
            }
            if (departs) break;
        }
        return Corridor.both(Arrays.copyOf(arc, n), Autopilot.CORRIDOR_HALF_WIDTH, new Corridor.Climb(0, gradient), relief)[1] + HULL;
    }

    /** Highest terrain under the measured course corridor, blocks (world Y); none under a roof. */
    public double ridge() {
        return roofed ? Double.NEGATIVE_INFINITY : ridge;
    }

    /**
     * Circle side if a straight climb from {@code pos} cannot clear the course (+1 or −1, the yaw sign of the turn),
     * otherwise 0. The last measurement's needed altitude grows by the climb gradient over the horizontal distance
     * flown since.
     */
    public int circle(Vec3 pos) {
        if (at == null || roofed || side == 0) return 0;
        return need + gradient * Math.hypot(pos.x - at.x, pos.z - at.z) > pos.y ? side : 0;
    }
}
