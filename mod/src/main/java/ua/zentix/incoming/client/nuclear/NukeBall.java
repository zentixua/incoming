package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ua.zentix.scene.light.Sight;
import ua.zentix.base.api.BlackBody;
import ua.zentix.incoming.client.matter.source.Mushroom;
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
    private static final double DIM = .1, WHOLE = 1;

    /**
     * presentation: share of the skin's own cooling below the core's that the picture shows. Between its knobs the ball shows the gas inside, and by the skin alone it was dark at 5 s
     * of 15 kt, where on film of Grable fire glows from within to 8-9 s. The light on the world goes by the skin ({@link FlashLight#source}).
     */
    private static final double SKIN = .35;
    /**
     * presentation: the fire in the picture is no cooler than this, K, before it rolls up, and by {@link #COOLS} less as it does: on film of Grable it is a blinding white to 4 s of 15 kt, burns white
     * under a dark crust at 6 and glows to 8-9 s. As cool as the law has it, beside daylight it was a dull orange from 3 s and red cracks at 6. The light on the world goes by the law.
     */
    private static final double FIRE = 2550, COOLS = 1500;

    /** Temperature of the ball's mean surface in the picture, K. */
    static double shown(MushroomModel.Shape s, double kt, boolean surface) {
        double core = FlashLight.coreTemperature(s, kt, surface); return Math.max(core + SKIN * (FlashLight.temperature(s.t(), kt, surface, s.capR()) - core), FIRE - COOLS * MushroomModel.rollUp(s.t(), kt, surface));
    }

    /**
     * Radius of the ball in the picture, blocks. Its gas spreads outward by one of the cells it is computed in, over a quarter of the time in which it rolls up; drawn by the
     * law's bare radius, the fire was a disk with a hard edge before a larger ball of its own smoke.
     */
    static double seen(MushroomModel.Shape s, Detonation d) {
        double r = d.blocks(s.capR());
        return r + Mushroom.cell(d.yieldKt(), Math.max(0, d.hobMetres()), d.surface(), d.scale()).applyAsDouble(r) * MushroomModel.smooth(0, .25 * MushroomModel.rollUpSeconds(d.yieldKt(), d.surface()), s.t());
    }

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
        centre(a, s, CENTRE); double kelvin = shown(s, d.yieldKt(), d.surface()); BlackBody.light(kelvin, BALL);
        // a ball no brighter than what stands round it is dark gas, and that is the smoke's to show
        left *= bright((.2126 * BALL[0] + .7152 * BALL[1] + .0722 * BALL[2]) * NukeLight.frameExposure());
        ballSurface(s.t(), d.hobMetres(), d.yieldKt(), d.surface(), NukeBallSurface.rises(), SURFACE);
        f.at.setColumn(i, COLUMN.set((float) (CENTRE[0] - eye.x), (float) (CENTRE[1] - eye.y), (float) (CENTRE[2] - eye.z), (float) seen(s, d)));
        f.look.setColumn(i, COLUMN.set((float) left, (float) SURFACE[0], (float) SURFACE[1], ground));
        f.glow.setColumn(i, COLUMN.set((float) BALL[0], (float) BALL[1], (float) BALL[2], (float) kelvin));
        return true;
    }

    /**
     * presentation: the fire that goes on after the ball has rolled up, on film of Grable to 9 s of 15 kt: the bell under the cap ({@link Mushroom#burning}), all of it fire, and the cap's ring, a band
     * that shows at its rim under the dark crust. How wide the band is, of the cap by its law, when it opens and once the smoke has rolled out round it; how flat; when it opens, of the roll-up.
     */
    private static final double BAND = .85, OUT = 1.35, FLAT = .17, OPENS = .3, OPEN = .5;
    /** The bell's fire has no crust: its pattern goes on slowly from the last frame without one. */
    private static final double BARE = 11, SLOWER = .15;
    /** When the bell's fire begins to give way to its smoke and when the band does, of the roll-up; none is left at {@link Mushroom#DARK} (on film of Grable patches at 9 s, dark at 12). */
    private static final double THINS = .7, LAST = .9;
    /** Bodies of that fire: middle from the eye, radius, height over radius. */
    private static final double[][] BODIES = new double[2][5];

    /** The {@link #BODIES} of {@code a}, how many: the bell first, where there is room for but one. */
    private static int bodies(ClientNuclear.Active a, @Nullable MushroomModel.Shape s, Vec3 eye) {
        Detonation d = a.d; if (s == null || Mushroom.hot(s.t(), d.yieldKt(), d.surface()) <= 0) return 0;
        double roll = MushroomModel.rollUp(s.t(), d.yieldKt(), d.surface()), age = d.blocks(s.t()), x = d.burst().x - eye.x, y = d.groundY() - eye.y, z = d.burst().z - eye.z; int n = 0;
        var c = a.cap().apply(age);
        var under = Mushroom.burning(s, d.yieldKt(), Math.max(0, d.hobMetres()), d.surface(), c);
        if (under.radius() > 0) { double[] b = BODIES[n++]; b[0] = x + under.x(); b[1] = y + under.y(); b[2] = z + under.z(); b[3] = under.radius(); b[4] = under.height() / under.radius(); }
        double flat = FLAT * MushroomModel.smooth(OPENS, OPEN, roll);
        if (flat > .01) {
            double[] b = BODIES[n++];
            b[0] = x + c.x(); b[1] = y + c.y() - .1 * c.height(); b[2] = z + c.z(); b[3] = c.radius() * (BAND + (OUT - BAND) * MushroomModel.smooth(OPENS, 2 * OPEN - OPENS, roll)); b[4] = flat;
        }
        return n;
    }

    /** How many fires go on from the ball of {@code a}. */
    static int fires(ClientNuclear.Active a, float partial, Vec3 eye) { return bodies(a, shape(a, partial), eye); }

    /** {@link #BODIES} of {@code a} into the columns from {@code i} on, {@code room} of them at most. They have no shell: how flat they are, and that they follow a ball, is in its place. */
    static void fires(ClientNuclear.Active a, int i, int room, Vec3 eye, float partial, NukePass.Frame f) {
        Detonation d = a.d; MushroomModel.Shape s = shape(a, partial); int n = Math.min(bodies(a, s, eye), room); if (n == 0) return;
        double kelvin = Mushroom.hot(s.t(), d.yieldKt(), d.surface()); BlackBody.light(kelvin, BALL);
        double left = bright((.2126 * BALL[0] + .7152 * BALL[1] + .0722 * BALL[2]) * NukeLight.frameExposure());
        ballSurface(s.t(), d.hobMetres(), d.yieldKt(), d.surface(), NukeBallSurface.rises(), SURFACE);
        for (int k = 0; k < n; k++) {
            double[] b = BODIES[k]; double frame = b[4] > FLAT && SURFACE[0] > BARE ? BARE + SLOWER * (SURFACE[0] - BARE) : SURFACE[0];
            f.at.setColumn(i + k, COLUMN.set((float) b[0], (float) b[1], (float) b[2], (float) b[3]));
            f.look.setColumn(i + k, COLUMN.set((float) Math.min(left, 1 - Mushroom.dark(s.t(), d.yieldKt(), d.surface(), b[4] > FLAT ? THINS : LAST)), (float) frame, (float) SURFACE[1], (float) (d.groundY() - eye.y)));
            f.shell.setColumn(i + k, COLUMN.set((float) b[4], 1, 0, 0));
            f.glow.setColumn(i + k, COLUMN.set((float) BALL[0], (float) BALL[1], (float) BALL[2], (float) kelvin));
        }
    }

    /**
     * Where the balls stand, for the smoke's picture ({@code matter:composite}): 8 numbers each into {@code out}, axis x and z from the eye, radius of the
     * ball and below it, height of its bottom from the eye. A radius of 0 ends the list.
     */
    public static void places(Vec3 eye, float partial, float[] out) {
        java.util.Arrays.fill(out, 0); int n = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d; MushroomModel.Shape s = shape(a, partial);
            // one drum for all its fire: over the bell the widest of ball and band, under its top the bell
            int fires = bodies(a, s, eye); double over = 0, down = 0, x = 0, z = 0, bell = 1;
            if (s != null && MushroomModel.rollUp(s.t(), d.yieldKt(), d.surface()) < 1) { centre(a, s, CENTRE); double r = seen(s, d); over = Math.max(r, 1); x = CENTRE[0] - eye.x; z = CENTRE[2] - eye.z; down = CENTRE[1] - r - eye.y; }
            for (int k = 0; k < fires; k++) {
                double[] b = BODIES[k]; x = b[0]; z = b[2];
                if (b[4] > FLAT) { bell = b[3]; down = b[1] + b[3] * b[4]; if (over == 0) over = b[3]; } else { if (fires == 1 && over == 0) down = b[1] - b[3] * b[4]; over = Math.max(over, b[3]); }
            }
            if (over == 0) continue;
            out[n] = (float) x; out[n + 1] = (float) z; out[n + 2] = (float) over; out[n + 3] = (float) bell; out[n + 4] = (float) down;
            if ((n += 8) == out.length) return;
        }
    }

    /** The detonation's cloud by its law at the frame's time, on its motion age: the ball that lights the world, and where its cap is; null: not yet there, or dispersed. */
    @Nullable
    static MushroomModel.Shape shape(ClientNuclear.Active a, float partial) {
        Detonation d = a.d;
        // the mushroom is in the air: its motion age (real time plus the jumps counted since the detonation)
        double t = a.airSeconds(partial);
        return MushroomModel.shape(t, d.yieldKt(), Math.max(0, d.hobMetres()), d.surface());
    }

    /**
     * World cap center (ball center while a ball), blocks: x, y, z into {@code out}, risen and gone with the wind as its smoke has ({@link ClientNuclear.Active#cap}): by a drift of its
     * own the fire stood beside its smoke, two bodies. Ball light source ({@link MushroomModel#light}).
     */
    static void centre(ClientNuclear.Active a, MushroomModel.Shape s, double[] out) {
        Detonation d = a.d;
        var cap = a.cap().apply(d.blocks(s.t()));
        out[0] = d.burst().x + cap.x();
        out[1] = d.groundY() + cap.y();
        out[2] = d.burst().z + cap.z();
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
