package clara;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;
import ua.zentix.laws.v1.Rule;

/** One nuclear bomb: light, silence, front, cloud, ash. */
public final class TheDeviceMod {
    /** What is needed of Minecraft. */
    public interface TheDeviceGame {
        /** y is that of the head. */
        record Body(UUID id, String world, double x, double y, double z, boolean player) {}
        /** Players everywhere, animals where loaded. */
        List<Body> living();
        /** A random handful of loaded crop blocks within the radius, as {x, y, z}. */
        List<double[]> someCrops(String world, double x, double z, double radius);
        /** y of the middle of the highest solid block of a column. */
        double top(String world, double x, double z);
        /** Solid blocks straight above this point. */
        int roof(String world, double x, double y, double z);
        /** Renderer: a small sun with hard shadows, as bright as noon at this distance. */
        void sun(String world, double x, double y, double z, double noonAt);
        void dust(String world, double x, double y, double z, double pascal);
        /** Renderer: puffs {x, y, z}, drawn beyond the view distance too. */
        void cloud(String world, List<double[]> puffs, double ageSeconds);
        void boom(UUID player, double decibel);
        void shake(UUID player, double metresPerSecond2);
        void lightsOut(String world, double x, double z, double radius);
        void sicken(UUID body, double sievertSoFar);
        void wither(String world, double[] crop);
        void removeBomb(String world, double x, double y, double z);
        void save(String key, String value);
        /** "" when nothing was saved. */
        String load(String key);
    }

    private static final String MOD = "thedevice";
    private static final String ASH = MOD + ":ash";
    /** 1 kt of TNT: 4.184e12 J. Small for a bomb, but a block is 1 m and people play within a few km. */
    private static final double YIELD = 4.184e12;
    /** Share that leaves as light: 0.35 in an air burst, about half of that on the ground (Glasstone and Dolan). */
    private static final double LIGHT = 0.18;
    /** Share in blast and hot air: about a half. */
    private static final double BLAST = 0.5;
    /** Soil carried up by a ground burst: about 0.3 kt per kt (est.). Half rises with the fireball, half sifts down later. */
    private static final double DUST = 3.0e5;
    private static final double SIFT_SECONDS = 7200;
    /** 1 kt of fission over 1 km2 gives about 75 Sv/h after an hour; there 0.3 kg of ash lie on a m2: 250 Sv/h for 1 kg/m2. */
    private static final double SIEVERT_PER_KG_S = 250.0 / 3600;
    /** A front of 1 kPa lifts loose dust that can be seen (est.). */
    private static final double DUST_PA = 1000;
    private static final int BEARINGS = 48;
    private static final double SEISMIC = 3000; // m/s in rock

    private final Laws laws;
    private final TheDeviceGame game;
    private final List<Blast> blasts = new ArrayList<>();
    private final Map<UUID, Double> lastPressure = new HashMap<>();
    private final Map<UUID, Double> dose = new HashMap<>();
    private long ticks;

    private static final class Blast {
        UUID id, player;
        String world;
        double x, y, z;
        long age;
        Cause cause;
        Deed sift;
        final double[] front = new double[BEARINGS];
        final List<double[]> puffs = new ArrayList<>();
    }

    public TheDeviceMod(Laws laws, TheDeviceGame game) {
        this.laws = laws;
        this.game = game;
        for (String line : game.load("blasts").split("\n")) {
            String[] f = line.split(" ");
            if (f.length != 11) continue;
            Blast b = blast(UUID.fromString(f[0]), f[1], num(f[2]), num(f[3]), num(f[4]), f[7].equals("-") ? null : UUID.fromString(f[7]));
            b.age = Long.parseLong(f[5]);
            Arrays.fill(b.front, FAR); // it passed long ago, or is lost with the restart
            puffs(b, num(f[8]), num(f[9]), num(f[10]), 80);
            for (Deed d : laws.deeds(MOD)) if (d.id().toString().equals(f[6])) b.sift = d; // it sleeps until tick() changes it
        }
    }

    private static final double FAR = 4000; // m; a 1 kt front is under 1 kPa there

    private static double num(String s) { return Double.parseDouble(s); }

    private Blast blast(UUID id, String world, double x, double y, double z, UUID player) {
        Blast b = new Blast();
        b.id = id;
        b.player = player;
        b.world = world;
        b.x = x;
        b.y = y;
        b.z = z;
        b.cause = Cause.of(MOD, id, player);
        blasts.add(b);
        return b;
    }

