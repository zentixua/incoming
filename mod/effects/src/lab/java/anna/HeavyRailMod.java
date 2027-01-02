package anna;

import java.util.*;
import ua.zentix.laws.v1.*;

/**
 * Heavy Rail. Couplings, grip, brakes and the way along the rails are the mod's. From the library come the weight here, what lies on the rails, the
 * sand, a spilled load's fall and what a blow does to whatever stands in the way.
 */
public final class HeavyRailMod {
    /** What the mod needs from Minecraft. */
    public interface HeavyRailGame {
        /** What the front of a wagon touches now; {@code mass} infinite for blocks that stand fast. */
        record Obstacle(Place at, double mass, double[] velocity) {}
        /** Someone near the line: how far along it, and how far from it. */
        record Ear(UUID player, double along, double away) {}

        /** The top of the rail after so many metres of a line, in the world itself. */
        Place rail(UUID line, double metres);
        boolean raining(Place at);
        /** A wagon is a craft: its blocks and all on it (walking passengers, a sleeper in a bunk, a cup on a table) go with it; the game carries them. */
        void move(UUID wagon, Place to, double[] direction, double speed);
        /** The wagon leaves the rails and is from now on a free craft with this speed and this roll, rad/s. */
        void derail(UUID wagon, double[] velocity, double roll);
        Obstacle touching(UUID wagon, boolean front);
        List<Ear> ears(UUID line);
        void clatter(Place at, double loudness);
        void wheelSpin(UUID wagon, boolean on);
        void railSong(UUID player, double loudness);
        void brakeSqueal(UUID wagon, double loudness);
        /** A window of a wagon opens or shuts. */
        void swing(Place window);
    }

    /** {@code cargo}: a substance's name, or null. */
    public record Wagon(UUID id, double length, double empty, String cargo, double load, boolean engine) {
        double mass() { return empty + load; }
    }

    private static final String MOD = "heavyrail";
    private static final int STEPS = 20;
    private static final double DT = 0.05 / STEPS;
    // Screw couplings with buffers: 5 MN/m, 12 cm of play in all, and a hook that goes at 1 MN (common figures for old European stock).
    private static final double SPRING = 5e6, DAMP = 1e5, PLAY = 0.06, HOOK = 1e6;
    private static final double TRACTION = 300e3, POWER = 1.5e6;            // a heavy freight engine
    private static final double BRAKE = 40e3, ENGINE_BRAKE = 160e3, HAND = 30e3; // block brakes press alike on a full and an empty wagon
    private static final double ROLLING = 0.002;
    private static final double DRY = 0.25, WET = 0.10, ICY = 0.04, SANDED = 0.25; // steel on steel
    private static final double HALF_GAUGE = 0.75, HIGH_LOADED = 1.8, HIGH_EMPTY = 1.3; // m, centre of weight over the rail
    private static final double SAND = 0.5; // kg on each metre

    private static final class Car {
        final Wagon wagon;
        double load, s, v, grade, g = 9.81, grip = DRY, turn;
        boolean hand, spins;
        double[] way = {1, 0, 0}, weight = {0, -9.81, 0};
        Place at;
        Car(Wagon w, double s) { wagon = w; load = w.load(); this.s = s; }
        double mass() { return wagon.empty() + load; }
    }
    /** Cars from the head on; {@code hooked[i]}: between i and i + 1. */
    private static final class Train {
        final UUID line, driver; final List<Car> cars = new ArrayList<>(); final List<Boolean> hooked = new ArrayList<>(), taut = new ArrayList<>();
        double throttle, brake, sanded = Double.NaN, sandbox = 400;
        boolean sanding;
        Train(UUID line, UUID driver) { this.line = line; this.driver = driver; }
    }

    private final Laws laws;
    private final HeavyRailGame game;
    private final Map<UUID, Train> trains = new LinkedHashMap<>();
    private long now;

    public HeavyRailMod(Laws laws, HeavyRailGame game) { this.laws = laws; this.game = game; }

    /** Puts a train on a line, its head at so many metres; buffers touching. */
    public void form(UUID train, UUID line, double head, List<Wagon> wagons, UUID driver) {
        Train t = new Train(line, driver);
        double s = head;
        for (int i = 0; i < wagons.size(); i++) {
            Wagon w = wagons.get(i);
            if (i > 0) { s -= (wagons.get(i - 1).length() + w.length()) / 2 - PLAY; t.hooked.add(true); t.taut.add(false); }
            t.cars.add(new Car(w, s));
        }
        trains.put(train, t);
    }
    /** -1 to 1. */
    public void drive(UUID train, double throttle) { Train t = trains.get(train); if (t != null) t.throttle = Math.max(-1, Math.min(1, throttle)); }
    /** The air brake, 0 to 1; wagons that have broken away have none. */
    public void brake(UUID train, double force) { Train t = trains.get(train); if (t != null) t.brake = clamp(force); }
    public void sand(UUID train, boolean on) { Train t = trains.get(train); if (t != null) { t.sanding = on; t.sanded = Double.NaN; } }
    public void handBrake(UUID wagon, boolean on) { for (Train t : trains.values()) for (Car c : t.cars) if (c.wagon.id().equals(wagon)) c.hand = on; }
    public void uncouple(UUID train, int behind) { Train t = trains.get(train); if (t != null && behind >= 0 && behind < t.hooked.size()) t.hooked.set(behind, false); }
    public void window(Place at, UUID player) {
        game.swing(at);
        laws.touched(at, at, Cause.of(MOD, UUID.randomUUID(), player));
    }

