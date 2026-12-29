package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.Wind;
import ua.zentix.scene.light.Sight;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Long-range SAM package → track points → tubes → alpha pixels with maps from jar. */
class SamTrailScreenTest {
    @Test
    void distantSustainerLeavesAPixelTrailAt15Through60Seconds() throws Exception {
        UUID id = UUID.randomUUID();
        Air before = FarFlightView.air;
        Air air = new Air(new Wind(-0.733, 10.6), Stability.C, 0.5);
        try {
            // In the game, this part is already behind the client entity. It is important to route the packet, not just TrailModel.look.
            Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
            receive.setAccessible(true);
            for (int tick = 32; tick <= 120; tick += S2C.FarFlights.FAR_PERIOD) {
                Vec3 p = new Vec3(0, 150, -14 * tick);
                receive.invoke(null, new S2C.FarFlight(id, S2C.FarFlight.INTERCEPTOR, false, false, false, p,
                        new Vec3(0, 0, -14), 180, 0, 0, FlightPhase.CRUISE.ordinal(), tick - 30,
                        new Vec3(0, 150, -10000), Float.NaN, tick == 120), (long) tick);
            }
            FlightTrack track = FlightTracks.interceptor(id);
            assertNotNull(track);
            assertNull(track.weapon);
            FarFlightView.air = air;
            TrailPoints points = new TrailPoints();
            FarFlightView.sample(new FarFlightView.Far(track, 1), 120, points);
            assertTrue(points.end() - points.first() >= 40, "the marching section beyond the entity boundary is recorded");
            FarView view = view();
            for (double seconds : new double[]{15, 30, 60}) {
                TubeLaw tubes = laid(view, 120 + 20 * seconds, points, air);
                if (seconds == 30) secondaryCannotReplaceTrailCache(points, air);
                double peak = 0;
                int visible = 0;
                for (double a : raster(tubes, view)) { peak = Math.max(peak, a); if (a >= 0.02) visible++; }
                System.out.printf("SAM pixels %.0f s: peak alpha %.3f, visible pixels %d, pieces %d%n", seconds, peak, visible, tubes.pieces.size());
                assertTrue(peak > 0.04 && visible >= 30, "the marching trail is visible in many pixels on " + seconds + " s");
            }
        } finally {
            FlightTracks.reset();
            FarFlightView.reset();
            FarFlightView.air = before;
        }
    }

    private static TubeLaw laid(FarView view, double t, TrailPoints points, Air air) {
        TubeLaw out = new TubeLaw();
        SmokeTubes.begin();
        FarFlightView.collectTrails(view, out, t, points, air);
        return out;
    }

    private static void secondaryCannotReplaceTrailCache(TrailPoints points, Air air) throws Exception {
        var nodes = FarFlightView.class.getDeclaredField("NODES");
        var drawn = FarFlightView.class.getDeclaredField("DRAWN");
        nodes.setAccessible(true); drawn.setAccessible(true);
        double[] expected = places((SmokeTubes.Node[]) nodes.get(null));
        int[] expectedDrawn = ((int[]) drawn.get(null)).clone();
        var trail = new FarFlightView.ViewState();
        trail.swap();
        try {
            laid(view(new Vec3(150, 50, -150)), 720, points, air);
        } finally {
            trail.swap();
        }
        assertArrayEquals(expected, places((SmokeTubes.Node[]) nodes.get(null)), "primary camera-relative trail endpoints");
        assertArrayEquals(expectedDrawn, (int[]) drawn.get(null), "primary trail frame stamps");
    }

    /** Every trail end of the frame cache as numbers (an empty slot as NaN). */
    private static double[] places(SmokeTubes.Node[] nodes) {
        return java.util.Arrays.stream(nodes).flatMapToDouble(n -> n == null ? java.util.stream.DoubleStream.of(Double.NaN)
                : java.util.stream.DoubleStream.of(n.x, n.y, n.z, n.sigma, n.extinction, n.age)).toArray();
    }

    private static FarView view() {
        return view(new Vec3(-150, 100, 150));
    }

    private static FarView view(Vec3 eye) {
        Vec3 aim = new Vec3(300, 170, -700);
        Vector3f f = aim.subtract(eye).toVector3f().normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
        Vector3f up = f.cross(left, new Vector3f()).normalize();
        return new FarView(eye, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / H,
                Math.toRadians(55), 1, 1, new Vector3f(1, 1, 1), 8000, 192, 192, 0, Sight.Air.at(0, 20000));
    }

    private static final int W = 640, H = 360;

    /** Opacity of each pixel: the smoke of the pieces whose squares cover it. */
    private static double[] raster(TubeLaw tubes, FarView view) {
        double[] alpha = new double[W * H];
        for (int i = 0; i < alpha.length; i++) {
            double x = (W / 2.0 - i % W - .5) * view.pixel(), y = (H / 2.0 - i / W - .5) * view.pixel();
            Vec3 way = new Vec3(view.forward()).add(new Vec3(view.left()).scale(x)).add(new Vec3(view.up()).scale(y)).normalize();
            alpha[i] = -Math.expm1(-tubes.drawn(way));
        }
        return alpha;
    }
}
