package ua.zentix.base.api.sound;

/**
 * The roar of a stream of gas that leaves an opening into still air, by the stream alone: how fast, how hot, how wide. The mouth of a cave, a broken window and a slit are one law.
 * Lighthill 1952: the power of free turbulence goes as the eighth power of the speed; its pitch as speed over width (Strouhal).
 */
public final class JetNoise {
    /**
     * Sound power over ρ₀·c³·A at the speed of sound, and how it goes with the density of the stream (Stone, NASA TM X-71618, 1974; SAE ARP 876): 1.3·10⁻⁴ of the stream's own power there. What
     * is faster than sound turns no larger share of its power into sound than {@link #SHARE} (Sutherland 1993, of motors that burn their own store: 0.2 to 1 %).
     */
    private static final double STONE = 6.67e-5, SHARE = .005;
    /**
     * The edges of an opening sound as well, by the sixth power (Curle 1955), and are all that is heard of a slow stream: W·s⁶/m⁸. Grilles and orifices in ducts give 0 to 10 dB more (VDI 2081);
     * a hole in a wall has no blades (est.).
     */
    private static final double EDGES = 1e-12;
    /** Pitch of the most power by width and speed. */
    public static final double STROUHAL = .2;
    /** Speed of sound outside and density there, m/s, kg/m³. */
    private static final double C = 343, RHO = Air.DENSITY;

    private JetNoise() {}

    /**
     * @param area  of the opening, m²
     * @param speed of the stream, m/s
     * @param dense density of its gas, kg/m³
     * @return sound power, W
     */
    public static double watts(double area, double speed, double dense) {
        if (!(speed > 0) || !(area > 0)) return 0;
        double m = speed / C, own = .5 * dense * speed * speed * speed * area;
        return Math.min(SHARE * own, STONE * RHO * C * C * C * area * Math.pow(m, 7.5) * dense / RHO + EDGES * dense / RHO * Math.pow(speed, 6) * area);
    }

    /** Level of a power, dB over 10⁻¹² W. */
    public static double level(double watts) {
        return 10 * Math.log10(Math.max(watts, 1e-30) / 1e-12);
    }

    /** Hz at which most of the power is. {@code wide}: smaller side of the opening, m. */
    public static double pitch(double wide, double speed) {
        return STROUHAL * speed / Math.max(wide, .01);
    }

    /**
     * Its octaves, over the whole power (one below the lowest counts there as well, so nothing of the heard ones is raised): a broad hill that rises with the third power of the pitch and falls
     * with the first, the fine turbulence that is heard on all sides of a jet (Tam, Golebiowski, Seiner 1996).
     */
    public static double[] octaves(double wide, double speed) {
        double peak = pitch(wide, speed), all = 0;
        double[] out = new double[Propagation.BANDS];
        for (double f = 63 / 1024.; f < 70_000; f *= 2) all += hill(f / peak);
        for (int b = 0; b < out.length; b++) out[b] = 10 * Math.log10(Math.max(hill(Propagation.OCTAVES[b] / peak) / all, 1e-20));
        return out;
    }

    /** What of the whole power lies in the octaves that are heard, dB: most of a cave's is below them. */
    public static double heard(double[] octaves) {
        double sum = 0;
        for (double o : octaves) sum += Math.pow(10, o / 10);
        return 10 * Math.log10(sum);
    }

    /** Share of an octave, in any unit; 1 is where most is. */
    private static double hill(double x) {
        double y = x * Math.pow(3, .25);
        return y * y * y / (1 + y * y * y * y);
    }
}
