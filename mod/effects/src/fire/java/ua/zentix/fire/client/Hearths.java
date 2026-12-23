package ua.zentix.fire.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.fire.inside.Seen;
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
    /** Seconds between two breaths of smoke; hearths at most, and lights (smoke takes 64 in all): a town in flames is seen in bigger pieces. */
    private static final int BREATH = 10, MOST = 48;
    /** Edge of the smallest and the largest piece, as a power of two. */
    private static final int SMALL = 2, LARGE = 6;
    private static final Dust SMOKE = Dust.of("wood smoke", .5, .5, .5);

    private record Hearth(Vec3 at, double watts, double radius) {}

    /** Sides flames shine to, and the least share of a hearth's faces worth a light of its own. */
    private static final Direction[] SHINES = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final double LEAST = .15;

    private List<Hearth> hearths = List.of();
    /** Their light, by the side it leaves to: a wall that burns lights the room and the yard, and neither through the wall. */
    private List<Hearth> lights = List.of();
    private int ticks;
    private final RandomSource random = RandomSource.create();

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            hearths = lights = List.of();
            return;
        }
        if (mc.isPaused()) return;
        if (++ticks % BREATH == 0) {
            find(mc.level);
            for (Hearth h : hearths) smoke(h);
            // of the far ones only smoke is seen
            for (Seen.Far f : Seen.far(mc.level)) smoke(new Hearth(new Vec3(f.x(), f.y(), f.z()), f.blocks() * WATTS, Math.max(.6, f.radius())));
        }
        for (Hearth h : hearths) {
            for (double n = Math.min(3, h.watts / 5e6); n > random.nextDouble(); n--) spark(mc.level, h);
            if (random.nextInt(24) == 0) Scene.sound(SoundEvents.FIRE_AMBIENT, h.at, 48, (float) Math.min(4, 1 + h.watts / 2e6), .6f + random.nextFloat() * .5f, random.nextDouble() * .5);
        }
    }

    private void find(ClientLevel level) {
        var sum = new Long2ObjectLinkedOpenHashMap<double[]>();
        var free = new BlockPos.MutableBlockPos();
        Seen.flames(level, (at, flames) -> {
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            double[] s = sum.computeIfAbsent(BlockPos.asLong(x >> SMALL, y >> SMALL, z >> SMALL), k -> new double[5 + 4 * SHINES.length]);
            double hot = flames / 3.;
            s[0] += x * hot;
            s[1] += y * hot;
            s[2] += z * hot;
            s[3] += hot;
            s[4]++;
            for (int i = 0; i < SHINES.length; i++) {
                BlockState beside = level.getBlockState(free.set(x, y, z).move(SHINES[i]));
                if (beside.isSolidRender(level, free)) continue;
                int n = 5 + 4 * i;
                s[n] += free.getX() * hot;
                s[n + 1] += free.getY() * hot;
                s[n + 2] += free.getZ() * hot;
                s[n + 3] += hot;
            }
        });
        // smoke and light each take the finest pieces that are few enough: a piece is one source of smoke, but shines to several sides
        hearths = null;
        var cells = sum;
        for (int size = SMALL; ; size++) {
            boolean last = size == LARGE;
            if (hearths == null && (cells.size() <= MOST || last)) hearths = joined(cells, size);
            List<Hearth> shine = shine(cells, size);
            if (hearths != null && (shine.size() <= MOST || last)) {
                lights = shine;
                return;
            }
            cells = coarser(cells);
        }
    }

    private static Long2ObjectLinkedOpenHashMap<double[]> coarser(Long2ObjectLinkedOpenHashMap<double[]> cells) {
        var to = new Long2ObjectLinkedOpenHashMap<double[]>();
        cells.forEach((k, s) -> {
            double[] into = to.computeIfAbsent(BlockPos.asLong(BlockPos.getX(k) >> 1, BlockPos.getY(k) >> 1, BlockPos.getZ(k) >> 1), n -> new double[s.length]);
            for (int i = 0; i < s.length; i++) into[i] += s[i];
        });
        return to;
    }

    private static List<Hearth> joined(Long2ObjectLinkedOpenHashMap<double[]> cells, int size) {
        List<Hearth> all = new ArrayList<>(cells.size());
        for (double[] s : cells.values()) all.add(new Hearth(middle(s, 0), s[3] * WATTS, radius(s, size)));
        return all;
    }

    private static List<Hearth> shine(Long2ObjectLinkedOpenHashMap<double[]> cells, int size) {
        List<Hearth> all = new ArrayList<>();
        for (double[] s : cells.values()) {
            double faces = 0;
            for (int n = 5; n < s.length; n += 4) faces += s[n + 3];
            for (int n = 5; n < s.length; n += 4) if (s[n + 3] > LEAST * faces) all.add(new Hearth(middle(s, n), s[3] * WATTS * s[n + 3] / faces, radius(s, size)));
        }
        return all;
    }

    private static Vec3 middle(double[] s, int n) {
        return new Vec3(s[n] / s[n + 3] + .5, s[n + 1] / s[n + 3] + .5, s[n + 2] / s[n + 3] + .5);
    }

    private static double radius(double[] s, int size) {
        return Math.clamp(Math.sqrt(s[4] / Math.PI), .6, 1 << size - 1);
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
        Ember.fly(level, h.at.add(random.nextGaussian() * r * .7, .4 + random.nextDouble() * 1.5, random.nextGaussian() * r * .7));
    }

    void lamps(Lamps to) {
        double t = ticks / 20.;
        for (Hearth h : lights) {
            // a fire's light trembles, each at its own time
            double own = h.at.x * 1.7 + h.at.z * 2.3, k = Math.min(1.4, h.watts / 2.5e6) * (1 + .08 * Math.sin(9 * t + own) + .06 * Math.sin(23 * t + 2 * own));
            to.at(h.at.x, h.at.y, h.at.z, .9 + .5 * h.radius, 1.5 * k, .55 * k, .1 * k);
        }
    }
}
