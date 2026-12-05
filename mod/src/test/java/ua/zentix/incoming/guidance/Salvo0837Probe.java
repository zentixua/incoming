package ua.zentix.incoming.guidance;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/**
 * Probe (analysis branch only): the 05.12 08:37 cruise-missile salvo, 10 rounds launched at 1902 -111 through the
 * operator waypoint 121 1109 to -997 491, each in its salvo lane ({@code WeaponSpec.Lanes#offset},
 * {@code Route#inLane}), from the rail (40°, {@code LaunchProfile} ignition and boost) through climb, cruise, pop-up
 * and dive, over zearth-like ground ({@link FlightManeuverProbe#zearth}). Also resamples each track as the distant
 * view receives it ({@code S2C.FarFlights} every 2 or 4 ticks, straight lines between).
 */
class Salvo0837Probe {
    static final Vec3 LAUNCH = new Vec3(1902, 0, -111), WAYPOINT = new Vec3(121, 0, 1109), TARGET = new Vec3(-997, 0, 491);

    record P(int t, FlightPhase ph, Vec3 pos, double yaw, double pitch, double speed, double turnDeg, double dPitch, double roll) {}

    static List<P> flyRound(AutopilotPropertiesTest.Ground g, double lane) {
        WeaponSpec.Airframe air = WeaponSpec.MISSILE.airframe();
        WeaponSpec.LaunchProfile lp = air.launchProfile();
        Vec3 aim = new Vec3(TARGET.x, g.at(TARGET.x, TARGET.z) + 0.5, TARGET.z);
        Vec3 start = new Vec3(LAUNCH.x, g.at(LAUNCH.x, LAUNCH.z) + 1.5, LAUNCH.z);
        Route route = Route.operator(List.of(WAYPOINT), start);
        if (lane != 0) route = route.inLane(lane, WeaponSpec.MISSILE.lanes().exit(), WeaponSpec.MISSILE.lanes().converge(), aim);
        MissileAutopilot missile = new MissileAutopilot(air);
        AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model(g, start, 0);
        Vec3 first = route.current();
        c.flight.set(FlightController.anglesTo(start, new Vec3(first.x, start.y, first.z))[0], -40);
        c.phase = FlightPhase.BOOST;
        List<P> log = new ArrayList<>();
        double capture = WeaponSpec.MISSILE.capture();
        boolean routeDone = false;
        for (c.tick = 0; c.tick < 4000; c.tick++) {
            Vec3 before = c.flight.forward();
            float pitch0 = c.flight.pitch();
            if (c.tick < lp.ignitionTicks()) {
                log.add(new P(c.tick, FlightPhase.IGNITION, c.pos, c.flight.yaw(), pitch0, 0, 0, 0, 0));
                continue;
            }
            if (c.phase == FlightPhase.BOOST) {
                int age = c.tick - lp.ignitionTicks();
                c.speed = lp.boost(c.flight, c.speed, age);
                if (age >= lp.boostTicks()) {
                    c.setPhase(FlightPhase.CLIMB);
                    c.altitude.reset(c.pos.y);
                }
            } else {
                route.update(c.pos, capture);
                Vec3 wp = route.current();
                Vec3 nav = wp != null ? new Vec3(wp.x, aim.y, wp.z) : aim;
                boolean finalLeg = route.finished();
                if (finalLeg && !routeDone) {
                    routeDone = true;
                    missile.approach(Math.hypot(aim.x - c.pos.x, aim.z - c.pos.z));
                }
                missile.fly(c, aim, nav, finalLeg);
                if (finalLeg && c.pos.distanceTo(aim) <= c.speed + air.reachPad()) {
                    log.add(new P(c.tick, c.phase, c.pos, c.flight.yaw(), c.flight.pitch(), c.speed, 0, 0, 0));
                    break;
                }
            }
            Vec3 dir = c.flight.forward();
            log.add(new P(c.tick, c.phase, c.pos, c.flight.yaw(), c.flight.pitch(), c.speed, FlightManeuverProbe.angle(before, dir),
                    c.flight.pitch() - pitch0, c.phase == FlightPhase.BOOST ? 0 : c.flight.bankAngle(c.speed)));
            Vec3 next = c.pos.add(dir.scale(c.speed));
            if (next.y < g.at(next.x, next.z) && c.phase != FlightPhase.BOOST) break;
            c.pos = next;
        }
        return log;
    }

    /** Signed lateral offset of {@code p} from the nominal path launch → waypoint → target, and the along-path distance. */
    static double[] lateral(Vec3 p) {
        Vec3[] pts = {LAUNCH, WAYPOINT, TARGET};
        double best = Double.MAX_VALUE, side = 0, along = 0, s0 = 0;
        for (int i = 1; i < pts.length; i++) {
            Vec3 a = pts[i - 1], b = pts[i];
            double dx = b.x - a.x, dz = b.z - a.z, len = Math.hypot(dx, dz);
            double u = Mth.clamp(((p.x - a.x) * dx + (p.z - a.z) * dz) / (len * len), 0, 1);
            double qx = a.x + u * dx - p.x, qz = a.z + u * dz - p.z, d = Math.hypot(qx, qz);
            if (d < best) {
                best = d;
                side = Math.signum(dx * (p.z - a.z) - dz * (p.x - a.x));
                along = s0 + u * len;
            }
            s0 += len;
        }
        return new double[]{side * best, along};
    }