    private static void puffs(Blast b, double x, double y, double z, double spread) {
        for (int i = 0; i < 64; i++) { // points spread evenly over a ball (golden angle)
            double h = 1 - 2 * (i + 0.5) / 64, r = Math.sqrt(1 - h * h), a = i * 2.39996;
            b.puffs.add(new double[] {x + spread * r * Math.cos(a), y + spread * h, z + spread * r * Math.sin(a)});
        }
    }

    /** A player has set it off. */
    public void detonate(String world, double x, double y, double z, UUID player) {
        Blast b = blast(UUID.randomUUID(), world, x, y, z, player);
        Place middle = Place.of(world, null, x, y, z);
        game.removeBomb(world, x, y, z);
        laws.touched(middle, middle, b.cause);
        // The light pulse of 1 kt is 80 % out after about 0.4 s. 3 m: the fireball within its first tick.
        laws.give(Gift.at(middle, 3, b.cause).light(LIGHT * YIELD).over(0.4), 0);
        laws.give(Gift.at(middle, 3, b.cause).put(ASH, DUST / 2).heat(BLAST * YIELD), 0);
        // Strong shaking: 0.3 g within 300 m, 0.05 g within 1 km (est. for 1 kt on the surface). Rules add up, so the inner one adds the rest.
        laws.hold(Rule.at(middle, 1000, b.cause).plus("ground", 0.5, 0, 0).over(3));
        laws.hold(Rule.at(middle, 300, b.cause).plus("ground", 2.5, 0, 0).over(3));
        game.lightsOut(world, x, z, 3000); // electromagnetic pulse of a ground burst: some km
        puffs(b, x, y + 20, z, 20);
    }

    public void tick() {
        ticks++;
        ears();
        for (Blast b : blasts) {
            b.age++;
            double s = b.age / 20.0;
            if (s < 2) game.sun(b.world, b.x, b.y + 15, b.z, 5000 * Math.min(1, 0.4 / s)); // 0.18 kt of light in 0.4 s is 1 kW/m2 at some 12 km; held back for the eye
            tremor(b, s);
            front(b);
            if (s < 1200) drift(b, s);
            sift(b, s);
            if (b.age % 100 == 0) ash(b, s);
        }
        if (ticks % 200 == 0) store();
    }

    /** What reaches an ear is what the laws say is there; the game only has to play it. */
    private void ears() {
        for (TheDeviceGame.Body body : game.living()) {
            if (!body.player() || blasts.isEmpty()) continue;
            double now = laws.read(Place.of(body.world(), null, body.x(), body.y(), body.z())).get("pressure");
            if (Double.isNaN(now)) continue;
            Double before = lastPressure.put(body.id(), now);
            double jump = before == null ? 0 : Math.abs(now - before);
            if (jump > 2) game.boom(body.id(), 20 * Math.log10(jump / 2e-5)); // from 2 Pa: 100 dB
        }
    }

    private void tremor(Blast b, double s) {
        for (TheDeviceGame.Body body : game.living()) {
            if (!body.player() || !body.world().equals(b.world)) continue;
            double d = dist(b, body), since = s - d / SEISMIC;
            if (since > 0 && since < 3) game.shake(body.id(), Math.min(3, 900 / (d + 1)) * (1 - since / 3)); // same 0.3 g at 300 m
        }
    }

    private static double dist(Blast b, TheDeviceGame.Body p) {
        return Math.sqrt((p.x() - b.x) * (p.x() - b.x) + (p.y() - b.y) * (p.y() - b.y) + (p.z() - b.z) * (p.z() - b.z));
    }

    /** Nobody tells when a front crosses open ground, so it is looked for, along 48 lines, just ahead of where it was. */
    private void front(Blast b) {
        for (int i = 0; i < BEARINGS; i++) {
            double a = 2 * Math.PI * i / BEARINGS, c = Math.cos(a), d = Math.sin(a), found = -1, pa = 0;
            if (b.front[i] >= FAR) continue;
            int steps = b.age < 10 ? 40 : 8; // 10 m each: it starts many times faster than sound (17 m a tick)
            for (int k = 1; k <= steps; k++) {
                double r = b.front[i] + k * 10, x = b.x + r * c, z = b.z + r * d;
                Reading there = laws.read(Place.of(b.world, null, x, game.top(b.world, x, z) + 1.5, z));
                if (!there.known()) { found = Math.max(found, b.front[i] + 17); break; }
                if (there.get("pressure") > DUST_PA) { found = r; pa = there.get("pressure"); }
            }
            if (found < 0) continue;
            b.front[i] = found;
            double x = b.x + found * c, z = b.z + found * d;
            if (pa > 0) game.dust(b.world, x, game.top(b.world, x, z) + 1, z, pa);
        }
    }

