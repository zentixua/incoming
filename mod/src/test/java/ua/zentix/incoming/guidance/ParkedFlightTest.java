package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An off-world flight goes on as a copy made from the projectile's save every time it crosses the edge of ticking chunks
 * ({@code VirtualFlights.park}), and back into the world the same way: the copy must fly the same flight. The scene
 * bench's salvo (a Shahed launched 400 blocks out, routed through its aim point, so it passes over the aim and comes
 * back) crosses the target area's edge several times per approach; a copy without the reapproach latch turns back at
 * the turn circle's edge, orbits at 2R and runs out of range off-world. Half the flights here route beside the aim, so
 * they extend and turn back; a copy that loses the latch (control) must diverge.
 */
class ParkedFlightTest {
    private static final int FLIGHTS = 10;

    @Tag("manual")
    @Test
    void aCopyFromTheSaveFliesTheSameFlight() {
        List<String> faults = new ArrayList<>();
        int diverged = 0;
        for (boolean missile : new boolean[] {false, true}) {
            for (int s = 0; s < FLIGHTS; s++) {
                List<Vec3> whole = fly(missile, s, Copy.NONE);
                List<Vec3> parked = fly(missile, s, Copy.SAVE);
                String name = String.format(Locale.ROOT, "%s seed %d", missile ? "missile" : "Shahed", s);
                if (whole.size() < 100) faults.add(name + ": the flight ended after " + whole.size() + " ticks");
                int at = differs(whole, parked);
                if (at >= 0) faults.add(name + ": the copy flew another flight from tick " + at + " (" + whole.get(at) + " against " + parked.get(at) + ")");
                if (differs(whole, fly(missile, s, Copy.LATCH_LOST)) >= 0) diverged++;
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
        // The control: a copy that forgets the approach's decisions flies elsewhere, so the comparison catches it.
        assertTrue(diverged > FLIGHTS / 2, "a copy without the reapproach latch diverged in only " + diverged + " flights");
    }

    enum Copy { NONE, SAVE, LATCH_LOST }

    static Vec3 aim(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double rad = 120 * Math.sqrt(r.nextDouble()), ang = r.nextDouble(Math.PI * 2);
        return new Vec3(rad * Math.cos(ang), 64.5, rad * Math.sin(ang));
    }

    /** The bench's strike: 400 blocks out at a bearing within ±45°, routed through the aim or beside it; positions per tick. */
    static List<Vec3> fly(boolean missileWeapon, long seed, Copy copy) {
        WeaponSpec.Airframe air = (missileWeapon ? WeaponSpec.MISSILE : WeaponSpec.DRONE).airframe();
        AutopilotPropertiesTest.Ground ground = (x, z) -> 64;
        SplittableRandom r = new SplittableRandom(seed * 31 + 7);
        Vec3 aim = aim(seed);
        double bearing = Math.toRadians(r.nextDouble(-45, 45));
        double out = missileWeapon ? 1600 : 400;
        Vec3 start = new Vec3(Math.sin(bearing) * out, 0, Math.cos(bearing) * out);
        DroneAutopilot drone = missileWeapon ? null : new DroneAutopilot(air);
        MissileAutopilot missile = missileWeapon ? new MissileAutopilot(air) : null;
        double y = drone != null ? drone.airborneAltitude(start, aim, 64) : missile.airborneAltitude(aim, 64);
        AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model(ground, new Vec3(start.x, y, start.z), air.cruiseSpeed());
        // Half the flights through the aim itself, as the bench; half through a point beside it, which leaves the aim inside
        // the turn circle: the flight extends and comes back.
        double side = seed % 2 == 0 ? 0 : (r.nextBoolean() ? 1 : -1) * r.nextDouble(30, 150);
        Vec3 via = new Vec3(aim.x + side * Math.cos(bearing), 0, aim.z - side * Math.sin(bearing));
        Route route = Route.operator(List.of(via), start);
        c.flight.set(FlightController.anglesTo(start, new Vec3(aim.x, y, aim.z))[0], 0);
        List<Vec3> path = new ArrayList<>();
        for (c.tick = 0; c.tick < 4000; c.tick++) {
            if (copy != Copy.NONE) {
                CompoundTag f = new CompoundTag();
                c.flight.save(f);
                c.flight.load(f);
                CompoundTag a = new CompoundTag();
                if (drone != null) {
                    drone.save(a);
                    drone = new DroneAutopilot(air);
                    if (copy == Copy.SAVE) drone.load(a);
                    else drone.setCruiseAlt(a.getDouble("cruise_alt"));
                } else {
                    missile.save(a);
                    missile = new MissileAutopilot(air);
                    if (copy == Copy.SAVE) missile.load(a);
                }
            }
            route.update(c.pos, c.speed, air.handling(), aim);
            Vec3 wp = route.current();
            Vec3 nav = wp != null ? new Vec3(wp.x, aim.y, wp.z) : aim;
            boolean finalLeg = route.finished();
            if (drone != null) drone.fly(c, aim, nav, finalLeg);
            else missile.fly(c, aim, nav, finalLeg);
            path.add(c.pos);
            if (finalLeg && c.pos.distanceTo(aim) <= c.speed + air.reachPad()) break;
            if (c.pos.y < 64 || c.phase == FlightPhase.TERMINAL && c.pos.y < aim.y - 1) break;
            c.pos = c.pos.add(c.flight.forward().scale(c.speed));
        }
        return path;
    }

    /** First tick the two flights stand apart, or −1 (paths of other lengths differ at the shorter one's end). */
    private static int differs(List<Vec3> a, List<Vec3> b) {
        int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) if (a.get(i).distanceToSqr(b.get(i)) > 1e-12) return i;
        return a.size() == b.size() ? -1 : n - 1;
    }
}
