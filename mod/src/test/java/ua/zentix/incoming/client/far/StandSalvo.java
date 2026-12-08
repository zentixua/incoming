package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.LauncherRack;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Air;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Wind;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The scene bench's 100-Shahed salvo (`tools/stand`, scene "100", resource {@code stand/salvo100.txt}: ten launchers 400 m south
 * of the aim disc, a wave of ten every 1.5 s) as the client receives it: each flight's packets every
 * {@link S2C.FarFlights#PERIOD} ticks (ignition on the rail, the booster's climb at the launch profile's acceleration, then a
 * straight 2.5 blocks a tick run to its aim point, the end packet there), laid into one {@link TrailPoints} as the far view lays
 * them. The eye is the bench's "outside" camera (800 95 0 looking at 1000 80 0, 70°, 2560 × 1600); {@link #WINDOW} is the
 * 100/outside window's start (15.5 s after the last impact). Not the server's autopilot: the trail is the booster's, and its
 * climb follows the launch profile.
 */
final class StandSalvo implements AutoCloseable {
    static final Vec3 EYE = new Vec3(800, 95, 0), LOOK = new Vec3(1000, 80, 0);
    /** Ground of the bench's flat world (top of the grass) and the rail's height above it. */
    static final double GROUND = 65, RAIL = 1.5;
    /** The Shahed-136's launch profile: ignition ticks, boost ticks, boost acceleration (blocks/tick²). */
    static final WeaponSpec.LaunchProfile LAUNCH = Objects.requireNonNull(WeaponType.DRONE.spec().airframe().launchProfile());
    static final int IGNITION = LAUNCH.ignitionTicks(), BOOST = LAUNCH.boostTicks();
    static final double ACCEL = LAUNCH.boostAccel(), CRUISE = WeaponType.DRONE.spec().airframe().gameCruise();
    /**
     * Climb through the boost: the rack's rail elevation, held the whole boost (est. of the fixture: the game slews the nose
     * toward {@code boostEndPitch} after {@code railTicks}).
     */
    static final double CLIMB = Math.toRadians(LauncherRack.DRONE.elevation());
    /** First salvo tick. */
    static final int START = 100;

    final TrailPoints points = new TrailPoints();
    final TrailRaid raid;
    final List<FarFlightView.Far> fars = new ArrayList<>();
    private final Air before = FarFlightView.air;
    final Air air = new Air(new Wind(-1.98, 4), Stability.D, 0.5);
    /** Start of the 100/outside window, ticks. */
    final long window;

    StandSalvo() throws Exception {
        raid = new TrailRaid();
        // the raid's own flights stay in FlightTracks' interceptors; this salvo's Fars are its own
        FarFlightView.air = air;
        Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
        receive.setAccessible(true);
        List<double[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(StandSalvo.class.getResourceAsStream("/stand/salvo100.txt")), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.trim().split("\\s+");
                rows.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                        Double.parseDouble(p[4])});
            }
        }
        long lastImpact = 0;
        List<UUID> ids = new ArrayList<>();
        for (int n = 0; n < rows.size(); n++) {
            double[] row = rows.get(n);
            UUID id = new UUID(0x5A1E0L, n);
            ids.add(id);
            long start = START + Math.round(row[0] * 20);
            Vec3 aim = new Vec3(row[3], GROUND, row[4]);
            Vec3 at = new Vec3(row[1], GROUND + RAIL, row[2]);
            Vec3 flat = new Vec3(aim.x - at.x, 0, aim.z - at.z).normalize();
            Vec3 v = Vec3.ZERO;
            for (int t = 0; ; t++) {
                FlightPhase phase;
                int age;
                boolean end = false;
                if (t < IGNITION) {
                    phase = FlightPhase.IGNITION;
                    age = t;
                } else if (t < IGNITION + BOOST) {
                    phase = FlightPhase.BOOST;
                    age = t - IGNITION;
                    double speed = ACCEL * (age + 1);
                    v = new Vec3(flat.x * Math.cos(CLIMB) * speed, Math.sin(CLIMB) * speed, flat.z * Math.cos(CLIMB) * speed);
                    at = at.add(v);
                } else {
                    phase = FlightPhase.CRUISE;
                    age = t - IGNITION - BOOST;
                    Vec3 to = aim.subtract(at);
                    double l = to.length();
                    end = l <= CRUISE;
                    v = end ? to : to.scale(CRUISE / l);
                    at = end ? aim : at.add(v);
                }
                if (t % S2C.FarFlights.PERIOD == 0 || end) {
                    float yaw = (float) Math.toDegrees(Math.atan2(-flat.x, flat.z));
                    float pitch = v.lengthSqr() > 0 ? (float) -Math.toDegrees(Math.asin(v.y / v.length())) : (float) -Math.toDegrees(CLIMB);
                    receive.invoke(null, new S2C.FarFlight(id, WeaponType.DRONE.id(), false, false, true, at, v, yaw, pitch, 0,
                            phase.ordinal(), age, aim, (float) GROUND, end), start + t);
                }
                if (end) {
                    lastImpact = Math.max(lastImpact, start + t);
                    break;
                }
            }
        }
        for (UUID id : ids) fars.add(new FarFlightView.Far(Objects.requireNonNull(FlightTracks.get(id)), fars.size() + 1));
        window = lastImpact + 310;
        raid.look(EYE, LOOK.subtract(EYE).toVector3f(), 70, 2560, 1600);
    }

    /** Lays every flight's points through tick {@code horizon}, as the client tick does. */
    void sample(long horizon) {
        for (FarFlightView.Far far : fars) {
            FarFlightView.sample(far, Math.min(far.track.lastTick(), horizon), points);
            if (far.track.lastTick() < horizon) for (long c : far.chain) points.finish(c);
        }
        points.expire(horizon);
    }

    private static final java.lang.management.ThreadMXBean CPU = java.lang.management.ManagementFactory.getThreadMXBean();

    /**
     * One frame at time t (ticks): the trails collected and the frame's ribbons planned and drawn; the thread's CPU nanoseconds of
     * each, into ns (CPU time: a shared machine's other loads do not count).
     */
    void frame(double t, long[] ns) {
        raid.quads.begin(raid.view.left(), raid.view.up());
        raid.sprites.begin(raid.view, raid.quads, null, raid.view.sun().w());
        long t0 = CPU.getCurrentThreadCpuTime();
        FarFlightView.collectTrails(raid.view, raid.sprites, t, points, air);
        long t1 = CPU.getCurrentThreadCpuTime();
        SmokeRibbons.flush();
        long t2 = CPU.getCurrentThreadCpuTime();
        ns[0] = t1 - t0;
        ns[1] = t2 - t1;
    }

    @Override
    public void close() throws ReflectiveOperationException {
        raid.close();
        FarFlightView.air = before;
    }
}
