package ua.zentix.incoming.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.particle.FxBudget;
import ua.zentix.incoming.warhead.GroundMaterial;

/**
 * Conventional blast solids as {@link Fx} particles: burning pieces with smoky tails (if fuel was present), sparks. Crater
 * fuel burns as Minecraft block fire (server, {@code warhead/FuelFires}). Smoke, dust and fireball are the blast model cloud ({@code client/fx/smoke}) at the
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
        if (fuel) {
            Fx.Spec tail = Fx.smoke().size(r * 0.12f, r * 0.55f).life(140).color(0x3A3430, 0x8A8279).alpha(0.55f).glow(0.6f, 5).drag(0.93f)
                    .rise(0.003f).fadeIn(1).fadeFrom(0.35f).budget(FxBudget.DEBRIS);
            n = Math.round(9 * r / 4 * k) + 3;
            for (int i = 0; i < n; i++) {
                Vec3 d = dir(rnd, 0.35);
                Fx.spark().vel(d.scale(0.9 + rnd.nextDouble() * 1.1)).size(0.16f, 0.08f).life(28 + rnd.nextInt(24)).gravity(0.045f).drag(0.985f)
                        .streak(1.5f).trail(tail, 0.45f, 0.85f).spawn(level, c.add(0, r * 0.3, 0));
            }
        }
        n = Math.round(sparks(chargeKg) * k);
        for (int i = 0; i < n; i++) {
            Vec3 d = dir(rnd, 0.0);
            Fx.spark().vel(d.scale(0.4 + rnd.nextDouble() * 1.3)).life(10 + rnd.nextInt(30)).gravity(0.04f).drag(0.96f)
                    .spawn(level, c.add(0, r * 0.3, 0));
        }
    }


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
