package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.model.FuelPool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The strikes of a lab run, from its settings: one, or a raid of {@code many=300} in {@code over=30} s within {@code radius=250} m, the first in the middle at once; {@code late=1}: the engine is told of each that much later, s. */
final class LabStrikes {
    final MatterSource source;
    /** What was given so far: soot, fine, coarse, heat, mist, grains. */
    final double[] given = new double[6];
    final int many;
    private final LabWorld world; private final float hob; private final int first, last; private final boolean waves; private final float late;
    private final float[] places; private final double[] pent;

    /** The kind of ground a run asks for. */
    static Ground ground(Map<String, String> set) { return Ground.valueOf(set.getOrDefault("ground", "turf").toUpperCase(java.util.Locale.ROOT)); }

    LabStrikes(Map<String, String> set, LabWorld world, boolean house) {
        Ground ground = ground(set);
        this.world = world; hob = f(set, "hob", 0); String weapon = set.get("weapon"); float kg = f(set, "kg", house ? 50 : 150);
        // a cruise missile's charge and fuel by default; the lab's ground is y = 0
        source = set.containsKey("nuke") ? NuclearHaze.wave(f(set, "nuke", 15), hob, hob == 0, 20000, f(set, "inner", 60)) : weapon != null ? LabScenes.strike(weapon, ground)
                : Burst.of(new Charge(kg, f(set, "carbon", 0), FuelPool.Fuel.JP10, f(set, "fuel", 0)), ground, hob, f(set, "fly", 0), 0, 0, (long) f(set, "seed", 5));
        waves = source.wave() != null && f(set, "wave", 1) > 0; first = (int) f(set, "e0", 0); last = (int) Math.min(f(set, "e1", 99), source.emitters().size());
        late = f(set, "late", 0); many = (int) f(set, "many", 1); places = new float[3 * many]; pent = new double[many]; Random random = new Random(9);
        float[] at = at(set); places[0] = at[0]; places[1] = at[1];
        for (int k = 1; k < many; k++) {
            double r = f(set, "radius", 250) * Math.sqrt(random.nextDouble()), turn = random.nextDouble() * 2 * Math.PI;
            places[3 * k] = at[0] + (float) (r * Math.cos(turn)); places[3 * k + 1] = at[1] + (float) (r * Math.sin(turn)); places[3 * k + 2] = f(set, "over", 30) * k / many;
        }
    }

    /** Where the strikes are, {@code at=x:z}, m: the game's are anywhere in the coarsest bricks, of a kilometre, and what shows at their sides is not seen from the middle of one. */
    static float[] at(Map<String, String> set) { String[] p = set.getOrDefault("at", "0:0").split(":"); return new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1])}; }

    private static float f(Map<String, String> s, String k, float d) { return LabScenes.f(s, k, d); }

    /** The waves already out at the engine's time: at the start the first one's, in a loaded state all that still run. */
    void begin(MatterEngine e) {
        if (!waves) return;
        for (int k = 0; k < many; k++) {
            float age = e.time() - places[3 * k + 2];
            if (age < (k == 0 ? 0 : 1e-4) || age > source.wave().end() || k == 0 && world.walls(0, hob, 0) >= MatterBlocks.INSIDE) continue;
            e.wave(source.wave(), places[3 * k], places[3 * k + 1], age, 5 + k);
        }
    }

    /** What the strikes give in the step of {@code dt} from the engine's time. */
    List<Release> now(MatterEngine e, float dt) { return now(e, e.time(), dt); }

    /** Whether at the time some strike is still in its first seconds ({@code Matter.advance}). */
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
            for (Emitter m : source.emitters().subList(first, last)) { Release r = Release.of(m, x, hob, z, from, age + dt); if (r != null) of.add(r); }
            pent[k] = Release.indoors(of, world, x, hob, z, pent[k], dt); now.addAll(of);
        }
        for (Release r : now) { Amounts a = r.amounts(); given[0] += a.soot(); given[1] += a.fine(); given[2] += a.coarse(); given[3] += a.heat(); given[4] += a.mist(); given[5] += a.grains(); }
        return now;
    }
}
