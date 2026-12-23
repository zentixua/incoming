package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.layer.NukePass;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;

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
    private static final double[] BALL = new double[4], CENTRE = new double[3], BALL_WEIGHT = new double[BALLS], SURFACE = new double[2];
    private static final Vector4f COLUMN = new Vector4f();

    /** Luminance of the ball beside the frame's white at which it is gone from the picture, and from which it is whole. */
    private static final double DIM = 1, WHOLE = 6;

    /** Share of the ball in the picture at luminance {@code l}, white being 1. */
    static double bright(double l) { double x = Math.clamp(Math.log(Math.max(l, 1e-9) / DIM) / Math.log(WHOLE / DIM), 0, 1); return x * x * (3 - 2 * x); }

    /** The ball of {@code a} into column {@code i} of the frame; false: it has rolled up, or there is none. */
    static boolean write(ClientNuclear.Active a, int i, Vec3 eye, float partial, NukePass.Frame f) {
        Detonation d = a.d; MushroomModel.Shape s = shape(a, partial); float ground = (float) (d.groundY() - eye.y);
        double left = s == null ? 0 : 1 - MushroomModel.rollUp(s.t(), d.yieldKt(), d.surface());
        f.look.setColumn(i, COLUMN.set(0, 0, 0, ground));
        if (left <= 0) {
            f.at.setColumn(i, COLUMN.set((float) (d.burst().x - eye.x), (float) (d.burst().y - eye.y), (float) (d.burst().z - eye.z), 0));
            return false;
        }
        centre(a, s, CENTRE); FlashLight.source(s, d.yieldKt(), d.surface(), BALL);
        // a ball no brighter than what stands round it is dark gas, and that is the smoke's to show
        left *= bright((.2126 * BALL[0] + .7152 * BALL[1] + .0722 * BALL[2]) * NukeLight.frameExposure());
        ballSurface(s.t(), d.hobMetres(), d.yieldKt(), d.surface(), NukeBallSurface.rises(), SURFACE);
        f.at.setColumn(i, COLUMN.set((float) (CENTRE[0] - eye.x), (float) (CENTRE[1] - eye.y), (float) (CENTRE[2] - eye.z), (float) d.blocks(s.capR())));
        f.look.setColumn(i, COLUMN.set((float) left, (float) SURFACE[0], (float) SURFACE[1], ground));
        f.glow.setColumn(i, COLUMN.set((float) BALL[0], (float) BALL[1], (float) BALL[2], (float) FlashLight.temperature(s.t(), d.yieldKt(), d.surface(), s.capR())));
        return true;
    }

    /**
     * Where the balls stand, for the smoke's picture ({@code matter:composite}): 8 numbers each into {@code out}, axis x and z from the eye, radius of the
     * ball and below it, height of its bottom from the eye. A radius of 0 ends the list.
     */
    public static void places(Vec3 eye, float partial, float[] out) {
        java.util.Arrays.fill(out, 0); int n = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d; MushroomModel.Shape s = shape(a, partial);
            if (s == null || MushroomModel.rollUp(s.t(), d.yieldKt(), d.surface()) >= 1) continue;
            centre(a, s, CENTRE); double r = d.blocks(s.capR());
            out[n] = (float) (CENTRE[0] - eye.x); out[n + 1] = (float) (CENTRE[2] - eye.z); out[n + 2] = (float) Math.max(r, 1); out[n + 3] = 1;
            out[n + 4] = (float) (CENTRE[1] - r - eye.y);
            if ((n += 8) == out.length) return;
        }
    }

    /** The detonation's cloud by its law at the frame's time, on its motion age: the ball that lights the world, and where its cap is; null: not yet there, or dispersed. */
    @Nullable
    static MushroomModel.Shape shape(ClientNuclear.Active a, float partial) {
        Detonation d = a.d;
        // the mushroom is in the air: its motion age (real time plus the jumps counted since the detonation)
        double t = a.airSeconds(partial);
        // ground front reach (skirt is dust at the stem base, no farther than the front)
        double front = d.metres(d.frontRadius(a.ticks(partial)));
        double hob = Math.max(0, d.hobMetres());
        return MushroomModel.shape(t, d.yieldKt(), hob, d.surface(), Math.sqrt(Math.max(0, front * front - hob * hob)),
                ua.zentix.incoming.nuclear.model.StemDust.ready(d.yieldKt(), hob, d.surface(), d.visibility()));
    }

    /**
     * World cap center (ball center while a ball), blocks: x, y, z into {@code out}; mushroom axis at this height has drifted
     * by its wind share. Ball light source ({@link MushroomModel#light}).
     */
    static void centre(ClientNuclear.Active a, MushroomModel.Shape s, double[] out) {
        Detonation d = a.d;
        double along = driftAlong(d, s);
        out[0] = d.burst().x + Math.cos(d.windDir()) * along;
        out[1] = d.groundY() + d.blocks(s.capY());
        out[2] = d.burst().z + Math.sin(d.windDir()) * along;
    }

    /** Downwind cap-center drift, blocks: mushroom axis at its height ({@link #centre}). */
    static double driftAlong(Detonation d, MushroomModel.Shape s) {
        double share = MushroomModel.driftShare(d.blocks(s.capY()), Math.max(d.blocks(s.endTop()), 1));
        return d.blocks(d.windSpeed() * s.t()) * share;
    }

    /**
     * Fireballs and caps as world light sources ({@code fx_nuke}: {@code PallBalls}, {@code PallBallLight}):
     * up to {@link #BALLS} strongest at the eye, from all detonations — ground in frame is lit even if the ball is behind the viewer.
     * Column i of {@code balls} — cap center relative to eye (xyz), cap radius (w), blocks; {@code light} — black-body light at its
     * visible temperature on a white wall at its surface, with eye adaptation ({@code exposure}, rgb), and air extinction, 1/block (w). Empty columns are zero. Returns whether any ball lights the ground
     * directly beneath it (nearest to it) by at least {@link #BALL_SEEN} of frame open-sky light {@code open}
     * (brightness, linear); otherwise the composite pass skips it.
     */
    static boolean balls(List<ClientNuclear.Active> all, Vec3 eye, float partial, double airSigma, double exposure, double open,
                         Matrix4f balls, Matrix4f light) {
        balls.zero();
        light.zero();
        java.util.Arrays.fill(BALL_WEIGHT, 0);
        boolean seen = false;
        for (ClientNuclear.Active a : all) {
            MushroomModel.Shape s = shape(a, partial);
            if (s == null) continue;
            Detonation d = a.d;
            FlashLight.source(s, d.yieldKt(), d.surface(), BALL);
            double r = d.blocks(s.capR()), h = Math.max(d.blocks(s.capY()), r), surface = BALL[3] * exposure;
            // ground directly below ball is nearest to it
            boolean lit = surface * r * r / (h * h) >= BALL_SEEN * Math.max(open, 1e-4);
            if (!lit) continue;
            centre(a, s, CENTRE);
            double dx = CENTRE[0] - eye.x, dy = CENTRE[1] - eye.y, dz = CENTRE[2] - eye.z;
            double w = surface * r * r / Math.max(dx * dx + dy * dy + dz * dz, r * r);
            int slot = 0;
            for (int i = 1; i < BALLS; i++) if (BALL_WEIGHT[i] < BALL_WEIGHT[slot]) slot = i;
            if (w <= BALL_WEIGHT[slot]) continue;
            BALL_WEIGHT[slot] = w;
            seen = true;
            balls.setColumn(slot, COLUMN.set((float) dx, (float) dy, (float) dz, (float) r));
            light.setColumn(slot, COLUMN.set((float) (BALL[0] * exposure), (float) (BALL[1] * exposure), (float) (BALL[2] * exposure),
                    (float) (airSigma / d.scale())));
        }
        return seen;
    }

    /**
     * Ball light on a world face ({@code nukeBallFace} in {@code nuke.glsl}), fraction of ball light on a white wall facing it
     * without air: direct beam e^(−σd) by face cosine {@code nv}; air-scattered light is combined direct and
     * scattered transmission ({@link ThermalModel#transmittance}, Glasstone fig. 7.104) minus direct, from sky around the ball, onto
     * the face by (1 + nv)/2 (est.) (forward scatter lights from the ball side); ball light reflected by ground of albedo {@code albedo}
     * onto horizontal (ball elevation sine {@code vy}) uses the face's visible ground share, (1 − ny)/2. Under
     * pall — direct and scattered near the ball through pall ({@code through}), and pall-scattered light downward onto horizontal
     * ({@code diffuse} per unit light above pall), onto face by (1 + ny)/2; without pall — 1 and 0. {@code sd} is air σd to
     * the ball (σ = 3.912/V).
     * <p>
     * Without scatter and reflection, faces turned away from the ball stayed in daylight alone, while faces toward it at 3–5 km
     * from 15 kt at the second maximum were ~250 times brighter than noon (18.10 complaint: "second sun", hard shadows over the whole
     * map): in clear weather at 4 km, scattered light is 0.2 of ball light (direct 0.46); ground reflects one fifth of the light
     * falling on it. Below ~0.05 V (1 km in clear weather), Glasstone's formula gives less transmittance than direct light — no scattered light
     * there, leaving ground reflection (deviation: nearby direct light is already much stronger).
     */
    static double ballFace(double nv, double vy, double ny, double sd, double albedo, double through, double diffuse) {
        double direct = Math.exp(-sd);
        double scattered = Math.max(ThermalModel.transmittance(Math.max(sd, 0), Sight.KOSCHMIEDER) - direct, 0);
        double beam = direct * Math.max(nv, 0) + scattered * 0.5 * (1 + nv);
        double ground = direct * Math.max(vy, 0) + scattered * 0.5 * (1 + vy);
        double sky = (direct + scattered) * diffuse;
        return beam * through + sky * 0.5 * (1 + ny) + albedo * (ground * through + sky) * 0.5 * (1 - ny);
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
        return Sight.Air.at(d.metres(eye.y - ua.zentix.incoming.client.fx.ClientAir.now().sea()), range);
    }

    /**
     * Same for shaders ({@code pall.glsl}: {@code PallAir}) in blocks: haze, clean air and weather at eye, 1 / haze-height
     * scale.
     */
    static void air(Detonation d, Vec3 eye, double range, Vector4f out) {
        Sight.Air a = air(d, eye, range);
        double scale = d.scale();
        out.set((float) (a.haze() / scale), (float) (a.clean() / scale), (float) (a.weather() / scale), (float) (1 / (Sight.HAZE_HEIGHT * scale)));
    }
}
