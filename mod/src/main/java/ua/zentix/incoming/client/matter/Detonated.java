package ua.zentix.incoming.client.matter;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;

/**
 * What a detonation gives the matter engine: the one place where that is said. The game ({@link MatterGame#nuclear}) and the lab ({@code LabMushroom}) both make its events here,
 * so what is seen in the lab is what the game does; nothing here asks for the client.
 *
 * @param cap where its cap is at an age, blocks from {@link #at}
 */
public record Detonated(Detonation d, boolean sea, Ground earth, DoubleFunction<Shape> cap) {
    /** Makes an event of a source at a place over ground of height {@code ground}; {@code kept}: seen with the effects switched off too. */
    public interface Maker { Matter.Event make(MatterSource source, Vec3 at, double ground, long seed, boolean kept); }

    /** Its events: the wave's haze, the cloud, the smoke of its fires; that one is null where it lights none. */
    public record Given(Matter.Event wave, Matter.Event cloud, Matter.@Nullable Event fires) {}

    /** The way of its cap by the detonation's own wind. */
    public static DoubleFunction<Shape> cap(Detonation d) {
        double[] w = wind(d); return Mushroom.cap(d.yieldKt(), d.hobMetres(), d.surface(), d.scale(), 1 / d.scale(), w[0], w[1]);
    }

    /** Wind 10 m up at the burst, m/s to the east and the south. */
    private static double[] wind(Detonation d) { Wind w = new Wind(d.windDir(), d.windSpeed()).low(); return new double[]{w.x() * w.speed(), w.z() * w.speed()}; }

    public Vec3 at() { return new Vec3(d.burst().x, d.groundY(), d.burst().z); }

    /**
     * All it gives. The cloud goes by the detonation's own clock and size: its law's second is {@code scale} of ours.
     *
     * @param shown the exposure its ball is shown with, over the view's
     * @param burns the fires' clock at an age, s
     * @param wet whether it is over water as far as is known when that is asked: a joiner's chunks may come after the events are made
     */
    public Given give(Maker to, DoubleSupplier shown, DoubleUnaryOperator burns, BooleanSupplier wet) { return give(to, shown, age -> 0, burns, wet); }

    /** The same for a player whose flash is off: {@code most}, the ceiling of its light on what it falls on at an age, s, by the view's exposure; 0: none ({@code NukeLight.ceiling}). */
    public Given give(Maker to, DoubleSupplier shown, DoubleUnaryOperator most, DoubleUnaryOperator burns, BooleanSupplier wet) {
        double kt = d.yieldKt(), hob = d.hobMetres(), scale = d.scale(); boolean surface = d.surface();
        Matter.Event wave = to.make(NuclearHaze.wave(d, sea), at(), d.groundY(), d.seed(), false).wide().left(age -> NuclearHaze.left(d, wet.getAsBoolean(), age));
        Matter.Event cloud = bodies(to.make(source(), at(), d.groundY(), d.seed(), true)).wide().glow(new Ball(d, cap, shown, most, false), new Ball(d, cap, shown, most, true))
                .hot(age -> Mushroom.hot(age, kt, surface, scale, 1 / scale, cap))
                .skin(age -> Mushroom.skin(MushroomModel.shape(Math.max(age / scale, .05), kt, hob, surface), kt, surface, cap.apply(age), earth == Ground.WATER));
        return new Given(wave, cloud, d.fires() ? to.make(NuclearHaze.fires(PallField.parcels(d), scale), at(), d.groundY(), d.seed(), false).wide().emitting(burns) : null);
    }

    /** What it will give at once, for {@link Matter#expect}: the bricks of its first moments are made for these. */
    public java.util.List<Matter.Event> coming(Maker to) {
        return java.util.List.of(bodies(to.make(source(), at(), d.groundY(), d.seed(), true)), to.make(NuclearHaze.wave(d, sea), at(), d.groundY(), d.seed(), false));
    }

    private MatterSource source() { double[] w = wind(d); return Mushroom.of(d.yieldKt(), d.hobMetres(), d.surface(), d.scale(), 1 / d.scale(), w[0], w[1], earth); }

    private Matter.Event bodies(Matter.Event e) {
        double kt = d.yieldKt(), hob = d.hobMetres(), scale = d.scale(); boolean surface = d.surface();
        return e.vast(cap, Mushroom.cell(kt, hob, surface, scale), age -> Mushroom.grown(age, kt, surface, 1 / scale)).thin(age -> Mushroom.fine(kt, hob, surface, scale, cap.apply(age)));
    }

    /**
     * The words by which the lab plays the same burst from the same place ({@code LabMushroom}): all that its matter depends on but the land. The eye counts too: the cells go by the distance from it.
     */
    public String words(Vec3 eye) {
        return String.format(java.util.Locale.ROOT, "kt=%s hob=%s surface=%d x=%s z=%s base=%s winddir=%s windspeed=%s seed=%d size=%s wave=%s visibility=%s fires=%d earth=%s sea=%d eyes=%.2f:%.2f:%.2f", d.yieldKt(), d.hobMetres(), d.surface() ? 1 : 0,
                d.burst().x, d.burst().z, d.groundY(), d.windDir(), d.windSpeed(), d.seed(), d.scale(), d.wave(), d.visibility(), d.fires() ? 1 : 0, earth.name().toLowerCase(java.util.Locale.ROOT), sea ? 1 : 0, eye.x, eye.y, eye.z);
    }

