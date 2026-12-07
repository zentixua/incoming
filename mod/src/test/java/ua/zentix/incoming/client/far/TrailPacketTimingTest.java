package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Air;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Wind;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ICBM's launch trail as a client of a dedicated server over the internet lays it: the server's path packets (every
 * {@link S2C.FarFlights#PERIOD} ticks) leave on an uneven server clock, cross a line with varying delay in order (TCP) and land
 * in whichever client tick they reach, now and then after a stall of half a second. The ribbon drawn from those points must be
 * the one an even packet stream draws: the same column, the same meander, one ribbon from the pad to burnout.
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
        f.cloudMotor = stage.flow();
        f.share = f.cloudMotor == null ? 0 : ua.zentix.incoming.client.fx.smoke.LaunchCloud.groundShare(f.cloudMotor, nozzle[1] - 59, -1);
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

    /** Ribbon chains (a point with no previous one starts one). */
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
                assertEquals(1, chains(net), "one ribbon from the pad to burnout\n" + report);
                assertTrue(at(n, 0.95) < 1.25 * at(e, 0.95) + 1, "95th percentile turn as an even stream's\n" + report);
                assertTrue(at(n, 0.5) < 1.25 * at(e, 0.5) + 0.5, "median turn as an even stream's\n" + report);
                assertTrue(n.getLast() < 90, "no fold\n" + report);
            }
            assertTrue(e.getLast() < 90, "no fold\n" + report);
        }
        System.out.print(report);
    }
}
