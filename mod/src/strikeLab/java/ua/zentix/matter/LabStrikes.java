package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.SiteAir;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.matter.OurLand;
import ua.zentix.incoming.client.matter.Struck;
import ua.zentix.incoming.client.matter.source.Buried;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Collapse;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The strikes of a lab run, from its settings: one, or a raid of {@code many=300} in {@code over=30} s within {@code radius=250} m, the first in the middle at once; {@code late=1}: the engine is told of each that much later, s.
 * What each gives is the game's ({@link Struck}); {@link #give(LabPlay)} plays them as the game does. The scenes that look into the engine itself step it with {@link #now}.
 */
final class LabStrikes {
    /** The words of a strike, those the game says of one ({@link Struck#words}) among them. */
    static final List<String> WORDS = List.of("weapon", "kg", "fuel", "under", "earth", "land", "ground", "high", "hob", "way", "raid", "open", "depth", "water", "soaked", "seed", "fires", "nuke", "inner", "wave", "e0", "e1", "late", "many", "radius", "over", "at");
    /** The strike; null: matter that is no charge's. */
    final @Nullable Struck struck;
    final MatterSource source;
    /** What was given so far: soot, fine, coarse, heat, mist, grains. */
    final double[] given = new double[6];
    final int many;
    private final LabWorld world; private final float base, hob; private final int first, last; private final boolean waves; private final float late;
    private final float[] places; private final double[] pent; private final String fires;

    /** The kind of ground a run asks for. */
    static Ground ground(Map<String, String> set) { return Ground.valueOf(set.getOrDefault("earth", set.getOrDefault("weapon", "").equals("water") ? "water" : set.getOrDefault("ground", "turf")).toUpperCase(Locale.ROOT)); }

    /** What lies round it: the wave lifts its dust. */
    static Ground land(Map<String, String> set) { return set.containsKey("land") ? Ground.valueOf(set.get("land").toUpperCase(Locale.ROOT)) : ground(set); }

