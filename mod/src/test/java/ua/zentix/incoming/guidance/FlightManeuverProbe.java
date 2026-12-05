package ua.zentix.incoming.guidance;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Probe (analysis branch only, not a regression test): per-tick manoeuvre of the real autopilots over a zearth-like
 * heightfield (rolling hills, forest canopy, town blocks), flown with the same step as {@code StrikeProjectile.advance}
 * ({@link AutopilotPropertiesTest.Model}). Writes per-tick CSV and a summary to {@code $PROBE_OUT} (default
 * /tmp/game-0512/probe/now). Units: block = m, 20 ticks/s; lateral g = v·ω/9.81 from the change of the velocity
 * direction between ticks.
 */
class FlightManeuverProbe {
    static final Path OUT = Path.of(System.getenv().getOrDefault("PROBE_OUT", "/tmp/game-0512/probe/now"));
    static final int SEEDS = 24;
    /** Rate below this, °/tick, does not count as a reversal (noise). */
    static final double DEADBAND = 0.25;

    enum Terrain { FLAT, ZEARTH }

    enum Path_ { DIRECT, BYPASS }

    /** Zearth-like ground: hills up to ~±55, forest canopy 5-9 above ground, towns of 4-28-high blocks. */
    static AutopilotPropertiesTest.Ground zearth(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double p1 = r.nextDouble(7), p2 = r.nextDouble(7), p3 = r.nextDouble(7), p4 = r.nextDouble(7), p5 = r.nextDouble(7);
        return (x, z) -> {
            int ix = Mth.floor(x), iz = Mth.floor(z);
            double g = 64 + 35 * Math.sin(ix / 700.0 + p1) * Math.sin(iz / 650.0 + p2)
                    + 14 * Math.sin(ix / 210.0 + p3) * Math.cos(iz / 190.0 + p4) + 4 * Math.sin(ix / 55.0 + p5) * Math.sin(iz / 61.0);
            g = Math.floor(g);
            double zone = Math.sin(ix / 400.0 + p2) * Math.cos(iz / 380.0 + p3);
            if (zone > 0.45) {
                // town: 16-block lots, 10x10 buildings on the lot's ground
                int lx = Math.floorDiv(ix, 16), lz = Math.floorDiv(iz, 16);
                int ox = Math.floorMod(ix, 16), oz = Math.floorMod(iz, 16);
                long h = hash(lx, lz, seed);
                if (ox >= 3 && ox < 13 && oz >= 3 && oz < 13 && (h & 3) != 0) {
                    int height = 4 + (int) ((h >>> 8) % 17) + ((h >>> 20) % 10 == 0 ? 10 : 0);
                    return g + height;
                }
            } else if (zone < -0.1) {
                // forest: a tree in about half of the 5x5 cells, 3x3 crown
                int cx = Math.floorDiv(ix, 5), cz = Math.floorDiv(iz, 5);
                int ox = Math.floorMod(ix, 5), oz = Math.floorMod(iz, 5);
                long h = hash(cx, cz, seed + 1);
                if ((h & 1) == 0 && ox >= 1 && ox <= 3 && oz >= 1 && oz <= 3) return g + 5 + (h >>> 4) % 5;
            }
            return g;
        };
    }

