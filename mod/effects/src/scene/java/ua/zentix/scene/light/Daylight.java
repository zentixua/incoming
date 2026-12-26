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

    private Daylight() {}

    /** Share of the light on open ground that comes from the sky, by channel, the sun's elevation having that sine. */
    static double share(int channel, double sinElevation) {
        double nm = Sight.CHANNEL_NM[channel], up = Sight.column(0, 1, Sight.AIR_HEIGHT), haze = Sight.column(0, 1, Sight.HAZE_HEIGHT);
        return -Math.expm1(-0.5 * Sight.cleanDepth(nm) * Sight.column(0, sinElevation, Sight.AIR_HEIGHT) / up
                - ONWARD * Sight.hazeDepth(nm) * Sight.column(0, sinElevation, Sight.HAZE_HEIGHT) / haze);
    }

    /**
     * @param sinElevation sine of the sun's elevation
     * @param strength     share of the beam that weather leaves; 0: no sun (night, the Nether)
     * @param open         light on open ground, sun and sky together
     * @param sun          the beam on a surface square to it, out
     * @param sky          the sky's light, out
     */
    public static void part(double sinElevation, double strength, float[] open, float[] sun, float[] sky) {
        for (int c = 0; c < 3; c++) {
            double beam = strength > 0 && sinElevation > 0 ? strength * (1 - share(c, sinElevation)) : 0;
            sun[c] = (float) (beam * open[c] / Math.max(sinElevation, 1e-3));
            sky[c] = (float) Math.max(open[c] * (1 - beam), LEAST * open[c]);
        }
    }
}
