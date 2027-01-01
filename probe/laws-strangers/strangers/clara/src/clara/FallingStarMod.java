package clara;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;

/** Lines at night, stones worth a search, and now and then a new valley. */
public final class FallingStarMod {
    /** What is needed of Minecraft. */
    public interface FallingStarGame {
        /** eye position. */
        record Watcher(UUID id, String world, double x, double y, double z) {}
        record LooseIron(UUID id, double x, double y, double z) {}
        List<Watcher> watchers();
        boolean night(String world);
        /** y of the middle of the highest solid block, sea floor included; only for land in memory. */
        double top(String world, double x, double z);
        /** Renderer: the head this tick. */
        void head(String world, double x, double y, double z, double watts);
        /** Renderer: trail points {x, y, z, age in s}. */
        void trail(String world, List<double[]> points);
        void boom(UUID player, double decibel);
        void setCore(String world, double x, double y, double z);
        void dropStone(String world, double x, double y, double z, double kg, boolean iron);
        void glow(String world, double x, double y, double z, double kelvin);
        void burnHand(UUID player, double kelvin);
        List<UUID> touching(String world, double x, double y, double z);
        /** Lodestones in memory near a core or a player, and this mod's iron lying about near them. */
        List<double[]> lodestones(String world);
        List<LooseIron> looseIron(String world);
        void compass(UUID player, double towardsX, double towardsZ);
        double[] look(UUID player);
        void chart(UUID player, String text);
        void save(String key, String value);
        String load(String key);
    }

    private static final String MOD = "fallingstar";
    private static final double SPEED = 3000;      // m/s; real ones come at 12 to 20 km/s and are braked high above our 6 km of sky
    private static final double CEILING = 6000;    // m
    private static final double STONE = 3500, IRON = 7870; // kg/m3
    private static final double CORE_HEAT = IRON * 450; // J to warm one block of iron by 1 K
    private static final double COOLS = 1200;      // s until the heat of a carried block is down to a third (est.; one day)
    private static final double TRAIL_SECONDS = 60;

    private final Laws laws;
    private final FallingStarGame game;
    private final Random random = new Random();
    private final List<Star> stars = new ArrayList<>();
    private final List<Trail> trails = new ArrayList<>();
    private final List<Landing> landings = new ArrayList<>();
    private final List<Core> cores = new ArrayList<>();
    private final Map<UUID, double[]> carried = new HashMap<>(); // player: kelvin
    private final Map<UUID, Boolean> scatters = new java.util.concurrent.ConcurrentHashMap<>(); // event: of iron
    private final ConcurrentLinkedQueue<News> laid = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Double> lastPressure = new HashMap<>();
    private final List<double[]> sights = new ArrayList<>(); // x, z, dx, dz
    private long ticks;

    private static final class Star {
        String world;
        Cause cause;
        double[] at, v;
        double kg, strength;
        boolean iron;
        Trail trail;
    }
    private static final class Trail { String world; final List<double[]> points = new ArrayList<>(); }
    private record Landing(String world, double x, double z, double kelvin, Cause cause, long due) {}
    private record Core(String world, double x, double y, double z) {}

    public FallingStarMod(Laws laws, FallingStarGame game) {
        this.laws = laws;
        this.game = game;
        for (String line : game.load("cores").split("\n")) {
            String[] f = line.split(" ");
            if (f.length == 4) cores.add(new Core(f[0], Double.parseDouble(f[1]), Double.parseDouble(f[2]), Double.parseDouble(f[3])));
        }
        laws.hear("laid", n -> { if (scatters.containsKey(n.cause().id())) laid.add(n); });
    }

    /** kg at the top of the sky; strength in Pa: the pressure of the air ahead at which it bursts (stones 1 to 20 MPa). */
    public void fall(String world, double x, double z, double kg, double strength, boolean iron) {
        Star s = new Star();
        s.world = world;
        s.cause = Cause.of(MOD, UUID.randomUUID(), null);
        double a = random.nextDouble() * 2 * Math.PI, steep = Math.toRadians(35 + random.nextDouble() * 30);
        s.v = new double[] {SPEED * Math.cos(steep) * Math.cos(a), -SPEED * Math.sin(steep), SPEED * Math.cos(steep) * Math.sin(a)};
        double t = CEILING / -s.v[1];
        s.at = new double[] {x - s.v[0] * t, CEILING, z - s.v[2] * t};
        s.kg = kg;
        s.strength = strength;
        s.iron = iron;
        s.trail = new Trail();
        s.trail.world = world;
        trails.add(s.trail);
        stars.add(s);
    }

