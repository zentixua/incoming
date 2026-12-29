package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.Wind;
import ua.zentix.scene.light.Sight;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ICBM's launch trail as a client of a dedicated server over the internet lays it: the server's path packets (every
 * {@link S2C.FarFlights#PERIOD} ticks) leave on an uneven server clock, cross a line with varying delay in order (TCP) and land
 * in whichever client tick they reach, now and then after a stall of half a second. The trail drawn from those points must be
 * the one an even packet stream draws: the same column, the same meander, one trail from the pad to burnout.
 */
class TrailPacketTimingTest {
    private static final UUID ID = UUID.randomUUID();
    private static final WeaponSpec.Ascent ASCENT = WeaponSpec.NUKE.ascent();
    private final Air before = FarFlightView.air;

    @AfterEach
    void restore() {
        FarFlightView.air = before;
        FarFlightView.forgetLaws();
    }

    /** Server path: ICBM boost, place and velocity per server tick (game speed cap as the entity). */
    private record Path(Vec3[] pos, Vec3[] vel) {
        static Path icbm(int ticks) {
            float[] angles = ASCENT.pathAngles();
            Vec3[] pos = new Vec3[ticks + 1], vel = new Vec3[ticks + 1];
            Vec3 at = new Vec3(0, 70, 0);
            double speed = 0;
            for (int t = 0; t <= ticks; t++) {
                if (t > 0) speed = Math.min(WeaponSpec.NUKE.airframe().cruiseSpeed(), ASCENT.step(speed, t));
                double g = Math.toRadians(angles[Math.min(t, angles.length - 1)]);
                Vec3 v = new Vec3(Math.cos(g) * speed, Math.sin(g) * speed, 0);
                at = at.add(v);
                pos[t] = at;
                vel[t] = v;
            }
            return new Path(pos, vel);
        }
    }

    private static S2C.FarFlight packet(Path path, int server) {
        return new S2C.FarFlight(ID, WeaponType.NUKE.id(), false, false, true, path.pos[server], path.vel[server], 0, -90, 0,
                FlightPhase.BOOST.ordinal(), server, new Vec3(30_000, 70, 0));
    }

    /**
     * Client tick each packet lands in. Even: the server tick itself. Internet: the server tick lasts 50 ms ± 15 (a busy server),
     * the line 60–200 ms with a long tail, in order; every ~12 s a stall of 0.5–0.8 s (a full TCP window, a server pause); the
     * client takes a packet at the first tick after it arrived.
     */
    private static long[] arrivals(int packets, boolean internet, long seed) {
        long[] out = new long[packets];
        Random r = new Random(seed);
        double server = 0, line = 0;
        for (int n = 0; n < packets; n++) {
            if (!internet) {
                out[n] = (long) n * S2C.FarFlights.PERIOD;
                continue;
            }
            for (int k = 0; k < S2C.FarFlights.PERIOD; k++) server += 50 + 15 * r.nextGaussian();
            double delay = 60 + 40 * -Math.log(1 - r.nextDouble());
            if (r.nextDouble() < S2C.FarFlights.PERIOD / 240.0) delay += 500 + 300 * r.nextDouble();
            line = Math.max(line, server + delay);
            out[n] = (long) Math.ceil(line / 50);
        }
        return out;
    }

    /** The launch cloud's share of the jet's products while it strikes the pad (ground at the launch height). */
    private static final FarFlightView.Launch LAUNCH = (f, t, stage) -> {
        double[] nozzle = new double[3];
        f.track.at(t, nozzle);
        f.track.offset(t, f.airframe.nozzle(stage), nozzle);
        f.jetMotor = stage.flow();
        f.share = f.jetMotor == null ? 0 : ua.zentix.incoming.client.fx.smoke.LaunchJet.groundShare(f.jetMotor, nozzle[1] - 59, -1);
        f.impinging = f.share > 0;
    };

    /** Trail points as the client lays them, one client tick at a time. */
    private static TrailPoints lay(Path path, int ticks, boolean internet, long seed) {
        int packets = ticks / S2C.FarFlights.PERIOD + 1;
        long[] at = arrivals(packets, internet, seed);
        FlightTrack track = new FlightTrack(ID, WeaponType.NUKE, false);
        FarFlightView.Far f = new FarFlightView.Far(track, 1);
        TrailPoints points = new TrailPoints();
        int next = 0;
        for (long now = 0; now <= at[packets - 1] + 1; now++) {
            for (; next < packets && at[next] == now; next++) track.record(now, packet(path, next * S2C.FarFlights.PERIOD));
            if (track.lastTick() >= 0) FarFlightView.sample(f, Math.min(track.lastTick(), now - 1), points, (x, y, z) -> 0xF000F0, LAUNCH);
        }
        return points;
    }

    /** Trail chains (a point with no previous one starts one). */
    private static int chains(TrailPoints p) {
        int n = 0;
        for (long s = p.first(); s < p.end(); s++) {
            int i = TrailPoints.index(s);
            if (p.style[i] != null && !p.holds(p.prev[i])) n++;
        }
        return n;
    }

    /** Turn of the drawn axis at its drawn nodes ({@link FarFlightView#anchor}), degrees, at frame time t. */
    private static List<Double> turns(TrailPoints p, double t, Air air) {
        List<double[]> nodes = new ArrayList<>();
        int previous = -1;
        for (long s = p.first(); s < p.end(); s++) {
            int i = TrailPoints.index(s);
            Trail style = p.style[i];
            if (style == null) continue;
            double age = Math.max(0, t - p.birth[i]);
            FarFlightView.law(p, s, i, t, age, style, air);
            int o = FarFlightView.LAW * i;
            double[] at = {FarFlightView.LAWS[o], FarFlightView.LAWS[o + 1], FarFlightView.LAWS[o + 2]};
            if (previous < 0 || FarFlightView.anchor(p, previous, i, FarFlightView.LAWS[o + 4]))
                nodes.add(at);
            previous = i;
        }
        List<Double> out = new ArrayList<>();
        for (int k = 2; k < nodes.size(); k++) {
            double[] a = nodes.get(k - 2), b = nodes.get(k - 1), c = nodes.get(k);
            double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], wx = c[0] - b[0], wy = c[1] - b[1], wz = c[2] - b[2];
            double cos = (ux * wx + uy * wy + uz * wz) / Math.sqrt((ux * ux + uy * uy + uz * uz) * (wx * wx + wy * wy + wz * wz));
            double deg = Math.toDegrees(Math.acos(Math.clamp(cos, -1, 1)));
            out.add(deg);
        }
        out.sort(null);
        return out;
    }

    private static double at(List<Double> sorted, double q) {
        return sorted.get(Math.min(sorted.size() - 1, (int) (q * sorted.size())));
    }

    /**
     * The column laid by internet-timed packets turns at its drawn nodes as the evenly laid one does: neighbouring points'
     * bends follow the flight, not how many metres the packets happened to put between them.
     */
    @Test
    void internetTimingDrawsTheSameColumn() {
        int ticks = 61 * 20;
        Path path = Path.icbm(ticks);
        StringBuilder report = new StringBuilder();
        for (double stability : new double[]{Stability.B, Stability.D}) {
            Air air = new Air(new Wind(30, 5), stability, 0.5);
            FarFlightView.air = air;
            TrailPoints even = lay(path, ticks, false, 0);
            List<Double> e = turns(even, ticks + 200, air);
            for (long seed = 1; seed <= 3; seed++) {
                TrailPoints net = lay(path, ticks, true, seed);
                List<Double> n = turns(net, ticks + 200, air);
                report.append(String.format(java.util.Locale.ROOT, "class %.0f seed %d: even median %.1f° p95 %.1f° max %.1f°, internet median %.1f° p95 %.1f° max %.1f°, chains %d%n",
                        stability, seed, at(e, 0.5), at(e, 0.95), e.getLast(), at(n, 0.5), at(n, 0.95), n.getLast(), chains(net)));
                assertEquals(1, chains(net), "one trail from the pad to burnout\n" + report);
                assertTrue(at(n, 0.95) < 1.25 * at(e, 0.95) + 1, "95th percentile turn as an even stream's\n" + report);
                assertTrue(at(n, 0.5) < 1.25 * at(e, 0.5) + 0.5, "median turn as an even stream's\n" + report);
                assertTrue(n.getLast() < 90, "no fold\n" + report);
            }
            assertTrue(e.getLast() < 90, "no fold\n" + report);
        }
        System.out.print(report);
    }

    /** Eye-relative point x, y, z on the screen: across and up over along the view, radians. */
    private static double[] screen(FarView view, double x, double y, double z) {
        org.joml.Vector3f f = view.forward(), l = view.left(), u = view.up();
        double d = x * f.x + y * f.y + z * f.z;
        return new double[]{(x * l.x + y * l.y + z * l.z) / d, (x * u.x + y * u.y + z * u.z) / d};
    }

    /**
     * Seen from the side 3 km off, the column's drawn axis bends smoothly, as a meander and not a zigzag of straight pieces. A tube has no edge to break: where two
     * pieces meet at an angle θ their smoke, spread by a Gaussian, draws a bend of the curvature 2·tan(θ/2)/(√(2π)σ), a radius of 0.53/tan(θ/2) of the trail's width at
     * half its depth. No bend is tighter than two widths (straight pieces from node to node: 1.5).
     */
    @Test
    void theFarColumnHasNoCorners() {
        int ticks = 61 * 20;
        Path path = Path.icbm(ticks);
        StringBuilder report = new StringBuilder();
        for (double stability : new double[]{Stability.B, Stability.D}) {
            Air air = new Air(new Wind(30, 5), stability, 0.5);
            FarFlightView.air = air;
            for (double seconds : new double[]{20, 55}) {
                TrailPoints points = lay(path, (int) (seconds * 20), false, 0);
                Vec3 mid = path.pos[(int) (seconds * 10)];
                Vec3 eye = new Vec3(mid.x, 100, 3000);
                org.joml.Vector3f f = mid.subtract(eye).toVector3f().normalize();
                org.joml.Vector3f left = new org.joml.Vector3f(0, 1, 0).cross(f, new org.joml.Vector3f()).normalize();
                org.joml.Vector3f up = f.cross(left, new org.joml.Vector3f()).normalize();
                FarView view = new FarView(eye, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 1080, Math.toRadians(55), 1, 1,
                        new org.joml.Vector3f(1, 1, 1), 32000, 192, 192, 0, Sight.Air.at(0, 20000));
                TubeLaw out = new TubeLaw();
                SmokeTubes.begin();
                FarFlightView.collectTrails(view, out, seconds * 20, points, air);
                double worst = 0;
                int joints = 0;
                for (int k = 1; k < out.pieces.size(); k++) {
                    double[] a = out.pieces.get(k - 1).a(), b = out.pieces.get(k - 1).b(), c = out.pieces.get(k).a(), e = out.pieces.get(k).b();
                    if (Math.abs(b[0] - c[0]) + Math.abs(b[1] - c[1]) + Math.abs(b[2] - c[2]) > 1e-6) continue;
                    // on the screen: the eye sees a turn along its ray as none
                    double[] s0 = screen(view, a[0], a[1], a[2]), s1 = screen(view, b[0], b[1], b[2]), s2 = screen(view, e[0], e[1], e[2]);
                    double ux = s1[0] - s0[0], uy = s1[1] - s0[1], wx = s2[0] - s1[0], wy = s2[1] - s1[1];
                    double l = Math.sqrt((ux * ux + uy * uy) * (wx * wx + wy * wy));
                    // pieces shorter than a pixel on screen show no corner
                    if (!(l > 1e-12) || Math.min(Math.hypot(ux, uy), Math.hypot(wx, wy)) < view.pixel()) continue;
                    double deg = Math.toDegrees(Math.acos(Math.clamp((ux * wx + uy * wy) / l, -1, 1)));
                    joints++;
                    if (deg > 25) report.append(String.format(java.util.Locale.ROOT, "  turn %.1f° at piece %d, node %.0f %.0f %.0f%n", deg, k, b[0], b[1], b[2]));
                    worst = Math.max(worst, deg);
                }
                report.append(String.format(java.util.Locale.ROOT, "class %.0f at %.0f s: %d pieces, %d joints, worst turn %.1f°%n",
                        stability, seconds, out.pieces.size(), joints, worst));
                assertTrue(joints > 5, "the column is drawn\n" + report);
                assertTrue(.532 / Math.tan(Math.toRadians(worst / 2)) >= 2, "a corner on the drawn axis\n" + report);
            }
        }
        System.out.print(report);
    }

    /**
     * The column's root, where the launch cloud takes the jet's products, is one tube with the trail above it: laid along the path
     * its axis rises without a fold or a step and its width grows no faster than the path climbs (the products the cloud leaves
     * the trail rise by their share of heat), and drawn from the side its lowest pieces join at mitred nodes, no tube end
     * among them but the trail's first (a cold column under a trail that rose 35 m over 7 m of path drew a flat funnel whose
     * pieces ended apart, its edges straight).
     */
    @Test
    void theColumnRootIsOneTube() {
        int ticks = 55 * 20;
        Path path = Path.icbm(ticks);
        StringBuilder report = new StringBuilder();
        for (double stability : new double[]{Stability.B, Stability.D}) {
            Air air = new Air(new Wind(30, 5), stability, 0.5);
            FarFlightView.air = air;
            TrailPoints points = lay(path, ticks, false, 0);
            double y0 = Double.NaN, s0 = Double.NaN, p0 = Double.NaN;
            for (long s = points.first(); s < points.end(); s++) {
                int i = TrailPoints.index(s);
                if (points.style[i] == null || points.path[i] > 400) continue;
                FarFlightView.law(points, s, i, ticks, ticks - points.birth[i], points.style[i], air);
                int o = FarFlightView.LAW * i;
                double y = FarFlightView.LAWS[o + 1], sigma = FarFlightView.LAWS[o + 4], along = points.path[i];
                if (!Double.isNaN(y0)) {
                    double step = along - p0;
                    report.append(String.format(java.util.Locale.ROOT, "class %.0f path %.0f: y %.1f σ %.1f%n", stability, along, y, sigma));
                    assertTrue(y > y0, "no fold\n" + report);
                    assertTrue(y - y0 <= 4 * step + 2 * Math.max(sigma, s0), "no step up\n" + report);
                    assertTrue(Math.abs(sigma - s0) <= 0.5 * step + 0.25 * Math.max(sigma, s0), "no step in width\n" + report);
                }
                y0 = y;
                s0 = sigma;
                p0 = along;
            }
            // drawn from the side, 1.5 km off as the eye at the pad's edge sees it
            Vec3 eye = new Vec3(0, 100, 1500);
            Vec3 at = new Vec3(0, 400, 0);
            org.joml.Vector3f f = at.subtract(eye).toVector3f().normalize();
            org.joml.Vector3f left = new org.joml.Vector3f(0, 1, 0).cross(f, new org.joml.Vector3f()).normalize();
            org.joml.Vector3f up = f.cross(left, new org.joml.Vector3f()).normalize();
            FarView view = new FarView(eye, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 1080, Math.toRadians(55), 1, 1,
                    new org.joml.Vector3f(1, 1, 1), 32000, 192, 192, 0, Sight.Air.at(0, 20000));
            TubeLaw out = new TubeLaw();
            SmokeTubes.begin();
            FarFlightView.collectTrails(view, out, ticks, points, air);
            // one run of pieces from the root up: each begins where the one before ends
            int breaks = 0;
            for (int k = 1; k < out.pieces.size(); k++) {
                double[] a = out.pieces.get(k - 1).b(), b = out.pieces.get(k).a();
                if (Math.min(a[1], b[1]) + eye.y < 400 && Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) > 1e-6) breaks++;
            }
            report.append(String.format(java.util.Locale.ROOT, "class %.0f: %d pieces, %d breaks below 400 m%n", stability, out.pieces.size(), breaks));
            assertEquals(0, breaks, "the root's pieces join\n" + report);
        }
        System.out.print(report);
    }

    private static double sq(double x) {
        return x * x;
    }
}
