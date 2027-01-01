package felix;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Rule;

/** Ships of blocks: re-entry heat, vacuum and tank air are said to the library; leaks and doors are its own work. */
public final class ThinHullMod {
    public interface ThinHullGame {
        List<Ship> ships();
        /** The outermost hull blocks facing along the flight, in the ship's frame. */
        List<Hull> facing(UUID ship, double[] direction);
        List<Place> vents(UUID ship);                  // air outlets, in the ship's frame
        List<UUID> crew(UUID ship);
        List<UUID> groundObservers();
        Place at(UUID body);                           // its eyes, in the world
        void glow(Place at, double kelvin);
        void sheath(UUID ship, double strength);       // plasma around the hull, hides the view
        void shake(UUID player, double strength);
        void streak(UUID ship, double brightness);
        void sound(UUID player, String id, double volume);
        void hearing(UUID player, double loudness);    // 0: silent outside his own suit
    }

    /** altitude in m above the planet's ground, velocity in m/s in the world. */
    public record Ship(UUID id, String world, double altitude, double[] velocity, boolean inSpace, double noseRadius) {}
    public record Hull(Place at, boolean shield) {}

    private static final String MOD = "thinhull";
    private static final double AIR0 = 1.225, SEA = 101_325;

    private record Later(long at, Runnable run) {}

    private final Laws laws;
    private final ThinHullGame game;
    private final PriorityQueue<Later> later = new PriorityQueue<>((a, b) -> Long.compare(a.at, b.at));
    private final Map<UUID, Map<String, Deed>> heating = new HashMap<>();
    private final Map<String, Deed> venting = new HashMap<>();
    private final Map<String, Double> drawn = new HashMap<>();   // kg already charged to the tank, per vent
    private final Map<UUID, Double> tanks = new HashMap<>();     // kg of air; the game saves it
    private final Map<String, Double> range = new HashMap<>();   // last distance observer-ship
    private final Set<String> boomed = new HashSet<>();
    private long now;

    public ThinHullMod(Laws laws, ThinHullGame game) {
        this.laws = laws;
        this.game = game;
        // Endless gifts sleep after a start; they are said afresh as needed.
        // The vacuum rule moves neither, so it stays.
        for (Deed d : laws.deeds(MOD)) if (d.moved("air") != 0 || d.moved("heat") != 0) d.end();
    }

    /** Called once for each world that is space. */
    public void space(String world) {
        UUID id = vacuumId(world);
        for (Deed d : laws.deeds(MOD)) if (d.cause().id().equals(id)) return;
        laws.hold(Rule.at(Place.of(world, null, 0, 0, 0), 3e7, Cause.of(MOD, id, null)).times("air", 0));
    }

    private static UUID vacuumId(String world) {
        return UUID.nameUUIDFromBytes(("vacuum " + world).getBytes(StandardCharsets.UTF_8));
    }

    public void fillTank(UUID ship, double kg) { tanks.merge(ship, kg, Double::sum); }

    public double tank(UUID ship) { return tanks.getOrDefault(ship, 0.0); }

    public void tick() {
        now++;
        while (!later.isEmpty() && later.peek().at <= now) later.poll().run.run();
        for (Ship ship : game.ships()) {
            if (now % 5 == 0) reentry(ship);
            if (now % 5 == 0) air(ship);
            for (UUID p : game.crew(ship.id())) hear(ship, p);
        }
    }

