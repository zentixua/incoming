package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ua.zentix.scene.light.Sight;
import ua.zentix.base.api.BlackBody;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.fx.layer.NukePass;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import java.util.List;

/**
 * The nuclear fireball in the frame ({@link NukePass}): where it is, how it looks and what it lights. The cloud it becomes is the matter engine's
 * ({@code client/matter/source/Mushroom}); the ball gives way to it as it rolls up ({@link MushroomModel#rollUp}).
 */
public final class NukeBall {
    private NukeBall() {}

    /** Balls that light the world, and detonations drawn at once, at most (columns of {@code nuke.glsl}'s matrices). */
    public static final int BALLS = 4;
    /**
     * A ball lights the world while its light on ground directly below is at least this fraction of frame open-sky light: less cannot be
     * distinguished on screen (~12 s at night and ~9 s by day for 15 kt).
     */
    static final double BALL_SEEN = 0.005;
    private static final double[] BALL = new double[4], BALL_WEIGHT = new double[BALLS], SURFACE = new double[2];
    private static final Vector4f COLUMN = new Vector4f();

    /** Luminance of the ball beside the frame's white at which it is gone from the picture, and from which it is whole. */
    private static final double DIM = .1, WHOLE = 1;

    /**
     * presentation: share of the skin's own cooling below the core's that the picture shows. Between its knobs the ball shows the gas inside, and by the skin alone it was dark at 5 s
     * of 15 kt, where on film of Grable fire glows from within to 8-9 s. The light on the world goes by the skin ({@link FlashLight#source}).
     */
    private static final double SKIN = .35;
    /**
     * presentation: the fire in the picture is no cooler than this, K, before it rolls up: on film of Grable it is a blinding white to 4 s of 15 kt. As cool as the law has it, beside daylight it was a dull orange from 3 s. The light on the world goes by the law.
     */
    private static final double FIRE = 2550;

    /** Temperature of the ball's mean surface in the picture, K. */
    static double shown(MushroomModel.Shape s, double kt, boolean surface) { return Math.max(fire(s, kt, surface), FIRE); }

    /** Temperature of the fire seen between the knobs of the ball, later of the cap, K. */
    static double fire(MushroomModel.Shape s, double kt, boolean surface) {
        double core = FlashLight.coreTemperature(s, kt, surface); return core + SKIN * (FlashLight.temperature(s.t(), kt, surface, s.capR()) - core);
    }

    /** The burning smoke is seen this much narrower than the law's ball while that gives way (est., by the game's frames at 2 s of 11 kt): left wider, it stood round it as a glass ring. */
    private static final double DRAWS = .12;

    /** Radius of the ball in the picture, blocks. */
    static double seen(MushroomModel.Shape s, Detonation d) { return d.blocks(s.capR()) * (1 - DRAWS * MushroomModel.smooth(.5 * GIVES, GIVEN, s.t() / MushroomModel.rollUpSeconds(d.yieldKt(), d.surface()))); }

    /** Share of the ball in the picture at luminance {@code l}, white being 1. */
    static double bright(double l) { double x = Math.clamp(Math.log(Math.max(l, 1e-9) / DIM) / Math.log(WHOLE / DIM), 0, 1); return x * x * (3 - 2 * x); }

    /**
     * The ball gives way to the engine's own burning smoke ({@link Mushroom#hot}) between these shares of the roll-up: while both are still white, so that no eye finds the moment. The smoke is white hot to its top from .17 on (2.3 s of 15 kt, lab, all its bricks: with few it is so earlier); before that the ball gave way to brown gas and stood as grey glass. On film of Fizeau (11 kt)
     * it is a smooth white ball at 1 s and white lumps at 2 to 3.
     */
    static final double GIVES = .17, GIVEN = .26;

    /** What is left of the ball in the picture, 1 to 0, {@code t} s of its law after the burst. */
    static double stands(double t, double kt, boolean surface) { return 1 - MushroomModel.smooth(GIVES, GIVEN, t / MushroomModel.rollUpSeconds(kt, surface)); }