    public void tick() {
        now++;
        for (Train t : trains.values()) {
            for (Car c : t.cars) look(t, c);
            if (t.sanding) strew(t);
            for (int i = 0; i < STEPS; i++) step(t);
            for (int i = 0; i < t.cars.size(); i++) {
                Car c = t.cars.get(i);
                c.at = game.rail(t.line, c.s);
                game.move(c.wagon.id(), c.at, c.way, c.v);
                if (c.wagon.engine()) game.wheelSpin(c.wagon.id(), c.spins);
                game.brakeSqueal(c.wagon.id(), (c.hand || t.brake > 0 && braked(t, i)) ? clamp(Math.abs(c.v) / 10) : 0);
                hit(t, c, c.v >= 0);
            }
            overturn(t);
        }
        trains.values().removeIf(t -> t.cars.isEmpty());
        sing();
    }

    /** What the rail is like under a wagon: direction and bend from three points, weight and what lies there from the library. */
    private void look(Train t, Car c) {
        Place a = game.rail(t.line, c.s - 4), b = game.rail(t.line, c.s), d = game.rail(t.line, c.s + 4);
        c.at = b;
        c.way = unit(d.x() - a.x(), d.y() - a.y(), d.z() - a.z());
        double[] in = unit(b.x() - a.x(), 0, b.z() - a.z()), out = unit(d.x() - b.x(), 0, d.z() - b.z());
        c.turn = Math.asin(Math.max(-1, Math.min(1, in[0] * out[2] - in[2] * out[0]))) / 4; // 1/m, + to the right (x east, z south)
        Reading there = laws.read(b);
        double[] w = there.way("weight");
        if (!Double.isNaN(w[0])) c.weight = w;
        c.g = Math.sqrt(dot(c.weight, c.weight));
        c.grade = dot(c.weight, c.way);
        // "On the block": the rail's own cell, or the bed below it. Both are asked.
        Reading bed = laws.read(Place.of(b.world(), b.frame(), b.x(), b.y() - 1, b.z()));
        if (lies(there, bed, "sand") > 0.05) c.grip = SANDED;
        else if (lies(there, bed, "ice") > 0.01 || lies(there, bed, "snow") > 0.01 || "ice".equals(bed.text("matter"))) c.grip = ICY;
        else if (lies(there, bed, "water") > 0.01 || game.raining(b)) c.grip = WET;
        else c.grip = DRY;
    }

    private static double lies(Reading a, Reading b, String what) {
        double x = a.get("lies/" + what), y = b.get("lies/" + what);
        return Math.max(Double.isNaN(x) ? 0 : x, Double.isNaN(y) ? 0 : y);
    }

    /** Sand from the engine's box onto the next six metres, each metre once. */
    private void strew(Train t) {
        Car head = t.cars.get(0);
        if (!head.wagon.engine()) return;
        double ahead = Math.floor(head.s + 6);
        if (Double.isNaN(t.sanded)) t.sanded = Math.floor(head.s - head.wagon.length() / 2) - 1;
        while (t.sanded < ahead && t.sandbox >= SAND) {
            t.sanded++;
            t.sandbox -= SAND;
            laws.give(Gift.at(game.rail(t.line, t.sanded), 0, Cause.of(MOD, UUID.randomUUID(), t.driver)).put("sand", SAND), 0);
        }
    }

    private static boolean braked(Train t, int i) {
        for (int k = 0; k < i; k++) if (!t.hooked.get(k)) return false;
        return true;
    }

