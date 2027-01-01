package felix;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;

/** Meteors: the fall through the high sky is the mod's (the library cannot be asked where a body is); the hit is the library's. */
public final class FallingStarMod {
    public interface FallingStarGame {
        double groundY(String world, double x, double z);
        Place eye(UUID player);
        double[] look(UUID player);
        void trail(List<Place> points);                      // glowing line, drawn far
        void sound(Place from, String id, double delaySeconds);
        void dropStone(Place at, double kg);                 // a small stone item
        void placeMeteorite(Place at);                       // the block, on the crater floor
        void glow(Place at, double kelvin);
        void hurt(UUID player, double amount);
        void pull(UUID entity, double[] metresPerSecond);
        List<UUID> meteoricThingsNear(Place at, double radius);
        Place at(UUID entity);
        void deflectCompasses(Place source, double radius);
        void tell(UUID player, String text);
    }

    private static final String MOD = "fallingstar";
    private static final double STONE_KG = 2600, STONE_C = 800, AMBIENT = 288;

    private static final class Body {
        Place at; double vx, vy, vz, mass, strength; Cause cause; int generation;
    }
    private record Point(Place at, long born) {}
    private record Later(long at, Runnable run) {}
    private record Sight(double x, double z, double ux, double uz) {}

    private final Laws laws;
    private final FallingStarGame game;
    private final Random random = new Random();
    private final List<Body> falling = new ArrayList<>();
    private final List<Point> trail = new ArrayList<>();
    private final List<Place> stones = new ArrayList<>();   // meteorite blocks lying in the world
    private final List<Place> lodestones = new ArrayList<>();
    private final Map<UUID, Sight> sights = new HashMap<>();
    private final PriorityQueue<Later> later = new PriorityQueue<>((a, b) -> Long.compare(a.at, b.at));
    private double[] wind = {0, 0, 0};
    private long now;

    public FallingStarMod(Laws laws, FallingStarGame game) {
        this.laws = laws;
        this.game = game;
    }

    /** Down onto the target: kg, m/s, the heading it comes from and the angle above the horizon in degrees. */
    public void summon(Place target, double mass, double speed, double azimuth, double elevation, UUID player) {
        double az = Math.toRadians(azimuth), el = Math.toRadians(elevation), run = 15_000;
        double dx = Math.sin(az) * Math.cos(el), dy = Math.sin(el), dz = Math.cos(az) * Math.cos(el);
        Body b = new Body();
        b.at = Place.of(target.world(), null, target.x() + dx * run, target.y() + dy * run, target.z() + dz * run);
        b.vx = -dx * speed;
        b.vy = -dy * speed;
        b.vz = -dz * speed;
        b.mass = mass;
        // Strength of stony bodies in the air: 0.5 to 10 MPa.
        b.strength = 5e5 * Math.pow(20, random.nextDouble());
        b.cause = Cause.of(MOD, UUID.randomUUID(), player);
        falling.add(b);
        sights.clear();
    }

    public void lodestone(Place at) { lodestones.add(at); }

    /** A player notes where he saw it fall; two or more notes give the crossing of the lines. */
    public void observe(UUID player) {
        Place e = game.eye(player);
        double[] d = game.look(player);
        double n = Math.hypot(d[0], d[2]);
        if (n < 1e-3) return;
        sights.put(player, new Sight(e.x(), e.z(), d[0] / n, d[2] / n));
        double bearing = (Math.toDegrees(Math.atan2(d[0], -d[2])) + 360) % 360;
        game.tell(player, String.format(java.util.Locale.ROOT, "Noted: %.0f degrees", bearing));
        double[] x = crossing();
        if (x != null) {
            String text = String.format(java.util.Locale.ROOT, "The sight lines cross near %.0f, %.0f", x[0], x[1]);
            sights.keySet().forEach(p -> game.tell(p, text));
        }
    }

