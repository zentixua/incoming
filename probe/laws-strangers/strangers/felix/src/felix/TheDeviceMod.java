package felix;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;

/** One 15 kt device: light, blast and rising heat are given to the library; pictures, sounds and sickness are the mod's. */
public final class TheDeviceMod {
    public interface TheDeviceGame {
        List<UUID> players();
        List<UUID> creatures();
        Place at(UUID body);
        double groundY(String world, double x, double z);
        boolean roofed(UUID body);
        List<Place> cropsNear(UUID player);
        void killCrop(Place at);
        void addDose(UUID body, double dose);          // radiation sickness is the game's effect
        void flash(UUID player, Place burst, double joules); // noon light and hard shadows (renderer)
        void dustFront(Place at);
        void cloud(Place burst, List<Puff> column);    // drawn far beyond the loaded chunks
        void shake(UUID player, double strength);
        void sound(UUID player, String id, Place from, double volume);
        void cutPower(Place centre, double radius);
    }

    /** A piece of the cloud: where and how much smoke, kg/m3. */
    public record Puff(Place at, double density) {}

    private static final String MOD = "thedevice";
    private static final String FALLOUT = MOD + ":fallout";
    private static final double YIELD = 15 * 4.184e12;  // 15 kt in J
    private static final double HEIGHT = 300;           // burst height, m: a low air burst
    private static final int RAYS = 72;

    private record Later(long at, Runnable run) {}
    private static final class Patch {
        Deed deed; long starts; double distance, side; double[] wind;
    }

    private final Laws laws;
    private final TheDeviceGame game;
    private final PriorityQueue<Later> later = new PriorityQueue<>((a, b) -> Long.compare(a.at, b.at));
    private final List<Patch> patches = new ArrayList<>();
    private final List<Deed> armed = new ArrayList<>();
    private long now;

    private Place burst, ground;
    private Cause cause;
    private long detonated = -1;
    private long fuseEnd = -1;
    private final double[] front = new double[RAYS];

    public TheDeviceMod(Laws laws, TheDeviceGame game) {
        this.laws = laws;
        this.game = game;
    }

    /** Only one device at a time; building it is the game's crafting. */
    public boolean arm(Place at, UUID player, double fuseSeconds) {
        if (fuseEnd > now || detonated >= 0) return false;
        ground = at;
        burst = up(at, HEIGHT);
        cause = Cause.of(MOD, UUID.randomUUID(), player);
        // Half of the yield as blast, said ahead so the library can work it ahead. Radius: a small source of 15 m.
        armed.add(laws.give(Gift.at(burst, 15, cause).heat(0.5 * YIELD), fuseSeconds));
        // 35 % as light, over 1 s (the second pulse of a 15 kt fireball lasts about that).
        armed.add(laws.give(Gift.at(burst, 15, cause).light(0.35 * YIELD).over(1), fuseSeconds));
        // 10 % stays as a hot bubble that rises and carries smoke up.
        armed.add(laws.give(Gift.at(burst, 60, cause).heat(0.10 * YIELD).put("smoke", 2e5).over(15), fuseSeconds + 0.5));
        // The stem: dust and smoke sucked up from the ground for a minute.
        armed.add(laws.give(Gift.at(up(ground, 5), 40, cause).put("smoke", 1e5).heat(2e11).over(60), fuseSeconds + 3));
        fuseEnd = now + Math.round(fuseSeconds * 20) + 1;
        return true;
    }

    public boolean disarm() {
        if (fuseEnd <= now) return false;
        armed.forEach(Deed::end);
        armed.clear();
        fuseEnd = -1;
        return true;
    }

    public void tick() {
        now++;
        while (!later.isEmpty() && later.peek().at <= now) later.poll().run.run();
        if (fuseEnd == now) detonate();
        if (detonated < 0) return;
        long age = now - detonated;
        if (age <= 20 * 20) dust();
        if (age % 40 == 0 && age <= 20 * 600) cloud();
        if (age % 1200 == 0) turnWithWind();
        if (age % 20 == 0) sickness();
    }

    private void detonate() {
        detonated = now;
        armed.clear();
        for (UUID p : game.players()) {
            Place at = game.at(p);
            if (!at.world().equals(burst.world())) continue;
            double d = distance(at, burst);
            game.flash(p, burst, 0.35 * YIELD);
            // Ground wave about 3000 m/s in rock: felt before anything is heard.
            after(d / 3000, () -> {
                game.shake(p, Math.min(1, 500 / d));
                game.sound(p, "thedevice:ground_thud", ground, Math.min(1, 1000 / d));
            });
            after(d / 343, () -> game.sound(p, "thedevice:blast", burst, Math.min(1, 2000 / d)));
        }
        game.cutPower(ground, 3000);
        after(60, this::fallout);
    }

