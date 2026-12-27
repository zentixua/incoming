package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Shahed routed through its own aim point (a salvo, {@link ParkedFlightTest}) passes the point and
 * starts its final leg with the aim almost below. Turning from path angle γ to vertical takes R·(1 − sin γ) of
 * horizontal travel (R = v²/a at the dive load): with less horizontal range than that left, the dive would pass over the
 * aim and come down beside it, so the flight flies on and comes back ({@link Autopilot#next}). Every flight hits.
 */
class DiveOverOwnAimTest {
    @Tag("manual")
    @Test
    void viaItsOwnAimHits() {
        WeaponSpec.Airframe air = WeaponSpec.DRONE.airframe();
        List<String> misses = new ArrayList<>();
        int n = 0;
        for (long s = 0; s < 80; s += 2) {
            n++;
            List<Vec3> path = ParkedFlightTest.fly(false, s, ParkedFlightTest.Copy.NONE);
            Vec3 aim = ParkedFlightTest.aim(s), end = path.getLast();
            double miss = end.distanceTo(aim);
            if (miss > air.cruiseSpeed() * 2 + air.reachPad()) {
                misses.add(String.format(Locale.ROOT, "seed %d: ended %.1f blocks from the aim (%.1f aside, %.1f above)", s, miss,
                        Math.hypot(end.x - aim.x, end.z - aim.z), end.y - aim.y));
            }
        }
        assertTrue(misses.isEmpty(), misses.size() + " of " + n + " flights missed:\n" + String.join("\n", misses));
    }

    /**
     * Within the reattack range only a point ahead that the dive overshoots is flown past. A point behind (an overshot
     * dive's second pass: scenario {@code drone_rail.player.teleport_near}, the Shahed turns back onto the player) is
     * turned toward, and a point the dive reaches is dived on.
     */
    @Test
    void onlyAnOvershotPointAheadIsFlownPast() {
        WeaponSpec.Airframe air = WeaponSpec.DRONE.airframe();
        WeaponSpec.Attack a = air.attack();
        double r = a.reattackMin(), lead = a.diveLead(), reach = air.reachPad(), v = air.cruiseSpeed();
        WeaponSpec.Envelope e = Autopilot.Turn.cruise(air.handling()).envelope();
        FlightController f = new FlightController(0, 0); // level, nose along +z
        Vec3 pos = new Vec3(0, 55, 0);
        Vec3 overhead = new Vec3(0, 10, 0.1 * r), behind = new Vec3(0, 10, -0.5 * r), far = new Vec3(0, 50, lead + 0.9 * r);
        assertTrue(Autopilot.next(false, pos, f, v, overhead, Bearing.of(pos, overhead), a, reach, e, false),
                "a point ahead and almost below is overshot by the dive: fly past");
        assertFalse(Autopilot.next(false, pos, f, v, behind, Bearing.of(pos, behind), a, reach, e, false),
                "a point behind is turned toward");
        assertFalse(Autopilot.next(false, pos, f, v, far, Bearing.of(pos, far), a, reach, e, false),
                "a point the level dive reaches, one response on, is dived on");
        assertFalse(Autopilot.next(false, pos, f, v, overhead, Bearing.of(pos, overhead), a, reach, e, true),
                "a committed dive keeps its point");
    }
}
