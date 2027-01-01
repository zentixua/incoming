package anna;

import java.util.*;
import ua.zentix.laws.v1.*;

/**
 * Belt and Shaft. Torque, speed, slipping belts and the wear of bearings are the mod's: the library knows nothing that turns.
 * Given to the library: every watt of friction, the smoke, the sawdust, and the force of a belt on whoever touches it.
 */
public final class BeltAndShaftMod {
    public enum Kind { WATER_WHEEL, STEAM_ENGINE, SAW, LAMP, FLYWHEEL, BEARING }

    /** What the mod needs from Minecraft. */
    public interface BeltAndShaftGame {
        /** Something that lies or stands on a belt or has walked into it. The game's collisions decide it, so a guard rail between them keeps it out of this list. */
        record Touch(UUID body, Place at, UUID belt, double[] along, double mass, double[] velocity) {}

        /** Speed of the water under this wheel, m/s; 0: none flows. */
        double waterSpeed(Place wheel);
        List<Touch> touches();
        void turn(UUID part, double radiansPerSecond);
        void lamp(UUID part, double brightness);
        void hum(UUID part, double loudness);
        void squeal(UUID part, Place at, double loudness);
        void glow(UUID part, double kelvin);
        void snapped(UUID belt, Place at);
    }

    private static final String MOD = "beltandshaft";
    private static final int STEPS = 20;
    private static final double DT = 0.05 / STEPS;
    // A breast wheel of some 10 kW geared up to the shaft: 1500 N m standing, no pull left at 12 rad/s, in water of 2 m/s.
    private static final double WHEEL_TORQUE = 1500, WHEEL_FREE = 12, WHEEL_WATER = 2;
    private static final double SAW_DRAG = 60;  // N m per rad/s: 4 kW at 8 rad/s, one heavy frame saw
    private static final double LAMP_DRAG = 2, FULL_LIGHT = 8;
    private static final double FLYWHEEL = 2250; // kg m2: a disc of 2 t, 1.5 m in radius
    // Flat leather belt: grips up to 900 N m at its pulley; about a kilogram of it is heated where it slips; chars at 150 C.
    private static final double GRIP = 900, STIFF = 2000, BELT_HEAT = 1500, BELT_LOSS = 8, BELT_SMOKES = 50, BELT_SNAPS = 130;
    private static final double PULLEY = 0.3; // m
    // Plain bearing under 5 kN, journal 3 cm: friction 0.3 dry, 0.01 oiled. Half a kilogram of steel takes the heat at first.
    private static final double DRY = 0.3 * 5000 * 0.03, OILED = 0.01 * 5000 * 0.03, JOURNAL_HEAT = 230, JOURNAL_LOSS = 0.6;
    private static final double OIL_SECONDS = 1200;
    private static final double SAWDUST = 0.01; // kg/s from one saw at work (est.: a kerf of 5 mm, 20 cm high, 1 cm/s, wood 600 kg/m3 is 0.006)

    private static final class Part {
        final UUID id; final Place at; final Kind kind; final Cause by;
        Shaft shaft;
        double oil = 1, warm, steam;
        boolean jammed;
        Deed deed; double told;
        int sparkWait;
        Part(UUID id, Place at, Kind kind, UUID owner) { this.id = id; this.at = at; this.kind = kind; by = Cause.of(MOD, id, owner); }
        double inertia() { return switch (kind) { case FLYWHEEL -> FLYWHEEL; case WATER_WHEEL, STEAM_ENGINE -> 300; case SAW -> 40; default -> 2; }; }
    }
    /** All parts joined rigidly: one speed. */
    private static final class Shaft { final List<Part> parts = new ArrayList<>(); double speed, inertia; }
    private static final class Belt {
        final UUID id; final Place at; final Part from, to; final Cause by;
        double warm, heat; Deed deed; double told;
        Belt(UUID id, Place at, Part from, Part to, UUID owner) { this.id = id; this.at = at; this.from = from; this.to = to; by = Cause.of(MOD, id, owner); }
    }

    private final Laws laws;
    private final BeltAndShaftGame game;
    private final Map<UUID, Part> parts = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> joints = new HashMap<>();
    private final Map<UUID, Belt> belts = new LinkedHashMap<>();
    private final Map<UUID, Deed> dragged = new HashMap<>();
    private final Map<UUID, double[]> draggedBy = new HashMap<>();
    private List<Shaft> shafts = new ArrayList<>();
    private boolean started, relaid;

    public BeltAndShaftMod(Laws laws, BeltAndShaftGame game) { this.laws = laws; this.game = game; }