    private void reentry(Ship ship) {
        double[] v = ship.velocity();
        double speed = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        double rho = ship.inSpace() ? 0 : AIR0 * Math.exp(-ship.altitude() / 8500);
        // Sutton-Graves stagnation heating for air, W/m2.
        double flux = 1.7415e-4 * Math.sqrt(rho / Math.max(1, ship.noseRadius())) * speed * speed * speed;
        Map<String, Deed> old = heating.getOrDefault(ship.id(), new HashMap<>());
        Map<String, Deed> next = new HashMap<>();
        Cause cause = Cause.of(MOD, ship.id(), null);
        if (flux > 5e3) {
            double[] dir = {v[0] / speed, v[1] / speed, v[2] / speed};
            for (Hull h : game.facing(ship.id(), dir)) {
                // One square metre a block. A shield block lets 3 % through: the library has no word for heat resistance.
                Gift gift = Gift.at(h.at(), 0, cause).heat(flux * (h.shield() ? 0.03 : 1)).steady();
                String key = key(h.at());
                Deed deed = old.remove(key);
                if (deed == null) deed = laws.give(gift, 0);
                else deed.change(gift);
                next.put(key, deed);
                double kelvin = laws.read(h.at()).get("warmth");
                if (kelvin > 800) game.glow(h.at(), kelvin);
            }
        }
        old.values().forEach(Deed::end);
        heating.put(ship.id(), next);

        double strength = Math.min(1, flux / 5e5);
        if (strength > 0.05) {
            game.sheath(ship.id(), strength);
            game.streak(ship.id(), strength);
        }
        double dynamic = 0.5 * rho * speed * speed;
        if (dynamic > 500) game.crew(ship.id()).forEach(p -> game.shake(p, Math.min(1, dynamic / 3e4)));
        if (speed > 343 && !ship.inSpace()) boom(ship);
        else boomed.removeIf(k -> k.startsWith(ship.id().toString()));
    }

    /** Each observer hears one boom, from where the ship was nearest, as late as sound is. */
    private void boom(Ship ship) {
        Place at = game.at(ship.id());
        for (UUID p : game.groundObservers()) {
            Place ear = game.at(p);
            if (!ear.world().equals(at.world())) continue;
            double d = Math.sqrt(Math.pow(at.x() - ear.x(), 2) + Math.pow(at.y() - ear.y(), 2) + Math.pow(at.z() - ear.z(), 2));
            String key = ship.id() + " " + p;
            Double before = range.put(key, d);
            if (before != null && d > before && boomed.add(key)) {
                later.add(new Later(now + Math.round(d / 343 * 20),
                        () -> game.sound(p, "thinhull:sonic_boom", Math.min(1, 1000 / d))));
            }
        }
    }

    /** Tanks feed each vent while the room is short of air. The rush out of a hole is the library's. */
    private void air(Ship ship) {
        for (Place vent : game.vents(ship.id())) {
            String key = ship.id() + " " + key(vent);
            Deed deed = venting.get(key);
            if (deed != null) {
                double moved = deed.moved("air");
                tanks.merge(ship.id(), -(moved - drawn.getOrDefault(key, 0.0)), Double::sum);
                drawn.put(key, moved);
            }
            // In a world of vacuum "over the open air" is the absolute pressure.
            double pressure = laws.read(vent).get("pressure");
            boolean want = ship.inSpace() && tank(ship.id()) > 0 && pressure < 0.95 * SEA;
            boolean enough = !ship.inSpace() || tank(ship.id()) <= 0 || pressure >= SEA;
            if (deed == null && want) {
                // 2 kg/s: fills a 75 m3 room (90 kg) in under a minute.
                venting.put(key, laws.give(Gift.at(vent, 0, Cause.of(MOD, ship.id(), null)).put("air", 2).steady(), 0));
                drawn.put(key, 0.0);
            } else if (deed != null && enough) {
                deed.end();
                venting.remove(key);
            }
        }
    }

    /** Sound needs air: what a crewman hears follows the pressure at his ears. */
    private void hear(Ship ship, UUID player) {
        Place ear = game.at(player);
        double pressure = laws.read(ear).get("pressure");
        if (Double.isNaN(pressure)) return;
        // In an atmosphere the reading is over the open air there: add that air's own pressure back.
        if (!ship.inSpace()) pressure += SEA * Math.exp(-ship.altitude() / 8500);
        game.hearing(player, Math.max(0, Math.min(1, pressure / (0.5 * SEA))));
        double[] wind = laws.read(ear).way("wind");
        if (Double.isNaN(wind[0])) return;
        double rush = Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1] + wind[2] * wind[2]);
        if (rush > 2 && now % 10 == 0) game.sound(player, "thinhull:rushing_air", Math.min(1, rush / 60) * pressure / SEA);
    }

    private static String key(Place p) {
        return (long) Math.floor(p.x()) + " " + (long) Math.floor(p.y()) + " " + (long) Math.floor(p.z());
    }
}
