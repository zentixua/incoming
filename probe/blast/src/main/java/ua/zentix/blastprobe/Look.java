package ua.zentix.blastprobe;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.fx.*;
import ua.zentix.incoming.client.fx.smoke.*;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.matter.source.*;
import ua.zentix.incoming.warhead.GroundMaterial;

/** What is seen and heard of any charge: the mod's fireball, flash, sound and the volume engine's smoke, by kilograms alone. */
final class Look {
    private static final double DUST = CloudModel.DUST_LOFTED * .06;

    static void blast(ClientLevel level, double kg, Vec3 at, double ground, long seed) {
        var source = new BlastSource(null, kg, 0, true, false); double hob = Math.max(0, at.y - ground); var mat = GroundMaterial.DIRT;
        var model = new CloudModel(source, FarBlasts.air(level, at), BlastTarget.of(mat, kg, hob), hob);
        MatterGame.strike(source, model, mat, at, ground, null, 0, 0, 0, seed);
        FarBlasts.cloud(level, source, model, at, mat, seed, source);
        try { // the near sound, flash and clods are package-private in the mod; the library will have them open
            var c = Class.forName("ua.zentix.incoming.client.fx.BlastEffects$Drone").getDeclaredConstructor(Vec3.class, GroundMaterial.class, long.class, Vec3.class, boolean.class, CloudModel.class);
            c.setAccessible(true); Effects.add((Effects.Effect) c.newInstance(at, mat, seed, null, true, model));
        } catch (ReflectiveOperationException x) { throw new RuntimeException(x); }
    }

    /** Dust of masonry broken now: heaps two metres wide, each with the mean speed of its blocks. */
    static void broken(Sim s, List<Load.Broken> l, double by) {
        Map<Long, float[]> heap = new HashMap<>();
        for (var b : l) {
            Mat m = Mat.values()[s.mat[b.block()]]; if (m == Mat.GLASS) continue; int i = b.block();
            float[] h = heap.computeIfAbsent((long) (s.px[i] >> 1) << 40 | (long) (s.py[i] >> 1) << 20 | s.pz[i] >> 1, k -> new float[8]);
            float[] v = {1, s.px[i] + .5f, s.py[i] + .5f, s.pz[i] + .5f, b.vx(), b.vz(), m == Mat.PLANKS || m == Mat.LOG ? 0 : 1, 0}; for (int k = 0; k < 8; k++) h[k] += v[k];
        }
        for (float[] h : heap.values()) {
            float n = h[0]; Ground g = h[6] > n / 2 ? Ground.BRICK : Ground.WOOD; Vec3 at = new Vec3(h[1] / n, by + h[2] / n, h[3] / n); long seed = at.hashCode();
            MatterGame.MATTER.add(Breach.of(g, n * g.matter.density * DUST, 1, 0, .5, h[4] / n * .35, h[5] / n * .35, seed), at, by, BlastTime.ticks() / 20., seed);
        }
    }
    /** Dust of pieces that broke on a blow, gathered for a tick: place and strength. */
    static void fallen(List<float[]> dust, double by) {
        if (dust.isEmpty()) return; Map<Long, float[]> heap = new HashMap<>();
        for (float[] d : dust) { float[] h = heap.computeIfAbsent((long) Math.floor(d[0] / 3) << 32 | (long) Math.floor(d[2] / 3) & 0xffffffffL, k -> new float[4]); h[0] += d[3]; h[1] += d[0] * d[3]; h[2] += d[1] * d[3]; h[3] += d[2] * d[3]; }
        for (float[] h : heap.values()) if (h[0] > .3f) MatterGame.collapse(GroundMaterial.BRICK, new Vec3(h[1] / h[0], by + Math.max(.2, h[2] / h[0] - .5), h[3] / h[0]), Math.min(4, h[0] * .4), 2.5, 0, ThreadLocalRandom.current().nextLong());
    }
}
