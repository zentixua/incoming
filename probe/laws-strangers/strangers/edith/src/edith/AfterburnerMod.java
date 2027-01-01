package edith;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Rule;

/**
 * 4. A jet as a craft of blocks (a frame): x is its right wing, y its back, z its nose, its middle the centre of mass. How it flies is ours: lift, drag and thrust are
 * worked out here and given as one push. What they do to air, grass, windows, trees and the jet's own joints is the library's.
 */
public final class AfterburnerMod {

    /** All from -1 to 1, throttle 0 to 1; above 0.9 the afterburner is lit. */
    public record Controls(double throttle, double pitch, double roll, double yaw, boolean brake) {
        static final Controls IDLE = new Controls(0, 0, 0, 0, false);
    }

    /** What the jet has run into: where, in its own frame and in the world, and how fast they close there, m/s. */
    public record Contact(double[] onJet, Place inWorld, double closing) {}

    public interface AfterburnerGame {
        String world();
        boolean loaded(UUID jet);
        double[] position(UUID body);
        /** m/s, in the world. */
        double[] velocity(UUID body);
        /** The frame's own x, y and z (right, up, nose) as directions in the world. */
        double[][] axes(UUID jet);
        /** kg of its blocks, without fuel and arms. */
        double emptyMass(UUID jet);
        /** Radians a second about right, up, nose: the craft's turning is set, not pushed. */
        void turn(UUID jet, double pitch, double yaw, double roll);
        /** True: all wheels have ground under them. */
        boolean onWheels(UUID jet);
        /** True: that ground is level stone, concrete or the like. */
        boolean hardGround(UUID jet);
        /** New contacts of this tick of the jet's body (not its wheels) with blocks. */
        List<Contact> contacts(UUID jet);
        void shake(UUID jet, double howMuch);
        List<UUID> playersNear(double[] at, double radius);
        /** The roar of the engine as this player hears it, 0 to 1. */
        void roar(UUID jet, UUID listener, double loudness);
        /** Seat thrown out with the pilot on it and a parachute over them; the body of both as one. */
        UUID throwOut(UUID jet, UUID pilot);
        boolean landed(UUID body);
        void foldParachute(UUID body);
        /** Takes up to so many kg of kerosene, or missiles, from the cart or hose at this player's hand; what was really there. */
        double takeFuel(UUID player, double most);
        int takeMissiles(UUID player, int most);
        void showMissiles(UUID jet, int count);
    }

    private static final String MOD = "afterburner";
    private static final double DT = 1 / 20.0;
    // The F-16C's published numbers, rounded.
    private static final double WING = 27.9, DRY_THRUST = 76_000, FULL_THRUST = 127_000, TANK = 3200;
    /** kg of fuel per N and second: 0.7 and 1.9 lb/(lbf h). */
    private static final double BURN_DRY = 2.0e-5, BURN_FULL = 5.4e-5;
    /** Lift for a radian, and the angle at which the wing lets go (est., a plain wing; the real one holds on longer). */
    private static final double LIFT_SLOPE = 4.5, STALL = Math.toRadians(17);
    private static final double SOUND = 343;
    /** Where things are on the craft, m in its frame. Tail pipe, wing tips, wheels. */
    private static final double TAIL = -7.5, TIP = 4.5, WHEEL_DOWN = -1.8;
    private static final double MISSILE = 90;
    private static final int RACK = 6;
    /** m/s it may lose at once before the tank is torn (est.); times its kg this is the push in N·s. */
    private static final double TANK_BEARS = 25;

    private final Laws laws;
    private final AfterburnerGame game;
    private final Map<UUID, Jet> jets = new HashMap<>();
    private final Map<UUID, Deed> chutes = new HashMap<>();
    private final Queue<News> heard = new ConcurrentLinkedQueue<>();

    public AfterburnerMod(Laws laws, AfterburnerGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end(); // thrust of before the restart: each jet says its own again
        laws.hear("broken", heard::add);
        laws.hear("struck", heard::add);
    }

    /** A jet that was built, or came back into memory. */
    public void add(UUID jet, double fuelKg, int missiles) {
        jets.put(jet, new Jet(jet, Math.min(TANK, fuelKg), missiles));
    }

    public void sitDown(UUID jet, UUID player) {
        Jet j = jets.get(jet);
        if (j != null && j.pilot == null) j.pilot = player;
    }

    public void start(UUID jet) {
        Jet j = jets.get(jet);
        if (j != null && j.fuel > 0) j.running = true;
    }

