package ua.zentix.incoming.client.matter.source;

import ua.zentix.base.api.BlackBody;
import ua.zentix.blast.client.WaterBlast;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.WaterModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.WindProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

/**
 * The nuclear cloud's causes. The engine's air carries it: cap, ring, stem and the dust drawn in are the flow's. What is given by law is the lift, the
 * heat that a cloud of the measured size needs to rise as the measured ones did ({@link CloudModel}), the ball's NO₂ and the water of the air it takes in.
 * <p>
 * Why not simply the ball's heat: the engine's air has one density and one stability, real air thins with height and the cloud's own water gives it
 * heat on the way, so the same heat carries a real cloud two to three times higher. The balance of a rising ball (Turner 1973) tells what is missing:
 * its buoyancy B drives its momentum, B = d(1.5·V·w)/dt, 1.5 for the air it moves aside, and stable air takes N²·V·w of it each second.
 */
public final class Mushroom {
    private Mushroom() {}

    /** Moments of the rise. */
    private static final int KEYS = 160;
    /** Places round the ring the lift is given in: at first they are one ball. */
    private static final int LOBES = 16;
    /**
     * Hot gas has next to no weight, and moving aside half its own volume of air it gains 2g, m/s²; the wave thrown back by the ground pushes a ball near it up as well, here as much again
     * ({@link #touches}; est., by film of Grable: at the measured height by 12 s; by 2g alone it is a tenth low).
     */
    private static final double GAIN = 2 * 9.81;
    /** A rising ball widens by this much of its way, by the air it takes in (Turner 1973: about a quarter; the engine's own, by the lab's mushroom). */
    private static final double TAKES = .29;
    /** Height in which the air thins e times, m. */
    private static final double THIN = 9000;
    /** Stability of the engine's air, 1/s² ({@code MatterEngine.Law}). */
    private static final double STABLE = 1.5e-4;

    /**
     * @param scale blocks to a metre
     * @param pace  seconds of the law in one of the engine's clock
     * @param windX the world's wind 10 m up, m/s: the cloud goes with it while it still rises
     * @param earth what a ball that touches the ground tears out of it
     */
    public static MatterSource of(double kt, double hob, boolean surface, double scale, double pace, double windX, double windZ, Ground earth) {
        Rise r = new Rise(kt, Math.max(0, hob), surface, scale, pace, windX, windZ); List<Emitter> all = new ArrayList<>();
        double soil = MushroomModel.soil(kt, hob, surface) * touches(kt, hob, surface); if (soil > 1e-3 && earth != Ground.WATER) all.add(soil(r, soil, earth)); if (nearGround(r) > 0 && earth != Ground.WATER) all.addAll(stem(r, earth));
        if (earth == Ground.WATER) all.addAll(water(r));
        if (earth.nuclear() != null) all.addAll(bank(r, earth)); all.add(gas(r)); if (touches(kt, hob, surface) > 0) all.addAll(wake(r)); else all.add(round(r)); all.addAll(lift(r)); all.addAll(thin(r)); all.addAll(drops(r, earth == Ground.WATER));
        return MatterSource.of(all);
    }

    /**
     * The finest cells for the cloud when its cap is so wide, blocks: a tenth of the cap's radius while it is still the ball, where fewer make it a box; a fifth
     * from 1.75 of the ball's on. With finer ones the grown cap parts into towers, or tips over in the wind. Never less than the whole ball's: finer cells of its
     * first second stood on under the coarser ones above, and a dark line went across the fire where they met.
     */
    public static DoubleUnaryOperator cell(double kt, double hob, boolean surface, double scale) {
        double ball = MushroomModel.shape(1, kt, hob, surface).capR() * scale; return radius -> Math.max(ball, radius) * (.1 + .1 * Math.clamp((radius / ball - 1.25) / .5, 0., 1.));
    }

    /** Where the cap is at an age, a ball: blocks from the burst's place, seconds of the engine. */
    public static DoubleFunction<Shape> cap(double kt, double hob, boolean surface, double scale, double pace, double windX, double windZ) {
        return new Rise(kt, Math.max(0, hob), surface, scale, pace, windX, windZ).cap();
    }

    /**
     * Height of the mixed air at the ground over the cloud's radius (est.): the ball itself has thrown aside the air it stands in, the wave behind it stirs the lowest tens
     * of metres, and then the air drawn in along the ground does; the wind above
     * the lowest hundred metres is even anyway, so there it matters little how high.
     */
    private static final double STIRS = .4;

    /**
     * How high above the ground the cloud has mixed the lowest air, blocks, {@code age} s of the engine after the burst: all of its wind is one there. Without it the cloud winds up
     * the slower air of the ground in its ring, and one side climbs over the other. It settles while the cloud disperses.
     */
    public static double stirred(double kt, double hob, boolean surface, double scale, double pace, double age) {
        double t = age * pace, risen = CloudModel.stabilizationSeconds(kt), life = MushroomModel.lifeSeconds(kt); if (!(t > 0) || t >= life) return 0;
        return STIRS * scale * MushroomModel.shape(Math.max(Math.min(t, risen), .05), kt, Math.max(0, hob), surface).capR() * Math.min(1, (life - t) / (life - risen));
    }

    /** Of the cap's radius, and of its height under its middle, where its core is once it has rolled (est., by film of Grable at 12 s). */
    private static final double CORE = .55, LOW = .2;
    /** presentation: the rolled core's light over its own, or by day the smoke round it would show none of it. */
    private static final double SHOWN = 3;
    /** presentation: colour and light of the rolled core are of no cooler matter than this, K: on film of Grable its slit is bright orange; as cool as the law has it, it was a dull pink by day. */
    private static final double ORANGE = 2100;
    /** How long the folds let it out, of the roll-up (est.: on film of Grable a slit of fire at 12 s, none at 30 s). */
    private static final double OPENS = .8;
    /** And from when to when it goes out for good, of the roll-up. The engine holds bright light back to its fourth root ({@code light.csh}, {@code FIRELIT}): by the bell alone a hundredth of it still stood in the cap's hollow as a red patch at
     * 20 s, brighter by night than at 14; taken to the fourth power it goes out evenly to the eye. */
    private static final double DIMS = .8, DARK = 1.4;