    /** The strike the words tell of; what they leave out is as in an open field. Without a weapon a bare charge of {@code kg}. */
    static @Nullable Struck struck(Map<String, String> set, double kg, LabWorld world, float x, float base, float z) {
        String name = set.getOrDefault("weapon", set.containsKey("kg") || set.containsKey("fuel") || !set.containsKey("nuke") ? "charge" : "none"); double[] axis = {0, -1, 0}; Ground ground = ground(set);
        WeaponType w = switch (name) {
            case "none" -> null;
            // a cruise missile's fuel and explosive, but nothing flies on
            case "charge" -> WeaponType.MISSILE;
            case "shahed", "drone" -> { axis = new double[]{49, -86, 0}; yield WeaponType.DRONE; }
            case "missile" -> { axis = new double[]{1, -1, 0}; yield WeaponType.MISSILE; }
            case "water" -> { axis = new double[]{1, 0, 0}; yield WeaponType.MISSILE; }
            case "grad", "rocket" -> WeaponType.ROCKET;
            case "lancet", "loiter" -> WeaponType.LOITER;
            case "buster", "bunker" -> WeaponType.BUNKER;
            default -> null;
        };
        if (w == null && !name.equals("none") || set.containsKey("nuke")) return null;
        BuriedBlast under = null; String deep = set.getOrDefault("under", w == WeaponType.BUNKER ? WeaponType.BUNKER.spec().warheadTnt() + ":" + (ground == Ground.STONE ? 6 : 10) : "none");
        if (!deep.equals("none")) { String[] p = deep.split(":"); under = new BuriedBlast(Double.parseDouble(p[0]), Double.parseDouble(p[1])); }
        BlastSource of = w == null || under != null ? BlastSource.air(0) : name.equals("charge") ? new BlastSource(w, kg, 0, true, false) : BlastSource.of(w, false);
        of = new BlastSource(w, d(set, "kg", under != null ? under.airCharge(BlastSource.hole()) : of.chargeKg()), d(set, "fuel", of.fuelKg()), true, false);
        String[] v = set.getOrDefault("way", "").split(":"); Vec3 way = v.length == 3 ? new Vec3(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2])) : name.equals("charge") || under != null ? Vec3.ZERO : Struck.way(of, new Vec3(axis[0], axis[1], axis[2]));
        double high = d(set, "high", d(set, "hob", 0)), open = ground == Ground.WATER ? Double.POSITIVE_INFINITY : OurLand.open((i, k) -> world.height((float) Math.floor(x) + i + .5f, (float) Math.floor(z) + k + .5f) - base);
        return new Struck(of, under, ground, high, way, d(set, "raid", 0) > 0, d(set, "open", open), d(set, "depth", 0), d(set, "water", ground == Ground.WATER ? 20 : 0), d(set, "soaked", 0) > 0, Long.parseLong(set.getOrDefault("seed", "5")));
    }

    /** What is no charge's: ground that falls in or is thrown up, a burning substation, a nuclear wave. */
    private static MatterSource other(Map<String, String> set, Ground g) {
        double tnt = BlastSource.Explosive.TNT.freeCarbon(), hob = d(set, "hob", 0);
        if (set.containsKey("nuke")) return NuclearHaze.wave(f(set, "nuke", 15), hob, hob == 0, 20000, f(set, "inner", 60));
        return switch (set.get("weapon")) {
            case "collapse" -> Collapse.of(g, 400, 8, 9, 16);
            case "vent" -> Buried.vented(new BuriedBlast(2423, 40), tnt, g, BlastSource.hole(), 17);
            case "entry" -> Burst.thrown(g, ua.zentix.incoming.warhead.BunkerImpact.entryVolume(.8), 1.6, 18);
            case "oil" -> Fires.substation(120, 19);
            case String s -> throw new IllegalArgumentException("no weapon " + s);
        };
    }

    LabStrikes(Map<String, String> set, LabWorld world, boolean house) { this(set, world, house, at(set)[0], 0, at(set)[1]); }

    /** Over ground of height {@code base} at the engine's {@code x}, {@code z}. */
    LabStrikes(Map<String, String> set, LabWorld world, boolean house, float x, float base, float z) {
        this.world = world; this.base = base; fires = set.getOrDefault("fires", ""); struck = struck(set, house ? 50 : 150, world, x, base, z); source = struck != null ? struck.matter() : other(set, ground(set)); hob = struck != null && struck.ground() != Ground.WATER ? (float) struck.high() : 0;
        waves = source.wave() != null && f(set, "wave", 1) > 0; first = (int) f(set, "e0", 0); last = (int) Math.min(f(set, "e1", 99), source.emitters().size());
        late = f(set, "late", 0); many = (int) f(set, "many", 1); places = new float[3 * many]; pent = new double[many]; Random random = new Random(9);
        places[0] = x; places[1] = z;
        for (int k = 1; k < many; k++) {
            double r = f(set, "radius", 250) * Math.sqrt(random.nextDouble()), turn = random.nextDouble() * 2 * Math.PI;
            places[3 * k] = x + (float) (r * Math.cos(turn)); places[3 * k + 1] = z + (float) (r * Math.sin(turn)); places[3 * k + 2] = f(set, "over", 30) * k / many;
        }
    }

    /** Gives them to the game's {@link Matter}, each in its tick. The engine's zero is the world's {@code ox}, {@code oz}: a place of the world goes into the seeds. */
    void give(LabPlay play, int ox, int oz) {
        CloudModel fire = struck == null ? null : struck.under() != null ? CloudModel.buried(struck.source(), SiteAir.STANDARD, struck.ground() == Ground.WATER) : new CloudModel(struck.source(), SiteAir.STANDARD, struck.ground() == Ground.WATER, struck.high());
        for (int k = 0; k < many; k++) {
            double born = places[3 * k + 2]; Vec3 at = new Vec3(ox + (double) places[3 * k], base + hob, oz + (double) places[3 * k + 1]); long more = k;
            play.at(born + late, () -> {
                if (struck == null) { play.matter.add(part(source), at, base, born, 5 + more); return; }
                Struck s = new Struck(struck.source(), struck.under(), struck.ground(), struck.high(), struck.way(), struck.few() || Struck.few(play.matter, born, at, play.eye), struck.open(), struck.depth(), struck.water(), struck.soaked(), struck.seed() + more);
                s.give((m, where, over, seed, kept) -> play.matter.add(part(m), where, over, born, seed), at, base, fire);
            });
        }
        burn(play);
    }

    /** Fires beside a strike of a game, each {@code second:watts:soot a joule:radius:x:y:z:seconds}, as its log says them where every step is waited for: they are given anew every second. */
    private void burn(LabPlay play) {
        for (String of : fires.split(",")) {
            if (of.isEmpty()) continue; double[] v = java.util.Arrays.stream(of.split(":")).mapToDouble(Double::parseDouble).toArray();
            play.at(v[0], () -> play.matter.add(Fires.burning(v[1], v[2], v[3], v[7], 7), new Vec3(v[4], v[5], v[6]), v[5], v[0], 7).steady());
        }
    }

    /** What a run leaves of a source: some of its emitters ({@code e0=}, {@code e1=}), no wave. */
    private MatterSource part(MatterSource s) { return first == 0 && last >= source.emitters().size() && (waves || s.wave() == null) ? s : new MatterSource(s.emitters().subList(first, Math.min(last, s.emitters().size())), waves ? s.wave() : null); }

    /** Where the strikes are, {@code at=x:z}, m: the game's are anywhere in the coarsest bricks, of a kilometre, and what shows at their sides is not seen from the middle of one. */
    static float[] at(Map<String, String> set) { String[] p = set.getOrDefault("at", "0:0").split(":"); return new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1])}; }

    private static float f(Map<String, String> s, String k, float d) { return LabScenes.f(s, k, d); }
    private static double d(Map<String, String> s, String k, double d) { return s.containsKey(k) ? Double.parseDouble(s.get(k)) : d; }

    /** The waves already out at the engine's time: at the start the first one's, in a loaded state all that still run. */
    void begin(MatterEngine e) {
        if (!waves) return;
        for (int k = 0; k < many; k++) {
            float age = e.time() - places[3 * k + 2];
            if (age < (k == 0 ? 0 : 1e-4) || age > source.wave().end() || k == 0 && world.walls(places[0], base + hob, places[1]) >= MatterBlocks.INSIDE) continue;
            e.wave(source.wave(), places[3 * k], places[3 * k + 1], age, 5 + k);
        }
    }

    /** What the strikes give in the step of {@code dt} from the engine's time. */
    List<Release> now(MatterEngine e, float dt) { return now(e, e.time(), dt); }

    /** Whether at the time some strike is still in its first seconds (as {@code Matter.advance}). */
    boolean early(double at, float calm) {
        for (int k = 0; k < many; k++) { double age = at - places[3 * k + 2]; if (age > -.1 && age < Math.max(calm, waves ? source.wave().end() : 0)) return true; }
        return false;
    }

    List<Release> now(MatterEngine e, double at, float dt) {
        List<Release> now = new ArrayList<>();
        for (int k = 0; k < many; k++) {
            float x = places[3 * k], z = places[3 * k + 1], born = places[3 * k + 2], age = (float) (at - born);
            if (age + dt <= late + 1e-4 || age > source.end() && pent[k] <= Release.NONE) continue;
            // told late: what it owes comes at once, as in the game
            float from = age <= late + 1e-4 ? 0 : Math.max(age, 0);
            List<Release> of = new ArrayList<>();
            if (k > 0 && age < dt && waves && age <= 1e-4) e.wave(source.wave(), x, z, age, 5 + k);
            for (Emitter m : source.emitters().subList(first, last)) { Release r = Release.of(m, x, base + hob, z, from, age + dt); if (r != null) of.add(r); }
            pent[k] = Release.indoors(of, world, x, base + hob, z, pent[k], dt, age); now.addAll(of);
        }
        for (Release r : now) { Amounts a = r.amounts(); given[0] += a.soot(); given[1] += a.fine(); given[2] += a.coarse(); given[3] += a.heat(); given[4] += a.mist(); given[5] += a.grains(); }
        return now;
    }
}