    /** The front is where the library says there is over 2 kPa; followed along rays so that dust is drawn where it is. */
    private void dust() {
        for (int i = 0; i < RAYS; i++) {
            double a = 2 * Math.PI * i / RAYS, found = -1;
            for (double r = front[i] + 4; r <= front[i] + 48; r += 4) {
                Place p = onGround(ground.x() + Math.cos(a) * r, ground.z() + Math.sin(a) * r, 1);
                if (laws.read(p).get("pressure") > 2000) found = r;
            }
            if (found < 0) continue;   // not there yet, or over
            front[i] = found;
            game.dustFront(onGround(ground.x() + Math.cos(a) * found, ground.z() + Math.sin(a) * found, 1));
        }
    }

    private void cloud() {
        List<Puff> column = new ArrayList<>();
        double[] drift = {0, 0};
        double[] wind = {0, 0, 0};
        double age = (now - detonated) / 20.0;
        for (double h = 0; h <= 1600; h += 80) {
            Place p = up(ground, h);
            Reading r = laws.read(p);
            double[] w = r.way("wind");
            if (!Double.isNaN(w[0])) wind = w;
            drift[0] = wind[0] * age;
            drift[1] = wind[2] * age;
            Place moved = Place.of(p.world(), null, p.x() + drift[0], p.y(), p.z() + drift[1]);
            double density = laws.read(moved).get("kg/smoke");
            // Where the library cannot say (far away, not in memory) the drawing goes on by its own law.
            if (Double.isNaN(density)) density = 0.01 * Math.exp(-age / 300);
            if (density > 1e-4) column.add(new Puff(moved, density));
        }
        game.cloud(burst, column);
    }

    private double[] windAloft() {
        double[] w = laws.read(burst).way("wind");
        return Double.isNaN(w[0]) || Math.hypot(w[0], w[2]) < 0.5 ? new double[] {3, 0, 0} : w;
    }

    /** Ash is laid patch by patch downwind, each when the wind would have brought it there. */
    private void fallout() {
        double[] wind = windAloft();
        for (int k = 1; k <= 20; k++) {
            for (int side = -1; side <= 1; side++) {
                Patch p = new Patch();
                p.distance = k * 150;
                p.side = side * 48 * (1 + k / 8.0);
                p.wind = wind;
                double wait = p.distance / Math.hypot(wind[0], wind[2]);
                p.starts = now + Math.round(wait * 20);
                p.deed = laws.give(ash(p), wait);
                patches.add(p);
            }
        }
    }

    private Gift ash(Patch p) {
        double speed = Math.hypot(p.wind[0], p.wind[2]);
        double ux = p.wind[0] / speed, uz = p.wind[2] / speed;
        double x = ground.x() + ux * p.distance - uz * p.side, z = ground.z() + uz * p.distance + ux * p.side;
        // About 0.5 kg/m2 on the axis near the burst, thinning with distance and to the sides; over an hour.
        double kg = 0.5 * Math.PI * 24 * 24 * Math.exp(-p.distance / 1500) * (p.side == 0 ? 1 : 0.4);
        return Gift.at(onGround(x, z, 30), 24, cause).put(FALLOUT, kg).over(3600);
    }

    /** Patches that have not begun may still be moved. */
    private void turnWithWind() {
        double[] wind = windAloft();
        for (Patch p : patches) {
            if (p.starts <= now) continue;
            p.wind = wind;
            p.deed.change(ash(p));
        }
    }

    private void sickness() {
        for (UUID body : game.creatures()) {
            Place at = game.at(body);
            if (!at.world().equals(ground.world())) continue;
            double lies = laws.read(Place.of(at.world(), at.frame(), at.x(), at.y() - 1, at.z())).get("lies/" + FALLOUT);
            if (lies > 0.01) game.addDose(body, lies * (game.roofed(body) ? 0.1 : 1));
        }
        for (UUID p : game.players()) {
            for (Place crop : game.cropsNear(p)) {
                Place soil = Place.of(crop.world(), crop.frame(), crop.x(), crop.y() - 1, crop.z());
                double lies = Math.max(0, laws.read(soil).get("lies/" + FALLOUT));
                if (lies > 0.1) {
                    game.killCrop(crop);
                    laws.touched(crop, crop, cause);
                }
            }
        }
    }

    private void after(double seconds, Runnable run) {
        later.add(new Later(now + Math.round(seconds * 20), run));
    }

    private Place onGround(double x, double z, double above) {
        return Place.of(ground.world(), null, x, game.groundY(ground.world(), x, z) + above, z);
    }

    private static Place up(Place p, double m) { return Place.of(p.world(), p.frame(), p.x(), p.y() + m, p.z()); }

    private static double distance(Place a, Place b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }
}