    /**
     * What of the cloud shines on its smoke, by its hottest matter ({@link FlashLight#coreTemperature}): the whole ball, then the core that the cap rolls round and that shows under it, orange up to
     * 15 s at 15 kt while the outside is long grey. The gas that is still seen burning is {@link #hot}'s.
     * What of that comes out through the cloud is the light of its skin ({@link FlashLight#source}), to which the eye has adapted too: far dust lit by the core itself was at night brighter at 9 s than the
     * cloud that lit it, and than at 5 s.
     *
     * @param s    the cloud by its law, {@code cap} where it is at that age, {@code scale} blocks to a metre
     * @param out  its middle from the burst's axis and over the ground, radius, blocks; red, green, blue over noon white; the share of it that the cloud keeps in
     */
    public static void shine(MushroomModel.Shape s, double kt, boolean surface, Shape cap, double scale, double[] out) {
        double seconds = MushroomModel.rollUpSeconds(kt, surface), roll = MushroomModel.rollUp(s.t(), kt, surface), own = FlashLight.coreTemperature(s, kt, surface); light(own + Math.max(ORANGE - own, 0) * roll, out);
        double late = s.t() / (OPENS * seconds), dim = 1 - MushroomModel.smooth(DIMS, DARK, s.t() / seconds), shown = (1 + (SHOWN - 1) * Math.cbrt(roll)) * Math.exp(-late * late * roll) * dim * dim * dim * dim; for (int c = 4; c < 7; c++) out[c] *= shown;
        out[0] = cap.x(); out[1] = cap.y() - LOW * roll * (s.top() - s.capBottom()) * scale; out[2] = cap.z(); out[3] = s.capR() * (1 - (1 - CORE) * roll) * scale;
        double all = out[4]; FlashLight.source(s, kt, surface, SKIN); out[7] = all > 0 ? Math.clamp(1 - SKIN[0] * (s.capR() * s.capR() * scale * scale) / (out[3] * out[3]) / all, 0, 1) : 0;
    }

    private static final double[] SKIN = new double[4];

    private static void light(double kelvin, double[] out) { double[] c = new double[4]; BlackBody.light(kelvin, c); System.arraycopy(c, 0, out, 4, 3); }

    /**
     * presentation: temperature of the cap's gas that no air is mixed into yet, K: it falls to EMBERS, slowly at first and then fast, by a bell of SOON of the roll-up, and what is left goes out from OUT of it on: by film of Fizeau (11 kt) white lumps
     * at 2 s, fire in cells between dark smoke at 5, only in the cracks at 7, embers at 9, none at 12; of Grable (15 kt at 160 m) a slit of it to 12 s. By the law's own core it was dark from the third second.
     */
    private static final double GLOWS = 6100, EMBERS = 1000, SOON = .47, OUT = .65;
    /**
     * That gas has the buoyancy that a body so wide and so fast needs, so many times over: it is but a part of the cap (est., by the lab, 3 to 12 s of 15 kt). And how much hotter than the cap the bell is, K: it burns brightest and longest.
     * Under a high burst there is no bell, and its cap shines from as little heat by itself: by its own need alone its lower half went dark at 3 s, along a level line. LIFTED over its middle and so much WIDER than it, of
     * its radius: the hot dust of the stem's top stays dark as it comes near. The bell's gas shines within AROUND of its radius of a place UPPER of it over its middle: round the middle itself the foot of the stem burnt too.
     */
    private static final double CORED = 2.5, SKIRT = 400, LIFTED = .35, WIDER = 1.15, UPPER = .85, AROUND = .97;
    /**
     * While the drawn ball gives way (OPENED to OPEN of the roll-up, within and a little past {@code NukeBall.GIVES} to {@code GIVEN}) and before, the gas shines within WHOLE of the ball's radius round a place so far, RAISED, over its middle, cap and bell alike:
     * all of the ball's top and sides, for that gas is what shows as the ball gives way, but not what is thrown out along the ground, which beside a ball still whole stood as hard white scraps with a gap between. A ball whose middle is CLEAR of its radii over the ground throws out none, and from LOW_BALL on less.
     */
    private static final double WHOLE = 1, RAISED = .6, OPENED = .2, OPEN = .32, LOW_BALL = .6, CLEAR = .9;
    /** How far out a hot body shines, and how far it is all fire, of its radius ({@code hot.glsl}, {@code shines}). */
    static final double EDGE = 1.25, FULL = 1.1;
    /** Colder than this nothing shines, K: the bright creases are a third hotter than their body, and a night's eye still sees those of one at 1000 K, so all the lights of the cap went out in one frame there. */
    private static final double SMOKE = 610;

    /** The gas of the cap and of the bell that shines at an age, s of the engine, for {@link ua.zentix.matter.Matter.Event#hot}; {@code pace}: seconds of the law in one of them. */
    public static float[] hot(double age, double kt, boolean surface, double scale, double pace, DoubleFunction<Shape> cap, DoubleFunction<Shape> bell) {
        double rolled = age * pace / MushroomModel.rollUpSeconds(kt, surface), kelvin = EMBERS * (1 - .5 * MushroomModel.smooth(OUT, OUT + .3, rolled)) + GLOWS * Math.exp(-rolled * rolled / SOON / SOON); if (age < 0 || kelvin <= SMOKE) return new float[0];
        Shape c = cap.apply(age), b = bell.apply(age); double step = .25 / pace, up = (cap.apply(age + step).y() - c.y()) / step; double torn = MushroomModel.smooth(.15, .45, rolled); boolean none = b.radius() <= 0 && age * pace >= PARTS; float[] of = new float[b.radius() > 0 || none ? 14 : 7];
        double open = Math.max(MushroomModel.smooth(OPENED, OPEN, rolled), MushroomModel.smooth(LOW_BALL, CLEAR, c.y() / c.radius())), high = c.y() + RAISED * c.radius(), whole = WHOLE * c.radius(), warm = .35 * WARM * scale * pace * pace;
        body(c, high + (c.y() - high) * open, whole + (OUTER * c.radius() - whole) * open, kelvin, CORED * up * up / c.radius(), torn, of, 0);
        if (b.radius() > 0) body(b, high + (b.y() + UPPER * b.radius() - high) * open, whole + (AROUND * b.radius() - whole) * open, kelvin + SKIRT, .75 * warm, MushroomModel.smooth(.25, .6, rolled), of, 7);
        else if (none) body(c, c.y() + LIFTED * c.radius(), WIDER * c.radius(), kelvin + SKIRT, warm, torn, of, 7); return of;
    }