    private void step(Train t) {
        int n = t.cars.size();
        double[] f = new double[n];
        for (int i = 0; i < n - 1; i++) {
            Car a = t.cars.get(i), b = t.cars.get(i + 1);
            double stretch = a.s - b.s - (a.wagon.length() + b.wagon.length()) / 2, rate = a.v - b.v, pull = 0;
            boolean taut = stretch > PLAY;
            if (taut && t.hooked.get(i)) pull = Math.max(0, SPRING * (stretch - PLAY) + DAMP * rate);
            else if (stretch < -PLAY) pull = Math.min(0, SPRING * (stretch + PLAY) + DAMP * rate);
            if (taut && t.hooked.get(i) && !t.taut.get(i) && rate > 0.02) game.clatter(b.at, clamp(rate * 2));
            t.taut.set(i, taut);
            if (pull > HOOK) { t.hooked.set(i, false); game.clatter(b.at, 1); pull = 0; }
            f[i] -= pull;
            f[i + 1] += pull;
        }
        for (int i = 0; i < n; i++) {
            Car c = t.cars.get(i);
            double m = c.mass(), hold = c.grip * m * c.g;
            f[i] += m * c.grade;
            c.spins = false;
            if (c.wagon.engine() && t.throttle != 0) {
                double want = Math.min(TRACTION, POWER / Math.max(1, Math.abs(c.v))) * Math.abs(t.throttle);
                c.spins = want > hold;
                f[i] += Math.signum(t.throttle) * (c.spins ? 0.7 * hold : want); // a spinning wheel pulls less than one that just holds
            }
            double stop = (c.hand ? HAND : 0) + (braked(t, i) ? t.brake * (c.wagon.engine() ? ENGINE_BRAKE : BRAKE) : 0);
            double drag = Math.min(stop, hold) + ROLLING * m * c.g;
            double free = c.v + f[i] / m * DT, most = drag / m * DT;
            c.v = Math.abs(free) <= most ? 0 : free - Math.signum(free) * most;
            c.s += c.v * DT;
        }
    }

    /** What stands on the line takes a blow; whether it is pushed aside, hurt or smashed is the library's. */
    private void hit(Train t, Car c, boolean front) {
        if (Math.abs(c.v) < 0.1) return;
        HeavyRailGame.Obstacle o = game.touching(c.wagon.id(), front);
        if (o == null) return;
        double m = c.mass(), lag = c.v - dot(o.velocity(), c.way);
        if (lag * Math.signum(c.v) <= 0) return;
        // Two masses, no spring back: m M / (m + M) x the difference. What stands fast takes a fifth of the wagon's momentum every tick it holds.
        double blow = Double.isInfinite(o.mass()) ? 0.2 * m * c.v : m * o.mass() / (m + o.mass()) * lag;
        laws.give(Gift.at(o.at(), 0, Cause.of(MOD, UUID.randomUUID(), t.driver)).push(blow * c.way[0], blow * c.way[1], blow * c.way[2]), 0);
        c.v -= blow / m;
    }

    private void overturn(Train t) {
        for (int i = 0; i < t.cars.size(); i++) {
            Car c = t.cars.get(i);
            double side = c.v * c.v * Math.abs(c.turn), high = c.load > 0.3 * c.wagon.empty() ? HIGH_LOADED : HIGH_EMPTY;
            if (side <= c.g * HALF_GAUGE / high) continue;
            double[] v = {c.v * c.way[0], c.v * c.way[1], c.v * c.way[2]};
            game.derail(c.wagon.id(), v, Math.signum(c.turn) * 1.5);
            if (c.wagon.cargo() != null && c.load > 0) {
                // Outwards from the bend, at 2 m/s beside the wagon's own speed: about what a body of it tipping over gives.
                double ox = Math.signum(c.turn) * c.way[2], oz = -Math.signum(c.turn) * c.way[0];
                Place top = Place.of(c.at.world(), null, c.at.x() + ox * 2, c.at.y() + 2, c.at.z() + oz * 2);
                laws.give(Gift.at(top, 1.5, Cause.of(MOD, UUID.randomUUID(), t.driver)).put(c.wagon.cargo(), c.load)
                        .push(c.load * (v[0] + 2 * ox), c.load * v[1], c.load * (v[2] + 2 * oz)), 0);
            }
            // The train falls apart here: the rest behind runs on loose.
            t.cars.remove(i);
            if (i < t.hooked.size()) { t.hooked.remove(i); t.taut.remove(i); if (i > 0) t.hooked.set(i - 1, false); }
            else if (i > 0) { t.hooked.remove(i - 1); t.taut.remove(i - 1); }
            i--;
        }
    }

    /** Steel carries the sound: heard along the line from 400 m, long before the train is in sight. */
    private void sing() {
        if (now % 5 != 0) return;
        Map<UUID, Double> loud = new HashMap<>();
        for (Train t : trains.values())
            for (HeavyRailGame.Ear ear : game.ears(t.line)) {
                double best = 0;
                for (Car c : t.cars) best = Math.max(best, clamp(Math.abs(c.v) / 20) * Math.exp(-Math.abs(c.s - ear.along()) / 130));
                loud.merge(ear.player(), best / (1 + ear.away() / 3), Math::max);
            }
        loud.forEach((player, l) -> game.railSong(player, l > 0.02 ? l : 0));
    }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static double[] unit(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return l == 0 ? new double[] {1, 0, 0} : new double[] {x / l, y / l, z / l};
    }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
