package ua.zentix.incoming.client.nuclear;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.Blowout;
import ua.zentix.incoming.nuclear.model.PulseIgnition;
import ua.zentix.incoming.nuclear.model.ThermalModel;

import java.util.ArrayList;
import java.util.List;

/**
 * Where and how much burns after detonation — client model for burning-city sound and secondary explosions (the server places
 * the fire itself; the client sees only what burns in local chunks). Rings of width {@link #RING} around ground zero: in each ring
 * light ignites fuel with the server's law ({@code RuinPlanner.kindling}: {@link #chance}, q is light on the ground, fading at the ruin
 * edge); {@link #SHARE} of fueled columns hold a fire. Which ground holds fuel (cured grass, buildings, not green turf) the model does not
 * know: it counts as if all did, and the comparison with local chunks weighs it by the storm's terrain survey ({@code FireStorm#fuelAt}).
 * Fire starts with the flash (server flash layer, {@code FlashScorch}: each location when light reaches the ignition threshold there,
 * {@link Detonation#flashTicks}); on arrival, the wave blows out a share ({@link Blowout}, {@link #keep}). The server fire limit per detonation ({@link #MAX_FIRES})
 * counts what burns after the wave ({@code RuinPlan.light}): only fire the wave will not blow out counts; the flash
 * layer keeps igniting while this count is below the limit, and ignites removable fire without counting it. The model cuts rings from ground zero with the same count
 * as the layer: the same amount ignited out to the same ring (before the wave, including what it will blow out: at 2 psi and above near ground zero, twice
 * the limit); the wave then leaves what the layer would have left without ruins. The model has no knowledge of ruins — its known
 * limitation, as is what the fire does next by the library's law (it spreads, burns houses down): ruins beyond the ring where
 * the layer hit its limit and ignited nothing start their own fires. After the wave in a city, the server also has fires beyond the model's last
 * ring (beyond ~146 blocks for a 15 kt airburst), while the model is empty there; near the player this is corrected by
 * {@link ua.zentix.incoming.client.fx.FireWatch} (actual local-chunk fire) and {@code NukeAfter.trust}; not at distance. Later burning follows
 * {@link #envelope}: it grows for {@link #RISE} ticks from
 * ignition, then decays with time constant {@link #TAU}. The client checks actual nearby fire against local chunks
 * ({@link ua.zentix.incoming.client.fx.FireWatch}).
 */
final class FireField {
    /** Ring width, blocks. */
    static final double RING = 32;
    /** Fraction of fueled columns that burn (est.). */
    static final double SHARE = 0.6;
    /** Default server post-wave fires per detonation ({@code fires_per_detonation}); the client does not know the server's custom value. */
    static final int MAX_FIRES = 20_000;
    /** Fire growth time, ticks. */
    static final double RISE = 20 * 20;
    /** And decay time, ticks: grass and dirt burn out in seconds, houses and forest in minutes. */
    static final double TAU = 5 * 60 * 20;
    /** Light marks fade at the ruin edge over this fraction of radius ({@code RuinPlanner.edge}). */
    private static final double EDGE_FADE = 0.2;

    final Detonation d;
    /** Flash-ignited fires in a ring, including those blown out by the wave ({@link #MAX_FIRES} caps those that remain). */
    final double[] lit;
    /** Share not blown out by the wave ({@link Blowout#keep}). */
    final double[] keep;
    /** Post-wave fires in a ring ({@link #lit} × {@link #keep}): what burns later; total capped at {@link #MAX_FIRES}. */
    final double[] fires;
    /**
     * Flash ignition of a ring and front arrival at ground in its middle (slant range from the detonation point: an airburst
     * wave reaches the ground below it after a second, while light arrives immediately), ticks since detonation.
     */
    final double[] ignite, arrival;
    /** Total post-wave fires. */
    final double total;
    /** Points of each ring its fire is heard from, x and z in turn, blocks from the burst: {@link #ARC} apart. */
    final double[][] points;
    /** Model points per ring: this many blocks apart around the circumference. */
    private static final double ARC = 64;

    FireField(Detonation d) {
        this.d = d;
        int rings = (int) Math.ceil(d.ruinRadius() / RING);
        double[] l = new double[rings], k = new double[rings], f = new double[rings], ig = new double[rings], at = new double[rings];
        double after = 0;
        for (int i = 0; i < rings; i++) {
            double r = radius(i);
            at[i] = d.arrivalTicks(Math.hypot(r, d.burst().y - d.groundY()));
            k[i] = 1;
            double places = after < MAX_FIRES ? candidates(d, i) : 0;
            if (places <= 0) continue;
            k[i] = keepAt(d, i);
            // server counts only fires not blown out: the ring filling it receives the remaining count and removable fires between them
            f[i] = Math.min(MAX_FIRES - after, places * k[i]);
            l[i] = f[i] / k[i];
            ig[i] = d.flashTicks(d.fluence(new Vec3(d.burst().x + r, d.groundY() + 1, d.burst().z)), ThermalModel.ignite(d.yieldKt()));
            after += f[i];
        }
        this.lit = l;
        this.keep = k;
        this.fires = f;
        this.ignite = ig;
        this.arrival = at;
        this.total = after;
        this.points = new double[rings][];
        for (int i = 0; i < rings; i++) if (l[i] > 0) points[i] = around(i);
    }

