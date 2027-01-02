package ua.zentix.scene.light;

/**
 * The world's open-air light parted into the sun's beam and the sky's own light, linear, by display channel. No Minecraft.
 * <p>
 * What the sky gives is what the air has taken out of the beam and sends on down: half of what clean air scatters (Rayleigh, as much up as
 * down) and {@link #ONWARD} of what haze does, along the beam's slant way through the same air as {@link Sight#sunThroughAir}. The game's ground is hardly darker by a low sun than at noon:
 * the eye is adapted to it, and to beam and sky alike. Were the sky alone to make up for what a low beam loses, at 10
 * degrees the shade would have five times a noon's light and the sun next to none, and all matter would be flat. Overhead the sky gives 0.17, 0.20 and 0.27 of red,
 * green and blue: shade 1.6 times bluer than sunlight and sky together. The colour of the sky as the frame shows it is no measure of that light:
 * the eye sees vanilla's saturated blue overhead, a shaded side is lit by the bright pale sky near the horizon too.
 */
public final class Daylight {
    /** Share of the light haze scatters that goes on forward (est.: asymmetry about 0.65 of continental aerosol). */
    static final double ONWARD = 0.8;
    /** Least share of the light that comes from the sky, whatever the beam. */
    static final double LEAST = 0.1;

    /**
     * Presentation: under a low sun what it shines on is no brighter than about so many times the ground, to which the eye is used, or a cloud would be white and flat.
     */
    static final double DAZZLES = 3;
    /** Sines of the sun's elevation between which its disc comes out of the horizon. */
    static final double SET = -.005, RISEN = .02;
    /** Sine of ten degrees: from there up the beam and the sky together are the light on open ground, below it the eye is used to the dim ground and the sun dazzles. */
    static final double LOW = .17;

    private Daylight() {}

    /** Share of the light on open ground that comes from the sky, by channel, the sun's elevation having that sine. */
    static double share(int channel, double sinElevation) {
        double nm = Sight.CHANNEL_NM[channel], up = Sight.column(0, 1, Sight.AIR_HEIGHT), haze = Sight.column(0, 1, Sight.HAZE_HEIGHT);
        return -Math.expm1(-0.5 * Sight.cleanDepth(nm) * Sight.column(0, sinElevation, Sight.AIR_HEIGHT) / up
                - ONWARD * Sight.hazeDepth(nm) * Sight.column(0, sinElevation, Sight.HAZE_HEIGHT) / haze);
    }

    /** Light of a clear sky on open ground, that of a noon's sun and sky being 1 (est., tables of illuminance: 400 lx at sunset, 2.5 klx at 5 degrees, 5 klx at 10). */
    private static double skylight(double sinElevation) { return Math.min(.004 + .3 * sinElevation, .2); }

    /**
     * The beam of a low sun on a surface square to it, by channel, light on open ground being 1. It shines through air as clear as the frame shows it ({@link Sight#FAR_CLEAR}); by the thicker haze of
     * {@link #share} a sun that stood blazing on the horizon lit nothing, and smoke before it was grey all round.
     */
    static void low(double sinElevation, double[] into) {
        double up = Math.clamp(Math.min((sinElevation - SET) / (RISEN - SET), (LOW - sinElevation) / .04), 0, 1), s = Math.max(sinElevation, 0), bright = 0;
        double clean = Sight.column(0, s, Sight.AIR_HEIGHT) - Sight.column(0, 1, Sight.AIR_HEIGHT), haze = Sight.column(0, s, Sight.HAZE_HEIGHT) - Sight.column(0, 1, Sight.HAZE_HEIGHT);
        for (int c = 0; c < 3; c++) into[c] = Math.exp(-clean * Sight.cleanDepth(Sight.CHANNEL_NM[c]) - haze * Sight.hazeDepth(Sight.CHANNEL_NM[c], Sight.FAR_CLEAR));
        double ground = skylight(s) + s * into[1];
        for (int c = 0; c < 3; c++) { into[c] /= ground; bright += into[c] * (c == 0 ? .2126 : c == 1 ? .7152 : .0722); }
        for (int c = 0; c < 3; c++) into[c] *= up * up * (3 - 2 * up) / (1 + bright / DAZZLES);
    }

    /** What a thick cloud of white matter shows of this light where it is brightest, linear, by channel (fitted to the engine's picture of spray at noon and by a sun 8 and 3 degrees high, within a tenth). */
    static double[] onWhite(double sinElevation, float[] sun, float[] sky) {
        double up = Math.clamp(sinElevation, 0, 1); up *= up; double[] o = new double[3]; for (int c = 0; c < 3; c++) o[c] = (.44 + .64 * up) * sun[c] + (.35 + .5 * up) * sky[c]; return o;
    }

    /**
     * @param sinElevation sine of the sun's elevation
     * @param strength     share of the beam that weather leaves; 0: no sun (night, the Nether)
     * @param open         light on open ground, sun and sky together
     * @param sun          the beam on a surface square to it, out
     * @param sky          the sky's light, out
     */
    public static void part(double sinElevation, double strength, float[] open, float[] sun, float[] sky) {
        double[] low = new double[3]; if (strength > 0 && sinElevation < LOW) low(sinElevation, low);
        for (int c = 0; c < 3; c++) {
            double beam = strength > 0 && sinElevation > 0 ? strength * (1 - share(c, sinElevation)) : 0;
            sun[c] = (float) (open[c] * Math.max(beam / Math.max(sinElevation, 1e-3), strength * low[c]));
            sky[c] = (float) Math.max(open[c] * (1 - beam), LEAST * open[c]);
        }
    }
}