    public void steer(UUID jet, Controls controls) {
        Jet j = jets.get(jet);
        if (j != null) j.controls = controls;
    }

    /** The stick stays where it was, so the empty jet flies on. */
    public void eject(UUID jet) {
        Jet j = jets.get(jet);
        if (j == null || j.pilot == null) return;
        UUID body = game.throwOut(jet, j.pilot);
        double[] up = game.axes(jet)[1];
        // Seat and pilot, 170 kg, leave at 15 m/s (ACES II).
        double[] p = game.position(body);
        laws.give(Gift.at(at(p[0], p[1], p[2]), 0.5, j.cause.spares(jet.toString())).push(up[0] * 2550, up[1] * 2550, up[2] * 2550), 0);
        chutes.put(body, null);
        j.pilot = null;
    }

    /** Held on the hose: 20 kg a tick at most. Works with a pilot in the seat. */
    public void refuel(UUID jet, UUID helper) {
        Jet j = jets.get(jet);
        if (j != null) j.fuel += game.takeFuel(helper, Math.min(20, TANK - j.fuel));
    }

    public void rearm(UUID jet, UUID helper) {
        Jet j = jets.get(jet);
        if (j == null) return;
        j.missiles += game.takeMissiles(helper, RACK - j.missiles);
        game.showMissiles(jet, j.missiles);
    }

    public void tick() {
        for (News n; (n = heard.poll()) != null; ) {
            if (n.what().equals("broken") && n.at().frame() != null) {
                Jet j = jets.get(n.at().frame());
                if (j != null) j.lost(n.at());
            } else if (n.what().equals("struck")) {
                for (Jet j : jets.values()) if (n.text("body").equals(j.id.toString())) j.struck(n.get("push"), n.cause());
            }
        }
        for (Iterator<Jet> it = jets.values().iterator(); it.hasNext(); ) {
            Jet j = it.next();
            if (!game.loaded(j.id)) continue;
            j.tick();
            if (j.wrecked) {
                j.silence();
                it.remove();
            }
        }
        for (Iterator<Map.Entry<UUID, Deed>> it = chutes.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Deed> c = it.next();
            if (game.landed(c.getKey())) {
                if (c.getValue() != null) c.getValue().end();
                game.foldParachute(c.getKey());
                it.remove();
            } else {
                c.setValue(drift(c.getKey(), c.getValue()));
            }
        }
    }

    /** The canopy's drag in the wind the library tells: 60 m2 x 1.3, so 170 kg come down at about 6 m/s and go along with the wind. */
    private Deed drift(UUID body, Deed deed) {
        double[] p = game.position(body), v = game.velocity(body), w = wind(at(p[0], p[1], p[2]));
        double x = w[0] - v[0], y = w[1] - v[1], z = w[2] - v[2];
        double speed = Math.sqrt(x * x + y * y + z * z);
        // Never more than half of the speed in a tick: a canopy opens over a second, and one step must not throw it back.
        double k = Math.min(0.5 * 1.2 * 60 * 1.3 * speed, 170 / DT * 0.5);
        // In the world and not in the body's frame: a body's own axes turn with its head, perhaps. Who else hangs within half a metre is no matter.
        Gift drag = Gift.at(at(p[0], p[1], p[2]), 0.5, Cause.of(MOD, body, null)).push(x * k, y * k, z * k).steady();
        if (deed == null) return laws.give(drag, 0);
        deed.change(drag);
        return deed;
    }

    private double[] wind(Place p) {
        double[] w = laws.read(p).way("wind");
        return Double.isNaN(w[0]) ? new double[3] : w;
    }

    private Place at(double x, double y, double z) {
        return Place.of(game.world(), null, x, y, z);
    }

    private final class Jet {
        final UUID id;
        final Cause cause;
        Controls controls = Controls.IDLE;
        UUID pilot;
        double fuel, spool;
        int missiles;
        boolean running, leftWing = true, rightWing = true, gear = true, wrecked;
        Deed flight, blast;
        double blastOf = -1;

        Jet(UUID id, double fuel, int missiles) {
            this.id = id;
            this.fuel = fuel;
            this.missiles = missiles;
            this.cause = Cause.of(MOD, id, null);
        }

