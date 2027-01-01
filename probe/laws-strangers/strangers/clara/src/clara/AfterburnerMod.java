package clara;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;

/**
 * A jet of blocks that flies by its forces. Its frame: +x the left wing, +y up, +z the nose, metres from its middle.
 * Wings at 2 to 6 m, nozzle at z -7, tail at z -6, gear under y -1. Its weight, its wheels and its motion are the craft's own (the game's).
 */
public final class AfterburnerMod {
    /** What is needed of Minecraft. */
    public interface AfterburnerGame {
        /** pitch: 1 pulls the nose up; roll: 1 to the right; throttle 0 to 1. All 0 with nobody in the seat. */
        record Stick(double pitch, double roll, double yaw, double throttle) {}
        /** A block of the jet and a block of the world that touch now: the first in the jet's axes, the second in the world's. */
        record Contact(double jx, double jy, double jz, double wx, double wy, double wz) {}
        Stick stick(UUID jet);
        List<Contact> contacts(UUID jet);
        /** m/s in the axes of the body itself. */
        double[] ownSpeed(UUID body);
        /** m/s in the axes of the world. */
        double[] speed(UUID body);
        double[] position(UUID body);
        boolean onGround(UUID body);
        void dismount(UUID pilot, UUID jet);
        List<UUID> playersNear(UUID jet, double metres);
        void buffet(UUID jet, double strength);
        void engineSound(UUID listener, UUID jet, double throttle);
        void boom(UUID listener, double decibel);
        void parachute(UUID player, boolean open);
        void gearCollapsed(UUID jet);
        void gauges(UUID jet, double metresPerSecond, double fuelKg, int rounds);
    }

    private static final String MOD = "afterburner";
    private static final double WING = 28;        // m2, as an F-16
    private static final double MASS = 8000;      // kg, an empty F-16
    private static final double TANK = 2500;      // kg
    private static final double DRY = 50e3;       // N; with the wing above: off the ground near 57 m/s after some 300 m
    private static final double REHEAT = 100e3;   // N, lights above 100 m/s only (a rule of the game: the runway has to matter)
    private static final double AIR = 1.225;      // kg/m3 at sea level
    private static final double SOUND = 340;      // m/s
    private static final double STALL = Math.toRadians(15);
    private static final int WING_BLOCKS = 14;    // in each wing
    private static final int ROUNDS = 510;
    private static final double CHUTE = 51;       // m2 of drag area: 80 kg sink at 5 m/s

    private final Laws laws;
    private final AfterburnerGame game;
    private final Map<UUID, Jet> jets = new ConcurrentHashMap<>();
    private final Map<UUID, Chute> chutes = new HashMap<>();
    private final Map<UUID, Double> lastPressure = new HashMap<>();

    private static final class Jet {
        final UUID id;
        final String world;
        Cause cause;
        UUID pilot;
        double fuel = TANK;
        int rounds = ROUNDS;
        boolean running;
        int lostLeft, lostRight, lostGear;
        boolean leaking;
        double trimThrottle;
        final Deed[] forces = new Deed[6];
        final Set<UUID> boomHeard = new HashSet<>();
        Jet(UUID id, String world) { this.id = id; this.world = world; }
    }

    private static final class Chute {
        String world;
        Cause cause;
        int age;
        Deed pull;
    }

    public AfterburnerMod(Laws laws, AfterburnerGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end(); // the forces of the last run sleep; each tick says them anew
        laws.hear("broken", this::broken);
    }

    /** A finished or loaded jet; also said after every start. */
    public void addJet(UUID jet, String world) {
        Jet j = new Jet(jet, world);
        j.cause = Cause.of(MOD, jet, null).spares(jet.toString());
        jets.put(jet, j);
    }

    public void start(UUID jet, UUID pilot) {
        Jet j = jets.get(jet);
        if (j == null || j.fuel <= 0) return;
        j.pilot = pilot;
        j.cause = Cause.of(MOD, UUID.randomUUID(), pilot).spares(jet.toString()).spares(pilot.toString());
        j.running = true;
    }

    public void stop(UUID jet) {
        Jet j = jets.get(jet);
        if (j != null) j.running = false;
    }

    /** By hose or cart; whoever does it, and whether the pilot sits inside, is the same. Returns the kg that went in. */
    public double refuel(UUID jet, double kg) {
        Jet j = jets.get(jet);
        if (j == null || j.leaking || !parked(j)) return 0;
        double in = Math.min(kg, TANK - j.fuel);
        j.fuel += in;
        return in;
    }

    public int rearm(UUID jet, int rounds) {
        Jet j = jets.get(jet);
        if (j == null || !parked(j)) return 0;
        int in = Math.min(rounds, ROUNDS - j.rounds);
        j.rounds += in;
        return in;
    }

    private boolean parked(Jet j) { return length(game.speed(j.id)) < 0.5; }

    /** One round of 20 mm: 0.1 kg at 1000 m/s, so 100 N·s. What it does to what it meets is the laws' part. */
    public void fire(UUID jet) {
        Jet j = jets.get(jet);
        if (j == null || j.rounds <= 0) return;
        j.rounds--;
        laws.give(Gift.at(Place.of(j.world, jet, 1, 0, 9), 0, j.cause).put("iron", 0.1).push(0, 0, 100), 0);
        push(j, 1, 0, 6, 0, 0, -100);
    }