    /**
     * The same in this game: as much as its cloud is not shown ({@link #waits}) there is nothing to give way to, and the ball goes out as it rolls up, with the light it casts. So the sky is not empty while the engine still runs through a cloud's past: that of a burst in the
     * first seconds of a game, or of one that burns as the player comes.
     */
    static double left(double t, Detonation d) { return left(t, d.yieldKt(), d.surface(), waits(d)); }

    /** {@code waits}: how far the ball stands in for its cloud, 0 to 1. */
    static double left(double t, double kt, boolean surface, double waits) { double s = stands(t, kt, surface); return waits <= 0 ? s : s + (alone(t, kt, surface) - s) * waits; }

    /** How far the ball stands in for a cloud of which the share {@code seen} is in the picture. Whole until half of the cloud is there: both half there would let the sky through. */
    static double waits(double seen) { return 1 - MushroomModel.smooth(.5, 1, seen); }

    private static double waits(Detonation d) { return MatterPass.failed() ? 1 : waits(MatterGame.cloud(d.id())); }

    /** Share of the ball under which it no longer fills the place of its cloud. */
    private static final double FILLS = .5;

    /** Whether detonation {@code d}, {@code age} s of its motion old, has a ball that still fills the place of a cloud that is not there. */
    public static boolean fills(Detonation d, double age) { return alone(age / d.scale(), d.yieldKt(), d.surface()) > FILLS; }

    static double alone(double t, double kt, boolean surface) { return 1 - MushroomModel.rollUp(t, kt, surface); }

    /** The ball of {@code a} into column {@code i} of the frame; false: it has given way, or there is none. */
    static boolean write(ClientNuclear.Active a, int i, Vec3 eye, float partial, NukePass.Frame f) {
        Detonation d = a.d; Now now = now(a, partial); MushroomModel.Shape s = now == null ? null : now.shape; float ground = (float) (d.groundY() - eye.y); double left = s == null ? 0 : left(s.t(), d);
        f.look.setColumn(i, COLUMN.set(0, 0, 0, ground));
        if (left <= 0) {
            f.at.setColumn(i, COLUMN.set((float) (d.burst().x - eye.x), (float) (d.burst().y - eye.y), (float) (d.burst().z - eye.z), 0));
            return false;
        }
        Vec3 at = now.centre; double kelvin = shown(s, d.yieldKt(), d.surface());
        double waits = waits(d); if (waits > 0) { double skin = FlashLight.temperature(s.t(), d.yieldKt(), d.surface(), s.capR()); kelvin += (skin - kelvin) * (1 - alone(s.t(), d.yieldKt(), d.surface())) * waits; }
        BlackBody.light(kelvin, BALL);
        // a ball no brighter than what stands round it is dark gas, and that is the smoke's to show
        left *= bright((.2126 * BALL[0] + .7152 * BALL[1] + .0722 * BALL[2]) * NukeLight.frameExposure());
        ballSurface(s.t(), d.hobMetres(), d.yieldKt(), d.surface(), NukeBallSurface.rises(), SURFACE);
        f.at.setColumn(i, COLUMN.set((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), (float) seen(s, d)));
        f.look.setColumn(i, COLUMN.set((float) left, (float) SURFACE[0], (float) SURFACE[1], ground));
        f.glow.setColumn(i, COLUMN.set((float) BALL[0], (float) BALL[1], (float) BALL[2], (float) kelvin));
        return true;
    }