        void tick() {
            double[] v = game.velocity(id), p = game.position(id);
            double[][] axis = game.axes(id);
            double[] w = wind(at(p[0], p[1], p[2]));
            double[] air = {v[0] - w[0], v[1] - w[1], v[2] - w[2]};
            double right = dot(air, axis[0]), up = dot(air, axis[1]), nose = dot(air, axis[2]);
            double speed = Math.sqrt(right * right + up * up + nose * nose);
            double mass = game.emptyMass(id) + fuel + missiles * MISSILE;
            // The comments give no word for the density of the air, so the usual fall with height, sea at 63.
            double dense = 1.225 * Math.exp(-(p[1] - 63) / 8500);
            double q = 0.5 * dense * speed * speed;

            spool += ((running ? controls.throttle() : 0) - spool) * 0.02; // about 3 s to answer
            boolean lit = spool > 0.9;
            double thrust = spool < 0.01 ? 0 : lit ? FULL_THRUST : DRY_THRUST * spool / 0.9;
            fuel -= thrust * (lit ? BURN_FULL : BURN_DRY) * DT;
            if (fuel <= 0) {
                fuel = 0;
                running = false;
            }

            double angle = nose > 1 ? Math.atan2(-up, nose) : 0;
            boolean stalled = Math.abs(angle) > STALL && speed > 5;
            double lift = stalled ? 0.6 * Math.signum(angle) : LIFT_SLOPE * angle;
            double wings = (leftWing ? 0.5 : 0) + (rightWing ? 0.5 : 0);
            double mach = speed / SOUND;
            double wave = mach < 0.95 ? 0 : 0.025; // what it costs to push the shock along
            double drag = 0.02 + 0.13 * lift * lift + wave + (gear && p[1] < 400 && speed < 130 ? 0.02 : 0) + (stalled ? 0.3 : 0);

            // Lift stands on the way of flight, drag lies along it; both in the jet's own axes.
            double l = q * WING * wings * lift, d = q * WING * drag;
            double s = Math.max(speed, 0.1);
            double fx = -d * right / s - q * 6 * right / s * 2; // 6 m2 of fin hold the nose to the wind
            double fy = -d * up / s + l * nose / s;
            double fz = -d * nose / s + l * -up / s + thrust;
            // Fuel and arms are numbers of ours, no blocks: their weight is given with the rest.
            double g = (fuel + missiles * MISSILE) * 9.81;
            fx -= g * axis[0][1];
            fy -= g * axis[1][1];
            fz -= g * axis[2][1];

            boolean wheels = gear && game.onWheels(id);
            if (wheels) {
                double roll = (controls.brake() || !running ? 0.5 : 0.02) * mass * 9.81;
                fz -= Math.signum(nose) * Math.min(roll, Math.abs(nose) * mass / DT * 0.5);
                if (!game.hardGround(id) && Math.abs(nose) > 15) {
                    // Soft ground stops a wheel: a sixth of the jet's push lands on the legs in one tick. What the legs bear, the library knows.
                    for (double side : new double[] {-1.5, 1.5}) {
                        laws.give(Gift.at(Place.of(game.world(), id, side, WHEEL_DOWN, 0), 0, cause).push(0, 0, -mass * nose / 6), 0);
                    }
                }
            }

            Gift push = Gift.at(Place.of(game.world(), id, 0, 0, 0), 0, cause).push(fx, fy, fz).steady();
            if (flight == null) flight = laws.give(push, 0);
            else flight.change(push);

            // Rudders answer by the air over them; a stalled wing does not listen to "up", and the nose falls by itself.
            double grip = Math.min(1, q / 6000) * (stalled ? 0.25 : 1);
            double pitch = controls.pitch() * 0.6 * grip - (stalled ? 0.35 : 0) + (wheels ? 0 : -0.3 * angle * grip);
            double roll = controls.roll() * 3 * grip;
            if (!leftWing && rightWing) roll -= 4 * Math.min(1, q / 2000); // one wing lifts: it screws down
            if (leftWing && !rightWing) roll += 4 * Math.min(1, q / 2000);
            game.turn(id, wheels && pitch < 0 ? 0 : pitch, controls.yaw() * 0.3 * (wheels ? 1 : grip), wheels ? 0 : roll);
            if (stalled || Math.abs(angle) > 0.8 * STALL && speed > 20) game.shake(id, stalled ? 1 : 0.4);

            exhaust(thrust, lit);
            for (Contact c : game.contacts(id)) hit(c, mass);
            sound(p, v, speed, thrust, mach, q * WING * wave * speed * DT);
        }