    /** Least squares: the point nearest to all lines. */
    private double[] crossing() {
        double a = 0, b = 0, c = 0, p = 0, q = 0;
        for (Sight s : sights.values()) {
            double mxx = 1 - s.ux * s.ux, mxz = -s.ux * s.uz, mzz = 1 - s.uz * s.uz;
            a += mxx;
            b += mxz;
            c += mzz;
            p += mxx * s.x + mxz * s.z;
            q += mxz * s.x + mzz * s.z;
        }
        double det = a * c - b * b;
        return sights.size() < 2 || det < 1e-3 ? null : new double[] {(c * p - b * q) / det, (a * q - b * p) / det};
    }

    public void tick() {
        now++;
        while (!later.isEmpty() && later.peek().at <= now) later.poll().run.run();
        List<Body> pieces = new ArrayList<>();
        falling.removeIf(b -> fly(b, pieces));
        falling.addAll(pieces);
        drawTrail();
        if (now % 20 == 0) hotStones();
        if (now % 2 == 0) lodestonePull();
    }

    /** True when this body is done. */
    private boolean fly(Body b, List<Body> pieces) {
        for (int step = 0; step < 10; step++) {
            double dt = 0.005;
            double speed = Math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz);
            double rho = 1.225 * Math.exp(-Math.max(0, b.at.y()) / 8500);
            double r = Math.cbrt(3 * b.mass / (4 * Math.PI * 3500));    // radius at 3500 kg/m3
            double drag = 0.5 * rho * speed * 1.0 * Math.PI * r * r / b.mass;
            b.vx -= drag * b.vx * dt;
            b.vy -= (drag * b.vy + 9.81) * dt;
            b.vz -= drag * b.vz * dt;
            b.at = Place.of(b.at.world(), null, b.at.x() + b.vx * dt, b.at.y() + b.vy * dt, b.at.z() + b.vz * dt);
            if (rho * speed * speed > b.strength && b.generation < 3 && b.mass > 100) {
                breakUp(b, rho * speed * speed, pieces);
                return true;
            }
            double ground = game.groundY(b.at.world(), b.at.x(), b.at.z());
            if (b.at.y() <= ground + 20) {
                strike(b, ground);
                return true;
            }
        }
        trail.add(new Point(b.at, now));
        return false;
    }

    private void breakUp(Body b, double pressure, List<Body> pieces) {
        double speed = Math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz);
        // A tenth of the energy of motion goes into the air at once: the boom.
        laws.give(Gift.at(b.at, 3, b.cause).heat(0.1 * 0.5 * b.mass * speed * speed), 0);
        game.sound(b.at, "fallingstar:boom", 0);   // the game delays it for each ear at 343 m/s
        int n = 3 + random.nextInt(4);
        for (int i = 0; i < n; i++) {
            Body c = new Body();
            c.at = b.at;
            c.mass = b.mass * 0.9 / n;
            c.vx = b.vx + random.nextGaussian() * 60;
            c.vy = b.vy + random.nextGaussian() * 20;
            c.vz = b.vz + random.nextGaussian() * 60;
            c.strength = b.strength * 2.5;
            c.cause = b.cause;
            c.generation = b.generation + 1;
            pieces.add(c);
        }
    }

    /** The last metres are handed to the library: the iron itself, with half the energy as motion and half as heat. */
    private void strike(Body b, double ground) {
        Place hit = Place.of(b.at.world(), null, b.at.x(), ground, b.at.z());
        double speed = Math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz);
        game.sound(hit, "fallingstar:impact", 0);
        if (b.mass < 50) {
            game.dropStone(hit, b.mass);
            return;
        }
        double k = Math.sqrt(0.5);   // speed that carries half the energy
        double r = Math.cbrt(3 * b.mass / (4 * Math.PI * 7800));
        laws.give(Gift.at(b.at, r, b.cause).put("iron", b.mass)
                .push(b.mass * b.vx * k, b.mass * b.vy * k, b.mass * b.vz * k), 0);
        double heat = 0.5 * 0.5 * b.mass * speed * speed;
        laws.give(Gift.at(hit, Math.max(1, r), b.cause).heat(heat), 20 / Math.max(speed, 20));
        later.add(new Later(now + 100, () -> settle(hit, b.cause)));
    }

    /** Puts the stone at the bottom of whatever bowl the library dug and gives it its heat. */
    private void settle(Place hit, Cause cause) {
        double y = game.groundY(hit.world(), hit.x(), hit.z());
        Place at = Place.of(hit.world(), null, hit.x(), y + 0.5, hit.z());
        game.placeMeteorite(at);
        laws.touched(at, at, cause);
        warm(at, 900, cause);
        stones.add(at);
        game.deflectCompasses(at, 32);
    }

    private void warm(Place at, double kelvin, Cause cause) {
        // mass * heat capacity * rise; over 1 s so that it warms and does not blast.
        laws.give(Gift.at(at, 0, cause).heat(STONE_KG * STONE_C * (kelvin - AMBIENT)).over(1), 0);
    }

    /** The player lifts the stone: returns its temperature, which the game keeps in the item with the time. */
    public double pickUp(Place at) {
        double kelvin = laws.read(at).get("warmth");
        stones.removeIf(s -> s.x() == at.x() && s.y() == at.y() && s.z() == at.z());
        return Double.isNaN(kelvin) ? AMBIENT : kelvin;
    }

    /** A carried stone cools by the mod's own law: halves its excess heat in ten minutes. */
    public static double carried(double kelvin, double seconds) {
        return AMBIENT + (kelvin - AMBIENT) * Math.pow(0.5, seconds / 600);
    }

    /** The game has set the stone down again. */
    public void setDown(Place at, double kelvin, UUID player) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), player);
        laws.touched(at, at, cause);
        if (kelvin > AMBIENT + 5) warm(at, kelvin, cause);
        stones.add(at);
    }

    public void touch(UUID player, Place stone) {
        double kelvin = laws.read(stone).get("warmth");
        if (kelvin > 330) game.hurt(player, Math.min(8, (kelvin - 330) / 100 + 1));
    }

    private void hotStones() {
        for (Place s : stones) {
            double kelvin = laws.read(s).get("warmth");
            if (kelvin > 800) game.glow(s, kelvin);   // dull red from about 800 K
        }
    }

    /** The trail lasts a minute and drifts with the wind where the library can say it, else with the last wind it said. */
    private void drawTrail() {
        trail.removeIf(p -> now - p.born > 1200);
        if (trail.isEmpty()) return;
        List<Place> points = new ArrayList<>(trail.size());
        for (int i = 0; i < trail.size(); i++) {
            Point p = trail.get(i);
            double[] w = laws.read(p.at).way("wind");
            if (!Double.isNaN(w[0])) wind = w;
            // Stronger aloft: a jet of up to 50 m/s near 10 km, changing with height so the trail bends.
            double jet = 50 * Math.exp(-Math.pow((p.at.y() - 10_000) / 4000, 2)) * Math.sin(p.at.y() / 1500);
            Place moved = Place.of(p.at.world(), null, p.at.x() + (wind[0] + jet) / 20,
                    p.at.y() + wind[1] / 20, p.at.z() + wind[2] / 20);
            trail.set(i, new Point(moved, p.born));
            points.add(moved);
        }
        game.trail(points);
    }

    private void lodestonePull() {
        for (Place l : lodestones) {
            for (UUID thing : game.meteoricThingsNear(l, 6)) {
                Place t = game.at(thing);
                double dx = l.x() - t.x(), dy = l.y() - t.y(), dz = l.z() - t.z();
                double d = Math.max(0.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
                double v = Math.min(3, 4 / (d * d));
                game.pull(thing, new double[] {dx / d * v, dy / d * v, dz / d * v});
            }
        }
    }
}