    static long hash(long a, long b, long seed) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ seed * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h & Long.MAX_VALUE;
    }

    /** One tick of logged state. */
    record Tick(int t, FlightPhase phase, double x, double y, double z, double yaw, double pitch, double speed,
                double turnDeg, double dYaw, double dPitch, double roll, double ground, double filter) {}

    /** Stats over a set of ticks. */
    static final class Stats {
        int ticks, yawRev, pitchRev, rollRev;
        double maxTurn, maxG, sumG, maxDPitch, maxDYaw, maxDRoll, maxPitchAccel, sumAbsDPitch;
        final List<Double> gs = new ArrayList<>();

        void add(List<Tick> log) {
            int sy = 0, sp = 0, sr = 0;
            double prevDP = Double.NaN, prevRoll = Double.NaN;
            for (Tick k : log) {
                ticks++;
                double g = k.speed * 20 * Math.toRadians(k.turnDeg * 20) / 9.81;
                gs.add(g);
                sumG += g;
                maxG = Math.max(maxG, g);
                maxTurn = Math.max(maxTurn, k.turnDeg * 20);
                maxDPitch = Math.max(maxDPitch, Math.abs(k.dPitch) * 20);
                maxDYaw = Math.max(maxDYaw, Math.abs(k.dYaw) * 20);
                sumAbsDPitch += Math.abs(k.dPitch);
                if (!Double.isNaN(prevDP)) maxPitchAccel = Math.max(maxPitchAccel, Math.abs(k.dPitch - prevDP) * 400);
                prevDP = k.dPitch;
                if (!Double.isNaN(prevRoll)) maxDRoll = Math.max(maxDRoll, Math.abs(k.roll - prevRoll) * 20);
                prevRoll = k.roll;
                int s = Math.abs(k.dYaw) > DEADBAND ? (int) Math.signum(k.dYaw) : 0;
                if (s != 0) { if (sy != 0 && s != sy) yawRev++; sy = s; }
                s = Math.abs(k.dPitch) > DEADBAND ? (int) Math.signum(k.dPitch) : 0;
                if (s != 0) { if (sp != 0 && s != sp) pitchRev++; sp = s; }
                s = Math.abs(k.roll) > 10 ? (int) Math.signum(k.roll) : 0;
                if (s != 0) { if (sr != 0 && s != sr) rollRev++; sr = s; }
            }
        }

        double p(double q) {
            if (gs.isEmpty()) return 0;
            List<Double> s = new ArrayList<>(gs);
            s.sort(null);
            return s.get(Math.min(s.size() - 1, (int) (q * s.size())));
        }

        double per10s(int n) {
            return ticks == 0 ? 0 : n * 200.0 / ticks;
        }

        String row(String name) {
            return String.format(Locale.ROOT, "| %s | %d | %.0f | %.1f | %.1f | %.1f | %.0f | %.0f | %.0f | %.1f | %.1f | %.1f |",
                    name, ticks, maxTurn, p(0.5), p(0.95), maxG, maxDPitch, maxPitchAccel, maxDRoll,
                    per10s(pitchRev), per10s(yawRev), per10s(rollRev));
        }
    }

    static final String HEADER = "| run | ticks | max turn °/s | median g | p95 g | max g | max pitch rate °/s | max pitch accel °/s² | max roll rate °/s | pitch reversals /10 s | yaw reversals /10 s | bank flips /10 s |\n"
            + "|---|---|---|---|---|---|---|---|---|---|---|---|";

    /** Flies Shahed or missile with the real autopilot; returns the per-tick log. */
    static List<Tick> fly(boolean missileWeapon, AutopilotPropertiesTest.Ground ground, Path_ path, long seed, double distance) {
        WeaponSpec spec = missileWeapon ? WeaponSpec.MISSILE : WeaponSpec.DRONE;
        WeaponSpec.Airframe air = spec.airframe();
        SplittableRandom r = new SplittableRandom(seed);
        double bearing = r.nextDouble(Math.PI * 2);
        Vec3 aim = new Vec3(0, 0, 0);
        aim = new Vec3(aim.x, ground.at(aim.x, aim.z) + 0.5, aim.z);
        Vec3 start = new Vec3(Math.sin(bearing) * distance, 0, Math.cos(bearing) * distance);
        double surface = ground.at(start.x, start.z);
        DroneAutopilot drone = missileWeapon ? null : new DroneAutopilot(air);
        MissileAutopilot missile = missileWeapon ? new MissileAutopilot(air) : null;
        double y = drone != null ? drone.airborneAltitude(start, aim, surface) : missile.airborneAltitude(aim, surface);
        start = new Vec3(start.x, y, start.z);
        AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model(ground, start, air.cruiseSpeed());
        c.altitude.reset(y);
        if (missile != null) missile.approach(distance);
        Route route = null;
        if (path == Path_.BYPASS) {
            Vec3 direct = aim.subtract(start);
            double turn = (r.nextBoolean() ? 1 : -1) * r.nextDouble(Math.PI / 3, Math.PI * 2 / 3);
            Vec3 approach = new Vec3(direct.x * Math.cos(turn) - direct.z * Math.sin(turn), 0, direct.x * Math.sin(turn) + direct.z * Math.cos(turn));
            route = Route.plan(start, aim, approach, distance * 1.4, spec.finalLeg(), r.nextBoolean() ? 1 : -1);
        }
        Vec3 first = route != null && route.current() != null ? route.current() : aim;
        c.flight.set(FlightController.anglesTo(start, new Vec3(first.x, start.y, first.z))[0], 0);
        double capture = missileWeapon ? 120 : 40;
        List<Tick> log = new ArrayList<>();
        for (c.tick = 0; c.tick < 6000; c.tick++) {
            Vec3 nav = aim;
            if (route != null) {
                route.update(c.pos, capture);
                Vec3 wp = route.current();
                if (wp != null) nav = new Vec3(wp.x, aim.y, wp.z);
            }
            boolean finalLeg = route == null || route.finished();
            Vec3 before = c.flight.forward();
            float yaw0 = c.flight.yaw(), pitch0 = c.flight.pitch();
            if (drone != null) drone.fly(c, aim, nav, finalLeg);
            else missile.fly(c, aim, nav, finalLeg);
            Vec3 dir = c.flight.forward();
            double turn = angle(before, dir);
            log.add(new Tick(c.tick, c.phase, c.pos.x, c.pos.y, c.pos.z, c.flight.yaw(), c.flight.pitch(), c.speed, turn,
                    Mth.wrapDegrees(c.flight.yaw() - yaw0), c.flight.pitch() - pitch0, c.flight.bankAngle(c.speed),
                    ground.at(c.pos.x, c.pos.z), c.altitude.filter()));
            if (finalLeg && c.pos.distanceTo(aim) <= c.speed + air.reachPad()) break;
            boolean crashed = false;
            for (double d = 0; d <= c.speed; d += 0.5) {
                Vec3 p = c.pos.add(dir.scale(d));
                if (p.y < ground.at(p.x, p.z)) { crashed = true; break; }
            }
            if (crashed) break;
            c.pos = c.pos.add(dir.scale(c.speed));
        }
        return log;
    }

    /** Lancet: orbit capture and circling at radius 40, then the dive. */
    static List<Tick> lancet(long seed) {
        WeaponSpec.Airframe air = WeaponSpec.LOITER.airframe();
        WeaponSpec.Agility dive = air.handling().dive();
        SplittableRandom r = new SplittableRandom(seed);
        Vec3 center = new Vec3(0, 64, 0);
        double h = air.cruiseHeight();
        Vec3 pos = new Vec3(r.nextDouble(-200, 200), 64 + h, -300);
        FlightController f = new FlightController((float) r.nextDouble(-180, 180), 0);
        Orbit orbit = new Orbit(air.handling().loiter().radius(), r.nextBoolean() ? 1 : -1);
        double speed = air.cruiseSpeed();
        List<Tick> log = new ArrayList<>();
        int diveAt = 400 + r.nextInt(200);
        for (int t = 0; t < 2000; t++) {
            Vec3 before = f.forward();
            float yaw0 = f.yaw(), pitch0 = f.pitch();
            FlightPhase ph;
            if (t < diveAt) {
                orbit.steer(f, pos, center, Vec3.ZERO, speed);
                f.holdPitch(0, 0.1, air.handling().cruise().pitchRate(), air.handling().cruise().pitchAccel());
                ph = FlightPhase.CRUISE;
            } else {
                Dive.steer(f, pos, speed, center, Vec3.ZERO, dive);
                speed = Math.min(air.diveSpeed(), speed + 0.1);
                ph = FlightPhase.TERMINAL;
            }
            Vec3 dir = f.forward();
            double turn = angle(before, dir);
            log.add(new Tick(t, ph, pos.x, pos.y, pos.z, f.yaw(), f.pitch(), speed, turn, Mth.wrapDegrees(f.yaw() - yaw0),
                    f.pitch() - pitch0, f.bankAngle(speed), 64, 0));
            pos = pos.add(dir.scale(speed));
            if (pos.y <= 64.5) break;
        }
        return log;
    }

    /** Grad: rail exit by the fire solution, ballistic flight 4-18 km game range (curvature from gravity only). */
    static List<Tick> grad(long seed) {
        WeaponSpec.Airframe air = WeaponSpec.ROCKET.airframe();
        SplittableRandom r = new SplittableRandom(seed);
        Vec3 from = new Vec3(0, 64, 0), to = new Vec3(r.nextDouble(1500, 4000), 64, 0);
        Ballistics.Drag drag = air.drag();
        float el = Ballistics.elevationFor(from, to, 30, 40);
        Vec3 v0 = Ballistics.aim(from, to, el, drag, Ballistics.Wind.CALM);
        Ballistics.Path p = Ballistics.fly(from, v0, drag, Ballistics.Wind.CALM, 60, 4000);
        List<Tick> log = new ArrayList<>();
        for (int t = 1; t + 1 < p.ticks(); t++) {
            Vec3 a = p.at(t).subtract(p.at(t - 1)), b = p.at(t + 1).subtract(p.at(t));
            double turn = angle(a, b);
            double pa = -Math.toDegrees(Math.atan2(a.y, a.horizontalDistance())), pb = -Math.toDegrees(Math.atan2(b.y, b.horizontalDistance()));
            Vec3 q = p.at(t);
            log.add(new Tick(t, FlightPhase.CRUISE, q.x, q.y, q.z, 0, pb, b.length(), turn, 0, pb - pa, 0, 64, 0));
        }
        return log;
    }

    /** Angle between directions, degrees: atan2 stays exact for small angles (acos near 1 does not). */
    static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.atan2(a.cross(b).length(), a.dot(b)));
    }

    static void csv(String name, List<Tick> log) throws IOException {
        Files.createDirectories(OUT.resolve("csv"));
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(OUT.resolve("csv/" + name + ".csv")))) {
            w.println("t,phase,x,y,z,yaw,pitch,speed,turn_deg,dyaw,dpitch,roll,ground,filter");
            for (Tick k : log) {
                w.printf(Locale.ROOT, "%d,%s,%.3f,%.3f,%.3f,%.3f,%.3f,%.4f,%.4f,%.4f,%.4f,%.2f,%.1f,%.3f%n", k.t, k.phase, k.x, k.y, k.z,
                        k.yaw, k.pitch, k.speed, k.turnDeg, k.dYaw, k.dPitch, k.roll, k.ground, k.filter);
            }
        }
    }

    @Test
    void probe() throws IOException {
        Files.createDirectories(OUT);
        StringBuilder md = new StringBuilder();
        StringBuilder phases = new StringBuilder();
        md.append(String.format(Locale.ROOT, "missile cruise %.2f dive %.2f b/t; turn %.2f °/tick; Shahed cruise %.2f dive %.2f; Lancet %.2f/%.2f%n%n",
                WeaponSpec.MISSILE.airframe().cruiseSpeed(), WeaponSpec.MISSILE.airframe().diveSpeed(), WeaponSpec.MISSILE.airframe().turnRate(),
                WeaponSpec.DRONE.airframe().cruiseSpeed(), WeaponSpec.DRONE.airframe().diveSpeed(),
                WeaponSpec.LOITER.airframe().cruiseSpeed(), WeaponSpec.LOITER.airframe().diveSpeed()));
        md.append(HEADER).append('\n');
        for (boolean m : new boolean[] {true, false}) {
            String w = m ? "missile" : "shahed";
            for (Terrain terrain : Terrain.values()) {
                for (Path_ path : Path_.values()) {
                    Map<FlightPhase, Stats> byPhase = new EnumMap<>(FlightPhase.class);
                    Stats all = new Stats();
                    int ends = 0;
                    for (int s = 0; s < SEEDS; s++) {
                        AutopilotPropertiesTest.Ground g = terrain == Terrain.FLAT ? (x, z) -> 64 : zearth(s * 7919L + 3);
                        List<Tick> log = fly(m, g, path, s, m ? 4000 : 2500);
                        csv(w + "-" + terrain + "-" + path + "-" + s, log);
                        StringBuilder seq = new StringBuilder();
                        FlightPhase last = null;
                        int flips = 0;
                        for (Tick k : log) if (k.phase != last) { seq.append(last == null ? "" : ">").append(k.phase).append('@').append(k.t); if (last != null) flips++; last = k.phase; }
                        Tick end = log.get(log.size() - 1);
                        phases.append(String.format(Locale.ROOT, "%s %s %s seed %d: %d changes, end tick %d clear %.1f: %s%n", w, terrain, path, s, flips, end.t, end.y - end.ground, seq));
                        all.add(log);
                        for (FlightPhase ph : FlightPhase.values()) {
                            List<Tick> part = log.stream().filter(k -> k.phase == ph).toList();
                            if (!part.isEmpty()) byPhase.computeIfAbsent(ph, x -> new Stats()).add(part);
                        }
                    }
                    String name = w + " " + terrain + " " + path;
                    md.append(all.row(name + " all")).append('\n');
                    for (Map.Entry<FlightPhase, Stats> e : byPhase.entrySet()) md.append(e.getValue().row(name + " " + e.getKey())).append('\n');
                }
            }
        }
        Stats lan = new Stats(), lanDive = new Stats(), grad = new Stats();
        for (int s = 0; s < SEEDS; s++) {
            List<Tick> l = lancet(s);
            if (s < 2) csv("lancet-" + s, l);
            lan.add(l.stream().filter(k -> k.phase == FlightPhase.CRUISE).toList());
            lanDive.add(l.stream().filter(k -> k.phase == FlightPhase.TERMINAL).toList());
            List<Tick> gr = grad(s);
            if (s < 2) csv("grad-" + s, gr);
            grad.add(gr);
        }
        md.append(lan.row("lancet orbit")).append('\n').append(lanDive.row("lancet dive")).append('\n').append(grad.row("grad ballistic")).append('\n');
        Files.writeString(OUT.resolve("summary.md"), md.toString());
        Files.writeString(OUT.resolve("phases.txt"), phases.toString());
        System.out.println(md);
    }
}