    private static void body(Shape s, double y, double radius, double kelvin, double heat, double torn, float[] to, int at) {
        to[at] = (float) s.x(); to[at + 1] = (float) y; to[at + 2] = (float) s.z(); to[at + 3] = (float) radius; to[at + 4] = (float) kelvin; to[at + 5] = (float) Math.max(heat, 1e-3); to[at + 6] = (float) torn;
    }

    /** presentation: what the skin of a young cap leaves of the light, soot and burnt soil among its brown gas: on film of Grable rust brown beside the fire, all but black at 8 s. */
    private static final float[] BURNT = {.3f, .21f, .165f};
    /** presentation: and once its fire is out, from ASHES to ASHEN of the roll-up: smoke, dark and grey, no longer brown (by film of Fizeau at 16 and 20 s, the cap's sunlit side 76 90 117 and 79 88 109 of 255; with {@link #BURNT} till then ours
     * was 80 78 87 and 101 93 95). What hangs under the cap stays the soil's, redder ({@code march.csh}, {@code UNDER}). */
    private static final float[] ASH = {.29f, .29f, .32f};
    private static final double ASHES = .6, ASHEN = 1.1;
    /** presentation: and what a grown cap's, the soot spread thin among its dust: grey, darker than the sunlit soil at its foot and less yellow (est., by film of Fizeau at 21 to 30 s, beside the dust in the same frame). */
    private static final float[] SLATE = {.66f, .72f, .78f};

    /**
     * How far its smoke stands out, of the law's cap, and how far its skin is burnt: narrower, a lump that stood out through it was a pale spot on the brown face; and from when to when it turns pale, of the roll-up: on film of Fizeau (11 kt) it is dark to 14 s, its
     * sunlit side twice as light as the shaded one at 21 s and as light as the soil's dust at 24. By PALE it has the grey of {@link #SLATE}, by CLEARS its own dust's.
     */
    private static final double OUTER = 1.3, BURNS = 1.6, TURNS = 1.3, PALE = 2.8, CLEARS = 8;

    /**
     * The skin of the cloud while it is young, for {@link ua.zentix.matter.Matter.Event#skin}: cap, bell and stem, whole until it has rolled up, then slowly gone; {@code s} null: the cloud has dispersed.
     * Over water nothing is burnt: its column and its drops are white.
     */
    public static float[] skin(@org.jetbrains.annotations.Nullable MushroomModel.Shape s, double kt, boolean surface, Shape cap, boolean water) {
        if (s == null) return new float[8];
        double rolled = s.t() / MushroomModel.rollUpSeconds(kt, surface), ash = MushroomModel.smooth(ASHES, ASHEN, rolled), pale = MushroomModel.smooth(TURNS, PALE, rolled); float[] skin = {(float) cap.x(), (float) cap.y(), (float) cap.z(), (float) (BURNS * cap.radius()), 1, 1, 1, (float) (1 - MushroomModel.smooth(PALE, CLEARS, rolled))};
        if (!water) for (int c = 0; c < 3; c++) skin[4 + c] = (float) (BURNT[c] + (ASH[c] - BURNT[c]) * ash + (SLATE[c] - ASH[c]) * pale);
        return skin;
    }

    /**
     * Of the cloud at one moment, blocks and seconds of the engine, by the air it has taken in, not yet widened by the thin air of the height: middle, radius across, half height, speed;
     * {@code whole} of it there is, of a ball so wide: a ball burst on the ground is but the part of a ball over it, whose middle rises slower than the ball's, and takes in the rest as it rolls up.
     * Pushed as a whole one, its smoke rose twice too fast and stood as a grey column out of the ball's top (100 kt from the fourth second).
     */
    record Body(double y, double r, double half, double w, double whole) {
        double volume() { return 4 / 3. * Math.PI * r * r * half * whole; }

        double momentum() { return 1.5 * volume() * w; }
    }

    /** The measured rise in moments, closer together at the start. */
    private static final class Rise {
        final double kt, hob, scale, pace, start; final boolean surface;
        /** The ball grown to its full size. */
        final MushroomModel.Shape ball;
        final double[] age = new double[KEYS + 1], east = new double[KEYS + 1], south = new double[KEYS + 1]; final MushroomModel.Shape[] at = new MushroomModel.Shape[KEYS + 1]; final Body[] grown = new Body[KEYS + 1];

        Rise(double kt, double hob, boolean surface, double scale, double pace, double windX, double windZ) {
            this.kt = kt; this.hob = hob; this.surface = surface; this.scale = scale; this.pace = pace; ball = law(1); double end = CloudModel.stabilizationSeconds(kt) / pace, fast = 0;
            double was = law(0).capY();
            for (double t = .5; t <= 30; t += .5) { double y = law(t).capY(); fast = Math.max(fast, 2 * (y - was)); was = y; }
            start = fast / (GAIN * (1 + touches(kt, hob, surface))) / pace;
            // the ball weighs next to nothing and goes with the wind of its height at once; what it takes in later comes with the wind of its own (common.glsl mean), and the cloud goes with what it is made of
            double volume = body(1 / pace).volume(), share = 0;
            for (int i = 0; i <= KEYS; i++) {
                double f = (double) i / KEYS; age[i] = end * f * f; at[i] = law(age[i] * pace); grown[i] = body(age[i]); double more = Math.max(volume, grown[i].volume()); if (i == 0) { share = aloft(0); continue; }
                double before = share;
                share = (share * volume + aloft(i) * (more - volume)) / more; volume = more; double way = (age[i] - age[i - 1]) * .5 * (before + share); east[i] = east[i - 1] + windX * way; south[i] = south[i - 1] + windZ * way;
            }
        }

