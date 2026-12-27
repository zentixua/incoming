package ua.zentix.base.api;

/**
 * Shock wave of a chemical charge in air: Kinney and Graham 1985, "Explosive Shocks in Air" (pressure, phase, impulse), and Rankine-Hugoniot
 * behind the front. Charge in kg TNT in free air: what stands round it is the caller's to count. One law for blocks, bodies and ears.
 */
public final class Shock {
    /** Pressure, speed of sound and density of still air at the ground. */
    public static final double P0 = 101_325, SOUND = 343, RHO0 = 1.225;

    /** On hard ground a charge works as this much more of it: the ground gives the wave back, less what digs the crater. */
    public static final double GROUND = 1.8;

    private Shock() {}

    /** Incident overpressure at {@code r}, Pa. */
    public static double peak(double r, double kg) {
        double z = Math.max(0, r) / Math.cbrt(kg), a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35;
        return P0 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d));
    }

    /** Incident impulse of the positive phase, Pa·s. */
    public static double impulse(double r, double kg) {
        double w = Math.cbrt(kg), z = Math.max(1e-3, r / w), a = z / .23, b = z / 1.55;
        return 100 * w * .067 * Math.sqrt(1 + a * a * a * a) / (z * z * Math.cbrt(1 + b * b * b));
    }

    /** Length of the positive phase, s. */
    public static double phase(double r, double kg) {
        double w = Math.cbrt(kg), z = Math.max(1e-6, r / w), a = z / .02, b = z / .74, c = z / 6.9;
        return 1e-3 * w * 980 * (1 + Math.pow(z / .54, 10)) / ((1 + a * a * a) * (1 + Math.pow(b, 6)) * Math.sqrt(1 + c * c));
    }

    /** Pressure on a wall that stands across the way of a wave of {@code peak}, Pa. */
    public static double reflected(double peak) {
        return 2 * peak * (7 * P0 + 4 * peak) / (7 * P0 + peak);
    }

    /** Speed of the front, m/s. */
    public static double front(double peak) {
        return SOUND * Math.sqrt(1 + 6 * Math.max(0, peak) / (7 * P0));
    }

    /** Speed of the air right behind the front, m/s. */
    public static double wind(double peak) {
        double x = Math.max(0, peak) / P0;
        return SOUND * 5 * x / 7 / Math.sqrt(1 + 6 * x / 7);
    }

    /** Density of the air right behind the front, kg/m³. */
    public static double density(double peak) {
        return RHO0 * (7 * P0 + 6 * peak) / (7 * P0 + peak);
    }

    /** Pressure of the moving air behind the front, Pa. */
    public static double dynamic(double peak) {
        return 2.5 * peak * peak / (7 * P0 + peak);
    }

    /** When the front reaches every whole metre up to {@code metres}, s. */
    public static float[] arrival(int metres, double kg) {
        float[] at = new float[metres + 2];
        double t = 0;
        for (int m = 1; m < at.length; m++) {
            for (int k = 0; k < 4; k++) t += .25 / front(peak(m - 1 + .125 + .25 * k, kg));
            at[m] = (float) t;
        }
        return at;
    }
}
