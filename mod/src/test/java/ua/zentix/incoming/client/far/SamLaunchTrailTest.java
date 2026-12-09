package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.LaunchCloud;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.util.Air;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Wind;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A SAM's boost trail beside its launcher, seen from about 100 m (the Grad-and-SAM film's fixed camera): 8–12 s after the launch it is a
 * tube 20–50 m wide that the wind carries toward the eye, its first pieces running nearly along the view. From the server's packets
 * through {@link FarFlightView#collectTrails} to the layer's ribbon quads: the trail's axis is one smooth line through its launch-cloud
 * points too, and two pieces meeting at a node draw it at one depth, so no strip ends in a straight cut across the trail (a grey
 * folded sheet with straight edges growing toward the camera).
 */
class SamLaunchTrailTest {
    /** The eye and the launcher's nozzle 100 m ahead of it, 9 m lower; the missile climbs away at 10°, turning left of the view. */
    private static final Vec3 EYE = new Vec3(-1297.5, 106, 7.5), SITE = EYE.add(98, -9, 18), AIM = new Vec3(-1100, 100, 10);
    private static final Vec3 COURSE = new Vec3(184, 34, -127).normalize();
    private static final int LAUNCH = 100;

    @Test
    void launchCloudPointsLieOnTheTrailsAxis() throws Exception {
        scene(true, 8, (points, quads, view) -> {
            double worst = axisStep(points);
            System.out.printf(Locale.ROOT, "SAM launch trail at 8 s: worst axis step %.2f sigma%n", worst);
            // the trail's own wander between neighbouring points stays under ~1.5 sigma; an unbent launch-cloud point among bent ones
            // steps the axis by a whole bend, ~8 sigma
            assertTrue(worst < 2.5, "the trail's axis through its launch-cloud points steps " + worst + " sigma");
        });
    }

    @Test
    void aStripMeetsItsNeighbourAtOneDepthAndNeverEndsInACut() throws Exception {
        for (boolean clouds : new boolean[]{true, false}) {
            for (double seconds : new double[]{4, 6, 8, 10, 12}) {
                scene(clouds, seconds, (points, quads, view) -> {
                    double[] m = nodes(quads, view);
                    System.out.printf(Locale.ROOT, "SAM launch trail at %.0f s (launch cloud %s): %d ribbon quads, worst node mismatch %.2f, worst open end %.2f%n",
                            seconds, clouds, (int) m[2], m[0], m[1]);
                    // the trail beside the launcher runs nearly along the view: mostly end-on discs, few strips or none
                    assertTrue(quads.size() > 0, "the trail draws at " + seconds + " s");
                    assertTrue(m[0] < 0.02, "two pieces draw their node at different depths at " + seconds + " s: " + m[0]);
                    assertTrue(m[1] < 0.05, "a strip ends at depth " + m[1] + " with nothing beyond it at " + seconds + " s");
                });
            }
        }
    }

    @Test
    void aPieceLosesNoMatterToItsNeighboursShare() throws Exception {
        for (double seconds : new double[]{4, 6, 8, 10, 12}) {
            scene(false, seconds, (points, quads, view) -> {
                Field fe = FarFlightView.class.getDeclaredField("END"), fa = FarFlightView.class.getDeclaredField("ANCHOR");
                fe.setAccessible(true);
                fa.setAccessible(true);
                FarSprites.End[] ends = (FarSprites.End[]) fe.get(null);
                int[] anchor = (int[]) fa.get(null);
                FarSprites.RibbonShape q = new FarSprites.RibbonShape();
                float[] joint = new float[3];
                double worst = 0;
                int last = -1;
                for (long k = points.first(); k < points.end(); k++) {
                    int i = TrailPoints.index(k);
                    if (points.style[i] == null || anchor[i] != i) continue;
                    if (last >= 0) {
                        FarSprites.End a = ends[last], b = ends[i];
                        double own = FarSprites.RibbonShape.stripShare(view.far(), a, b);
                        joint[0] = Float.NaN;
                        q.set(view.far(), view.forward().x, view.forward().y, view.forward().z, a, b, joint);
                        // a strip drawn at less than its own share (its nodes take an end-on neighbour's) leaves the rest to its disc
                        double strip = Float.isNaN(q.shareA) ? 0 : 0.5 * (q.shareA + q.shareB);
                        if (strip < own - 0.05 && Math.max(a.alpha(), b.alpha()) > 0.05 && q.capAlpha <= 0)
                            worst = Math.max(worst, own - strip);
                    }
                    last = i;
                }
                System.out.printf(Locale.ROOT, "SAM launch trail at %.0f s: worst share lost without a disc %.2f%n", seconds, worst);
                assertTrue(worst == 0, "a piece loses " + worst + " of its share to its nodes with no disc at " + seconds + " s");
            });
        }
    }

    interface Check {
        void accept(TrailPoints points, FxQuads quads, FarView view) throws Exception;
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
        FxQuads quads = new FxQuads();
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
            LaunchCloud cloud = new LaunchCloud(CloudModel.Air.STANDARD, SITE.y - 1, 1, 0.4f, 0.3f, 0.2f, 0);
            int n = 0;
            for (long s = points.first(); s < points.end(); s++) {
                int i = TrailPoints.index(s);
                if (points.style[i] == null) continue;
                double share = Math.max(0, 0.3 - 0.03 * points.path[i]);
                boolean in = clouds && (share > 0 || n == 11 || n == 13);
                points.cloud[i] = in ? cloud : null;
                points.ground[i] = in ? (float) Math.max(share, 0.005) : 0;
                points.column[i] = in ? 0.03f : 0;
                n++;
            }
            Vector3f f = AIM.subtract(EYE).toVector3f().normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
            Vector3f up = f.cross(left, new Vector3f()).normalize();
            FarView view = new FarView(EYE, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 1080, Math.toRadians(55), 1, 1,
                    new Vector3f(1, 1, 1), 8000, 192, 192, 0, Sight.Air.at(0, 20000));
            quads.begin(view.left(), view.up());
            FarSprites sprites = new FarSprites();
            sprites.begin(view, quads, null, view.sun().w());
            FarFlightView.collectTrails(view, sprites, LAUNCH + 20 * seconds, points, air);
            SmokeRibbons.flush();
            check.accept(points, quads, view);
        } finally {
            free(quads);
            FlightTracks.reset();
            FarFlightView.reset();
            FarFlightView.air = before;
        }
    }

    /** Largest second difference of the drawn axis between neighbouring trail points, in the middle point's sigma. */
    private static double axisStep(TrailPoints points) throws Exception {
        Field field = FarFlightView.class.getDeclaredField("END");
        field.setAccessible(true);
        FarSprites.End[] ends = (FarSprites.End[]) field.get(null);
        double worst = 0;
        FarSprites.End p2 = null, p1 = null;
        for (long s = points.first(); s < points.end(); s++) {
            FarSprites.End e = ends[TrailPoints.index(s)];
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
     * The ribbon quads' ends ({@link FarSprites#ribbon}: two corners at one place along the trail, in whatever order the layer gets
     * them), each corner's centre opacity as the eye gets it (its share times 1 − e^−τ): {worst difference between two quads at one
     * node, corner by corner, worst opacity of a quad's end no quad continues, ribbon quads}.
     */
    private static double[] nodes(FxQuads quads, FarView view) throws Exception {
        Field stage = FxQuads.class.getDeclaredField("stage");
        stage.setAccessible(true);
        long data = stage.getLong(quads);
        // per quad its two ends, each {x, y, z, opacity} of both corners
        List<double[][]> ends = new ArrayList<>();
        for (int q = 0, n = quads.size(); q < n; q++) {
            long start = data + q * 4L * FxQuads.VERTEX;
            if (MemoryUtil.memGetByte(start + 33) != FxQuads.RIBBON) continue;
            double[][] c = new double[4][5];
            for (int k = 0; k < 4; k++) {
                long p = start + k * (long) FxQuads.VERTEX;
                // the corner's real place, as fx.vsh takes it (Position / unfold: an end moved along its rays for its weight)
                double unfold = Math.max(MemoryUtil.memGetShort(p + 26) / 32767.0, 1e-4);
                c[k][0] = MemoryUtil.memGetFloat(p) / unfold;
                c[k][1] = MemoryUtil.memGetFloat(p + 4) / unfold;
                c[k][2] = MemoryUtil.memGetFloat(p + 8) / unfold;
                double share = (MemoryUtil.memGetByte(p + 23) & 255) / 255.0, tau = RibbonNoise.tau(MemoryUtil.memGetByte(p + 35) & 255);
                c[k][3] = share * (1 - Math.exp(-tau));
                // the place along the trail: both corners of an end share it
                c[k][4] = MemoryUtil.memGetFloat(p + 16);
            }
            int mate = 1;
            for (int k = 2; k < 4; k++) if (Math.abs(c[k][4] - c[0][4]) < Math.abs(c[mate][4] - c[0][4])) mate = k;
            int[] rest = new int[2];
            for (int k = 1, r = 0; k < 4; k++) if (k != mate) rest[r++] = k;
            ends.add(new double[][]{c[0], c[mate]});
            ends.add(new double[][]{c[rest[0]], c[rest[1]]});
        }
        double mismatch = 0, open = 0;
        for (int i = 0; i < ends.size(); i++) {
            double[][] e = ends.get(i);
            boolean continued = false;
            for (int j = 0; j < ends.size(); j++) {
                double[][] o = ends.get(j);
                // an end of another quad on the same two corners
                if (j / 2 == i / 2) continue;
                if (same(e[0], o[0]) && same(e[1], o[1])) mismatch = Math.max(mismatch, Math.max(Math.abs(e[0][3] - o[0][3]), Math.abs(e[1][3] - o[1][3])));
                else if (same(e[0], o[1]) && same(e[1], o[0])) mismatch = Math.max(mismatch, Math.max(Math.abs(e[0][3] - o[1][3]), Math.abs(e[1][3] - o[0][3])));
                else continue;
                continued = true;
            }
            // an end off the screen may run on into a piece the layer skips there
            if (!continued && (seen(view, e[0]) || seen(view, e[1]))) open = Math.max(open, Math.max(e[0][3], e[1][3]));
        }
        return new double[]{mismatch, open, ends.size() / 2.0};
    }

    /** Whether the corner c (relative to the eye) is in the 1920×1080 frame of the view. */
    private static boolean seen(FarView view, double[] c) {
        double d = c[0] * view.forward().x + c[1] * view.forward().y + c[2] * view.forward().z;
        if (d <= 0) return false;
        double x = (c[0] * view.left().x + c[1] * view.left().y + c[2] * view.left().z) / (d * view.pixel());
        double y = (c[0] * view.up().x + c[1] * view.up().y + c[2] * view.up().z) / (d * view.pixel());
        return Math.abs(x) <= 960 && Math.abs(y) <= 540;
    }

    private static boolean same(double[] a, double[] b) {
        // the unfold word is a 15-bit share (/32767): a real place comes back within ~2e-5 of its distance
        double d = Math.abs(a[0]) + Math.abs(a[1]) + Math.abs(a[2]);
        return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) < 1e-3 + 1e-4 * d;
    }

    private static void free(FxQuads quads) throws Exception {
        Field stage = FxQuads.class.getDeclaredField("stage");
        stage.setAccessible(true);
        long data = stage.getLong(quads);
        if (data != 0) MemoryUtil.nmemFree(data);
        stage.setLong(quads, 0);
        Field out = FxQuads.class.getDeclaredField("out");
        out.setAccessible(true);
        ((com.mojang.blaze3d.vertex.ByteBufferBuilder) out.get(quads)).close();
    }
}