        /**
         * The law's cloud rises at full speed at once, hot gas comes to it ({@link #GAIN}): given higher than the gas is yet, water and lift would be a cloud of their own over it. And it
         * starts where the burst was, a second's rise under the law's ball: with that second at once its smoke stood as a black ring over the ball of fire.
         */
        double high(int i) { return ball.capY() + (at[i].capY() - ball.capY()) * (1 - Math.exp(-age[i] / start)) - (ball.capY() - hob) * Math.exp(-age[i] * pace); }

        /** Wind at the cloud's height over that at 10 m. */
        double aloft(int i) { return WindProfile.at(high(i) * scale); }

        /** At {@code t} s of the law, metres. */
        MushroomModel.Shape law(double t) { return MushroomModel.shape(Math.max(t, .05), kt, hob, surface); }

        Body body(double t) {
            double from = Math.max(t * pace, .05), to = from + .5; MushroomModel.Shape a = law(from), b = law(to); double half = .5 * (a.top() - a.capBottom()), y = a.capBottom() + half, far = .5 * (b.top() - b.capBottom()), next = b.capBottom() + far;
            double taken = Math.min(1, (ball.capR() + TAKES * Math.max(0, y - ball.capY())) / a.capR());
            double part = over(ball.capY() / ball.capR()), speed = (next + far * middle(next / far) - y - half * middle(y / half)) / (to - from);
            return new Body(y * scale, a.capR() * taken * scale, half * taken * scale, Math.max(0, speed) * scale * pace * (1 - Math.exp(-t / start)), part + (1 - part) * MushroomModel.rollUp(from, kt, surface));
        }

        /** Of a ball whose middle is {@code high} of its radii over the ground: share of it over the ground, and how far the middle of that is over the ball's, radii. */
        static double over(double high) { double h = Math.clamp(high, -1., 1.); return (2 + 3 * h - h * h * h) / 4; }
        static double middle(double high) { double h = Math.clamp(high, -.99, 1.), k = 1 - h * h; return 3 * k * k / (16 * over(h)); }

        static double share(double[] sum, int i) { return i == KEYS ? 1 : (sum[i] - sum[0]) / (sum[KEYS] - sum[0]); }

        /** {@code total} given round the cloud's own ring by the shares {@code sum} of the moments. */
        List<Emitter> ring(Amounts total, double[] sum, double turned, long seed) {
            List<Emitter> ring = new ArrayList<>();
            for (int n = 0; n < LOBES; n++) {
                double turn = 2 * Math.PI * (n + turned) / LOBES; List<Emitter.Key> keys = new ArrayList<>();
                for (int i = 0; i <= KEYS; i++) keys.add(new Emitter.Key(age[i], share(sum, i),
                        ball(i, at[i].ringR() * Math.cos(turn), at[i].ringR() * Math.sin(turn), at[i].ringA(), at[i].ringB())));
                ring.add(new Emitter(total.times(1. / LOBES), keys, Dust.GREY, 0, seed + n));
            }
            return ring;
        }

        DoubleFunction<Shape> cap() {
            List<Emitter.Key> keys = new ArrayList<>(); for (int i = 0; i <= KEYS; i++) keys.add(new Emitter.Key(age[i], (double) i / KEYS, ball(i, 0, 0, at[i].capR(), .5 * (at[i].top() - at[i].capBottom()))));
            return new Emitter(Amounts.NONE, keys, Dust.GREY, 0, 0)::shape;
        }

        /**
         * The law's radius is that of the whole outline, and the smoke's lobes stand out over the ball that is given: once they are grown (LEANS to LEAN_TILL of the roll-up) that is LEAN of the law's
         * (est., by film of Fizeau at 14 to 27 s). No sooner and no more: a body whose motion draws in faster than its smoke drops that smoke's edge under itself, and neck and stem were filled with one cone.
         */
        static final double LEAN = .9, LEANS = 1, LEAN_TILL = 2.6;

        Shape ball(int i, double x, double z, double r, double high) {
            double across = scale * (1 - (1 - LEAN) * MushroomModel.smooth(LEANS, LEAN_TILL, age[i] * pace / MushroomModel.rollUpSeconds(kt, surface)));
            return new Shape(Shape.Kind.BALL, x * across + east[i], high(i) * scale, z * across + south[i], 0, 0, 0, r * across, 0, high * scale);
        }
    }

    private static List<Emitter> lift(Rise r) {
        double[] sum = new double[KEYS + 1]; double spent = 0;
        for (int i = 1; i <= KEYS; i++) {
            // of a ball that is but in part over the ground less moves with it than of a whole one: with all of the lift its top was 14 % over the law's at 9 s of 100 kt, so with none over it (est., by the lab)
            // over half the age: the law's speed is of measured heights, and its small steps are not the air's
            double t = r.age[i]; Body at = r.grown[i], before = r.body(.5 * t), mid = r.body(.5 * (t + r.age[i - 1]));
            spent += STABLE * mid.volume() * mid.w * (t - r.age[i - 1]); sum[i] = Math.max(sum[i - 1], at.whole * at.whole * Math.max(0, at.momentum() - before.momentum()) / (.5 * t) + spent);
        }
        return r.ring(new Amounts(0, 0, 0, 0, 0, sum[KEYS], 0, 0, 0, 0, 0), sum, .25, 5);
    }

    /** What the cloud widens by as the air thins with height: the engine's air is as dense everywhere, so there it is air that comes in. */
    private static List<Emitter> thin(Rise r) {
        double[] sum = new double[KEYS + 1];
        for (int i = 1; i <= KEYS; i++) {
            Body a = r.grown[i - 1], b = r.grown[i]; double wide = b.y / r.scale / THIN;
            sum[i] = sum[i - 1] + Math.max(0, b.y - a.y) / r.scale / THIN * b.volume() * Math.exp(wide);
        }
        return r.ring(new Amounts(0, 0, 0, 0, 0, 0, sum[KEYS], 0, 0, 0, 0), sum, .5, 15);
    }