    static double g(P k) {
        return k.speed * 20 * Math.toRadians(k.turnDeg * 20) / 9.81;
    }

    @Test
    void probe() throws IOException {
        WeaponSpec.Lanes lanes = WeaponSpec.MISSILE.lanes();
        StringBuilder md = new StringBuilder();
        double legA = LAUNCH.distanceTo(WAYPOINT), legB = WAYPOINT.distanceTo(TARGET);
        md.append(String.format(Locale.ROOT, "route %.0f + %.0f = %.0f blocks (straight launch-target %.0f); lanes ±%.0f, exit %.0f, converge %.0f; capture %.0f%n%n",
                legA, legB, legA + legB, LAUNCH.distanceTo(TARGET), lanes.halfWidth(), lanes.exit(), lanes.converge(), WeaponSpec.MISSILE.capture()));
        md.append("| terrain | round | lane | gap-adjusted launch tick | ignition→impact s | path avg m/s | straight avg m/s | boost+climb s | waypoint turn max g | max °/s | bank max ° | bank max jump °/tick | pitch rev/10 s cruise | max lateral overshoot vs lane |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        StringBuilder far = new StringBuilder();
        StringBuilder cross = new StringBuilder();
        for (int terrain = 0; terrain < 4; terrain++) {
            AutopilotPropertiesTest.Ground ground = FlightManeuverProbe.zearth(terrain * 7919L + 3);
            long salvoSeed = 1000 + terrain;
            SplittableRandom gaps = new SplittableRandom(salvoSeed);
            int launchAt = 12;
            List<double[][]> tracks = new ArrayList<>();
            double[] lanesOf = new double[10];
            for (int round = 0; round < 10; round++) {
                double lane = lanes.offset(salvoSeed, round, 10);
                lanesOf[round] = lane;
                List<P> log = flyRound(ground, lane);
                P last = log.get(log.size() - 1);
                double path = 0;
                for (int i = 1; i < log.size(); i++) path += log.get(i).pos.distanceTo(log.get(i - 1).pos);
                double secs = (last.t - WeaponSpec.MISSILE.airframe().launchProfile().ignitionTicks()) / 20.0;
                int climbEnd = log.stream().filter(k -> k.ph == FlightPhase.CRUISE).mapToInt(P::t).findFirst().orElse(0);
                double maxG = 0, maxRate = 0, maxBank = 0, maxJump = 0;
                int rev = 0, sp = 0, cruiseTicks = 0;
                double prevRoll = 0;
                for (P k : log) {
                    if (k.pos.distanceTo(new Vec3(WAYPOINT.x, k.pos.y, WAYPOINT.z)) < 400 && k.ph == FlightPhase.CRUISE) {
                        maxG = Math.max(maxG, g(k));
                        maxRate = Math.max(maxRate, k.turnDeg * 20);
                        maxBank = Math.max(maxBank, Math.abs(k.roll));
                        maxJump = Math.max(maxJump, Math.abs(k.roll - prevRoll));
                    }
                    prevRoll = k.roll;
                    if (k.ph == FlightPhase.CRUISE) {
                        cruiseTicks++;
                        int s = Math.abs(k.dPitch) > FlightManeuverProbe.DEADBAND ? (int) Math.signum(k.dPitch) : 0;
                        if (s != 0) { if (sp != 0 && s != sp) rev++; sp = s; }
                    }
                }
                // lateral track sampled every 10 path blocks
                double[][] tr = new double[400][];
                double overshoot = 0;
                for (P k : log) {
                    if (k.ph != FlightPhase.CRUISE) continue;
                    double[] la = lateral(k.pos);
                    int bin = (int) (la[1] / 10);
                    if (bin >= 0 && bin < tr.length) tr[bin] = la;
                    double s = la[1], total = legA + legB, f = Math.min(1, s / lanes.exit()) * Math.min(1, (total - s) / lanes.converge());
                    if (s > lanes.exit() && s < total - lanes.converge()) overshoot = Math.max(overshoot, Math.abs(la[0] - lane * f));
                }
                tracks.add(tr);
                md.append(String.format(Locale.ROOT, "| %d | %d | %+.0f | %d | %.1f | %.0f | %.0f | %.1f | %.1f | %.0f | %.0f | %.0f | %.1f | %.0f |%n",
                        terrain, round, lane, launchAt, secs, path / secs * 20 / 20, LAUNCH.distanceTo(TARGET) / secs, climbEnd / 20.0, maxG, maxRate, maxBank, maxJump,
                        cruiseTicks == 0 ? 0 : rev * 200.0 / cruiseTicks, overshoot));
                launchAt += 15 + gaps.nextInt(16);
                if (terrain == 0 && round < 3) farView(far, round, log);
            }
            // crossings: pairs whose lateral order flips between 300 blocks before and 600 after the waypoint
            double sW = legA;
            int pairs = 0, flips = 0, weave = 0;
            for (int a = 0; a < 10; a++) {
                for (int b = a + 1; b < 10; b++) {
                    int prev = 0;
                    for (int bin = (int) ((sW - 600) / 10); bin < (int) ((sW + 900) / 10); bin++) {
                        double[] la = tracks.get(a)[bin], lb = tracks.get(b)[bin];
                        if (la == null || lb == null) continue;
                        int s = (int) Math.signum(la[0] - lb[0]);
                        if (s != 0 && prev != 0 && s != prev) flips++;
                        if (s != 0) prev = s;
                    }
                    pairs++;
                }
                int dir = 0;
                double lastL = Double.NaN;
                for (int bin = (int) ((sW - 600) / 10); bin < (int) ((sW + 900) / 10); bin++) {
                    double[] la = tracks.get(a)[bin];
                    if (la == null) continue;
                    if (!Double.isNaN(lastL)) {
                        double d = la[0] - lastL;
                        int s = Math.abs(d) > 0.5 ? (int) Math.signum(d) : 0;
                        if (s != 0) { if (dir != 0 && s != dir) weave++; dir = s; }
                    }
                    lastL = la[0];
                }
            }
            cross.append(String.format(Locale.ROOT, "terrain %d: %d of %d pairs change lateral order within -600..+900 blocks of the waypoint (%d flips); lateral direction reversals, all 10 rounds: %d%n",
                    terrain, countPairsFlipped(tracks, sW), pairs, flips, weave));
            if (terrain == 0) {
                cross.append("terrain 0 lateral offset (blocks) per round at s = W-400, W-100, W, W+100, W+300, W+600:\n");
                for (int a = 0; a < 10; a++) {
                    StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "  round %d lane %+.0f:", a, lanesOf[a]));
                    for (double ds : new double[]{-400, -100, 0, 100, 300, 600}) {
                        double[] la = tracks.get(a)[(int) ((sW + ds) / 10)];
                        row.append(la == null ? "   -" : String.format(Locale.ROOT, " %+5.0f", la[0]));
                    }
                    cross.append(row).append('\n');
                }
            }
        }
        md.append('\n').append(cross).append('\n').append(far);
        Path out = Path.of(System.getenv().getOrDefault("PROBE_OUT", "/tmp/game-0512/probe/now"), "salvo-0837.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString());
        System.out.println(md);
    }

