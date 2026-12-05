package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteTest {
    /** A Shahed at its game cruise: leads follow from its airframe ({@link Route#lead}). */
    private static final double SHAHED = 2.5;
    private static final ua.zentix.incoming.strike.WeaponSpec.Handling H = ua.zentix.incoming.strike.WeaponSpec.DRONE.airframe().handling();
    private static final Vec3 LAUNCH = new Vec3(0, 64, 0);
    private static final Vec3 TARGET = new Vec3(0, 64, 400);
    private static final Vec3 NORTH_TO_SOUTH = new Vec3(0, 0, 1);

    @Test
    void longFlightGetsSideWaypointOfRequestedLength() {
        // shahed: 50 s × 2.1 block/tick = 2100 path blocks, last section 300
        Route r = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, 1);
        assertEquals(2, r.size(), "side bypass and entry point");
        assertEquals(2100, r.remaining(LAUNCH, TARGET), 1.0, "route length");
        Vec3 entry = r.points().get(1);
        assertEquals(100, entry.z, 1e-6, "entrance in 300 blocks to the target in the direction of approach");
        assertTrue(Math.abs(r.points().get(0).x) > 500, "the bypass point is moved to the side");
    }

    @Test
    void sideSwitchesWithSign() {
        Route left = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, 1);
        Route right = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, -1);
        assertEquals(-left.points().get(0).x, right.points().get(0).x, 1e-6);
    }

    @Test
    void shortFlightGoesStraightToEntry() {
        Route r = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 100, 300, 1);
        assertEquals(1, r.size(), "entry point only");
    }

    @Test
    void waypointPassedWhenReachedOrOvershot() {
        Route r = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, 1);
        Vec3 side = r.points().get(0);
        r.update(side.add(5, 0, 5), SHAHED, H, TARGET);
        assertEquals(1, r.index(), "the bypass point is taken within the capture radius");
        // the entry point slipped past the radius, but beyond the perpendicular - also taken
        Vec3 entry = r.points().get(1);
        r.update(new Vec3(entry.x + 25, 64, entry.z + 10), SHAHED, H, TARGET);
        assertTrue(r.finished(), "next is the goal");
        assertNull(r.current());
        assertEquals(TARGET.z - entry.z - 10, r.remaining(new Vec3(entry.x, 64, entry.z + 10), TARGET), 1e-6);
    }

    @Test
    void entryBehindLaunchIsTakenWhenOvershot() {
        // the flight is shorter than the last section: the entry point is behind the start, Shahed turns towards it in a circle
        //  with a radius of ~40 blocks and could circle around it forever, without entering the capture radius
        Vec3 start = new Vec3(0, 64, 200);
        Route r = Route.plan(start, TARGET, NORTH_TO_SOUTH, 200, 300, 1);
        Vec3 entry = r.points().get(0);
        assertEquals(100, entry.z, 1e-6, "entrance behind the start");
        r.update(new Vec3(entry.x + 30, 64, entry.z - 25), SHAHED, H, TARGET);
        assertTrue(r.finished(), "behind the entry point along the section from the start - taken");
    }

    @Test
    void skipGoesStraightToTarget() {
        Route r = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, 1);
        r.skip();
        assertEquals(400, r.remaining(LAUNCH, TARGET), 1e-6);
    }

    @Test
    void survivesSaving() {
        Route r = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, -1);
        r.update(r.points().get(0), SHAHED, H, TARGET);
        Route back = Route.load(r.save());
        assertEquals(r.points(), back.points());
        assertEquals(r.index(), back.index());
        Route orbit = Route.load(Route.plan(new Vec3(0, 64, 200), TARGET, NORTH_TO_SOUTH, 200, 300, 1).save());
        orbit.update(new Vec3(30, 64, 75), SHAHED, H, TARGET);
        assertTrue(orbit.finished(), "the beginning of the route is saved");
    }

    @Test
    void operatorMarkSurvivesGateAndSaving() {
        Route plan = Route.plan(LAUNCH, TARGET, NORTH_TO_SOUTH, 2100, 300, 1);
        assertFalse(plan.byOperator(), "launch route - not operator");
        assertFalse(Route.load(plan.after(LAUNCH, LAUNCH).save()).byOperator());
        Route op = Route.operator(List.of(new Vec3(100, 0, 100)), LAUNCH).after(LAUNCH, LAUNCH);
        assertTrue(op.byOperator(), "the launcher's point in front of the operator's points is still his route");
        assertTrue(Route.load(op.save()).byOperator());
    }
}