        /** What stands behind is burnt and blown over by this alone. In the jet's frame, so it goes with it; said again only when the engine changes. */
        void exhaust(double thrust, boolean lit) {
            if (Math.abs(thrust - blastOf) < 2000 && (thrust > 0) == (blastOf > 0)) return;
            blastOf = thrust;
            if (thrust == 0) {
                if (blast != null) blast.end();
                blast = null;
                return;
            }
            // Backwards the same N as the jet gets forwards. Heat: 43 MJ for each kg burnt, two thirds leave by the pipe.
            double watts = thrust * (lit ? BURN_FULL : BURN_DRY) * 43e6 * 0.66;
            Gift fire = Gift.at(Place.of(game.world(), id, 0, 0, TAIL - 4), 2.5, cause.spares(id.toString())).push(0, 0, -thrust).heat(watts).steady();
            if (blast == null) blast = laws.give(fire, 0);
            else blast.change(fire);
        }

        /** The library tells what falls and flies into things; a craft that is steered into a tree is not named there, so the meeting is said: the same push on both. */
        void hit(Contact c, double mass) {
            double[] n = game.velocity(id), x = game.axes(id)[0], y = game.axes(id)[1], z = game.axes(id)[2];
            double s = Math.max(0.1, Math.sqrt(dot(n, n)));
            // Far from the middle less of the jet is behind the blow: a wing tip has about a tenth of it.
            double behind = mass / (1 + c.onJet()[0] * c.onJet()[0] * 0.45);
            double blow = behind * c.closing();
            laws.give(Gift.at(c.inWorld(), 0, cause).push(n[0] / s * blow, n[1] / s * blow, n[2] / s * blow), 0);
            laws.give(Gift.at(Place.of(game.world(), id, c.onJet()[0], c.onJet()[1], c.onJet()[2]), 0, cause)
                    .push(-dot(n, x) / s * blow, -dot(n, y) / s * blow, -dot(n, z) / s * blow), 0);
            if (Math.abs(c.onJet()[0]) < 1.5) struck(blow, cause);
        }

        /** Told by the library block by block; a wing is gone when its root or middle goes. */
        void lost(Place where) {
            if (where.y() < WHEEL_DOWN + 0.8) gear = false;
            else if (where.x() > 1.5 && where.x() < TIP) rightWing = false;
            else if (where.x() < -1.5 && where.x() > -TIP) leftWing = false;
        }

        void struck(double push, Cause by) {
            if (wrecked || Double.isNaN(push) || push < TANK_BEARS * game.emptyMass(id)) return;
            wrecked = true;
            double[] p = game.position(id);
            // The tank is torn: what is left in it lies about and burns; a spark's worth of it goes at once.
            try {
                laws.give(Gift.at(at(p[0], p[1], p[2]), 3, by).put("kerosene", fuel), 0);
                laws.give(Gift.at(at(p[0], p[1], p[2]), 3, by).heat(fuel * 43e6 * 0.02).over(1), 0.1);
            } catch (RuntimeException noSuchSubstance) {
                // No list of substances: if this one is unknown its heat is said instead, as it would burn, over a minute.
                laws.give(Gift.at(at(p[0], p[1], p[2]), 3, by).heat(fuel * 43e6 * 0.3).over(60), 0);
            }
        }

        /**
         * The boom: every tick above the speed of sound the work of the shock's drag goes into the air behind the tail, about 1 MJ (0.25 kg of TNT). Each is a front of its own
         * that runs at the speed of sound; that they meet in a cone, and when it arrives, is the library's. The roar is the game's sound, so its silence is ours.
         */
        void sound(double[] p, double[] v, double speed, double thrust, double mach, double work) {
            if (mach > 1 && work > 0) {
                laws.give(Gift.at(Place.of(game.world(), id, 0, 0, TAIL - 3), 0, cause.spares(id.toString())).heat(work), 0);
            }
            double loud = thrust / FULL_THRUST;
            for (UUID who : game.playersNear(p, 600)) {
                double[] e = game.position(who);
                double[] to = {e[0] - p[0], e[1] - p[1], e[2] - p[2]};
                double far = Math.sqrt(dot(to, to));
                boolean inside = true;
                if (mach > 1 && !who.equals(pilot)) {
                    // Inside the cone of half angle asin(1/M) behind the jet it is heard, outside not yet.
                    double behind = -dot(to, v) / speed;
                    double aside = Math.sqrt(Math.max(0, far * far - behind * behind));
                    inside = behind > 0 && aside <= behind * Math.tan(Math.asin(1 / mach));
                }
                game.roar(id, who, inside ? loud * Math.min(1, 40 / Math.max(1, far)) : 0);
            }
        }

        void silence() {
            if (flight != null) flight.end();
            if (blast != null) blast.end();
        }
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