    public void eject(UUID pilot) {
        for (Jet j : jets.values()) {
            if (!pilot.equals(j.pilot)) continue;
            j.trimThrottle = game.stick(j.id).throttle(); // it flies on as it was left
            j.pilot = null;
            game.dismount(pilot, j.id);
            Chute c = new Chute();
            c.world = j.world;
            c.cause = Cause.of(MOD, UUID.randomUUID(), pilot).spares(j.id.toString());
            chutes.put(pilot, c);
            // A seat throws a man of 80 kg out at about 18 m/s: 1440 N·s. Two ticks later, when he is out of the cockpit.
            laws.give(Gift.at(Place.of(j.world, pilot, 0, 0, 0), 0, c.cause).push(0, 1440, 0), 0.1);
        }
    }

    public void tick() {
        for (Jet j : jets.values()) fly(j);
        chutes.entrySet().removeIf(e -> !descend(e.getKey(), e.getValue()));
    }

    private void fly(Jet j) {
        Reading here = laws.read(Place.of(j.world, j.id, 0, 0, 0));
        if (!here.known()) {
            if ("gone".equals(here.text("why"))) { calm(j); jets.remove(j.id); }
            return;
        }
        double[] v = here.way("speed");
        if (Double.isNaN(v[0])) v = game.ownSpeed(j.id);
        double[] w = here.way("wind");
        if (Double.isNaN(w[0])) w = new double[3];
        double ax = v[0] - w[0], ay = v[1] - w[1], az = v[2] - w[2], fast = Math.sqrt(ax * ax + ay * ay + az * az);
        AfterburnerGame.Stick stick = game.stick(j.id);
        double throttle = j.pilot == null ? j.trimThrottle : stick.throttle();
        if (j.fuel <= 0) j.running = false;
        double thrust = !j.running ? 0 : throttle * (fast > 100 && throttle > 0.9 ? REHEAT : DRY);
        j.fuel = Math.max(0, j.fuel - thrust * 5.5e-5 / 20); // 0.2 kg/(N·h) with reheat

        double attack = fast < 1 ? 0 : Math.atan2(-ay, az);
        boolean stalled = Math.abs(attack) > STALL;
        double lift = stalled ? 0.5 * Math.signum(attack) : 0.2 + 4.6 * attack; // 1.4 at 15 degrees, then it breaks down
        double mach = fast / SOUND;
        double wave = mach > 1 ? 0.015 : 0;
        double q = 0.5 * AIR * fast * fast;
        double drag = 0.012 + wave + 0.1 * lift * lift + (stalled ? 0.4 : 0);
        double up = fast < 1 ? 0 : az / fast, fore = fast < 1 ? 0 : -ay / fast; // lift stands across the stream
        double half = q * WING / 2 * lift;
        double left = half * (1 - j.lostLeft / (double) WING_BLOCKS), right = half * (1 - j.lostRight / (double) WING_BLOCKS);
        double roll = stick.roll() * q * 1.5;
        double back = fast < 1 ? 0 : q * WING * drag / fast;
        force(j, 0, 0, 0, -6, 0, 0, thrust);
        force(j, 1, 3, 0, 0, 0, left * up + roll, left * fore);
        force(j, 2, -3, 0, 0, 0, right * up - roll, right * fore);
        force(j, 3, 0, 0, 0, -ax * back, -ay * back, -az * back);
        // Tail of 6 m2: holds the nose in the stream, and the stick turns it. Side fin of 5 m2 the same.
        double tail = q * 6 * (3 * Math.max(-0.35, Math.min(0.35, attack)) - 0.7 * stick.pitch());
        double fin = fast < 1 ? 0 : q * 5 * (-3 * ax / fast + 0.3 * stick.yaw());
        force(j, 4, 0, 0, -6, fin, tail, 0);
        exhaust(j, thrust);
        if (stalled && fast > 15) game.buffet(j.id, q / 3000);
        boom(j, mach, q * WING * wave * fast, throttle);
        for (AfterburnerGame.Contact c : game.contacts(j.id)) bump(j, c, v);
        game.gauges(j.id, fast, j.fuel, j.rounds);
    }

    private static double length(double[] v) { return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }

    /** A force on the one block of the jet at this point. */
    private void force(Jet j, int slot, double x, double y, double z, double fx, double fy, double fz) {
        say(j, slot, Gift.at(Place.of(j.world, j.id, x, y, z), 0, bare(j)).push(fx, fy, fz).steady(), fx != 0 || fy != 0 || fz != 0);
    }

    private void say(Jet j, int slot, Gift gift, boolean any) {
        if (!any) {
            if (j.forces[slot] != null) { j.forces[slot].end(); j.forces[slot] = null; }
        } else if (j.forces[slot] == null) j.forces[slot] = laws.give(gift, 0);
        else j.forces[slot].change(gift);
    }

