package anna;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.*;

/**
 * Thin Hull. The mod says how thin the air outside is, how hot the entry is, what flies at the ship and what the tanks give; leaks, draughts, doors,
 * cold, boiling and what a stone does to a hull are the library's. Flying the ship, sheath, streak and sounds are the mod's and the game's.
 */
public final class ThinHullMod {
    /** What the mod needs from Minecraft. */
    public interface ThinHullGame {
        /** {@code velocity} along the world's axes, {@code heading} the same along the ship's own, m/s; {@code height} over the planet's ground, m, infinite in space. */
        record Ship(UUID id, Place at, double[] velocity, double[] heading, double radius, double height) {}
        /** A block of the ship that the oncoming air meets first. */
        record Face(Place block, boolean shield) {}
        record Ear(UUID player, Place head, UUID aboard) {}

        List<Ship> ships();
        List<Face> front(UUID ship, double[] heading);
        boolean isShield(Place block);
        List<Ear> ears();
        /** Outlets of the air tanks, one or more a room. */
        List<Place> vents(UUID ship);
        double tank(UUID ship);
        void setTank(UUID ship, double kg);

        void glow(Place block, double kelvin);
        /** 1: nothing is seen through it. */
        void sheath(UUID ship, double[] heading, double thickness);
        void shake(UUID ship, double strength);
        void streak(Place from, Place to, double brightness);
        void rumble(UUID player, Place from, double loudness);
        void leak(Place hole, double loudness);
        /** All the player hears through the air is made this much quieter: 1 as ever, 0 silence. */
        void hearing(UUID player, double share);
    }

    private static final String MOD = "thinhull";
    private static final double BAR = 101325;
    // The game's planets are small: air thins by e every 150 m (Earth: 8400 m), and a ship of 150 m/s stands for one at 6 km/s.
    private static final double SCALE_HEIGHT = 150, SPEED_SCALE = 40;
    // Sutton and Graves: W/m2 at the nose = 1.74e-4 x sqrt(density / nose radius) x v^3.
    private static final double SUTTON = 1.74e-4;
    private static final double SIGMA = 5.67e-8;
    // Bare plating is taken to be a few centimetres thick, not a full metre: 3 cm of steel to its melting is about 200 MJ/m2 with the melt; aluminium
    // about 80. 25 is a game number: a wrong entry takes the first block after about a minute at 400 kW/m2. A shield stands 24 times that.
    private static final double BARE = 25e6, SHIELD = 600e6;
    private static final double VENT_KG = 0.5; // kg/s and outlet: a 50 m3 room from nothing in two minutes
    private static final double SOUND = 343;

    private record Spot(UUID ship, int x, int y, int z) {
        static Spot of(Place p) { return new Spot(p.frame(), (int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())); }
    }
    private record Rumble(long at, UUID player, Place from, double loudness) {}

    private static final class State {
        Cause entry;
        Deed air, fire;
        double thin = -1, flux;
        long rumbleAt;
        double[] heading;
        Place last;
        final Map<Spot, Deed> vents = new HashMap<>();
        final Map<Spot, Double> metered = new HashMap<>();
        final Map<Spot, Deed> softened = new HashMap<>();
    }

    private final Laws laws;
    private final ThinHullGame game;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<Spot, Double> burnt = new ConcurrentHashMap<>(); // J/m2 borne; the guard reads it on another thread
    private final Queue<Place> opened = new ConcurrentLinkedQueue<>();
    private final Map<Spot, Place> holes = new LinkedHashMap<>();
    private final Map<Spot, Integer> quiet = new HashMap<>();
    private final PriorityQueue<Rumble> rumbles = new PriorityQueue<>(Comparator.comparingLong(Rumble::at));
    private long now;

    public ThinHullMod(Laws laws, ThinHullGame game) {
        this.laws = laws;
        this.game = game;
        laws.hear("broken", news -> { if (news.at().frame() != null) opened.add(news.at()); });
        // A shield block neither melts nor breaks by the entry's heat until it is used up. Other causes (a stone) may break it.
        laws.guard(news -> news.cause().mod().equals(MOD) && news.at().frame() != null && "entry".equals(kind(news.cause()))
                && game.isShield(news.at()) && burnt.getOrDefault(Spot.of(news.at()), 0.0) < SHIELD, "broken", "turned");
    }

    private final Set<UUID> entries = ConcurrentHashMap.newKeySet();
    private String kind(Cause cause) { return entries.contains(cause.id()) ? "entry" : "other"; }