    /** The cloud is drawn by points that go with the air of the laws: its rising, its rolling and its leaning are theirs. */
    private void drift(Blast b, double s) {
        double[] sum = new double[3];
        int known = 0;
        double[][] ways = new double[b.puffs.size()][];
        for (int i = 0; i < ways.length; i++) {
            double[] p = b.puffs.get(i);
            double[] w = laws.read(Place.of(b.world, null, p[0], p[1], p[2])).way("wind");
            if (Double.isNaN(w[0])) continue;
            ways[i] = w;
            known++;
            for (int k = 0; k < 3; k++) sum[k] += w[k];
        }
        if (known == 0) { game.cloud(b.world, b.puffs, s); return; }
        for (int i = 0; i < ways.length; i++) {
            double[] w = ways[i] != null ? ways[i] : new double[] {sum[0] / known, sum[1] / known, sum[2] / known};
            for (int k = 0; k < 3; k++) b.puffs.get(i)[k] += w[k] / 20;
        }
        game.cloud(b.world, b.puffs, s);
    }

    private static double[] heart(Blast b) {
        double[] m = new double[3];
        for (double[] p : b.puffs) for (int k = 0; k < 3; k++) m[k] += p[k] / b.puffs.size();
        return m;
    }

    /** The fine half leaves the cloud for two hours, wherever the cloud is by then. */
    private void sift(Blast b, double s) {
        if (s > SIFT_SECONDS) {
            if (b.sift != null) { b.sift.end(); b.sift = null; }
            return;
        }
        if (s < 120 || b.sift != null && b.age % 200 != 0) return; // the cloud of 1 kt stands after a few minutes
        double[] m = heart(b);
        Gift gift = Gift.at(Place.of(b.world, null, m[0], m[1], m[2]), 60, b.cause).put(ASH, DUST / 2 / (SIFT_SECONDS - 120)).steady();
        if (b.sift == null) b.sift = laws.give(gift, 0); else b.sift.change(gift);
    }

    /** Dose: the kg that lie there, by the decay of fission ash (t to the power of -1.2, t in hours). */
    private void ash(Blast b, double s) {
        double decay = Math.pow(Math.max(s, 60) / 3600, -1.2);
        for (TheDeviceGame.Body body : game.living()) {
            if (!body.world().equals(b.world)) continue;
            double roof = game.roof(b.world, body.x(), body.y(), body.z());
            double rate = lies(b.world, body.x(), body.z()) * SIEVERT_PER_KG_S * decay * Math.pow(2, -7 * roof); // earth halves it every 0.14 m
            if (rate > 0) game.sicken(body.id(), dose.merge(body.id(), rate * 5, Double::sum));
        }
        double[] m = heart(b);
        for (double[] crop : game.someCrops(b.world, (b.x + m[0]) / 2, (b.z + m[2]) / 2, 2000))
            if (lies(b.world, crop[0], crop[2]) * SIEVERT_PER_KG_S * decay * 3600 > 5) game.wither(b.world, crop); // 5 Sv/h (est.)
    }

    private double lies(String world, double x, double z) {
        double kg = laws.read(Place.of(world, null, x, game.top(world, x, z), z)).get("lies/" + ASH);
        return Double.isNaN(kg) ? 0 : kg;
    }

    private void store() {
        StringBuilder all = new StringBuilder();
        for (Blast b : blasts) {
            double[] m = heart(b);
            all.append(b.id + " " + b.world + " " + b.x + " " + b.y + " " + b.z + " " + b.age + " " + (b.sift == null ? "-" : b.sift.id()) + " "
                + (b.player == null ? "-" : b.player) + " " + m[0] + " " + m[1] + " " + m[2] + "\n");
        }
        game.save("blasts", all.toString());
    }
}