    /**
     * NO₂ of the ball as the engine's dust: its extinction is what it takes of blue, and of that share it passes on what it takes less in red and in
     * green ({@link MushroomModel#NO2_CROSS}); green is the engine's mean of the two. Mixed with the drops by extinction, as light meets them.
     */
    static final Dust NITROGEN = nitrogen();
    /** presentation: of the light it passes on, or in full sun it is a pale yellow, where film shows a deep orange brown. */
    private static final double DEEP = .6;

    private static Dust nitrogen() {
        double[] c = MushroomModel.NO2_CROSS; double red = DEEP * (1 - c[0] / c[2]), green = DEEP * (1 - c[1] / c[2]);
        return new Dust("nitrogen", (float) red, (float) Math.max(.02, .5 * (2 * green - red)), false, false, 1);
    }

    /** What the ball holds from the first second: NO₂, brown in the light and through it. */
    private static Emitter gas(Rise r) {
        MushroomModel.Shape s = r.law(1); double area = s.capNo2() * MushroomModel.capVolume(s) * MushroomModel.NO2_CROSS[2] * r.scale * r.scale;
        return new Emitter(Amounts.matter(0, area, 0, 0), inside(r, .05, .85), NITROGEN, 0, 3);
    }

    /**
     * The air round a high ball that the flash turned to NO₂: with no ground under it there is no bell to take it, and the rising cap draws it in from all sides. By the ball's own gas alone its top was
     * a clear film from the ninth second, where film of high bursts has a dome one does not see through.
     */
    private static Emitter round(Rise r) {
        DoubleFunction<Shape> cap = r.cap(); double over = GATHERS * MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace; List<Emitter.Key> keys = new ArrayList<>();
        for (int i = 0; i <= 40; i++) { double t = PARTS / r.pace + i / 40. * over; Shape at = cap.apply(t); keys.add(new Emitter.Key(t, i / 40., new Shape(at.kind(), at.x(), at.y(), at.z(), 0, 0, 0, .85 * at.radius(), 0, .85 * at.height()))); }
        return new Emitter(Amounts.matter(0, shell(r), 0, 0), keys, NITROGEN, 0, 47);
    }

    /** NO₂ of the air that the flash and the wave heated round the ball, m² blue of the engine's. */
    private static double shell(Rise r) { MushroomModel.Shape s = r.law(1); return SHELL * s.capNo2() * MushroomModel.capVolume(s) * MushroomModel.NO2_CROSS[2] * r.scale * r.scale; }

    /** Within the ball during its first second: what stood out over it was a black ring round the fire. */
    private static List<Emitter.Key> inside(Rise r, double up, double wide) {
        DoubleFunction<Shape> cap = r.cap(); List<Emitter.Key> keys = new ArrayList<>();
        for (int i = 0; i <= 10; i++) { double t = i / 10. / r.pace; Shape at = cap.apply(t); keys.add(new Emitter.Key(t, i / 10., Shape.ball(at.x(), at.y() + up * at.radius(), at.z(), wide * at.radius()))); }
        return keys;
    }

    /**
     * The bell: the air that the flash and the wave round the ball heated and turned to NO₂ rises after the cap as a ring of its own, brown, smaller, and stays under it. Its middle, of the cap's height over
     * the ground, its radius, of the ball's, and its half height, of the cap's (est., by film of Fizeau at 9 to 30 s: some 620 m across all that time while the cap widens; its middle at .42 of the whole height to 18 s, then at half).
     */
    private static final double UNDER = .58, KEEPS = .95, FLAT = .6;
    /** The grown ring is no wider than this share of its cap: that of 1 kt hardly widens as it rises, and its ring stood out under it. */
    private static final double INSIDE = .88;
    /** Its NO₂ over the ball's own (est.: one does not see through it), and how long it gathers, of the cap's roll-up. */
    private static final double SHELL = 4, GATHERS = 3;
    /** And the bell's over a ball near the ground, by the same measures: its gas has all of it to 1.2 of the roll-up. With eight times as much the least trace of it hid all behind it: what fell behind the bell and the cap stood as one column
     * as wide as they, brown spots broke out beside a white ball in two frames, and by the cap a scrap left behind was a black lump. */
    private static final double BELL = .5, BELL_GATHERS = 1.2;

    /** Its gas reaches up towards the cap by this share of its half height more: the neck between them is of the same gas (est., by film: .8 of the bell across). */
    private static final double NECK = .4;

    /** The bell while the ball rolls up, by the same measures (est., by film of Fizeau, 11 kt on a tower, at 3-9 s): the lower part of the ball, that stays behind as its upper one goes up. As wide as the cap to be seen, and its gas mixes in, so wider here. It is there from so many seconds on. */
    private static final double UNDER_YOUNG = .47, WIDE_YOUNG = 1.3, FLAT_YOUNG = .5, PARTS = 1.2;

    /** Where the bell is at an age, as {@link #cap}, {@code pace} seconds of the law in one of the engine's; radius 0 until the ball begins to part. */
    public static DoubleFunction<Shape> bell(double kt, double hob, boolean surface, double pace, DoubleFunction<Shape> cap) {
        boolean none = touches(kt, hob, surface) <= 0; double seconds = MushroomModel.rollUpSeconds(kt, surface), ball = KEEPS * MushroomModel.shape(1, kt, Math.max(0, hob), surface).capR() / pace;
        return age -> { Shape c = cap.apply(age); double old = MushroomModel.smooth(.4, 1, age * pace / seconds), up = UNDER_YOUNG + (UNDER - UNDER_YOUNG) * MushroomModel.smooth(1.1, 1.9, age * pace / seconds), wide = WIDE_YOUNG * c.radius() * (1 - old) + Math.min(ball, INSIDE * c.radius()) * old, flat = FLAT_YOUNG + (FLAT - FLAT_YOUNG) * old;
            return new Shape(Shape.Kind.BALL, up * c.x(), up * c.y(), up * c.z(), 0, 0, 0, !none && age * pace >= PARTS ? wide : 0, 0, flat * c.height()); };
    }

    /** Buoyancy of the gas the bell begins with, m/s² (est.: with it the bell keeps to its law, and its heat is told from cold dust), and how long it comes, s of the law. */
    static final double WARM = 10; private static final double BEGINS = 3;
    /** Of the bell's NO₂, what it has by then. */
    private static final double FIRST = .3;