    static int countPairsFlipped(List<double[][]> tracks, double sW) {
        int n = 0;
        for (int a = 0; a < 10; a++) {
            for (int b = a + 1; b < 10; b++) {
                int prev = 0;
                boolean flipped = false;
                for (int bin = (int) ((sW - 600) / 10); bin < (int) ((sW + 900) / 10); bin++) {
                    double[] la = tracks.get(a)[bin], lb = tracks.get(b)[bin];
                    if (la == null || lb == null) continue;
                    int s = (int) Math.signum(la[0] - lb[0]);
                    if (s != 0 && prev != 0 && s != prev) flipped = true;
                    if (s != 0) prev = s;
                }
                if (flipped) n++;
            }
        }
        return n;
    }

    /**
     * Distant view of the waypoint turn: samples every {@code period} ticks, straight lines and linear angles between
     * ({@code FlightTrack}): corner angle at each sample, deviation of the drawn line from the flown arc, bank change
     * per tick as drawn.
     */
    static void farView(StringBuilder out, int round, List<P> log) {
        for (int period : new int[]{2, 4}) {
            double maxCorner = 0, maxDev = 0, maxRollStep = 0;
            for (int i = period; i + period < log.size(); i += period) {
                P a = log.get(i - period), b = log.get(i), c = log.get(i + period);
                if (b.ph != FlightPhase.CRUISE || b.pos.distanceTo(new Vec3(WAYPOINT.x, b.pos.y, WAYPOINT.z)) > 400) continue;
                Vec3 u = b.pos.subtract(a.pos), v = c.pos.subtract(b.pos);
                maxCorner = Math.max(maxCorner, FlightManeuverProbe.angle(new Vec3(u.x, 0, u.z), new Vec3(v.x, 0, v.z)));
                for (int k = 1; k < period; k++) {
                    Vec3 drawn = a.pos.lerp(b.pos, k / (double) period);
                    maxDev = Math.max(maxDev, drawn.distanceTo(log.get(i - period + k).pos));
                }
                maxRollStep = Math.max(maxRollStep, Math.abs(b.roll - a.roll) / period);
            }
            out.append(String.format(Locale.ROOT, "far view round %d, sample every %d ticks: corner at each sample up to %.1f°, drawn line off the flown arc up to %.2f blocks, bank change up to %.0f°/tick%n",
                    round, period, maxCorner, maxDev, maxRollStep));
        }
    }
}
