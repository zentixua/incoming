package boris;

import java.util.*;
import ua.zentix.laws.v1.*;

/** A sea that rises and falls twice a day. */
public final class SaltAndTideMod {
    public interface SaltAndTideGame {
        String world();
        /** Columns of the shore near players that the sea can reach. */
        List<Column> shore();
        /** False if the block is solid and not water. */
        boolean setWater(int x, int y, int z, boolean water);
        List<Basin> basins();
        void driveWheel(Place wheel, double watts);
        /** Doors and windows by the shore: the outer and inner block, and whether they are sealed. */
        List<Opening> openings();
        List<Place> boats();
        void tiltBoat(Place boat, double degrees);
        void spawnShoreFind(Place at, String what);
        void washFootprints(double level);
    }

    public record Column(int x, int z, int floor, int basin) {} // basin -1: open sea
    public record Basin(int id, Place gate, boolean closed, double area, Place wheel) {}
    public record Opening(Place outside, Place inside, boolean sealed) {}

    private static final String MOD = "saltandtide";
    private static final int SEA = 62;              // top water block of a vanilla ocean
    private static final double RANGE = 3;          // m, high above low water
    private static final double PERIOD = 12000;     // ticks: twice a day
    private static final double G = 9.81, RHO = 1000;

    private final Laws laws;
    private final SaltAndTideGame game;
    private final Random random = new Random();
    private final Map<String, Integer> tops = new HashMap<>();
    private final Map<Integer, Double> basinLevels = new HashMap<>();
    private final Map<Opening, Deed> leaks = new HashMap<>();
    private long ticks;
    private double last = SEA, storm;

    public SaltAndTideMod(Laws laws, SaltAndTideGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end();
    }

    public double level() { return SEA + RANGE / 2 * Math.sin(2 * Math.PI * ticks / PERIOD); }

    public void tick() {
        ticks++;
        if (ticks % 20 == 0) {
            double level = level();
            basins(level);
            sea(level);
            leaks();
            if (level < last) ebb(level);
            game.washFootprints(level);
            last = level;
        }
        if (ticks % 10 == 0) boats();
    }

    private void sea(double level) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
        for (Column c : game.shore()) {
            double own = c.basin() < 0 ? level : basinLevels.getOrDefault(c.basin(), level);
            int top = Math.max(c.floor(), (int) Math.floor(own));
            int old = tops.getOrDefault(c.x() + "," + c.z(), SEA);
            for (int y = old + 1; y <= top; y++) change(c, y, true, cause);
            for (int y = old; y > top && y > c.floor(); y--) change(c, y, false, cause);
            tops.put(c.x() + "," + c.z(), top);
        }
    }

    private void change(Column c, int y, boolean water, Cause cause) {
        if (!game.setWater(c.x(), y, c.z(), water)) return;
        Place at = Place.of(game.world(), null, c.x() + 0.5, y + 0.5, c.z() + 0.5);
        laws.touched(at, at, cause);
        // Wet sand has little strength left: the foot of a sandcastle gives way.
        if (water) laws.hold(Rule.at(at, 1.5, cause).times("bears/sand", 0.1).over(30));
    }

    /** A closed gate holds the water; an open one lets it run through a 1x2 m gap and turn the wheel. */
    private void basins(double sea) {
        for (Basin b : game.basins()) {
            double inside = basinLevels.getOrDefault(b.id(), sea);
            if (!b.closed()) {
                double head = inside - sea;
                double flow = 0.6 * 2 * Math.sqrt(2 * G * Math.abs(head));        // orifice, m3/s
                double step = Math.signum(head) * Math.min(Math.abs(head), flow / b.area());
                inside -= step;
                if (b.wheel() != null) game.driveWheel(b.wheel(), 0.7 * RHO * G * flow * Math.abs(head));
            }
            basinLevels.put(b.id(), inside);
        }
    }

    /** Through a 10 cm2 crack, by the water's depth as the library reads it. */
    private void leaks() {
        for (Opening o : game.openings()) {
            double pressure = laws.read(o.outside()).get("pressure");
            boolean wet = !o.sealed() && pressure > 500;   // Pa: 5 cm of water; NaN is dry
            double rate = wet ? 0.6 * 0.001 * Math.sqrt(2 * pressure / RHO) * RHO : 0;
            Deed deed = leaks.get(o);
            if (!wet) {
                if (deed != null) { deed.end(); leaks.remove(o); }
                continue;
            }
            Cause cause = deed == null ? Cause.of(MOD, UUID.randomUUID(), null) : deed.cause();
            Gift water = Gift.at(o.inside(), 0, cause).put("water", rate).steady();
            if (deed == null) leaks.put(o, laws.give(water, 0));
            else deed.change(water);
        }
    }

    private void ebb(double level) {
        List<Column> shore = game.shore();
        if (shore.isEmpty() || random.nextInt(10) != 0) return;
        Column c = shore.get(random.nextInt(shore.size()));
        if (c.floor() < level) return;
        Place at = Place.of(game.world(), null, c.x() + 0.5, c.floor() + 1, c.z() + 0.5);
        String[] finds = storm > 12 ? new String[] {"driftwood", "sunken_cargo"} : new String[] {"crab", "shell", "small_fish", "pool"};
        game.spawnShoreFind(at, finds[random.nextInt(finds.length)]);
    }

    /** Waves are the mod's own: their height grows with wind and with open water upwind. */
    private void boats() {
        storm *= 0.999;
        for (Place boat : game.boats()) {
            Place under = Place.of(boat.world(), null, boat.x(), boat.y() - 0.6, boat.z());
            if (!laws.read(under).text("matter").equals("water")) {
                game.tiltBoat(boat, 15);
                continue;
            }
            double[] wind = laws.read(boat).way("wind");
            double speed = Math.hypot(wind[0], wind[2]);
            if (!(speed > 0.5)) { game.tiltBoat(boat, 0); continue; }
            storm = Math.max(storm, speed);
            int fetch = fetch(boat, -wind[0] / speed, -wind[2] / speed);
            double height = 0.0016 * speed * Math.sqrt(fetch / G);   // fetch-limited wave height, m
            double phase = Math.sin(ticks * 2 * Math.PI / 60);       // 3 s period
            game.tiltBoat(boat, phase * Math.min(30, height * 60));
            double shove = 500 * height * phase * 0.5;               // 500 kg boat, N.s
            Cause sea = Cause.of(MOD, UUID.randomUUID(), null);
            laws.give(Gift.at(boat, 0, sea).push(wind[0] / speed * shove, 0, wind[2] / speed * shove), 0);
        }
    }

    /** Metres of open water upwind, at most 256: a breakwater cuts it short. */
    private int fetch(Place from, double dx, double dz) {
        for (int d = 1; d < 256; d += d < 16 ? 1 : 8) {
            Reading r = laws.read(Place.of(from.world(), null, from.x() + dx * d, level(), from.z() + dz * d));
            if (r.known() && !r.text("matter").equals("water") && !r.text("matter").equals("air")) return d;
        }
        return 256;
    }
}