    public void tick() {
        ticks++;
        List<FallingStarGame.Watcher> watchers = game.watchers();
        if (ticks % 20 == 0) for (FallingStarGame.Watcher w : watchers) chance(w);
        ears(watchers);
        for (Iterator<Star> i = stars.iterator(); i.hasNext();) if (!fly(i.next())) i.remove();
        for (Iterator<Trail> i = trails.iterator(); i.hasNext();) if (!bend(i.next(), watchers)) i.remove();
        for (Iterator<Landing> i = landings.iterator(); i.hasNext();) if (cool(i.next())) i.remove();
        for (News n; (n = laid.poll()) != null;) pickUp(n);
        if (ticks % 10 == 0) cores(watchers);
        carry();
    }

    /** A line every 2 minutes of night; one in 30 reaches the ground; one in 3000 is the big one. */
    private void chance(FallingStarGame.Watcher w) {
        if (!game.night(w.world()) || random.nextInt(120) != 0) return;
        int luck = random.nextInt(3000);
        double a = random.nextDouble() * 2 * Math.PI, far = 200 + random.nextDouble() * 1500;
        boolean iron = random.nextInt(4) == 0;
        fall(w.world(), w.x() + far * Math.cos(a), w.z() + far * Math.sin(a), luck == 0 ? 2e5 : luck <= 100 ? 300 : 0.1, luck == 0 ? 5e7 : 1e6 + random.nextDouble() * 6e6, iron);
    }

