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

    /**
     * Path as flown ({@link Route#flown}): straight ahead it is the distance; a point behind costs a half turn (πR + D); a
     * right-angle corner between long legs cuts 2R of legs for a quarter circle. This is what the time to impact and the
     * range count, so a missile launched away from its target is not announced at half its real flight time.
     */
    @Test
    void flownPathCountsTheTurns() {
        double r = 580;
        Route.Turning t = Route.Turning.of(r);
        Vec3 south = new Vec3(0, 0, 1);
        assertEquals(3000, Route.flownDirect(LAUNCH, south, LAUNCH.add(0, 0, 3000), t), 1e-6, "straight ahead");
        assertEquals(Math.PI * r + 3000, Route.flownDirect(LAUNCH, south, LAUNCH.add(0, 0, -3000), t), 2 * r * r / 3000,
                "behind: a half turn first");
        Route corner = new Route(List.of(new Vec3(0, 0, 3000)), LAUNCH);
        assertEquals(6000 - 2 * r + Math.PI / 2 * r, corner.flown(LAUNCH, south, new Vec3(3000, 64, 3000), t), 1e-6,
                "right-angle fillet");
        assertEquals(corner.remaining(LAUNCH, new Vec3(3000, 64, 3000)), corner.flown(LAUNCH, south, new Vec3(3000, 64, 3000),
                Route.Turning.of(0)), 1e-9, "no radius: the legs");
        Vec3 inside = LAUNCH.add(r / 2, 0, r / 4);
        assertEquals(LAUNCH.distanceTo(inside), Route.flownDirect(LAUNCH, south, inside, t), 1e-6,
                "inside the turn circle without a reapproach: straight");
    }

    /**
     * A target inside the turn circle beyond the reattack range is flown past until it lies a circle's reach away
     * ({@link Autopilot#turnReach}), then turned back to ({@link Autopilot.Reapproach}); within the reattack range it
     * counts straight only where the dive from level flight reaches it ({@link Autopilot#diveReaches}: R·(1 − sin 0) of
     * horizontal range), else it too is flown past and come back to, unless the dive is already committed.
     */
    @Test
    void targetInsideTheCircleCountsTheReapproach() {
        double r = 580, reattack = 0.4 * r;
        Route.Turning t = new Route.Turning(r, 0, reattack, 0, false, false, 0, Double.POSITIVE_INFINITY);
        Vec3 south = new Vec3(0, 0, 1);
        Vec3 inside = LAUNCH.add(r / 2, 0, r / 4);
        double along = r / 4, d2 = r * r / 4 + r * r / 16;
        double out = along + Math.sqrt(along * along - d2 + 4 * r * r);
        double back = Route.flownDirect(LAUNCH.add(south.scale(out)), south, inside, Route.Turning.of(r));
        assertEquals(out + back, Route.flownDirect(LAUNCH, south, inside, t), 1e-6, "out to 2R, then the turn back");
        assertTrue(out + back > Math.PI * r, "a loop, not the straight " + Math.sqrt(d2));
        // a Shahed-like dive from level cruise, the target far below its arc
        Route.Turning padded = new Route.Turning(r, 0, reattack, 0.2 * reattack, false, false, 0, Double.POSITIVE_INFINITY);
        Vec3 close = LAUNCH.add(reattack * 0.9, 0, 0);
        assertEquals(reattack * 0.9, Route.flownDirect(LAUNCH, south, close, padded), 1e-6, "within the dive's reach: straight");
        Vec3 near = LAUNCH.add(reattack * 0.5, 0, 0);
        double outNear = Math.sqrt(4 * r * r - reattack * reattack * 0.25);
        double backNear = Route.flownDirect(LAUNCH.add(south.scale(outNear)), south, near, Route.Turning.of(r));
        assertEquals(outNear + backNear, Route.flownDirect(LAUNCH, south, near, padded), 1e-6, "short of the dive's reach: out and back");
        // a committed dive is not cancelled there: the estimate of a missile in its terminal dive must not jump to a loop
        Route.Turning diving = new Route.Turning(r, 0, reattack, 0.2 * reattack, false, true, 60, 0.5 * reattack);
        assertEquals(reattack * 0.5, Route.flownDirect(LAUNCH, south, near, diving), 1e-6, "committed dive: straight");
    }

    /**
     * Turn points inside the turn circle are passed on the turn ({@link Route#update}) and the turn goes on toward the
     * next one. The operator route of scenario {@code missile_rail.point.waypoints.0} (a 150° corner, then points 315 and
     * 660 blocks on): the missile flies 3680 blocks from its rail through one long turn. Counting the inside points
     * straight gives 664 at launch, so the time to impact would read a fifth of the flight.
     */
    @Test
    void turnPointsInsideTheCircleArePassedOnTheTurn() {
        Vec3 rail = new Vec3(-383.55, 0, -98.43);
        Vec3 heading = new Vec3(-Math.sin(Math.toRadians(118.7)), 0, Math.cos(Math.toRadians(118.7)));
        Vec3 gate = rail.add(heading.scale(96));
        Route route = Route.operator(List.of(new Vec3(-1012.1, 0, -441.96), new Vec3(-697.4, 0, -444.59), new Vec3(-476.5, 0, 176.2)), gate)
                .after(gate, rail);
        assertEquals(3680, route.flown(rail, heading, Vec3.ZERO, Route.Turning.of(580)), 3680 * 0.02);
    }

    /**
     * Scenario {@code missile_rail.craft.none.3}: a rail 304 blocks beside the aim faces a detour point 970 blocks out,
     * the entry point lies back beside the rail. After the hairpin the aim is inside the plain turn circle but inside the
     * autopilot's circle by less than the margin: the path still flies out to the turn's reach and back (the missile
     * flew 625 ticks). Counting it straight gave 924 blocks, less than the legs, and a time to impact of 182 ticks.
     */
    @Test
    void aimJustInsideTheCircleAfterAHairpinCountsTheFlyOut() {
        Route.Turning t = new Route.Turning(580.5, 92.86, 232.2, 6.5, false, true, 0, 0); // a missile: its pop-up takes any target within reattack range
        Vec3 aim = new Vec3(3253384.5, 0, 2073736.5);
        Vec3 rail = new Vec3(3253355.75, 0, 2074040.44).subtract(aim);
        Route route = new Route(List.of(new Vec3(3252388.14, 0, 2074112.46).subtract(aim), new Vec3(3253325.08, 0, 2074364.64).subtract(aim)), rail);
        Vec3 heading = new Vec3(-0.76398, 0, 0.05687);
        double flown = route.flown(rail, heading, Vec3.ZERO, t);
        assertTrue(flown > route.remaining(rail, Vec3.ZERO), "no shorter than the legs " + route.remaining(rail, Vec3.ZERO) + ": " + flown);
        assertEquals(4353, flown, 4353 * 0.02, "out to the reach, the half turn and back");
    }

    /**
     * The lead follows the turn the craft makes, from where it comes in: out of a wide hairpin at the detour point it
     * meets the entry point 70° off the planned leg, whose own corner is a few degrees. The leg's corner would give it no
     * lead, so it would fly over the point with the target inside its turn circle (scenario
     * {@code missile_rail.player.target_gone.0}: a loop out of range).
     */
    @Test
    void leadFollowsTheTurnFromWhereTheCraftComesIn() {
        var e = H.cruise();
        Vec3 from = new Vec3(0, 0, -1000), after = new Vec3(30, 0, 600);
        Vec3 offLeg = new Vec3(-Math.sin(Math.toRadians(70)) * 800, 0, -Math.cos(Math.toRadians(70)) * 800);
        double onLeg = Route.lead(from, Vec3.ZERO, after, SHAHED, e);
        double off = Route.lead(from, offLeg, Vec3.ZERO, after, SHAHED, e);
        assertEquals(onLeg, Route.lead(from, from, Vec3.ZERO, after, SHAHED, e), 1e-9, "on the leg: the leg's corner");
        assertTrue(onLeg < e.onset(SHAHED) + 0.05 * e.radius(SHAHED), "a few degrees: hardly any lead " + onLeg);
        assertEquals(e.radius(SHAHED) * Math.tan(Math.toRadians(70 - Math.toDegrees(Math.atan2(30, 600))) / 2) + e.onset(SHAHED), off, 1e-6,
                "70° off the leg: the fillet of that turn");
    }

    /** A turn sharper than 90° starts one radius before the point, as a right-angle one: its fillet would start far out and pass the point wide. */
    @Test
    void sharpTurnStartsOneRadiusBeforeThePoint() {
        var e = H.cruise();
        double right = Route.lead(new Vec3(0, 0, -1000), Vec3.ZERO, new Vec3(1000, 0, 0), SHAHED, e);
        double hairpin = Route.lead(new Vec3(0, 0, -1000), Vec3.ZERO, new Vec3(50, 0, -1000), SHAHED, e);
        assertEquals(e.radius(SHAHED) + e.onset(SHAHED), right, 1e-9);
        assertEquals(right, hairpin, 1e-9);
    }

    /**
     * A craft turning onto its target arrives along the tangent from its turn circle ({@link Route#lineStart}): heading
     * +x 1000 blocks from a target on +z, radius 400, the straight starts on the circle, and its line touches it. Past
     * a corner up to 90° it arrives on the line from the last point (the fillet ends on it).
     */
    @Test
    void lineStartIsWhereTheTurnOntoTheTargetEnds() {
        double r = 400;
        Vec3 pos = Vec3.ZERO, target = new Vec3(0, 0, 1000);
        Vec3 start = Route.lineStartDirect(pos, new Vec3(1, 0, 0), target, Route.Turning.of(r));
        Vec3 centre = new Vec3(0, 0, r);
        assertEquals(r, Math.hypot(start.x - centre.x, start.z - centre.z), 1e-6, "on the turn circle");
        double lx = target.x - start.x, lz = target.z - start.z, ll = Math.hypot(lx, lz);
        double reach = Math.abs((centre.x - start.x) * lz - (centre.z - start.z) * lx) / ll;
        assertEquals(r, reach, 1e-6, "tangent to it");
        assertTrue(start.x > 0, "ahead of the craft, where the turn takes it");
        // Already heading at the target: the straight starts here; inside the turn circle: here too.
        assertEquals(0, Route.lineStartDirect(pos, new Vec3(0, 0, 1), target, Route.Turning.of(r)).distanceTo(pos), 1e-6);
        // A 45° corner at (0, 0, 1000) onto a target at (1000, 0, 2000): the straight begins on that line.
        Vec3 corner = new Vec3(0, 0, 1000), far = new Vec3(1000, 0, 2000);
        Vec3 after = new Route(List.of(corner)).lineStart(pos, new Vec3(0, 0, 1), far, Route.Turning.of(r));
        double cx = far.x - corner.x, cz = far.z - corner.z;
        assertEquals(0, ((after.x - corner.x) * cz - (after.z - corner.z) * cx) / Math.hypot(cx, cz), 1e-6, "on the line from the corner");
    }
}
