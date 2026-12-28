package ua.zentix.incoming.strike;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.CruiseMissileEntity;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.BomberEntity;
import ua.zentix.incoming.entity.LauncherEntity;
import ua.zentix.incoming.entity.LoiterEntity;
import ua.zentix.incoming.entity.flight.ProximityFuse;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.guidance.FlightController;
import ua.zentix.incoming.guidance.DroneAutopilot;
import ua.zentix.incoming.guidance.MissileAutopilot;
import ua.zentix.incoming.guidance.MissileForecast;
import ua.zentix.incoming.guidance.Pilot;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.util.Local;

/**
 * Time from an order to its first impact before anything is launched: the path {@link StrikeService} gives the round and
 * the laws by which the round itself counts its time to impact ({@code etaTicks}), over level ground. Pure code for the
 * map on the client. Whether a launcher finds room is known only to the server; an order it cannot place comes in from
 * afar and its flight list then shows its own time.
 */
public final class FlightTime {
    private FlightTime() {}

    /**
     * Ticks to impact at {@code aim}.
     *
     * @param from where the launcher stands (horizontal)
     * @param yaw heading of the approach without turn points, ° ({@code StrikeService.Loop})
     * @param launcher it starts from a launcher; false: in the air, from afar
     * @param airBurst nuclear warhead that bursts above the aim
     */
    public static int ticks(WeaponType weapon, Vec3 from, Vec3 aim, float yaw, Waypoints via, boolean launcher, boolean airBurst) {
        WeaponSpec spec = weapon.spec();
        return switch (spec.launch()) {
            case GUIDED -> guided(weapon, from, aim, yaw, via, launcher && spec.rack() != null, airBurst);
            case LOITER -> {
                Vec3 start = launcher ? level(from, aim) : (via.isEmpty() ? aim.subtract(Local.horizontal(yaw).scale(spec.standoff())) : via.afar(aim, spec.standoff()));
                Vec3 heading = towards(start, via.isEmpty() ? aim : via.points().getFirst());
                Route route = via.isEmpty() ? Route.direct() : via.route(start);
                double cruise = spec.airframe().cruiseSpeed();
                double path = route.flown(start, heading, aim, Route.Turning.of(spec.airframe().turnRadius(cruise)));
                yield (int) Math.ceil(Math.max(0, path - spec.airframe().orbitRadius(0, 1)) / cruise) + (launcher ? waiting(spec) + spec.airframe().launchProfile().boostTicks() : 0)
                        + LoiterEntity.overTarget();
            }
            case BOMBER -> {
                double cruise = spec.airframe().cruiseSpeed(), line = BomberEntity.releaseLine(spec.airframe().cruiseHeight());
                double length = cruise * spec.route().seconds() * 20 + line;
                double path = via.isEmpty() ? length : via.length(via.afar(aim, length), aim);
                yield (int) Math.ceil(Math.max(0, path - line) / cruise) + BomberEntity.fallTicks();
            }
            case ROCKET -> {
                Vec3 start = level(from, aim);
                yield deploying(spec) + spec.airframe().ballistic().rocket().ignitionTicks()
                        + Ballistics.ticksFor(start, aim, spec.rack().elevation(), spec.airframe().ballistic().rocket().minFlight());
            }
            case ICBM -> throw new IllegalArgumentException("the ICBM's flight is a world setting");
        };
    }

    private static int guided(WeaponType weapon, Vec3 from, Vec3 aim, float yaw, Waypoints via, boolean launcher, boolean airBurst) {
        WeaponSpec spec = weapon.spec();
        WeaponSpec.Airframe air = spec.airframe();
        double cruise = air.cruiseSpeed(), radius = air.turnRadius(cruise);
        double length = StrikeService.pathLength(weapon), entry = StrikeService.entryDistance(weapon, aim, launcher || spec.rack() == null ? from : null);
        Vec3 approach = Local.horizontal(yaw);
        Vec3 start = launcher ? level(from, aim)
                : (via.isEmpty() ? aim.subtract(approach.scale(Math.max(length, entry))) : level(via.afar(aim, spec.finalLeg()), aim)).add(0, air.cruiseHeight(), 0);
        Route route = via.isEmpty() ? Route.plan(start, aim, approach, length, entry, 1, radius) : via.route(start);
        Vec3 heading = towards(start, route.current() == null ? aim : route.current());
        if (launcher) {
            // straight along the rail to the arming distance, as the launch lays it
            Vec3 gate = start.add(heading.scale(ProximityFuse.ARM_DISTANCE));
            route = (via.isEmpty() ? Route.plan(gate, aim, approach, Math.max(0, length - ProximityFuse.ARM_DISTANCE), entry, 1, radius) : via.route(gate)).after(gate, start);
        }
        FlightController flight = new FlightController(FlightController.anglesTo(start, start.add(heading))[0], launcher ? -spec.rack().elevation() : 0);
        FlightPhase phase = launcher ? FlightPhase.READY : FlightPhase.CRUISE;
        int wait = launcher ? waiting(spec) : 0;
        if (air.flownAhead()) {
            // flown ahead by its own autopilot; one released from the air starts as the entity does
            boolean released = spec.rack() == null && CruiseMissileEntity.dropped(air, start, aim);
            if (released) start = start.add(0, CruiseMissileEntity.RELEASE_ABOVE, 0);
            return wait + MissileForecast.of(air, pilot(air, start, aim, launcher), flight, start, launcher ? 0 : released ? CruiseMissileEntity.RELEASE_SPEED * cruise : cruise,
                    released ? FlightPhase.CLIMB : phase, 0, route, aim, airBurst).ticks();
        }
        double path = route.flown(start, flight.forward(), aim, Route.Turning.of(air, cruise, false, phase, flight.pitch(), start.y - aim.y));
        return wait + (launcher ? air.launchProfile().boostTicks() : 0) + (int) Math.ceil(path / cruise);
    }

    private static Pilot pilot(WeaponSpec.Airframe air, Vec3 start, Vec3 aim, boolean launcher) {
        if (air.impactAngle() > 0) return new MissileAutopilot(air);
        DroneAutopilot drone = new DroneAutopilot(air);
        if (launcher) drone.fromLauncher(start, aim);
        else drone.airborneAltitude(start, aim, aim.y);
        return drone;
    }

    /** From the order to the round leaving a launcher that has yet to be set up. */
    private static int waiting(WeaponSpec spec) {
        return deploying(spec) + spec.airframe().launchProfile().ignitionTicks();
    }

    private static int deploying(WeaponSpec spec) {
        return Math.max(LauncherEntity.DEPLOY_TICKS + 5, spec.rack().minReady());
    }

    private static Vec3 level(Vec3 p, Vec3 aim) {
        return new Vec3(p.x, aim.y, p.z);
    }

    private static Vec3 towards(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }
}