    /** How high above the ground it has mixed the air at an age, blocks. */
    public static double stirred(Detonation d, double age) { return Mushroom.stirred(d.yieldKt(), d.hobMetres(), d.surface(), d.scale(), 1 / d.scale(), age); }

    /**
     * What far smoke and dust lack of the ball's light beside the land there ({@link FlashLight#world}), as a light of its own over {@link Mushroom#shine}'s, whose numbers {@code out} is: the frame's exposure
     * follows the land's light, and by the light of the skin alone, an eightieth of it at 4.5 s of 15 kt, dust stood dark blue by night over orange land. A light of its own because the cloud's own smoke must
     * not have it: one light for both made the cap white. {@code light.csh} gives nothing near it to a core that has gone out (2), and a light half kept in is no wall's there; from 3 radii on it is whole.
     */
    static void beyond(MushroomModel.Shape s, double kt, boolean surface, double scale, double[] out) {
        FlashLight.world(s, kt, surface, WORLD);
        double wide = s.capR() * scale / out[3], leaves = 1 - out[7];
        for (int c = 0; c < 3; c++) out[4 + c] = Math.max(WORLD[c] * wide * wide - out[4 + c] * leaves, 0) / (1 - KEPT);
        out[7] = KEPT; out[8] = 2;
    }

    static final double KEPT = .5;
    /** Of the ceiling with the flash off: what the cloud's own fire may give to what it falls on, and what the far light may; together, with the lit air round it ({@code ROUND_}), even pale dust stays under white. */
    public static final double OWN = .4, FAR = .9;

    /** Brings the cloud's own light under the ceiling {@code most} by one share, so its hue stays; {@code by}: the frame's exposure. */
    static void held(double[] light, double by, double most) {
        double x = Math.max(light[4], Math.max(light[5], light[6])) * by / (OWN * most), h = 1 / Math.sqrt(1 + x * x);
        for (int c = 4; c < 7; c++) light[c] *= h;
    }

    /**
     * The far light with the flash off, place by place as on the land: the ball's light up to the ceiling and no more. Such is the light of a ball so wide that its own surface has the ceiling: within it all takes that, and beyond it falls as
     * the true ball's does. One share for the whole light made far dust black over orange land. No smoke within it is in another's shade; the cloud's own takes it too, for it is faint.
     */
    static void wide(MushroomModel.Shape s, double kt, boolean surface, double scale, double by, double most, double[] out) {
        FlashLight.world(s, kt, surface, WORLD);
        double over = Math.max(1, Math.max(WORLD[0], Math.max(WORLD[1], WORLD[2])) * by / (FAR * most));
        out[3] = s.capR() * scale * Math.sqrt(over);
        for (int c = 0; c < 3; c++) out[4 + c] = WORLD[c] / over;
        out[7] = 0; out[8] = 2;
    }

    private static final double[] WORLD = new double[4];

    /** The light of a detonation's fire on its smoke, and what far smoke lacks of it ({@link #beyond}). */
    private record Ball(Detonation d, DoubleFunction<Shape> cap, DoubleSupplier shown, DoubleUnaryOperator most, boolean far) implements Matter.Glow {
        private static final double[] LIGHT = new double[9];
        /** Dimmer than this beside noon white, it lights no smoke that is seen by day or night. */
        private static final double DARK = 1e-4;

        @Override public double end() { return CloudModel.stabilizationSeconds(d.yieldKt()) * d.scale(); }

        @Override
        public void at(double age, double[] out) {
            out[3] = 0; MushroomModel.Shape s = MushroomModel.shape(age / d.scale(), d.yieldKt(), d.hobMetres(), d.surface()); if (s == null) return;
            Mushroom.shine(s, d.yieldKt(), d.surface(), cap.apply(age), d.scale(), LIGHT);
            if (LIGHT[3] <= 0) return;
            double by = shown.getAsDouble(), ceiling = most.applyAsDouble(age);
            if (ceiling > 0 && far) wide(s, d.yieldKt(), d.surface(), d.scale(), by, ceiling, LIGHT);
            else if (ceiling > 0) held(LIGHT, by, ceiling);
            else if (far) beyond(s, d.yieldKt(), d.surface(), d.scale(), LIGHT);
            if (Math.max(LIGHT[4], LIGHT[5]) * (ceiling > 0 ? by : 1) < DARK) return;
            System.arraycopy(LIGHT, 0, out, 0, 4);
            for (int c = 4; c < 7; c++) out[c] = LIGHT[c] * by; out[7] = LIGHT[7]; out[8] = LIGHT[8];
        }
    }
}
