package ua.zentix.incoming.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.Puffs;
import ua.zentix.incoming.client.fx.smoke.ThinSmoke;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.warhead.GroundMaterial;

/**
 * Conventional blast solids as {@link Fx} particles: burning pieces with smoky tails (if fuel was present), sparks. Crater
 * fuel burns as Minecraft block fire (server, recordings before the fires library). Smoke, dust and fireball are the blast model cloud ({@code client/fx/smoke}) at the
 * {@code FarBlasts} event: baked billows and fireball frames in the effects layer; none here. Casing fragment hits — {@link FragmentHits}.
 * Pieces and sparks follow the model fireball size
 * ({@code r}, blocks). Bomb breakout from underground ({@link #burst}) — previous particle visuals.
 */
final class Explosions {
    private Explosions() {}

    /**
     * Instantaneous part of a surface blast (t = 0) — solids: explosive products sparks and, if the tank held fuel, fuel-soaked burning
     * casing pieces with smoky tails. Warhead casing fragments themselves
     * do not glow (≈500–700 K, {@code warhead.FragmentModel}) or smoke — nothing to burn: they are visible through hits
     * ({@link FragmentHits}). Burning piece and spark counts follow fireball radius r (est.) (as previously by visual radius).
     */
    static void solids(ClientLevel level, Vec3 c, float r, boolean fuel, double chargeKg, RandomSource rnd) {
        float k = Fx.density(c);
        int n;
        Vec3 from = inside(level, c, c.add(0, r * 0.3, 0));
        if (fuel) {
            n = Math.round(9 * r / 4 * k) + 3;
            // one smoke source for the strike's drops, a trail each (a source per drop is a source per smoke trail, ~2000 in a
            // 100-strike raid)
            Puffs drops = new Puffs(ua.zentix.incoming.client.far.FarBlasts.air(level, c), 0.23f, 0.2f, 0.19f, rnd.nextLong());
            // thin smoke knows no walls: in a closed room the strike's own cloud hides the drops' trails
            boolean trails = !ua.zentix.incoming.client.far.FarBlasts.closed(level, c);
            if (trails) ThinSmoke.add(drops);
            for (int i = 0; i < n; i++) {
                Vec3 d = dir(rnd, 0.35);
                double burn = FUEL_DROP_BURN * dropSurface(rnd.nextDouble());
                Fx.spark().vel(d.scale(0.9 + rnd.nextDouble() * 1.1)).size(0.16f, 0.08f).life(28 + rnd.nextInt(24)).gravity(0.045f).drag(0.985f)
                        .streak(1.5f).smoke(drops, trails ? burn * FUEL_SOOT : 0, burn * FUEL_HEAT * FirePlume.CONVECTIVE, 0.85f)
                        .spent().spawn(level, from);
            }
        }
        n = Math.round(sparks(chargeKg) * k);
        for (int i = 0; i < n; i++) {
            Vec3 d = dir(rnd, 0.0);
            Fx.spark().vel(d.scale(0.4 + rnd.nextDouble() * 1.3)).life(10 + rnd.nextInt(30)).gravity(0.04f).drag(0.96f)
                    .spent().spawn(level, from);
        }
    }


    /**
     * The largest burning drop of the tank's fuel thrown by the blast ({@link Fx.Spec#smoke}): the size of a fist, m across (est.), it burns from its
     * surface at a pool's rate ({@link FuelPool.Fuel#PETROL}), {@link #HEADWIND} times faster in the air it flies through (est.: forced
     * convection), kg/s. Its smoke is a thin thread, not the column of a pool.
     */
    static final double FUEL_DROP = 0.08, HEADWIND = 3, FUEL_DROP_BURN = Math.PI * FUEL_DROP * FUEL_DROP * FuelPool.Fuel.PETROL.poolBurn * HEADWIND;
    /** Smallest drop that still trails smoke to be seen, share of {@link #FUEL_DROP} across (est.). */
    static final double FUEL_DROP_LEAST = 0.25;

    /** Burning surface of a thrown drop, share of the largest one's, for u spread evenly over 0..1: fuel breaks up into many small drops and few large (est.). */
    static double dropSurface(double u) {
        double d = FUEL_DROP_LEAST + (1 - FUEL_DROP_LEAST) * u * u;
        return d * d;
    }

    /** Soot yield of a small flame torn by the wind of its flight, kg/kg (est.: it smokes more than a pool's 0.04), and heat of combustion, J/kg. */
    static final double FUEL_SOOT = 0.1, FUEL_HEAT = FuelPool.Fuel.PETROL.heatJPerKg;

    /** Product sparks of a 50 kg TNT charge (Shahed-136), the count {@link #sparks} scales from (est.). */
    static final double SPARKS_50KG = 70;

    /**
     * Glowing product sparks thrown out of a {@code chargeKg} kg TNT burst: by the detonation products' fireball surface, ∝ W^⅔ (its radius
     * ∝ W^⅓), from {@link #SPARKS_50KG} at 50 kg (est.): Lancet 3 kg ≈ 11, Grad 6.4 kg ≈ 18, Tomahawk 150 kg ≈ 146.
     */
    static int sparks(double chargeKg) {
        return chargeKg <= 0 ? 0 : (int) Math.round(SPARKS_50KG * Math.pow(chargeKg / 50, 2.0 / 3));
    }

    /**
     * Secondary crater explosion (ammunition, fuel): flame tongues and sparks; its smoke and heat belong to the blast cloud
     * (fuel burning inside it is already in the cloud model).
     */
    static void cookoff(ClientLevel level, Vec3 p, float r, RandomSource rnd) {
        for (int i = 0; i < 8; i++) {
            Vec3 d = dir(rnd, 0.3);
            // flame tongues of the burning fuel, 0.4–1 of the burst radius tall (est.), based at the burst
            float size = Fx.flameSize(r * (0.4 + 0.6 * rnd.nextDouble()));
            Fx.fire().vel(d.scale(r * 0.08)).size(size, size).growFast().life(8 + rnd.nextInt(8)).drag(0.8f).spawn(level, Fx.flameCentre(p, size));
        }
        for (int i = 0; i < 25; i++) {
            Fx.spark().vel(dir(rnd, 0.2).scale(0.3 + rnd.nextDouble())).life(10 + rnd.nextInt(20)).gravity(0.04f).spawn(level, p.add(0, 0.5, 0));
        }
    }

    /**
     * Where a piece the burst at {@code c} throws is born: {@code to}, or before the first block on the way there: a ball wider than its room
     * throws nothing through the walls. A burst inside a block (half a block into the ground) knows no walls.
     */
    static Vec3 inside(ClientLevel level, Vec3 c, Vec3 to) {
        Vec3 start = c.add(0, 0.1, 0);
        var hit = level.clip(new net.minecraft.world.level.ClipContext(start, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.isInside()) return to;
        // a quarter of a block of room for the piece itself
        double free = Math.max(0, hit.getLocation().distanceTo(start) - 0.25);
        return start.add(to.subtract(start).normalize().scale(free));
    }

    /** Random direction; {@code minUp} — lower bound on the vertical component (0 — hemisphere). */
    static Vec3 dir(RandomSource rnd, double minUp) {
        double y = minUp + (1 - minUp) * rnd.nextDouble();
        double a = rnd.nextDouble() * Mth.TWO_PI, h = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(a) * h, y, Math.sin(a) * h);
    }

    static int rgb(GroundMaterial m) {
        return (int) (m.r * 255) << 16 | (int) (m.g * 255) << 8 | (int) (m.b * 255);
    }

}