    /** Flight above 1 km/s is a path of this mod: what the air takes from it is given to the laws as heat along the way, and is heard as they carry it. */
    private boolean fly(Star s) {
        double v = Math.sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2]);
        double air = 1.2 * Math.exp(-s.at[1] / 8000);
        double r = Math.cbrt(s.kg / (s.iron ? IRON : STONE) * 0.75 / Math.PI);
        double slow = Math.exp(-0.5 * air * Math.PI * r * r * v / s.kg / 20);
        double lost = 0.5 * s.kg * v * v * (1 - slow * slow);
        for (int k = 0; k < 3; k++) { s.v[k] *= slow; s.at[k] += s.v[k] / 20; }
        s.kg -= Math.min(s.kg * 0.5, lost * 2e-8); // melts away: 2e-8 kg for each J
        for (int k = 0; k < 8; k++) s.trail.points.add(new double[] {s.at[0] - s.v[0] * k / 160, s.at[1] - s.v[1] * k / 160, s.at[2] - s.v[2] * k / 160, 0});
        game.head(s.world, s.at[0], s.at[1], s.at[2], lost * 20 * 0.1); // a tenth of it shines
        Place here = Place.of(s.world, null, s.at[0], s.at[1], s.at[2]);
        if (lost > 1e6) laws.give(Gift.at(here, 1, s.cause).heat(lost), 0);
        v *= slow;
        if (s.kg < 1 && v < 1500) return false; // burnt out: it was a pretty line
        if (air * v * v > s.strength) { burst(s, here); return false; }
        Reading below = laws.read(here);
        double ground = below.known() ? game.top(s.world, s.at[0], s.at[2]) : 64;
        if (s.at[1] > ground) return true;
        double back = (ground - s.at[1]) / -s.v[1];
        for (int k = 0; k < 3; k++) s.at[k] += s.v[k] * back;
        if (v * v * s.kg > 2e9) strike(s, v); else { s.v = new double[] {0, -Math.min(v, 300), 0}; s.at[1] += 20; scatter(s, 1); }
        return false;
    }

    /** It goes to pieces in three bursts, a third of a second apart; a tenth of its motion is set free in all. */
    private void burst(Star s, Place here) {
        double free = 0.05 * s.kg * (s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2]);
        for (int k = 0; k < 3; k++)
            laws.give(Gift.at(Place.of(s.world, null, here.x() + s.v[0] * k / 40, here.y() + s.v[1] * k / 40, here.z() + s.v[2] * k / 40), 1, s.cause).heat(free / 3), k * 0.35);
        scatter(s, 24);
    }

    /** The pieces are matter with a push: their way through wind and air, and what they hit, is the laws' part. Small ones are braked to 150 m/s at once (dark flight). */
    private void scatter(Star s, int pieces) {
        scatters.put(s.cause.id(), s.iron);
        double v = Math.sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2]), k = Math.min(1, 150 / v), left = Math.min(s.kg, 2000);
        for (int i = 0; i < pieces; i++) {
            double kg = i == pieces - 1 ? left : left * (0.05 + 0.25 * random.nextDouble());
            left -= kg;
            double along = i * 6.0 / Math.max(1, v); // the heavier, the further on
            Place at = Place.of(s.world, null, s.at[0] - s.v[0] * along + pieces * random.nextGaussian(), s.at[1] - s.v[1] * along, s.at[2] - s.v[2] * along + pieces * random.nextGaussian());
            laws.give(Gift.at(at, 0, s.cause).put(s.iron ? "iron" : "stone", kg).push(s.v[0] * k * kg, s.v[1] * k * kg, s.v[2] * k * kg), 0.05);
        }
    }

    /** All its motion goes into the ground at once; rim, layers, pool and wave follow from that. */
    private void strike(Star s, double v) {
        double joules = 0.5 * s.kg * v * v, tnt = joules / 4.184e6;
        double bowl = 0.55 * Math.pow(tnt, 1 / 3.4); // m, radius of a crater in soil for so many kg of TNT just under the ground
        double deep = Math.min(4, bowl / 5);
        Place under = Place.of(s.world, null, s.at[0], s.at[1] - deep, s.at[2]);
        boolean sea = laws.read(Place.of(s.world, null, s.at[0], s.at[1] + 1, s.at[2])).text("matter").contains("water");
        laws.give(Gift.at(under, 2, s.cause).heat(joules * 0.85), 0);
        // What stays as warmth in the floor: a tenth. To melt 1 m3 of sand takes about 2.5e9 J, so a 200 t stone glazes some 35 blocks.
        double melt = Math.max(1, Math.cbrt(joules * 0.1 / 2.5e9 * 0.75 / Math.PI));
        laws.give(Gift.at(Place.of(s.world, null, s.at[0], s.at[1] - bowl * 0.4, s.at[2]), melt, s.cause).heat(joules * 0.1).over(10), 2);
        if (sea) for (int i = 0; i < 16; i++) { // the ring: 270 t of water at each of 16 points, driven outwards with 15 m/s (est.)
            double a = i * Math.PI / 8, c = Math.cos(a), d = Math.sin(a);
            laws.give(Gift.at(Place.of(s.world, null, s.at[0] + bowl * c, s.at[1] + 3, s.at[2] + bowl * d), 4, s.cause).push(4e6 * c, 0, 4e6 * d), 0.2);
        }
        landings.add(new Landing(s.world, s.at[0], s.at[2], 1200, s.cause, ticks + 400));
    }

    /** When the earth has come down, the core lies in the middle, as a block of the game. */
    private boolean cool(Landing l) {
        if (ticks < l.due() || !laws.read(Place.of(l.world(), null, l.x(), 64, l.z())).known()) return false;
        double y = game.top(l.world(), l.x(), l.z()) + 1;
        core(l.world(), l.x(), y, l.z(), l.kelvin(), l.cause());
        return true;
    }

    private void core(String world, double x, double y, double z, double kelvin, Cause cause) {
        Place at = Place.of(world, null, x, y, z);
        double now = laws.read(at).get("warmth");
        game.setCore(world, x, y, z);
        laws.touched(at, at, cause);
        // Over 5 s, for heat at once would be a blast.
        laws.give(Gift.at(at, 0, cause).heat(CORE_HEAT * Math.max(0, kelvin - (Double.isNaN(now) ? 288 : now))).over(5), 0.05);
        cores.add(new Core(world, x, y, z));
        store();
    }

    private void store() {
        StringBuilder all = new StringBuilder();
        for (Core c : cores) all.append(c.world() + " " + c.x() + " " + c.y() + " " + c.z() + "\n");
        game.save("cores", all.toString());
    }

    private double warmth(Core c) { return laws.read(Place.of(c.world(), null, c.x(), c.y(), c.z())).get("warmth"); }

    private void cores(List<FallingStarGame.Watcher> watchers) {
        for (Core c : cores) {
            double k = warmth(c);
            if (k > 750) game.glow(c.world(), c.x(), c.y(), c.z(), k); // iron begins to glow red near 750 K
            if (k > 330) for (UUID p : game.touching(c.world(), c.x(), c.y(), c.z())) game.burnHand(p, k);
        }
        for (FallingStarGame.Watcher w : watchers) {
            Core near = null;
            double best = 24 * 24; // m: a compass is turned within 24 blocks (a rule of the game)
            for (Core c : cores) {
                double d = (c.x() - w.x()) * (c.x() - w.x()) + (c.z() - w.z()) * (c.z() - w.z());
                if (c.world().equals(w.world()) && d < best) { best = d; near = c; }
            }
            if (near != null) game.compass(w.id(), near.x(), near.z());
        }
        for (String world : watchers.stream().map(FallingStarGame.Watcher::world).distinct().toList())
            for (double[] stone : game.lodestones(world)) for (FallingStarGame.LooseIron i : game.looseIron(world)) {
                double x = stone[0] - i.x(), y = stone[1] - i.y(), z = stone[2] - i.z(), d = Math.sqrt(x * x + y * y + z * z);
                if (d < 0.8 || d > 10) continue;
                double n = Math.min(40, 200 / (d * d)) / d; // N on a lump of 1 kg: 8 N at 5 m (a rule of the game)
                laws.give(Gift.at(Place.of(world, null, i.x(), i.y(), i.z()), 0, Cause.of(MOD, i.id(), null).spares("blocks")).push(x * n, y * n, z * n).over(0.5), 0);
            }
    }

    /** Said before the game takes the block away. */
    public void take(UUID player, String world, double x, double y, double z) {
        for (Iterator<Core> i = cores.iterator(); i.hasNext();) {
            Core c = i.next();
            if (!c.world().equals(world) || Math.abs(c.x() - x) > 0.6 || Math.abs(c.y() - y) > 0.6 || Math.abs(c.z() - z) > 0.6) continue;
            double k = warmth(c);
            carried.put(player, new double[] {Double.isNaN(k) ? 288 : k});
            i.remove();
            store();
            return;
        }
    }

    /** He sets it down at home, on planks perhaps, as warm as it still is. */
    public void place(UUID player, String world, double x, double y, double z) {
        double[] k = carried.remove(player);
        core(world, x, y, z, k == null ? 288 : k[0], Cause.of(MOD, UUID.randomUUID(), player));
    }

    private void carry() {
        carried.forEach((player, k) -> {
            k[0] = 288 + (k[0] - 288) * Math.exp(-1 / (20 * COOLS));
            if (ticks % 20 == 0 && k[0] > 330) game.burnHand(player, k[0]);
        });
    }

    /** A piece came to rest: what lies there becomes a stone one can pick up. */
    private void pickUp(News n) {
        boolean iron = scatters.get(n.cause().id());
        String what = iron ? "iron" : "stone";
        double kg = laws.read(n.at()).get("lies/" + what);
        if (!(kg > 0.05)) return;
        laws.give(Gift.at(n.at(), 0, n.cause()).put(what, -kg), 0);
        game.dropStone(n.at().world(), n.at().x(), n.at().y() + 0.5, n.at().z(), kg, iron);
    }

    private void ears(List<FallingStarGame.Watcher> watchers) {
        for (FallingStarGame.Watcher w : watchers) {
            double now = laws.read(Place.of(w.world(), null, w.x(), w.y(), w.z())).get("pressure");
            if (Double.isNaN(now)) continue;
            Double before = lastPressure.put(w.id(), now);
            if (before != null && Math.abs(now - before) > 1 && !trails.isEmpty()) game.boom(w.id(), 20 * Math.log10(Math.abs(now - before) / 2e-5));
        }
    }

    /** The trail goes with the air. Where nobody can say how that moves, as the air over the nearest watcher, four times as fast at 1500 m and above. */
    private boolean bend(Trail t, List<FallingStarGame.Watcher> watchers) {
        double[] low = new double[3];
        for (FallingStarGame.Watcher w : watchers) if (w.world().equals(t.world)) {
            double[] a = laws.read(Place.of(w.world(), null, w.x(), w.y() + 100, w.z())).way("wind");
            if (!Double.isNaN(a[0])) { low = a; break; }
        }
        for (double[] p : t.points) {
            double[] w = laws.read(Place.of(t.world, null, p[0], p[1], p[2])).way("wind");
            double by = Math.min(4, 1 + p[1] / 500);
            for (int k = 0; k < 3; k++) p[k] += (Double.isNaN(w[0]) ? low[k] * by : w[k]) / 20;
            p[3] += 0.05;
        }
        t.points.removeIf(p -> p[3] > TRAIL_SECONDS);
        game.trail(t.world, t.points);
        return !t.points.isEmpty();
    }

    /** A player notes the way in which he saw it go down; from two notes on the lines are crossed. */
    public void note(UUID player) {
        double[] look = game.look(player);
        double flat = Math.hypot(look[0], look[2]);
        for (FallingStarGame.Watcher w : game.watchers()) if (w.id().equals(player) && flat > 0.01) sights.add(new double[] {w.x(), w.z(), look[0] / flat, look[2] / flat});
        double a = 0, b = 0, c = 0, e = 0, f = 0; // the point with the least distance to all lines
        for (double[] s : sights) {
            double nx = -s[3], nz = s[2], d = nx * s[0] + nz * s[1];
            a += nx * nx; b += nx * nz; c += nz * nz; e += nx * d; f += nz * d;
        }
        double det = a * c - b * b;
        game.chart(player, sights.size() < 2 || det < 0.01 ? "One line is not enough: note it from another place."
            : String.format(java.util.Locale.ROOT, "The lines cross near x %.0f, z %.0f.", (c * e - b * f) / det, (a * f - b * e) / det));
    }

    public void forgetNotes() { sights.clear(); }
}