    private static List<Emitter> wake(Rise r) {
        double area = BELL / SHELL * shell(r), over = BELL_GATHERS * MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace;
        DoubleFunction<Shape> bell = bell(r.kt, r.hob, r.surface, r.pace, r.cap()); double from = PARTS / r.pace, till = from + BEGINS / r.pace; Shape then = bell.apply(till);
        List<Emitter.Key> first = new ArrayList<>(), keys = new ArrayList<>();
        for (int i = 0; i <= 12; i++) { double f = i / 12., t = from + f * (till - from); Shape at = bell.apply(t); first.add(new Emitter.Key(t, f, new Shape(at.kind(), at.x(), at.y() + NECK * at.height(), at.z(), 0, 0, 0, .8 * at.radius(), 0, (.8 + NECK) * at.height()))); }
        for (int i = 0; i <= KEYS; i++) { double t = Math.max(r.age[i], till); if (t > r.age[i] && (i == KEYS || r.age[i + 1] <= till)) continue; Shape at = bell.apply(t);
            keys.add(new Emitter.Key(t, i == KEYS ? 1 : Math.min(1, (t - till) / over), new Shape(at.kind(), at.x(), at.y() + NECK * at.height(), at.z(), 0, 0, 0, .8 * at.radius(), 0, (.8 + NECK) * at.height()))); }
        double heat = WARM * r.scale * r.pace * r.pace * 4 / 3. * Math.PI * then.radius() * then.radius() * then.height();
        return List.of(new Emitter(new Amounts(0, FIRST * area, 0, 0, 0, heat, 0, 0, 0, 0, 0), first, NITROGEN, .5, 46), new Emitter(Amounts.matter(0, (1 - FIRST) * area, 0, 0), keys, NITROGEN, 0, 45));
    }

    /** Finer cells round the cloud too, by this share of its radius: bricks are made there only where its gas comes near. At its very edge the top it rose with came
     * into cells four times as large and was a flat slab over it, until the law's edge was there a third of a second later. */
    private static final double ROOM = .3;

    /** A stem no wider than this share of the ball has only its own width finer, a wide one, from a third on, more round it; and its cells go by its own width: by the ball's its knobs would be steps. */
    private static final double SLENDER = .2;

    /**
     * Where the cloud needs finer cells than the eye's distance asks for ({@link ua.zentix.matter.MatterEngine#thin}): x, z, foot, top, radius and widest cells, blocks, of the stem, no wider than those of a young thick one, or it
     * is a chain of lumps or a square tower, and of the cap while it is young, or it is half as wide again as its law.
     */
    public static float[] fine(double kt, double hob, boolean surface, double scale, Shape cap, Shape bell) {
        double ball = MushroomModel.shape(1, kt, hob, surface).capR(), wide = Math.max(.1, slim(nearGround(hob, ball))) * Math.max(ball * scale, cap.radius()), low = bell.radius() > 0 ? bell.y() : cap.y() - cap.height(), under = bell.radius() > 0 ? Math.max(1, bell.y() - 1.1 * bell.height()) : low; float x = (float) cap.x(), z = (float) cap.z();
        DoubleUnaryOperator cell = cell(kt, hob, surface, scale); float widest = (float) (.95 * cell.applyAsDouble(cap.radius())); double by = ROOM * cap.radius(), of = ROOM * bell.radius();
        double slender = Math.clamp((1 / 3. - wide / (ball * scale)) / (1 / 3. - SLENDER), 0, 1);     // little by little, for it widens with the cap: at once, its cells jumped
        return new float[]{.3f * x, .3f * z, -1, (float) under, (float) ((3 - .8 * slender) * wide), (float) Math.min(.3 * wide, .1 * ball * scale),
                x, z, (float) (low - by), (float) (cap.y() + cap.height() + by), (float) (cap.radius() + by), widest,
                (float) bell.x(), (float) bell.z(), (float) (bell.y() - bell.height() - of), (float) (bell.y() + bell.height() + of), (float) (bell.radius() + of), widest};
    }

    /** Soil that the cloud of a surface burst carries up, kg for each kiloton: .3 million tonnes for a megaton (Glasstone and Dolan 1977, 9.50 ff., est.). */
    private static final double SOIL = 3e5;

