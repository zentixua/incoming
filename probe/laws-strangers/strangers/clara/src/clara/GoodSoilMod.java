package clara;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Rule;

/**
 * Ground with a memory: one {@link Soil} for the top block of each column that was ever worked, walked or watered.
 * What the ground remembers and how things grow is this mod's. Water on the ground, earth on its way and what breaks is the laws'.
 */
public final class GoodSoilMod {
    /** What is needed of Minecraft. */
    public interface GoodSoilGame {
        record Animal(UUID id, double x, double y, double z, boolean hungry) {}
        /** Animals that lean on a fence block: where it is, which way, how many. */
        record Crowd(double x, double y, double z, double dx, double dz, int heads) {}
        /** One world this mod works in. */
        String world();
        /** mm of rain in an hour, here and now; 0 under a roof. */
        double rain(int x, int z);
        /** 0 at dawn, 0.5 at noon, 1 at dusk; below 0 at night. */
        double day();
        /** Something that stops light stands at this point. */
        boolean opaque(double x, double y, double z);
        /** 0 to 1: how much roots, hedges or plants hold this block of soil. */
        double roots(int x, int y, int z);
        List<Animal> animals();
        List<Crowd> crowdsAtFences();
        void walkTo(UUID animal, double x, double y, double z);
        /** height and green 0 to 1, lean in blocks. */
        void showCrop(int x, int y, int z, double height, double green, double leanX, double leanZ);
        void showFruit(int x, int y, int z, double amount);
        void removeCrop(int x, int y, int z);
        void track(double x, double y, double z);
        /** "farmland", "dirt_path", "mud", "dirt", "air". */
        void setGround(int x, int y, int z, String block);
        void save(String key, String value);
        String load(String key);
    }

    private static final String MOD = "goodsoil";
    /** kg of water a block of loam can hold (40 % pores), and what it keeps against its weight. */
    private static final double FULL = 400, KEEPS = 100;
    /** m/s: loam lets 1e-5 to 1e-4 through; a day here has 20 minutes, 72 times fewer, so 5e-3. */
    private static final double LETS_THROUGH = 5e-3;
    private static final int PASS = 100;           // ticks between two looks at the field
    private static final double SECONDS = PASS / 20.0;
    private static final double DRINKS = 6.0 / 1200; // kg/s: 6 mm a day
    private static final double SOIL = 1300;       // kg in a block of earth
    private static final double TREAD_HARD = 150;  // passes of a man until grass is gone (trampling trials: 100 to 250)
    private static final Set<String> HEALERS = Set.of("clover", "beans");

    private final Laws laws;
    private final GoodSoilGame game;
    private final Map<Long, Soil> field = new HashMap<>();
    private final Map<UUID, Long> animalAt = new HashMap<>();
    private final Cause cause;
    private long ticks;

    private static final class Soil {
        int x, y, z;
        double rich = 1, water = 200, tread, dung, lost, flow;
        boolean bog;
        String last = "-", crop = "-";
        double grown, bees, sun, leanX, leanZ;
        int looks;
        Deed slack;
    }