    public void add(UUID id, Kind kind, Place at, UUID owner) { parts.put(id, new Part(id, at, kind, owner)); relaid = true; }
    /** A shaft or a gear between two parts. */
    public void join(UUID a, UUID b) {
        joints.computeIfAbsent(a, k -> new HashSet<>()).add(b);
        joints.computeIfAbsent(b, k -> new HashSet<>()).add(a);
        relaid = true;
    }
    public void belt(UUID id, Place at, UUID from, UUID to, UUID owner) { belts.put(id, new Belt(id, at, parts.get(from), parts.get(to), owner)); }
    public void remove(UUID id) {
        Part p = parts.remove(id);
        if (p != null) {
            stop(p);
            Set<UUID> others = joints.remove(id);
            if (others != null) others.forEach(o -> joints.get(o).remove(id));
            belts.values().removeIf(b -> { if (b.from != p && b.to != p) return false; if (b.deed != null) b.deed.end(); return true; });
            relaid = true;
        }
        Belt b = belts.remove(id);
        if (b != null && b.deed != null) b.deed.end();
    }
    public void oil(UUID bearing) { Part p = parts.get(bearing); if (p != null) p.oil = 1; }
    /** A log sticks in the saw, or is pulled out again. */
    public void jam(UUID saw, boolean stuck) { Part p = parts.get(saw); if (p != null) p.jammed = stuck; }
    /** 0 to 1. */
    public void steam(UUID engine, double open) { Part p = parts.get(engine); if (p != null) p.steam = clamp(open); }

    public void tick() {
        if (!started) { started = true; laws.deeds(MOD).forEach(Deed::end); } // steady gifts of the last session; those still true are said again
        if (relaid) lay();
        Map<Part, Double> pull = new HashMap<>();
        for (Part p : parts.values())
            if (p.kind == Kind.WATER_WHEEL) pull.put(p, clamp(waterAt(p) / WHEEL_WATER));
            else if (p.kind == Kind.STEAM_ENGINE) pull.put(p, p.steam);
        belts.values().forEach(b -> b.heat = 0);
        for (int i = 0; i < STEPS; i++) step(pull);
        for (Part p : parts.values()) show(p);
        for (Belt b : List.copyOf(belts.values())) slip(b);
        drag();
    }

    /** Ice under the wheel stops it, whoever froze it; flowing water is the game's. */
    private double waterAt(Part wheel) {
        Place under = Place.of(wheel.at.world(), wheel.at.frame(), wheel.at.x(), wheel.at.y() - 1, wheel.at.z());
        return "ice".equals(laws.read(under).text("matter")) ? 0 : Math.max(0, game.waterSpeed(wheel.at));
    }

    private void lay() {
        relaid = false;
        List<Shaft> fresh = new ArrayList<>();
        Set<Part> done = new HashSet<>();
        for (Part first : parts.values()) {
            if (!done.add(first)) continue;
            Shaft s = new Shaft();
            double momentum = 0;
            Deque<Part> open = new ArrayDeque<>(List.of(first));
            while (!open.isEmpty()) {
                Part p = open.pop();
                s.parts.add(p);
                s.inertia += p.inertia();
                if (p.shaft != null) momentum += p.inertia() * p.shaft.speed;
                for (UUID o : joints.getOrDefault(p.id, Set.of())) {
                    Part next = parts.get(o);
                    if (next != null && done.add(next)) open.push(next);
                }
            }
            s.speed = momentum / s.inertia; // what turned goes on turning, now together
            fresh.add(s);
        }
        for (Shaft s : fresh) for (Part p : s.parts) p.shaft = s;
        shafts = fresh;
    }

    private void step(Map<Part, Double> pull) {
        Map<Shaft, Double> torque = new IdentityHashMap<>();
        for (Belt b : belts.values()) {
            double slip = b.from.shaft.speed - b.to.shaft.speed;
            double t = Math.max(-GRIP, Math.min(GRIP, STIFF * slip));
            torque.merge(b.from.shaft, -t, Double::sum);
            torque.merge(b.to.shaft, t, Double::sum);
            if (Math.abs(t) >= GRIP) b.heat += t * slip * DT;
        }
        for (Shaft s : shafts) {
            double t = torque.getOrDefault(s, 0.0), brake = 0;
            for (Part p : s.parts) switch (p.kind) {
                case WATER_WHEEL, STEAM_ENGINE -> { double o = pull.get(p); if (o > 0) t += WHEEL_TORQUE * o * Math.max(0, 1 - s.speed / (WHEEL_FREE * o)); }
                case SAW -> { t -= SAW_DRAG * s.speed; if (p.jammed) brake += 50e3; }
                case LAMP -> t -= LAMP_DRAG * s.speed;
                case BEARING -> brake += friction(p);
                case FLYWHEEL -> { }
            }
            double free = s.speed + t / s.inertia * DT, most = brake / s.inertia * DT; // dry friction stops, it never turns back
            s.speed = Math.abs(free) <= most ? 0 : free - Math.signum(free) * most;
        }
    }

    private static double friction(Part p) { return p.oil > 0.1 ? OILED : OILED + (DRY - OILED) * (1 - p.oil / 0.1); }

