package ua.zentix.incoming.nuclear.model;

/**
 * Black-body light in frame units: linear sRGB, a white wall under noon sun is 1. Planck's law over the visible
 * spectrum, CIE 1931 color-matching functions via the multi-lobe approximation of Wyman, Sloan, Shirley (2013), as for
 * fireball frames ({@code tools/gen_particles.py}). Brightness is referenced to the sun: a 5 800 K black body is the solar disk,
 * {@link #SUN_DISK} times brighter than a white wall (1.6·10⁹ cd/m² versus E/π ≈ 3.5·10⁴ cd/m² for a wall under sun and sky).
 */
public final class BlackBody {
    /** Solar disk relative to a white wall at noon. */
    public static final double SUN_DISK = 46_200;
    /** Sun's black-body temperature, K. */
    static final double SUN_K = 5_800;
    /** Wavelengths, nm: 380–780 in steps of 2. */
    private static final double FROM_NM = 380, TO_NM = 780, STEP_NM = 2;
    /** Second radiation constant c₂ = hc/k, m·K. */
    private static final double C2 = 1.4388e-2;
    /** XYZ → linear sRGB (D65). */
    private static final double[][] TO_RGB = {{3.2406, -1.5372, -0.4986}, {-0.9689, 1.8758, 0.0415}, {0.0557, -0.2040, 1.0570}};
    private static final double SUN_Y = xyz(SUN_K)[1];

    private BlackBody() {}

    /**
     * Black-body light at {@code kelvin} in frame units: linear sRGB r, g, b (nonnegative) and luminance Y
     * in {@code out} (4 numbers). Out-of-sRGB-gamut color is clipped per channel; luminance is the actual value.
     */
    public static void light(double kelvin, double[] out) {
        double[] xyz = xyz(kelvin);
        double k = SUN_DISK / SUN_Y;
        for (int i = 0; i < 3; i++) {
            double c = TO_RGB[i][0] * xyz[0] + TO_RGB[i][1] * xyz[1] + TO_RGB[i][2] * xyz[2];
            out[i] = Math.max(0, c) * k;
        }
        out[3] = xyz[1] * k;
    }

    /** Black-body luminance in frame units (a white wall at noon is 1). */
    public static double luminance(double kelvin) {
        return xyz(kelvin)[1] * SUN_DISK / SUN_Y;
    }

    /** Black-body XYZ (in its own units: Planck without the constants before the fraction, summed every 2 nm). */
    private static double[] xyz(double kelvin) {
        double x = 0, y = 0, z = 0;
        double[] lam = Cie.LAMBDA, lam5 = Cie.LAMBDA5, cx = Cie.X, cy = Cie.Y, cz = Cie.Z;
        for (int i = 0; i < lam.length; i++) {
            double b = 1 / (lam5[i] * Math.expm1(C2 / (lam[i] * kelvin)));
            x += b * cx[i];
            y += b * cy[i];
            z += b * cz[i];
        }
        return new double[]{x, y, z};
    }

    /**
     * The wavelength grid and the CIE lobes on it, computed once: they do not depend on temperature, and evaluating them per
     * call was most of a call's cost (ICBM plume light, {@code FlameModel}, hundreds of calls per altitude step). The sums
     * are term for term those of the per-call evaluation.
     */
    private static final class Cie {
        static final double[] LAMBDA, LAMBDA5, X, Y, Z;

        static {
            int n = 0;
            for (double nm = FROM_NM; nm <= TO_NM + 1e-9; nm += STEP_NM) n++;
            LAMBDA = new double[n];
            LAMBDA5 = new double[n];
            X = new double[n];
            Y = new double[n];
            Z = new double[n];
            int i = 0;
            for (double nm = FROM_NM; nm <= TO_NM + 1e-9; nm += STEP_NM, i++) {
                double lam = nm * 1e-9;
                LAMBDA[i] = lam;
                LAMBDA5[i] = Math.pow(lam, 5);
                X[i] = 1.056 * lobe(nm, 599.8, 37.9, 31.0) + 0.362 * lobe(nm, 442.0, 16.0, 26.7) - 0.065 * lobe(nm, 501.1, 20.4, 26.2);
                Y[i] = 0.821 * lobe(nm, 568.8, 46.9, 40.5) + 0.286 * lobe(nm, 530.9, 16.3, 31.1);
                Z[i] = 1.217 * lobe(nm, 437.0, 11.8, 36.0) + 0.681 * lobe(nm, 459.0, 26.0, 13.8);
            }
        }
    }

    /** CIE approximation lobe: a Gaussian with different widths on the left and right. */
    private static double lobe(double nm, double mu, double left, double right) {
        double s = nm < mu ? left : right, u = (nm - mu) / s;
        return Math.exp(-0.5 * u * u);
    }
}
