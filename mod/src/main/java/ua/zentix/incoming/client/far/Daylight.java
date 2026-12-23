package ua.zentix.incoming.client.far;

/**
 * The world's open-air light parted into the sun's beam and the sky's own light, linear, by display channel. No Minecraft.
 * <p>
 * What the sky gives is what the air has taken out of the beam and sends on down: half of what clean air scatters (Rayleigh, as much up as
 * down) and {@link #ONWARD} of what haze does, in the same air as {@link Sight#sunThroughAir}. Overhead that is 0.17, 0.20 and 0.27 of red,
 * green and blue: shade 1.6 times bluer than sunlight and sky together. The colour of the sky as the frame shows it is no measure of that light:
 * the eye sees vanilla's saturated blue overhead, a shaded side is lit by the bright pale sky near the horizon too.
 */
public final class Daylight {
    /** Share of the light haze scatters that goes on forward (est.: asymmetry about 0.65 of continental aerosol). */
    static final double ONWARD = 0.8;
    /** Least share of the light that comes from the sky, whatever the beam. */
    static final double LEAST = 0.1;

    private Daylight() {}

    /** Share of the light on open ground under the overhead sun that comes from the sky, by channel. */
    static double share(int channel) {
        double nm = Sight.CHANNEL_NM[channel];
        return -Math.expm1(-0.5 * Sight.cleanDepth(nm) - ONWARD * Sight.hazeDepth(nm));
    }

    /**
     * @param sinElevation sine of the sun's elevation
     * @param strength     share of the beam that weather leaves; 0: no sun (night, the Nether)
     * @param open         light on open ground, sun and sky together
     * @param sun          the beam on a surface square to it, out
     * @param sky          the sky's light, out
     */
    public static void part(double sinElevation, double strength, float[] open, float[] sun, float[] sky) {
        double[] through = new double[3];
        if (strength > 0) Sight.sunThroughAir(sinElevation, 0, through);
        for (int c = 0; c < 3; c++) {
            sun[c] = (float) (strength * through[c] * (1 - share(c)));
            sky[c] = (float) Math.max(open[c] - sun[c] * Math.max(sinElevation, 0), LEAST * open[c]);
        }
    }
}