    private void show(Part p) {
        double speed = p.shaft.speed, turn = Math.abs(speed);
        game.turn(p.id, speed);
        game.hum(p.id, clamp(turn / WHEEL_FREE));
        switch (p.kind) {
            case LAMP -> game.lamp(p.id, clamp(turn * turn / (FULL_LIGHT * FULL_LIGHT)));
            // Sawdust falls and lies, loose, beside the saw.
            case SAW -> tell(p, turn > 1 && !p.jammed ? 1 : 0, g -> g.put("wood", SAWDUST));
            case BEARING -> {
                p.oil = Math.max(0, p.oil - turn / FULL_LIGHT * 0.05 / OIL_SECONDS);
                double watts = friction(p) * turn;
                p.warm = Math.max(0, p.warm + (watts - JOURNAL_LOSS * p.warm) * 0.05 / JOURNAL_HEAT);
                double kelvin = 293 + p.warm;
                game.squeal(p.id, p.at, p.oil > 0.1 ? 0 : clamp(turn / FULL_LIGHT));
                game.glow(p.id, kelvin > 750 ? kelvin : 0);
                double out = JOURNAL_LOSS * p.warm;
                tell(p, out > 20 ? out : 0, g -> g.heat(out));
                // 400 W into a cubic metre kindles nothing, a glowing journal does. So where sawdust lies under it, a second of a real small fire is given.
                Place floor = Place.of(p.at.world(), p.at.frame(), p.at.x(), p.at.y() - 1, p.at.z());
                if (kelvin > 700 && --p.sparkWait <= 0) {
                    p.sparkWait = 200;
                    if (laws.read(floor).get("lies/wood") > 0.01 || laws.read(p.at).get("lies/wood") > 0.01)
                        laws.give(Gift.at(p.at, 0, p.by).heat(0.5e6).over(1), 0);
                }
            }
            default -> { }
        }
    }

    private interface Amount { Gift on(Gift place); }
    /** One steady gift for each part, said again only when it has changed by a fifth. */
    private void tell(Part p, double size, Amount amount) {
        if (size == 0) { stop(p); return; }
        if (p.deed != null && Math.abs(size - p.told) < 0.2 * p.told) return;
        Gift gift = amount.on(Gift.at(p.at, 0, p.by)).steady();
        if (p.deed == null) p.deed = laws.give(gift, 0);
        else p.deed.change(gift);
        p.told = size;
    }
    private static void stop(Part p) { if (p.deed != null) { p.deed.end(); p.deed = null; } }

    private void slip(Belt b) {
        double watts = b.heat / 0.05;
        b.warm = Math.max(0, b.warm + (watts - BELT_LOSS * b.warm) * 0.05 / BELT_HEAT);
        game.squeal(b.id, b.at, clamp(watts / 2000));
        if (b.warm > BELT_SMOKES) {
            if (b.deed == null || Math.abs(watts - b.told) > 0.2 * b.told) {
                // Charring leather: about 0.3 g of smoke a second (est.).
                Gift gift = Gift.at(b.at, 0, b.by).heat(watts).put("smoke", 3e-4).steady();
                if (b.deed == null) b.deed = laws.give(gift, 0); else b.deed.change(gift);
                b.told = watts;
            }
        } else if (b.deed != null) { b.deed.end(); b.deed = null; }
        if (b.warm > BELT_SNAPS) {
            belts.remove(b.id);
            if (b.deed != null) b.deed.end();
            game.snapped(b.id, b.at);
        }
    }

    /** A belt pulls whatever lies on it, or a sleeve, by friction, until that is as fast as it. Said in the world's axes: a body's own are not known. */
    private void drag() {
        Set<UUID> here = new HashSet<>();
        for (BeltAndShaftGame.Touch t : game.touches()) {
            Belt b = belts.get(t.belt());
            if (b == null) continue;
            double speed = b.to.shaft.speed * PULLEY;
            double[] a = t.along(), v = t.velocity();
            double lag = speed - (v[0] * a[0] + v[1] * a[1] + v[2] * a[2]);
            double g = length(laws.read(t.at()).way("weight"));
            double most = 0.5 * t.mass() * (Double.isNaN(g) ? 9.81 : g); // rubber or leather on cloth: 0.5
            double f = Math.max(-most, Math.min(most, t.mass() * lag / 0.2));
            if (Math.abs(f) < 0.02 * most) continue;
            here.add(t.body());
            double[] now = {f * a[0], f * a[1], f * a[2], Math.floor(t.at().x()), Math.floor(t.at().y()), Math.floor(t.at().z())};
            if (Arrays.equals(now, draggedBy.put(t.body(), now))) continue;
            Gift push = Gift.at(t.at(), 0, b.by).push(now[0], now[1], now[2]).steady();
            Deed deed = dragged.get(t.body());
            if (deed == null) dragged.put(t.body(), laws.give(push, 0)); else deed.change(push);
        }
        dragged.entrySet().removeIf(e -> {
            if (here.contains(e.getKey())) return false;
            e.getValue().end();
            draggedBy.remove(e.getKey());
            return true;
        });
    }

    private static double length(double[] v) { return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