    private void calm(Jet j) {
        for (int i = 0; i < j.forces.length; i++) say(j, i, null, false);
    }

    /** 45 kg of hot gas a second, thrown back with the force that drives the jet; burning fuel gives about 1700 W for each N of thrust beside the motion. */
    private void exhaust(Jet j, double thrust) {
        say(j, 5, Gift.at(Place.of(j.world, j.id, 0, 0, -8.5), 0.9, j.cause).put("air", 45).push(0, 0, -thrust).heat(thrust * 1700).steady(), thrust > 0);
    }

    /**
     * What the air's resistance above the speed of sound takes from the jet goes off as pressure along its way, a little in every tick (about 0.8 MJ at 400 m/s).
     * The laws carry each of them outwards at the speed of sound; where they arrive together is the boom, and before it there is silence.
     */
    private void boom(Jet j, double mach, double watt, double throttle) {
        if (mach > 1) laws.give(Gift.at(Place.of(j.world, j.id, 0, 0, -9), 0, j.cause).heat(watt / 20), 0);
        else j.boomHeard.clear();
        for (UUID player : game.playersNear(j.id, 3000)) {
            double[] p = game.position(player);
            double now = laws.read(Place.of(j.world, null, p[0], p[1] + 1.6, p[2])).get("pressure");
            Double before = Double.isNaN(now) ? null : lastPressure.put(player, now);
            double jump = before == null ? 0 : Math.abs(now - before);
            if (mach > 1 && jump > 20 && !player.equals(j.pilot)) {
                game.boom(player, 20 * Math.log10(jump / 2e-5));
                j.boomHeard.add(player);
            }
            if (j.running && (mach <= 1 || player.equals(j.pilot) || j.boomHeard.contains(player))) game.engineSound(player, j.id, throttle);
        }
    }

    /** What touches is stopped within a block's length: the wing (600 kg) or the trunk bears the blow, or does not. */
    private void bump(Jet j, AfterburnerGame.Contact c, double[] v) {
        double fast = length(v);
        if (fast < 5) return;
        double kg = Math.abs(c.jx()) > 1.5 ? 600 : c.jy() < -0.5 ? 400 : MASS;
        push(j, c.jx(), c.jy(), c.jz(), -v[0] * kg, -v[1] * kg, -v[2] * kg);
        double[] s = game.speed(j.id);
        laws.give(Gift.at(Place.of(j.world, null, c.wx(), c.wy(), c.wz()), 0, j.cause).push(s[0] * kg, s[1] * kg, s[2] * kg), 0);
    }

    private void push(Jet j, double x, double y, double z, double px, double py, double pz) {
        laws.give(Gift.at(Place.of(j.world, j.id, x, y, z), 0, bare(j)).push(px, py, pz), 0);
    }

    /** Not j.cause: that one spares the jet, and here it is the jet that has to move and to bear it. */
    private static Cause bare(Jet j) { return Cause.of(MOD, j.cause.id(), j.cause.player()); }

    private void broken(News n) {
        Jet j = n.at().frame() == null ? null : jets.get(n.at().frame());
        if (j == null) return;
        double x = n.at().x(), y = n.at().y(), z = n.at().z();
        if (x > 1.5) j.lostLeft = Math.min(WING_BLOCKS, j.lostLeft + 1);
        else if (x < -1.5) j.lostRight = Math.min(WING_BLOCKS, j.lostRight + 1);
        else if (y < -0.5) { if (++j.lostGear == 1) game.gearCollapsed(j.id); }
        else if (z < -5) j.running = false;
        else if (z < 0 && !j.leaking) { // the tank: what was in it runs out over 5 s; the torn wires light it (1 MJ)
            j.leaking = true;
            laws.give(Gift.at(n.at(), 1, j.cause).put("kerosene", j.fuel).over(5), 0);
            laws.give(Gift.at(n.at(), 0, j.cause).heat(1e6).over(1), 0.5);
            j.fuel = 0;
        }
    }

    /** False: he is down. The canopy opens after 2 s; from then the air carries him as it moves. */
    private boolean descend(UUID who, Chute c) {
        c.age++;
        if (c.age > 40 && game.onGround(who)) {
            if (c.pull != null) c.pull.end();
            game.parachute(who, false);
            return false;
        }
        if (c.age < 40) return true;
        if (c.age == 40) game.parachute(who, true);
        double[] p = game.position(who), v = game.speed(who);
        double x = p[0] + v[0] / 20, y = p[1] + v[1] / 20 + 1, z = p[2] + v[2] / 20;
        double[] w = laws.read(Place.of(c.world, null, x, y, z)).way("wind");
        if (Double.isNaN(w[0])) w = new double[3];
        double[] r = {w[0] - v[0], w[1] - v[1], w[2] - v[2]};
        double k = Math.min(0.5 * AIR * CHUTE * length(r), 80 * 20 * 0.5); // at most half of the difference in one tick
        Gift gift = Gift.at(Place.of(c.world, null, x, y, z), 1, c.cause).push(r[0] * k, r[1] * k, r[2] * k).steady();
        if (c.pull == null) c.pull = laws.give(gift, 0); else c.pull.change(gift);
        return true;
    }
}