    /**
     * Where the balls stand, for the smoke's picture ({@code matter:composite}): 8 numbers each into {@code out}, axis x and z from the eye, radius of the
     * ball and below it, height of its bottom from the eye. A radius of 0 ends the list.
     */
    public static void places(Vec3 eye, float partial, float[] out) {
        java.util.Arrays.fill(out, 0); int n = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d; Now now = now(a, partial);
            if (now == null || left(now.shape.t(), d) <= 0) continue;
            double r = seen(now.shape, d); Vec3 at = now.centre;
            out[n] = (float) (at.x - eye.x); out[n + 1] = (float) (at.z - eye.z); out[n + 2] = (float) Math.max(r, 1); out[n + 3] = 1; out[n + 4] = (float) (at.y - r - eye.y);
            if ((n += 8) == out.length) return;
        }
    }

    /**
     * A detonation's cloud at one moment: its {@code shape} by the law; {@code centre}, the middle of its cap (of the ball while it is one) in the world, risen and gone with the wind as
     * its smoke has ({@link ClientNuclear.Active#cap}: by a drift of its own the fire stood beside its smoke, two bodies); {@code light}, what it casts on the world
     * ({@link FlashLight#world}: a sum over the spectrum, worked out once a frame for all who ask).
     */
    record Now(MushroomModel.Shape shape, Vec3 centre, double[] light) {}

    /** The cloud of {@code a} at the frame's time, on its motion age (real time plus the jumps counted since the detonation): the ball that lights the world, and where its cap is; null: not yet there, or dispersed. */
    @Nullable
    static Now now(ClientNuclear.Active a, float partial) {
        double t = a.airSeconds(partial);
        if (t != a.cloudAt) {
            a.cloudAt = t;
            a.cloud = at(a, t);
        }
        return a.cloud;
    }

    @Nullable
    private static Now at(ClientNuclear.Active a, double t) {
        Detonation d = a.d;
        MushroomModel.Shape s = MushroomModel.shape(t, d.yieldKt(), Math.max(0, d.hobMetres()), d.surface());
        if (s == null) return null;
        var cap = a.cap().apply(d.blocks(s.t()));
        double[] light = new double[4];
        FlashLight.world(s, d.yieldKt(), d.surface(), light);
        return new Now(s, new Vec3(d.burst().x + cap.x(), d.groundY() + cap.y(), d.burst().z + cap.z()), light);
    }

    /** The shape of {@link #now} alone. */
    @Nullable
    static MushroomModel.Shape shape(ClientNuclear.Active a, float partial) {
        Now now = now(a, partial);
        return now == null ? null : now.shape;
    }

    /**
     * Fireballs and caps as world light sources ({@code fx_nuke}: {@code PallBalls}, {@code PallBallLight}):
     * up to {@link #BALLS} strongest at the eye, from all detonations — ground in frame is lit even if the ball is behind the viewer.
     * Column i of {@code balls} — cap center relative to eye (xyz), cap radius (w), blocks; {@code light} — black-body light at its
     * temperature ({@link FlashLight#world}) on a white wall at its surface, with eye adaptation ({@code exposure}, rgb), and air extinction, 1/block (w); {@code under} — height of the ground under it from the eye; {@code dust} — its wave's dust ({@link UnderDust}), null: none is drawn. Empty columns are zero. Returns whether any ball lights the ground
     * directly beneath it (nearest to it) by at least {@link #BALL_SEEN} of frame open-sky light {@code open}
     * (brightness, linear); otherwise the composite pass skips it.
     */
    static boolean balls(List<ClientNuclear.Active> all, Vec3 eye, float partial, double airSigma, double exposure, double open,
                         Matrix4f balls, Matrix4f light, Vector4f under, Vector4f held, @Nullable Matrix4f dust) {
        balls.zero();
        light.zero();
        java.util.Arrays.fill(BALL_WEIGHT, 0);
        boolean seen = false;
        for (ClientNuclear.Active a : all) {
            Now now = now(a, partial);
            if (now == null) continue;
            Detonation d = a.d;
            MushroomModel.Shape s = now.shape;
            double[] shine = now.light;
            double r = d.blocks(s.capR()), h = Math.max(d.blocks(s.capY()), r), surface = shine[3] * exposure;
            // ground directly below ball is nearest to it
            boolean lit = surface * r * r / (h * h) >= BALL_SEEN * Math.max(open, 1e-4);
            if (!lit) continue;
            double dx = now.centre.x - eye.x, dy = now.centre.y - eye.y, dz = now.centre.z - eye.z;
            double w = surface * r * r / Math.max(dx * dx + dy * dy + dz * dz, r * r);
            int slot = 0;
            for (int i = 1; i < BALLS; i++) if (BALL_WEIGHT[i] < BALL_WEIGHT[slot]) slot = i;
            if (w <= BALL_WEIGHT[slot]) continue;
            BALL_WEIGHT[slot] = w;
            seen = true;
            balls.setColumn(slot, COLUMN.set((float) dx, (float) dy, (float) dz, (float) r));
            under.setComponent(slot, (float) (d.groundY() - eye.y));
            held.setComponent(slot, (float) NukeLight.ceiling(a.seconds(partial) * d.scale()));
            if (dust != null) {
                a.under.at(a.wall, a.seconds(partial), a.overWater(), Math.hypot(now.centre.x - d.burst().x, now.centre.z - d.burst().z), COLUMN);
                dust.setColumn(slot, COLUMN);
            }
            light.setColumn(slot, COLUMN.set((float) (shine[0] * exposure), (float) (shine[1] * exposure), (float) (shine[2] * exposure),
                    (float) (airSigma / d.scale())));
        }
        return seen;
    }

    /**
     * One linear world-pixel channel under ball light ({@code relit} in {@code scene.glsl}): on-screen world
     * {@code world}, share of its previous on-screen light {@code kept} (shadow), on-screen open-sky light on a white block
     * {@code open} (Minecraft lightmap), ball light on a white wall {@code added} (linear). Block color is pixel
     * divided by open-sky light, capped at white.
     */
    static double relit(double world, double kept, double open, double added) {
        double lin = PallLight.linear(world);
        return lin * PallLight.linear(kept) + Math.min(lin / Math.max(PallLight.linear(open), 1e-4), 1) * added;
    }

    /**
     * The ball's surface pattern at t (seconds of the detonation) into {@code out}: position in its frames and its share ({@code nuke.glsl}: look). −1 before
     * the brightness minimum (the surface is the smooth shock front), −1 to 0 until the front breaks away and the uneven inside shows through it
     * ({@code FireballModel.unmasked}); then the frame follows the way the ball has risen ({@code FireballModel.surfaceRise}). {@code rises}: that way at each
     * frame ({@code NukeBallSurface.rises}), null: not loaded, no pattern.
     */
    static void ballSurface(double t, double hobM, double yieldKt, boolean surface, float[] rises, double[] out) {
        double unmasked = FireballModel.unmasked(t, yieldKt);
        double frame = rises == null ? 0 : NukeBallSurface.frame(rises, FireballModel.surfaceRise(t, hobM, yieldKt, surface));
        out[0] = unmasked < 1 ? unmasked - 1 : frame;
        out[1] = rises != null ? 1 : 0;
    }

    /**
     * Air from eye to detonation d's mushroom ({@link Sight.Air}: haze thins with height), in model meters: in blocks the mushroom
     * is effects_scale times smaller, but haze to it is as for the real mushroom at its real altitude above sea level.
     */
    static Sight.Air air(Detonation d, Vec3 eye, double range) {
        return Sight.Air.far(d.metres(eye.y - ua.zentix.incoming.client.fx.ClientAir.now().sea()), range);
    }

    /**
     * Same for shaders ({@code pall.glsl}: {@code PallAir}) in blocks: haze, clean air and weather at eye, 1 / haze-height
     * scale.
     */
    static void air(Detonation d, Vec3 eye, double range, Vector4f out) {
        Sight.Air a = air(d, eye, range);
        double scale = d.scale();
        float[] airs = {(float) a.haze(), (float) a.clean(), (float) a.weather(), (float) (1 / Sight.HAZE_HEIGHT)}; ua.zentix.scene.light.PackAir.thicken(airs);
        out.set((float) (airs[0] / scale), (float) (airs[1] / scale), (float) (airs[2] / scale), (float) (airs[3] / scale));
    }
}
