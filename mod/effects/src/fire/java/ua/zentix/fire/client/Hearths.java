package ua.zentix.fire.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.fire.inside.Seen;
import ua.zentix.fire.law.Looks;
import ua.zentix.matter.Surroundings.Lamps;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.scene.Scene;

/** Burning blocks that stand together, as one: what smoke, light, sparks and sound come from. */
final class Hearths {
    /** Heat of a block that burns with all its faces, W (150 kW/m² of a wall less what the room gives back, est.). */
    private static final double WATTS = 200e3;
    /** kg of wood give 15 MJ, .028 of it soot of 8700 m²/kg and .012 tar of 4500 (Mulholland; est. for a house). */
    private static final double JOULES = 15e6, SOOT = .028 * 8700, TAR = .012 * 4500;
    /** Seconds between two breaths of smoke; hearths at most: a town in flames is seen in bigger pieces. */
    private static final int BREATH = 10, MOST = 48;
    private static final Dust SMOKE = Dust.of("wood smoke", .5, .5, .5);

    private record Hearth(Vec3 at, double watts, double radius) {}

    private List<Hearth> hearths = List.of();
    private int ticks;
    private final RandomSource random = RandomSource.create();

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            hearths = List.of();
            return;
        }
        if (mc.isPaused()) return;
        if (++ticks % BREATH == 0) {
            hearths = find(mc.level);
            for (Hearth h : hearths) smoke(h);
            // of the far ones only smoke is seen
            for (Seen.Far f : Seen.far(mc.level)) smoke(new Hearth(new Vec3(f.x(), f.y(), f.z()), f.blocks() * WATTS, Math.max(.6, f.radius())));
        }
        for (Hearth h : hearths) {
            if (random.nextDouble() < h.watts / 8e7) spark(mc.level, h);
            if (random.nextInt(24) == 0) Scene.sound(SoundEvents.FIRE_AMBIENT, h.at, 48, (float) Math.min(4, 1 + h.watts / 2e6), .6f + random.nextFloat() * .5f, random.nextDouble() * .5);
        }
    }

    private static List<Hearth> find(ClientLevel level) {
        for (int size = 2; ; size++) {
            int shift = size;
            var sum = new Long2ObjectLinkedOpenHashMap<double[]>();
            Seen.each(level, (one, at) -> {
                int flames = Looks.flames(one.looks());
                if (flames == 0) return;
                int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
                double[] s = sum.computeIfAbsent(BlockPos.asLong(x >> shift, y >> shift, z >> shift), k -> new double[5]);
                double hot = flames / 3.;
                s[0] += x * hot;
                s[1] += y * hot;
                s[2] += z * hot;
                s[3] += hot;
                s[4]++;
            });
            if (sum.size() > MOST && size < 6) continue;
            List<Hearth> all = new ArrayList<>(sum.size());
            for (double[] s : sum.values()) all.add(new Hearth(new Vec3(s[0] / s[3] + .5, s[1] / s[3] + .5, s[2] / s[3] + .5), s[3] * WATTS, Math.clamp(Math.sqrt(s[4] / Math.PI), .6, 1 << size - 1)));
            return all;
        }
    }

    private void smoke(Hearth h) {
        double seconds = BREATH / 20., joules = h.watts * seconds, kg = joules / JOULES;
        // Heskestad's height of the flame, less what hides in the hearth
        double flame = Math.clamp(.235 * Math.pow(h.watts / 1e3, .4) - 2.04 * h.radius, .8, 6);
        Amounts a = Amounts.heat(joules * .7).plus(Amounts.matter(kg * SOOT, kg * TAR, 0, 0));
        Scene.add(MatterSource.of(Emitter.steady(a, 0, seconds, Shape.column(0, .3, 0, 0, flame, 0, h.radius), SMOKE, .5, ticks)), h.at, Mth.floor(h.at.y - h.radius), ticks);
    }

    private void spark(ClientLevel level, Hearth h) {
        double r = h.radius;
        level.addParticle(ParticleTypes.LAVA, true, h.at.x + random.nextGaussian() * r, h.at.y + .6 + random.nextDouble() * 1.5, h.at.z + random.nextGaussian() * r,
                random.nextGaussian() * .02, .05 + random.nextDouble() * .08, random.nextGaussian() * .02);
    }

    void lamps(Lamps to) {
        double t = ticks / 20.;
        for (Hearth h : hearths) {
            // a fire's light trembles, each at its own time
            double own = h.at.x * 1.7 + h.at.z * 2.3, k = Math.min(1.4, h.watts / 2.5e6) * (1 + .08 * Math.sin(9 * t + own) + .06 * Math.sin(23 * t + 2 * own));
            to.at(h.at.x, h.at.y + .8, h.at.z, .9 + .5 * h.radius, 1.5 * k, .55 * k, .1 * k);
        }
    }
}