    /** A stone from space: {@code from} in the world, velocity along its axes. 50 g at 2000 m/s carry 100 kJ, a light cannon's shell. */
    public void meteor(Place from, double vx, double vy, double vz, double kg) {
        laws.give(Gift.at(from, 0, Cause.of(MOD, UUID.randomUUID(), null)).put("stone", kg).push(kg * vx, kg * vy, kg * vz), 0);
    }

    /** A player has taken a block out of a ship by hand. Filling the hole needs no call: the leak's wind stops by itself. */
    public void blockTaken(Place at) { if (at.frame() != null) opened.add(at); }

    public void tick() {
        if (now++ == 0) laws.deeds(MOD).forEach(Deed::end); // all are said again below
        Set<UUID> here = new HashSet<>();
        for (ThinHullGame.Ship ship : game.ships()) {
            here.add(ship.id());
            State s = states.computeIfAbsent(ship.id(), id -> new State());
            double thin = ship.height() == Double.POSITIVE_INFINITY ? 0 : Math.exp(-Math.max(0, ship.height()) / SCALE_HEIGHT);
            outside(ship, s, thin);
            enter(ship, s, thin);
            if (now % 5 == 0) tanks(ship, s, thin);
        }
        states.entrySet().removeIf(e -> {
            if (here.contains(e.getKey())) return false;
            State s = e.getValue();
            if (s.air != null) s.air.end();
            if (s.fire != null) s.fire.end();
            s.vents.values().forEach(Deed::end);
            s.softened.values().forEach(Deed::end);
            if (s.entry != null) entries.remove(s.entry.id());
            burnt.keySet().removeIf(k -> k.ship().equals(e.getKey()));
            holes.keySet().removeIf(k -> k.ship().equals(e.getKey()));
            return true;
        });
        leaks();
        hearing();
        while (!rumbles.isEmpty() && rumbles.peek().at() <= now) {
            Rumble r = rumbles.poll();
            game.rumble(r.player(), r.from(), r.loudness());
        }
    }

    /** The air outside goes with the ship: one rule about it, told anew when it has changed by a twentieth. */
    private void outside(ThinHullGame.Ship ship, State s, double thin) {
        if (thin < 1e-4) thin = 0;
        if (s.air != null && Math.abs(thin - s.thin) <= 0.05 * Math.max(thin, s.thin)) return;
        s.thin = thin;
        Rule rule = Rule.at(Place.of(ship.at().world(), ship.id(), 0, 0, 0), ship.radius() + 16, Cause.of(MOD, ship.id(), null)).times("air", thin);
        if (s.air == null) s.air = laws.hold(rule);
        else s.air.change(rule);
    }

