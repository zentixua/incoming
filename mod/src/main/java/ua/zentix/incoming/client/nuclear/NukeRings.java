package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import ua.zentix.base.api.BlackBody;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.client.fx.layer.FxLayer;
import ua.zentix.incoming.client.fx.layer.RingPass;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/** The frame's condensation rings for the effects layer: {@link CondensationRings} of the detonations nearest to the eye, and the light they stand in. */
public final class NukeRings {
    private NukeRings() {}

    private static final RingPass.Frame FRAME = new RingPass.Frame(CondensationRings.TEXELS, CondensationRings.ROWS * NukeBall.BALLS);
    private static final NukePall.Sky SKY = new NukePall.Sky();
    private static final double[] BALL = new double[4], CENTRE = new double[3], BEAM = new double[3];
    private static final Vector4f COLUMN = new Vector4f();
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
        RingPass.Frame f = FRAME;
        f.rows = 0;
        double top = 0;
        // the farthest of the nearest first: what comes later is laid over it
        for (int column = 0, n = NukeBall.BALLS - 1; n >= 0; n--) {
            ClientNuclear.Active a = nearest(eye, partial, n);
            if (a == null) continue;
            double t = a.seconds(partial);
            int rows = a.rings().write(t, eye, column, f.table, f.rows);
            for (int i = 0; i < rows; i++) top = Math.max(top, f.table[(f.rows + i) * CondensationRings.TEXELS * 4 + 1]);
            f.rows += rows;
            f.balls.setColumn(column, COLUMN.zero()); f.light.setColumn(column, COLUMN);
            int mine = column++;
            MushroomModel.Shape s = NukeBall.shape(a, partial);
            if (s == null) continue;
            // presentation: the mist is lit by the fire that is seen in the cloud, not by its dark skin, whose light is gone at 6 s of 15 kt while the cap still glows
            double kelvin = NukeBall.fire(s, a.d.yieldKt(), a.d.surface());
            BlackBody.light(kelvin, BALL);
            NukeBall.centre(a, s, CENTRE);
            f.balls.setColumn(mine, COLUMN.set((float) (CENTRE[0] - eye.x), (float) (CENTRE[1] - eye.y), (float) (CENTRE[2] - eye.z), (float) a.d.blocks(s.capR())));
            f.light.setColumn(mine, COLUMN.set((float) BALL[0], (float) BALL[1], (float) BALL[2], (float) shown(kelvin)));
        }
        if (f.rows == 0) return null;
        double range = Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial));
        NukeBall.air(ClientNuclear.detonations().getFirst().d, eye, range, f.air);
        NukePall.sky(level, eye, partial, SKY);
        f.sun.set(SKY.sx, SKY.sy, 0); f.skyLight.set(SKY.sky[0], SKY.sky[1], SKY.sky[2]);
        // the sun at a low angle is brighter up there than at the eye: at the height of the highest ring, for all of them
        SKY.sunAt(SKY.eyeUp + top, BEAM); f.sunLight.set(BEAM[0], BEAM[1], BEAM[2]);
        float[] fog = FxLayer.fogColor();
        float day = (float) PallLight.display(NukeLight.daylight());
        f.airSky.set(SKY.shown[0] * day, SKY.shown[1] * day, SKY.shown[2] * day);
        f.airFog.set(fog[0] * day, fog[1] * day, fog[2] * day, net.minecraft.client.Minecraft.getInstance().gameRenderer.getRenderDistance());
        f.exposure = SKY.exposure; f.bodyExposure = (float) NukeLight.bodyExposure();
        return f;
    }

    /** The {@code n}-th nearest detonation with mist now, null: there are fewer. */
    @Nullable
    private static ClientNuclear.Active nearest(Vec3 eye, float partial, int n) {
        return ClientNuclear.detonations().stream().filter(a -> a.rings().on(a.seconds(partial)))
                .sorted(java.util.Comparator.comparingDouble(a -> a.d.burst().distanceToSqr(eye))).skip(n).findFirst().orElse(null);
    }
}