    /** Ground that a ball touching it takes in, share {@code part} of a surface burst's. */
    private static Emitter soil(Rise r, double part, Ground earth) {
        double kg = SOIL * r.kt * part * r.scale * r.scale;
        // in its upper part, which goes up with the cap: what was given at the ground stayed behind and filled the neck
        return new Emitter(earth.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE), inside(r, .34, .64), earth.dust, 0, 4);
    }

    /**
     * Of a surface burst's soil, what the air rushing in under a ball that did not touch the ground draws up in the stem (est., by film of Grable: a stem one does not see through). No more than that: with a hundred times
     * as much any cell with a trace of dust hid all behind it, and the stem was a pillar with a flat face whose sides were the steps of the cells, the squarer the slimmer it was.
     */
    private static final double STEM = .06;

    /** Lift of the stem's hot dust for each cubic metre of the ball, m/s² (est.: under a high burst it comes up to the cloud by itself in some ten seconds). */
    private static final double HOT = 1.5;

    /** How much a ball stirs the ground under it, 1 up to its own radius over it, 0 from three (est.). */
    private static double nearGround(double hob, double ball) { return 1 - Math.clamp((hob / ball - 1) / 2, 0., 1.); }
    private static double nearGround(Rise r) { return nearGround(r.hob, r.law(1).capR()); }

    /**
     * Whether the ball and the ground have to do with each other at once, 1 up to its own radius over it, 0 from 1.4 (est.): then there is soil in it, and the hot air thrown back between them makes the bell.
     * On film of a burst of 21 kt at 432 m (Dog, 1951) there is clean air under the ball, no bell, and a thin stem that comes up to it later.
     */
    public static double touches(double kt, double hob, boolean surface) { return 1 - Math.clamp((hob / MushroomModel.shape(1, kt, Math.max(0, hob), surface).capR() - 1) / .4, 0., 1.); }

    /** The stem climbs so much faster than the cap under which it stands, and its radius of the ball's under a ball that lies on the ground (est., by film of Dog and of Grable at 12 s). STOUT: so much wider it is under such a ball while that rolls up (est., by film of Fizeau at 6 to 10 s: a dark column more than half of the cap across). */
    private static final double CLIMBS = 1.7, SLIM = .36, STOUT = 1.8;
    /** How long the ground feeds it, of the cap's roll-up (est.). */
    private static final double FEEDS = 4;

    /** Radius of the stem, of the cap's at the time. */
    private static double slim(double near) { return SLIM * near; }

    /**
     * The stem is no pipe but some strands of dust that stand close: how many beside the middle one, how thick each and how far out it stands at the top and at the foot, where they part, of the stem's radius
     * (est., by film of Fizeau, 6 to 20 s: a dark core with paler strands beside it, wider at the ground, its edge never straight). SWAYS: a strand is now nearer and now farther out by this share, so that it rises uneven;
     * THICKENS: till then the stem widens with the cap, of its roll-up: .7 of the cap across at 14 s on that film, .4 at 28.
     */
    private static final int STRANDS = 6; private static final double SWAYS = .5, THICKENS = .9;
    private static final double HEART = .52, STRAND = .36, CLOSE = .6, PARTED = .85;

    /**
     * Dust under a ball that passed over the ground, stirred up by its wave and drawn up after it: the stem. It grows from the ground into the wake, till it
     * comes up to the cloud and follows it. The higher the burst, the less dust and the thinner. A ball on the ground has it too, beside the {@link #soil} it took in at once:
     * by that alone its stem was a thread under a wide cap.
     */
    private static List<Emitter> stem(Rise r, Ground earth) {
        double rf = r.law(1).capR(), near = nearGround(r), kg = STEM * near * near * SOIL * r.kt * r.scale * r.scale, until = FEEDS * MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace;
        double lift = near * HOT * 4 / 3. * Math.PI * rf * rf * rf * Math.pow(r.scale, 4) * r.pace * r.pace; DoubleFunction<Shape> cap = r.cap(), bell = bell(r.kt, r.hob, r.surface, r.pace, cap); double from = r.hob * r.scale;
        Amounts all = earth.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE).plus(new Amounts(0, 0, 0, 0, 0, lift, 0, 0, 0, 0, 0)); List<Emitter> strands = new ArrayList<>(); java.util.Random random = new java.util.Random(31); int n = 16;
        double grown = cap.apply(THICKENS * MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace).radius();
        double whole = HEART * HEART + STRANDS * STRAND * STRAND;
        for (int j = 0; j <= STRANDS; j++) {
            boolean core = j == 0; double turn = 2 * Math.PI * (j + .7 * random.nextDouble()) / STRANDS, out = core ? 0 : .8 + .4 * random.nextDouble(), thick = core ? HEART : STRAND * (.8 + .4 * random.nextDouble()), late = core ? 1 : .75 + .25 * random.nextDouble();
            List<Emitter.Key> keys = new ArrayList<>();
            for (int i = 0; i <= n; i++) {
                Shape c = cap.apply(until * i / n), b = bell.apply(until * i / n); double wide = slim(near) * Math.min(c.radius(), grown) * (1 + (STOUT - 1) * touches(r.kt, r.hob, r.surface) * (1 - MushroomModel.smooth(.7, 1.5, until * i / n * r.pace / MushroomModel.rollUpSeconds(r.kt, r.surface)))), top = late * Math.clamp(CLIMBS * (c.y() - from), wide, Math.max(wide, b.radius() > 0 ? b.y() - .7 * b.height() : c.y() - .5 * c.height())), lean = top / Math.max(c.y(), 1);
                double narrow = 1 - WAIST * (1 - near), sway = narrow * out * (1 + SWAYS * Math.sin(1.7 * i + 2.4 * j)), x = sway * wide * Math.cos(turn), z = sway * wide * Math.sin(turn), foot = PARTED, in = CLOSE - PARTED;
                keys.add(new Emitter.Key(until * i / n, (double) i / n, Shape.column(foot * x, 0, foot * z, lean * c.x() + in * x, top, lean * c.z() + in * z, narrow * thick * wide)));
            }
            strands.add(new Emitter(all.times((core ? HEART * HEART : STRAND * STRAND) / whole), keys, earth.dust, .2, 6 + 70 * j));
        }
        if (near < 1) knobs(strands, r, all, slim(near), 1 - near, cap, bell, earth);
        return strands;
    }

    /**
     * Of a ball high over the ground the stem is slim, and is no column with an even side but one knob upon another, each somewhat to its side and of its own width, with waists between them (est., by film of Dog: a knob
     * is .9 to 1.7 of the stem's radius, and stands off its axis by up to .9 of it). KNOB: from one to the next, of the stem's radius; SWELLS_IN: a knob comes out of the stem's head in so long, s;
     * WAIST: what is left between them of the stem's own column.
     */
    private static final double KNOB = 1.5, SWELLS_IN = 2.2, WAIST = .5;

    /** Knobs of the slim stem, {@code much} of 1 as it stands apart from the cloud: each comes when the head of the stem gets to its height. */
    private static void knobs(List<Emitter> to, Rise r, Amounts all, double slim, double much, DoubleFunction<Shape> cap, DoubleFunction<Shape> bell, Ground earth) {
        java.util.Random random = new java.util.Random(47); double from = r.hob * r.scale, end = MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace, step = end / 200, next = 0; int n = 0;
        Shape grown = cap.apply(end); double tall = grown.y() - .5 * grown.height();
        for (double t = step; t < end; t += step) {
            Shape c = cap.apply(t), b = bell.apply(t); double wide = Math.max(slim * c.radius(), tall / 400), head = Math.min(CLIMBS * (c.y() - from), b.radius() > 0 ? b.y() - .7 * b.height() : c.y() - .5 * c.height());
            while (head > next + wide && next < tall) {
                double turn = 2.4 * n + random.nextDouble(), of = wide * (.9 + .8 * random.nextDouble()), out = wide * (.3 + .6 * random.nextDouble()), y = next + .4 * of, lean = y / Math.max(c.y(), 1), x = lean * c.x() + out * Math.cos(turn), z = lean * c.z() + out * Math.sin(turn);
                List<Emitter.Key> keys = new ArrayList<>();
                for (int i = 0; i <= 5; i++) { double part = i / 5.; keys.add(new Emitter.Key(t + part * SWELLS_IN / r.pace, part, Shape.ball(x, y + .5 * of * part, z, of * (.4 + .6 * part)))); }
                to.add(new Emitter(all.times(much * 4 / 3. * of * of * of / (wide * wide * tall)), keys, earth.dust, .4, 700 + n)); next += KNOB * wide; n++;
            }
        }
    }

    /**
     * Heaps of the bank of dust round the foot, how far out they stand, of the ball's radius, and how high the outermost are, of those at the foot, and all of them, of their width (est., by film of Grable: a wall 230 m high at 12 s, and of Fizeau:
     * lower outwards). So many that each stands against the next: fewer and farther out, one stood alone over the wave's dust as a bush.
     */
    private static final int HEAPS = 34;
    private static final double FAR = 2.2, OUTWARDS = .3, SQUAT = .45;
    /** Optical depth through a heap; its lift for each cubic metre, m/s² (est., by film of Fizeau: the bank stays low and torn; with five times as much it rose to a hill that hid the stem). */
    private static final double THICK = 12, TEPID = .1;
    /** A heap grows out of the ground in so long, s, from so much of its height. Given whole within two seconds they stood as clouds hundreds of metres high about the ball, and hid it. */
    private static final double SWELLS = 9, FLAT_AT_FIRST = .1;

    /**
     * The bank of dust round the foot. The flash heats the ground to a crust that bursts, the wave stirs the hot dust up a moment later, and it billows up by its own heat, here more and there less:
     * a wall of heaps, not a sheet. Only near a ball that is itself near the ground.
     */
    private static List<Emitter> bank(Rise r, Ground earth) {
        double rf = r.law(1).capR(), near = nearGround(r); if (near <= 0) return List.of(); List<Emitter> all = new ArrayList<>(); java.util.Random random = new java.util.Random(77);
        for (int n = 0; n < HEAPS; n++) {
            double turn = n * 2.39996 + .5 * random.nextDouble(), out = Math.sqrt((n + .5) / HEAPS), away = rf * (.4 + (FAR - .4) * out), tall = 1 - (1 - OUTWARDS) * out, wide = rf * (.3 + .2 * random.nextDouble()), at = (1 + away / 500) / r.pace, m = r.scale, area = near * THICK * Math.PI * wide * wide * m * m;
            List<Emitter.Key> keys = new ArrayList<>();
            for (int i = 0; i <= 6; i++) {
                double grown = i / 6., high = SQUAT * tall * (FLAT_AT_FIRST + (1 - FLAT_AT_FIRST) * grown);
                keys.add(new Emitter.Key(at + SWELLS * grown / r.pace, grown, new Shape(Shape.Kind.BALL, away * Math.cos(turn) * m, .65 * wide * high * m, away * Math.sin(turn) * m, 0, 0, 0, wide * m, 0, wide * high * m)));
            }
            double lift = TEPID * tall * tall * 4 / 3. * Math.PI * wide * wide * wide * Math.pow(m, 4) * r.pace * r.pace;
            Amounts dust = earth.dust(area, .1 * area);
            all.add(new Emitter(dust.plus(new Amounts(0, 0, 0, 0, 0, lift, 0, 0, 0, 0, 0)), keys, GroundWave.dust(earth), .6, 60 + n));
        }
        return all;
    }

    /** Tonnes of drops that fly up for each square metre of the column's side (est.: it is as white as it can be, and its fall drives out a surge one does not see through). */
    private static final double SPRAY = .1;

    /** The column of a burst on water ({@link WaterModel}): its water flies up at the speed that carries it so high, and falls. */
    private static List<Emitter> water(Rise r) {
        double wet = WaterModel.wetBurst(r.hob, r.kt); if (wet < .05) return List.of();
        double high = WaterModel.columnHeight(r.kt) * wet * r.scale, across = WaterModel.columnRadius(r.kt) * r.scale;
        return WaterBlast.thrown(high, across, 1000 * SPRAY * 2 * across * high, false, 35);
    }

    /** presentation: what fouls the drops of a cap over land, and its share of what they hide: on film of Grable the cap is grey brown, not the white of a cloud. */
    private static final Dust CAP = new Dust("cap", .68f, .2f, false, false, 1);
    private static final double FOUL = .75;

    /**
     * Water of the air that the cloud takes in as it rolls and rises: drops of it are what whitens the cap. The air comes in from below, up the middle of the
     * ring, and there its water turns to drops, as many as the cap holds by {@link MushroomModel.Shape#capDrops}; the flow carries them up and over the cap.
     * Round the ring's outside the air goes down past the cloud: drops born there stay behind and hang under the cap as a curtain. Over land soot, soil and brown gas come up with them.
     */
    private static List<Emitter> drops(Rise r, boolean clean) {
        double[] sum = new double[KEYS + 1]; for (int i = 0; i <= KEYS; i++) sum[i] = Math.max(i == 0 ? 0 : sum[i - 1], r.at[i].capDrops() * MushroomModel.capVolume(r.at[i]));
        List<Emitter.Key> keys = new ArrayList<>(); for (int i = 0; i <= KEYS; i++) keys.add(new Emitter.Key(r.age[i], Rise.share(sum, i), r.ball(i, 0, 0, r.at[i].ringA(), r.at[i].ringB())));
        double all = (sum[KEYS] - sum[0]) * r.scale * r.scale, foul = clean ? 0 : FOUL;
        List<Emitter> of = new ArrayList<>(List.of(new Emitter(Amounts.matter(0, 0, 0, (1 - foul) * all), keys, Dust.GREY, 0, 25)));
        if (foul > 0) of.add(new Emitter(Amounts.matter(0, foul * all, 0, 0), keys, CAP, 0, 25)); return of;
    }
}