    private void enter(ThinHullGame.Ship ship, State s, double thin) {
        double speed = length(ship.velocity()), v = speed * SPEED_SCALE, density = 1.2 * thin;
        double flux = thin < 1e-4 ? 0 : SUTTON * Math.sqrt(density / Math.max(1, ship.radius())) * v * v * v; // W/m2
        double press = 0.5 * density * v * v; // Pa
        game.shake(ship.id(), clamp(press / 50e3));
        game.sheath(ship.id(), ship.heading(), clamp(flux / 300e3));
        if (flux > 50e3) {
            if (s.last != null) game.streak(s.last, ship.at(), clamp(flux / 400e3));
            if (now >= s.rumbleAt) {
                s.rumbleAt = now + 20;
                for (ThinHullGame.Ear ear : game.ears())
                    if (ear.aboard() == null && ear.head().world().equals(ship.at().world())) {
                        double d = distance(ear.head(), ship.at());
                        rumbles.add(new Rumble(now + Math.round(d / SOUND * 20), ear.player(), ship.at(), clamp(200 / Math.max(1, d))));
                    }
            }
        }
        s.last = ship.at();

        if (flux < 10e3 || speed < 1) {
            if (s.fire != null) { s.fire.end(); s.fire = null; }
            if (s.entry != null && flux == 0) { s.softened.values().forEach(Deed::end); s.softened.clear(); entries.remove(s.entry.id()); s.entry = null; }
            return;
        }
        if (s.entry == null) { s.entry = Cause.of(MOD, UUID.randomUUID(), null); entries.add(s.entry.id()); }
        double[] h = ship.heading();
        double[] to = {h[0] / speed, h[1] / speed, h[2] / speed};
        // The glowing air stands before the ship as a lamp: what faces it is lit, what is behind is in the shade. A lamp of P watts gives P / (4 pi d2).
        boolean turned = s.heading == null || to[0] * s.heading[0] + to[1] * s.heading[1] + to[2] * s.heading[2] < 0.99;
        if (s.fire == null || turned || Math.abs(flux - s.flux) > 0.1 * s.flux) {
            double d = ship.radius() + 6;
            Gift lamp = Gift.at(Place.of(ship.at().world(), ship.id(), to[0] * d, to[1] * d, to[2] * d), 1, s.entry)
                    .light(flux * 4 * Math.PI * d * d).steady();
            if (s.fire == null) s.fire = laws.give(lamp, 0);
            else s.fire.change(lamp);
            s.flux = flux;
            s.heading = to;
        }
        if (now % 20 != 0) return;
        for (ThinHullGame.Face face : game.front(ship.id(), ship.heading())) {
            Spot spot = Spot.of(face.block());
            double borne = burnt.merge(spot, flux, Double::sum); // one second of it
            game.glow(face.block(), Math.pow(flux / SIGMA, 0.25) * clamp(0.4 + borne / BARE));
            if (face.shield() || borne < BARE) continue;
            // A full metre of iron would not notice this heat. So plating that has borne too much is made soft, and the ram of the air takes it off.
            s.softened.computeIfAbsent(spot, k -> laws.hold(Rule.at(face.block(), 0, s.entry).times("bears", 0.001).sticks()));
            double newtons = Math.max(20e3, press); // over its square metre
            laws.give(Gift.at(face.block(), 0, s.entry).push(-to[0] * newtons, -to[1] * newtons, -to[2] * newtons).over(1), 0);
        }
    }

    /** The tanks blow into every room that has too little, as long as they have some. What really went in is the library's own count. */
    private void tanks(ThinHullGame.Ship ship, State s, double thin) {
        double left = game.tank(ship.id()), before = left;
        Set<Spot> listed = new HashSet<>();
        for (Place vent : game.vents(ship.id())) {
            Spot spot = Spot.of(vent);
            listed.add(spot);
            Reading there = laws.read(vent);
            Deed deed = s.vents.get(spot);
            if (deed != null) {
                double moved = deed.moved("air");
                left -= moved - s.metered.getOrDefault(spot, 0.0);
                s.metered.put(spot, moved);
            }
            double bar = there.get("pressure") + BAR * thin;
            if (deed == null && there.known() && bar < 0.95 * BAR && left > 0) {
                s.vents.put(spot, laws.give(Gift.at(vent, 0, Cause.of(MOD, ship.id(), null)).put("air", VENT_KG).steady(), 0));
                s.metered.put(spot, 0.0);
            } else if (deed != null && (left <= 0 || bar >= BAR)) {
                deed.end();
                s.vents.remove(spot);
            }
        }
        s.vents.entrySet().removeIf(e -> { if (listed.contains(e.getKey())) return false; e.getValue().end(); return true; });
        if (left != before) game.setTank(ship.id(), Math.max(0, left));
    }

    /** The noise of a hole is as loud as the draught through it, so it dies with the air behind it. */
    private void leaks() {
        for (Place p; (p = opened.poll()) != null; ) if (holes.size() < 200) holes.put(Spot.of(p), p);
        if (now % 4 != 0) return;
        holes.entrySet().removeIf(e -> {
            double wind = length(laws.read(e.getValue()).way("wind"));
            boolean blows = wind > 3;
            game.leak(e.getValue(), blows ? clamp(wind / 150) : 0);
            if (blows) { quiet.remove(e.getKey()); return false; }
            if (quiet.merge(e.getKey(), 1, Integer::sum) < 25) return false; // five seconds of silence
            quiet.remove(e.getKey());
            return true;
        });
    }

    private void hearing() {
        if (now % 5 != 0) return;
        for (ThinHullGame.Ear ear : game.ears()) {
            State s = ear.aboard() == null ? null : states.get(ear.aboard());
            double p = laws.read(ear.head()).get("pressure");
            game.hearing(ear.player(), s == null || Double.isNaN(p) ? 1 : clamp((p + BAR * s.thin) / BAR));
        }
    }

    private static double distance(Place a, Place b) { return length(new double[] {a.x() - b.x(), a.y() - b.y(), a.z() - b.z()}); }
    private static double length(double[] v) { return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