    public GoodSoilMod(Laws laws, GoodSoilGame game) {
        this.laws = laws;
        this.game = game;
        cause = Cause.of(MOD, UUID.nameUUIDFromBytes((MOD + game.world()).getBytes(java.nio.charset.StandardCharsets.UTF_8)), null);
        for (Deed d : laws.deeds(MOD)) d.end(); // the slack soil of the last run is found again below
        for (String line : game.load("field").split("\n")) {
            String[] f = line.split(" ");
            if (f.length != 12) continue;
            Soil s = soil(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]));
            s.rich = Double.parseDouble(f[3]);
            s.water = Double.parseDouble(f[4]);
            s.tread = Double.parseDouble(f[5]);
            s.dung = Double.parseDouble(f[6]);
            s.lost = Double.parseDouble(f[7]);
            s.last = f[8];
            s.crop = f[9];
            s.grown = Double.parseDouble(f[10]);
            s.bees = Double.parseDouble(f[11]);
        }
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }

    private Soil soil(int x, int y, int z) {
        Soil s = field.computeIfAbsent(key(x, z), k -> new Soil());
        s.x = x;
        s.y = y;
        s.z = z;
        return s;
    }

    private Place place(Soil s, double up) { return Place.of(game.world(), null, s.x + 0.5, s.y + 0.5 + up, s.z + 0.5); }

    /** False: nothing sprouts here. y is that of the ground. */
    public boolean plant(int x, int y, int z, String crop) {
        Soil s = soil(x, y, z);
        if (hard(s) || s.bog) return false;
        s.crop = crop;
        s.grown = s.bees = s.sun = s.leanX = s.leanZ = 0;
        s.looks = 0;
        return true;
    }

    /** Returns how much is brought in, 1 for a full crop; the ground remembers it. */
    public double harvest(int x, int y, int z) {
        Soil s = soil(x, y, z);
        double yield = s.grown * look(s) * (0.3 + 0.7 * Math.min(1, s.bees / 8)); // 8 visits set all the fruit; wind and chance alone a third
        if (HEALERS.contains(s.crop)) s.rich = Math.min(1.2, s.rich + 0.4);
        else s.rich = Math.max(0.2, s.rich - (s.crop.equals(s.last) ? 0.2 : 0.07));
        s.rich = Math.min(1.5, s.rich + s.dung); // dung is ripe for the next crop
        s.dung = 0;
        s.last = s.crop;
        s.crop = "-";
        return yield;
    }

    public void dig(int x, int y, int z) {
        Soil s = soil(x, y, z);
        s.tread = 0;
        ground(s, "farmland");
    }

    /** Each step on the ground, of men and beasts. */
    public void step(int x, int y, int z, double kg) {
        Soil s = soil(x, y, z);
        boolean before = hard(s);
        s.tread += kg / 80;
        if (!before && hard(s)) {
            if (!s.crop.equals("-")) { s.crop = "-"; game.removeCrop(x, y + 1, z); }
            ground(s, "dirt_path");
        }
    }

    private static boolean hard(Soil s) { return s.tread > TREAD_HARD; }

    private void ground(Soil s, String block) {
        game.setGround(s.x, s.y, s.z, block);
        laws.touched(place(s, 0), place(s, 0), cause);
    }

    /** A bucket or a ditch: the water is put on the ground, over some seconds; where it runs is the laws' part, what soaks in is taken up in {@link #tick}. */
    public void water(int x, int y, int z, double kg, double seconds) {
        Soil s = soil(x, y, z);
        laws.give(Gift.at(place(s, 1), 0, cause).put("water", kg).over(seconds), 0);
    }

    public void beeVisits(int x, int y, int z) { soil(x, y, z).bees++; }

    public void tick() {
        ticks++;
        if (ticks % 20 == 0) fences();
        if (ticks % 20 == 10) graze();
        if (ticks % PASS != 0) return;
        List<Soil> all = new ArrayList<>(field.values());
        for (Soil s : all) soak(s);
        for (Soil s : all) seep(s);
        for (Soil s : all) { s.water = Math.max(0, s.water + s.flow); s.flow = 0; }
        for (Soil s : all) { wet(s); wash(s); grow(s); }
        if (ticks % 6000 == 0) store();
    }

    /** Rain, and what the laws say lies on the ground, goes in as fast as the ground lets it; a hard path takes a tenth. */
    private void soak(Soil s) {
        double lets = LETS_THROUGH * 1000 * SECONDS * (hard(s) ? 0.1 : 1);
        double rain = game.rain(s.x, s.z) / 3600 * SECONDS, room = Math.max(0, FULL - s.water);
        double lies = laws.read(place(s, 0)).get("lies/water");
        double ponded = Double.isNaN(lies) ? 0 : lies;
        double in = Math.min(room, Math.min(lets, ponded + rain));
        s.water += in;
        double fromPond = Math.min(ponded, Math.max(0, in - rain)), runs = rain - Math.min(rain, in);
        if (fromPond > 0.01) laws.give(Gift.at(place(s, 1), 0, cause).put("water", -fromPond), 0);
        if (runs > 0.01) laws.give(Gift.at(place(s, 1), 0, cause).put("water", runs), 0);
        s.lost += (runs + ponded * 0.2) * steep(s) * (1 - game.roots(s.x, s.y, s.z)) * 2; // kg of earth that running water takes with it (est.)
    }

    /** Blocks down to the lowest neighbour that is known, 0 on the flat. */
    private double steep(Soil s) { Soil d = down(s); return d == null ? 0 : Math.min(3, s.y - d.y); }

    private Soil down(Soil s) {
        Soil best = null;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            Soil n = field.get(key(s.x + d[0], s.z + d[1]));
            if (n != null && n.y < s.y && (best == null || n.y < best.y)) best = n;
        }
        return best;
    }

    /** Darcy: water above what the soil keeps goes to where weight and wetness draw it. */
    private void seep(Soil s) {
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            Soil n = field.get(key(s.x + d[0], s.z + d[1]));
            if (n == null) continue;
            double head = s.y + s.water / FULL - n.y - n.water / FULL;
            if (head <= 0 || s.water <= KEEPS) continue;
            double kg = LETS_THROUGH * 1000 * SECONDS * Math.min(1, head) * (s.water - KEEPS) / (FULL - KEEPS);
            kg = Math.min(kg, Math.min((s.water - KEEPS) / 4, Math.max(0, FULL - n.water) / 4));
            s.flow -= kg;
            n.flow += kg;
        }
        s.flow -= (s.crop.equals("-") ? 0.3 : 1) * DRINKS * SECONDS;
    }

    /** Full of water it is a bog, and soaked bare earth on a slope has half of its hold. */
    private void wet(Soil s) {
        if (!s.bog && s.water > 0.95 * FULL && steep(s) == 0) { s.bog = true; ground(s, "mud"); }
        else if (s.bog && s.water < 0.7 * FULL) { s.bog = false; ground(s, hard(s) ? "dirt_path" : "dirt"); }
        boolean slack = s.water > 0.9 * FULL && steep(s) >= 1 && game.roots(s.x, s.y, s.z) < 0.5;
        if (slack && s.slack == null) s.slack = laws.hold(Rule.at(place(s, 0), 0, cause).times("shear", 0.5));
        else if (!slack && s.slack != null) { s.slack.end(); s.slack = null; }
    }

    /** When a block's worth of earth is washed loose, the block goes and its earth is given to the laws, moving downhill: where it settles is theirs. */
    private void wash(Soil s) {
        Soil d = down(s);
        if (s.lost < SOIL / 20 || d == null) return; // a gully of one block stands for 20 years of a real one
        s.lost = 0;
        if (!s.crop.equals("-")) { s.crop = "-"; game.removeCrop(s.x, s.y + 1, s.z); }
        ground(s, "air");
        laws.give(Gift.at(place(s, 0), 0, cause).put("dirt", SOIL).push((d.x - s.x) * 2 * SOIL, 0, (d.z - s.z) * 2 * SOIL), 0.05); // 2 m/s, a mud stream
        s.y--;
        s.rich = Math.max(0.2, s.rich - 0.3); // the good earth was on top
    }

    private double look(Soil s) {
        double wet = s.water < 60 ? s.water / 60 : s.water > 380 ? 0.2 : 1;
        return Math.min(1, s.rich) * wet * (s.looks == 0 ? 1 : Math.min(1, 1.3 * s.sun / s.looks));
    }

    private void grow(Soil s) {
        if (s.crop.equals("-")) return;
        double day = game.day();
        if (day >= 0) light(s, day);
        s.grown = Math.min(1, s.grown + look(s) * SECONDS / 3600); // three days to ripeness
        double n = Math.max(1, s.looks);
        game.showCrop(s.x, s.y + 1, s.z, s.grown * (0.4 + 0.6 * look(s)), Math.min(1, s.rich), 0.4 * s.leanX / n, 0.4 * s.leanZ / n);
        game.showFruit(s.x, s.y + 1, s.z, s.grown * (0.3 + 0.7 * Math.min(1, s.bees / 8)));
    }

    /** Is the sun hidden from here now? And from which sides does the sky look in: a plant leans that way. */
    private void light(Soil s, double day) {
        double a = Math.PI * day, strong = Math.sin(a);
        boolean lit = free(s, Math.cos(a), Math.max(0.1, strong), 0.2);
        s.looks++;
        s.sun += lit ? 1 : 0.25; // a clear sky without the sun gives about a quarter
        for (int i = 0; i < 4; i++) {
            double dx = i == 0 ? 1 : i == 1 ? -1 : 0, dz = i == 2 ? 1 : i == 3 ? -1 : 0;
            if (free(s, dx, 1, dz)) { s.leanX += dx / 2; s.leanZ += dz / 2; }
        }
    }

    private boolean free(Soil s, double dx, double dy, double dz) {
        double n = Math.sqrt(dx * dx + dy * dy + dz * dz);
        for (double r = 1.5; r < 48; r += 0.9) if (game.opaque(s.x + 0.5 + dx / n * r, s.y + 1.5 + dy / n * r, s.z + 0.5 + dz / n * r)) return false;
        return true;
    }

    /** A cow leans with about 500 N. Whether the fence bears it is for the laws to say. */
    private void fences() {
        for (GoodSoilGame.Crowd c : game.crowdsAtFences()) {
            double newton = 500.0 * c.heads();
            laws.give(Gift.at(Place.of(game.world(), null, c.x(), c.y(), c.z()), 0, cause.spares("creatures")).push(c.dx() * newton, 0, c.dz() * newton).over(1), 0);
        }
    }

    private void graze() {
        for (GoodSoilGame.Animal a : game.animals()) {
            int x = (int) Math.floor(a.x()), z = (int) Math.floor(a.z());
            Soil here = field.get(key(x, z));
            Long last = animalAt.put(a.id(), key(x, z));
            if (here != null && (last == null || last != key(x, z))) {
                game.track(a.x(), here.y + 1, a.z());
                step(x, here.y, z, 400);
                if (Math.floorMod(a.id().hashCode() + ticks / 20, 60) == 0) here.dung = Math.min(0.5, here.dung + 0.25);
            }
            if (!a.hungry()) continue;
            Soil best = null;
            double near = 16 * 16; // m: how far it sees food
            for (Soil s : field.values()) {
                double d = (s.x + 0.5 - a.x()) * (s.x + 0.5 - a.x()) + (s.z + 0.5 - a.z()) * (s.z + 0.5 - a.z());
                if (!s.crop.equals("-") && s.grown > 0.1 && d < near) { near = d; best = s; }
            }
            if (best == null) continue;
            if (near > 1.5) game.walkTo(a.id(), best.x + 0.5, best.y + 1, best.z + 0.5);
            else { best.crop = "-"; best.grown = 0; game.removeCrop(best.x, best.y + 1, best.z); }
        }
    }

    public void store() {
        StringBuilder all = new StringBuilder();
        for (Soil s : field.values())
            all.append(String.format(Locale.ROOT, "%d %d %d %.3f %.1f %.1f %.2f %.1f %s %s %.3f %.0f\n", s.x, s.y, s.z, s.rich, s.water, s.tread, s.dung, s.lost, s.last, s.crop, s.grown, s.bees));
        game.save("field", all.toString());
    }
}
