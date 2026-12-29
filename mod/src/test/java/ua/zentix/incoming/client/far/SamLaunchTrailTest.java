package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.Wind;
import ua.zentix.scene.light.Sight;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A SAM's boost trail beside its launcher, seen from about 100 m (the Grad-and-SAM film's fixed camera): 8–12 s after the launch it is a
 * tube 20–50 m wide that the wind carries toward the eye, its first pieces running nearly along the view. From the server's packets
 * through {@link FarFlightView#collectTrails} to the layer's tubes: the trail's axis is one smooth line through its launch-cloud
 * points too, and each piece runs into the next at one place, width and depth.
 */
class SamLaunchTrailTest {
    /** The eye and the launcher's nozzle 100 m ahead of it, 9 m lower; the missile climbs away at 10°, turning left of the view. */
    private static final Vec3 EYE = new Vec3(-1297.5, 106, 7.5), SITE = EYE.add(98, -9, 18), AIM = new Vec3(-1100, 100, 10);
    private static final Vec3 COURSE = new Vec3(184, 34, -127).normalize();
    private static final int LAUNCH = 100;

    @Tag("manual")
    @Test
    void launchCloudPointsLieOnTheTrailsAxis() throws Exception {
        scene(true, 8, (points, tubes, view) -> {
            double worst = axisStep(points);
            System.out.printf(Locale.ROOT, "SAM launch trail at 8 s: worst axis step %.2f sigma%n", worst);
            // the trail's own wander between neighbouring points stays under ~1.5 sigma; an unbent launch-cloud point among bent ones
            // steps the axis by a whole bend, ~8 sigma
            assertTrue(worst < 2.5, "the trail's axis through its launch-cloud points steps " + worst + " sigma");
        });
    }

    @Test
    void aPieceRunsIntoTheNextWithoutAStepOrAGap() throws Exception {
        for (boolean clouds : new boolean[]{true, false}) {
            for (double seconds : new double[]{4, 6, 8, 10, 12}) {
                scene(clouds, seconds, (points, tubes, view) -> {
                    double[] m = joints(tubes);
                    System.out.printf(Locale.ROOT, "SAM launch trail at %.0f s (launch cloud %s): %d pieces, worst step %.4f, %.0f gaps%n", seconds, clouds, tubes.pieces.size(), m[0], m[1]);
                    assertTrue(tubes.pieces.size() > 3, "the trail draws at " + seconds + " s");
                    assertTrue(m[1] <= 0, "the trail breaks at " + seconds + " s: " + m[1] + " gaps");
                });
            }
        }
    }

    interface Check {
        void accept(TrailPoints points, TubeLaw tubes, FarView view) throws Exception;
    }

    /**
     * The SAM's boost trail laid from its packets, its first points in the launch cloud (the ground's share of the jet falling over
     * the first 10 m of the climb, two later points flagged as the share flickers over uneven ground beneath), drawn seconds after
     * the launch by the far view into a layer's quads.
     */
    static void scene(boolean clouds, double seconds, Check check) throws Exception {
        UUID id = UUID.randomUUID();
        Air before = FarFlightView.air;
        Air air = new Air(new Wind(-1.98, 12), Stability.C, 0.5);
        try {
            Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
            receive.setAccessible(true);
            int end = LAUNCH + 40;
            float yaw = (float) Math.toDegrees(Math.atan2(-COURSE.x, COURSE.z)), pitch = (float) -Math.toDegrees(Math.asin(COURSE.y));
            for (int tick = LAUNCH; tick <= end; tick += S2C.FarFlights.FAR_PERIOD) {
                double t = tick - LAUNCH, path = 20 + t + 0.25 * t * t, speed = 1 + 0.5 * t;
                receive.invoke(null, new S2C.FarFlight(id, S2C.FarFlight.INTERCEPTOR, false, false, false, SITE.add(COURSE.scale(path)),
                        COURSE.scale(speed), yaw, pitch, 0, FlightPhase.BOOST.ordinal(), (int) t, SITE.add(COURSE.scale(3000)), Float.NaN,
                        tick == end), (long) tick);
            }
            FlightTrack track = FlightTracks.interceptor(id);
            assertNotNull(track);
            FarFlightView.air = air;
            TrailPoints points = new TrailPoints();
            FarFlightView.sample(new FarFlightView.Far(track, 1), end, points);
            int n = 0;
            for (long s = points.first(); s < points.end(); s++) {
                int i = TrailPoints.index(s);
                if (points.style[i] == null) continue;
                double share = Math.max(0, 0.3 - 0.03 * points.path[i]);
                boolean in = clouds && (share > 0 || n == 11 || n == 13);
                points.ground[i] = in ? (float) Math.max(share, 0.005) : 0;
                points.column[i] = in ? 0.03f : 0;
                n++;
            }
            Vector3f f = AIM.subtract(EYE).toVector3f().normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
            Vector3f up = f.cross(left, new Vector3f()).normalize();
            FarView view = new FarView(EYE, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 1080, Math.toRadians(55), 1, 1,
                    new Vector3f(1, 1, 1), 8000, 192, 192, 0, Sight.Air.at(0, 20000));
            TubeLaw tubes = new TubeLaw();
            SmokeTubes.begin();
            // every piece, on the frame or not: the check is of the trail
            FarFlightView.collectTrails(SmokeTubesTest.wide(view), tubes, LAUNCH + 20 * seconds, points, air);
            check.accept(points, tubes, view);
        } finally {
            FlightTracks.reset();
            FarFlightView.reset();
            FarFlightView.air = before;
        }
    }

    /** Largest second difference of the drawn axis between neighbouring trail points, in the middle point's sigma. */
    private static double axisStep(TrailPoints points) throws Exception {
        Field field = FarFlightView.class.getDeclaredField("NODES");
        field.setAccessible(true);
        SmokeTubes.Node[] ends = (SmokeTubes.Node[]) field.get(null);
        double worst = 0;
        SmokeTubes.Node p2 = null, p1 = null;
        for (long s = points.first(); s < points.end(); s++) {
            SmokeTubes.Node e = ends[TrailPoints.index(s)];
            if (e == null) continue;
            if (p2 != null) {
                double dx = p2.x - 2 * p1.x + e.x, dy = p2.y - 2 * p1.y + e.y, dz = p2.z - 2 * p1.z + e.z;
                worst = Math.max(worst, Math.sqrt(dx * dx + dy * dy + dz * dz) / p1.sigma);
            }
            p2 = p1;
            p1 = e;
        }
        return worst;
    }

    /**
     * {worst step of place, width and matter where one piece runs into the next, in sigmas and shares; widest gap: pieces that nothing runs on from beyond the
     * trail's own two ends}.
     */
    private static double[] joints(TubeLaw tubes) {
        double step = 0;
        int open = -1;
        for (int k = 0; k < tubes.pieces.size(); k++) {
            double[] end = tubes.pieces.get(k).b();
            double near = Double.MAX_VALUE;
            for (TubeLaw.Piece o : tubes.pieces) {
                double[] a = o.a();
                double off = Math.sqrt((a[0] - end[0]) * (a[0] - end[0]) + (a[1] - end[1]) * (a[1] - end[1]) + (a[2] - end[2]) * (a[2] - end[2])) / end[3];
                near = Math.min(near, off + Math.abs(a[3] / end[3] - 1) + Math.abs(a[4] / end[4] - 1));
            }
            if (near > .01) open++;
            else step = Math.max(step, near);
        }
        return new double[]{step, open};
    }
}