    private static double[] around(int ring) {
        double r = radius(ring), offset = ring * 0.618;
        int n = (int) Math.max(8, Math.min(96, Math.ceil(2 * Math.PI * r / ARC)));
        double[] at = new double[2 * n];
        for (int j = 0; j < n; j++) {
            double ang = 2 * Math.PI * (j + 0.5) / n + offset;
            at[2 * j] = Math.cos(ang) * r;
            at[2 * j + 1] = Math.sin(ang) * r;
        }
        return at;
    }

    /**
     * How many locations in {@code ring} the flash would ignite without a fire limit: fraction of columns with a place for fire,
     * using light probability at the ring middle ({@code RuinPlanner.fire}); inside the fireball at ground level or below the ignition
     * threshold — 0.
     */
    static double candidates(Detonation d, int ring) {
        double r = radius(ring), ruin = d.ruinRadius();
        if (d.surface() && r < d.fireballRadius() * 0.8) return 0;
        double q = d.fluence(new Vec3(d.burst().x + r, d.groundY() + 1, d.burst().z)) * edge(r, ruin);
        if (q < ThermalModel.ignite(d.yieldKt())) return 0;
        double area = Math.PI * (Math.pow((ring + 1) * RING, 2) - Math.pow(ring * RING, 2));
        return SHARE * chance(d, q) * area;
    }

    /**
     * Share of fuel the flash ignites at {@code q} cal/cm² ({@link PulseIgnition#share(double, PulseIgnition.Fuel, double)}): the
     * fuel that carries a mass fire is a cured grass bed or a building lit through its windows (paper behind glass, 7.9/0.8 = 9.9
     * cal/cm² at 1 Mt, within 8 % of dry grass 9.1), so the dry-grass threshold stands for both.
     */
    static double chance(Detonation d, double q) {
        return PulseIgnition.share(q, PulseIgnition.Fuel.GRASS, d.yieldKt());
    }

    /** Share of {@code ring} fire the wave will not blow out ({@link Blowout#keep} at ring middle). */
    static double keepAt(Detonation d, int ring) {
        return Blowout.keep(d.psi(new Vec3(d.burst().x + radius(ring), d.groundY() + 1, d.burst().z)));
    }

    private static double edge(double r, double ruin) {
        double f = Math.max(0, Math.min(1, (1 - r / ruin) / EDGE_FADE));
        return f * f * (3 - 2 * f);
    }

    static double radius(int ring) {
        return (ring + 0.5) * RING;
    }

    /** Fraction of fire burning {@code ticks} after flash ignition. */
    static double envelope(double ticks) {
        if (ticks <= 0) return 0;
        return ticks < RISE ? ticks / RISE : Math.exp(-(ticks - RISE) / TAU);
    }

    /** Amount burning in the ring {@code ticks} after detonation: flash-ignited fires, minus those blown out when the wave arrives. */
    double burning(int ring, double ticks) {
        return lit[ring] * envelope(ticks - ignite[ring]) * (ticks < arrival[ring] ? 1 : keep[ring]);
    }

    /** Total burning amount. */
    double burning(double ticks) {
        double s = 0;
        for (int i = 0; i < fires.length; i++) s += burning(i, ticks);
        return s;
    }

    /** Fire ended: ticks since detonation when less than 2 % remains. */
    double endTicks() {
        return lastIgnition() + RISE + TAU * Math.log(50);
    }

    /** Ignition of the last burning ring (flash), ticks since detonation. */
    double lastIgnition() {
        double last = 0;
        for (int i = 0; i < lit.length; i++) if (lit[i] > 0) last = Math.max(last, ignite[i]);
        return last;
    }

    /** Secondary explosion in the burning city: gas, fuel, warehouses. */
    record Secondary(double ticks, double x, double z, boolean big, long seed) {}

    /**
     * Detonation secondary explosions (all from the detonation seed: identical on all clients and in replay): more burning means
     * more explosions; locations where fire burns; timing from {@link #SECONDARY_AFTER} after wave arrival, becoming less frequent.
     */
    List<Secondary> secondaries() {
        List<Secondary> out = new ArrayList<>();
        if (total < 1) return out;
        RandomSource random = RandomSource.create(d.seed() ^ 0x5EC0DA2L);
        int n = (int) Math.round(Math.max(4, Math.min(24, total / 800)));
        for (int k = 0; k < n; k++) {
            double u = random.nextDouble() * total;
            int ring = 0;
            while (ring < fires.length - 1 && u > fires[ring]) u -= fires[ring++];
            double r = (ring + random.nextDouble()) * RING;
            double angle = random.nextDouble() * 2 * Math.PI;
            // timing: after fire develops, becoming less frequent (mean — SECONDARY_TAU), no later than SECONDARY_END
            double t = arrival[ring] + SECONDARY_AFTER - SECONDARY_TAU * Math.log(1 - random.nextDouble() * (1 - Math.exp(-SECONDARY_END / SECONDARY_TAU)));
            out.add(new Secondary(t, d.burst().x + Math.cos(angle) * r, d.burst().z + Math.sin(angle) * r, random.nextFloat() < 0.2f, random.nextLong()));
        }
        out.sort((a, b) -> Double.compare(a.ticks, b.ticks));
        return out;
    }

    /** Secondary explosions no earlier than this many ticks after wave arrival, this mean delay, and no later than this. */
    static final double SECONDARY_AFTER = 30 * 20, SECONDARY_TAU = 3 * 60 * 20, SECONDARY_END = 10 * 60 * 20;
}
