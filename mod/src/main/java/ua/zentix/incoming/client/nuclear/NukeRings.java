package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import ua.zentix.base.api.BlackBody;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.client.fx.layer.FxLayer;
import ua.zentix.incoming.client.fx.layer.RingPass;

/** The frame's condensation rings for the effects layer: {@link CondensationRings} of the detonations nearest to the eye, and the light they stand in. */
public final class NukeRings {
    private NukeRings() {}

    private static final RingPass.Frame FRAME = new RingPass.Frame();
    private static final NukePall.Sky SKY = new NukePall.Sky();
    private static final double[] BALL = new double[4], BEAM = new double[3];
    private static final Vector4f COLUMN = new Vector4f();
    private static final java.util.List<ClientNuclear.Active> NEAR = new java.util.ArrayList<>();
    /** Off only for a measurement as a pair (the dev client's and the sandbox's {@code diag rings=0}). */
    public static boolean enabled = true;

    /** The fire is white on the picture from this temperature on, K; below it its brightness there goes by this power of its light. */
    private static final double WHITE_K = 2440, SHOWS = .23;

    /**
     * How bright the picture shows fire of {@code kelvin}, linear, white 1 (fitted to the game's frames of 15 kt by night: the cap's mean is .4 at 5 s, .28 at 8 s). The mist beside
     * it is held under this: by the light in full, at a night's exposure of a thousand days, rings stood cream round a cap already dark red.
     */
    static double shown(double kelvin) { return Math.min(1, Math.pow(BlackBody.luminance(kelvin) / BlackBody.luminance(WHITE_K), SHOWS)); }

    /** Null: no ring in the world. */
    @Nullable
    public static RingPass.Frame frame(ClientLevel level, Vec3 eye, float partial) {
        if (ClientNuclear.isEmpty() || !enabled) return null;
        long began = System.nanoTime();
        RingPass.Frame f = FRAME;
        f.clear();
        NEAR.clear();
        for (ClientNuclear.Active a : ClientNuclear.detonations()) { CondensationRings r = a.rings(); if (r != null && r.on(a.seconds(partial))) NEAR.add(a); }
        if (NEAR.isEmpty()) return null;
        if (NEAR.size() > 1) NEAR.sort(java.util.Comparator.comparingDouble(a -> a.d.burst().distanceToSqr(eye)));
        double top = 0;
        // the farthest of the nearest first: what comes later is laid over it
        for (int column = 0, n = Math.min(NEAR.size(), NukeBall.BALLS) - 1; n >= 0; n--, column++) {
            ClientNuclear.Active a = NEAR.get(n);
            int rows = a.rings().write(a.seconds(partial), eye, column, f.table, 1 + f.rows);
            for (int i = 0; i < rows; i++) top = Math.max(top, f.table[(1 + f.rows + i) * CondensationRings.TEXELS * 4 + 1]);
            f.rows += rows;
            NukeBall.Now now = NukeBall.now(a, partial);
            if (now == null) continue;
            // presentation: the mist is lit by the fire that is seen in the cloud, not by its dark skin, whose light is gone at 6 s of 15 kt while the cap still glows
            double kelvin = NukeBall.fire(now.shape(), a.d.yieldKt(), a.d.surface());
            BlackBody.light(kelvin, BALL);
            f.put(RingPass.BALL + column, now.centre().x - eye.x, now.centre().y - eye.y, now.centre().z - eye.z, a.d.blocks(now.shape().capR()));
            f.put(RingPass.LIGHT + column, BALL[0], BALL[1], BALL[2], shown(kelvin));
        }
        NEAR.clear();
        if (f.rows == 0) return null;
        double range = Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial));
        NukeBall.air(ClientNuclear.detonations().getFirst().d, eye, range, COLUMN);
        f.put(RingPass.AIR, COLUMN.x, COLUMN.y, COLUMN.z, COLUMN.w);
        NukePall.sky(level, eye, partial, SKY);
        // the sun at a low angle is brighter up there than at the eye: at the height of the highest ring, for all of them
        SKY.sunAt(SKY.eyeUp + top, BEAM);
        f.put(RingPass.SUN, SKY.sx, SKY.sy, 0, 0); f.put(RingPass.SUN_LIGHT, BEAM[0], BEAM[1], BEAM[2], 0); f.put(RingPass.SKY_LIGHT, SKY.sky[0], SKY.sky[1], SKY.sky[2], 0);
        ua.zentix.incoming.nuclear.Detonation first = ClientNuclear.detonations().getFirst().d; float[] own = FxLayer.fogColor(), fog = ua.zentix.scene.light.PackAir.far(level, partial, own, first.burst().x - eye.x, first.burst().z - eye.z, false), up = fog == own ? SKY.shown : fog;
        float day = (float) PallLight.display(NukeLight.daylight());
        f.put(RingPass.AIR_SKY, up[0] * day, up[1] * day, up[2] * day, 0);
        f.put(RingPass.AIR_FOG, fog[0] * day, fog[1] * day, fog[2] * day, net.minecraft.client.Minecraft.getInstance().gameRenderer.getRenderDistance());
        f.put(RingPass.EXPOSURE, SKY.exposure, NukeLight.bodyExposure(), 0, 0);
        f.nanos = System.nanoTime() - began;
        return f;
    }
}
