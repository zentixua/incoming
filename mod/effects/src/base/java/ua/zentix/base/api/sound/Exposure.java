package ua.zentix.base.api.sound;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import ua.zentix.base.api.Shock;

/**
 * How much of a blast wave the ear takes: the A-weighted energy of its pulse. A wave's first step is all the ear hears of a long one; a charge's is
 * over in milliseconds, so it hears the whole. Harm to hearing and the way a blast carries both go by it.
 */
public final class Exposure {
    /** Reference sound pressure, Pa. */
    public static final double REFERENCE_PA = 2e-5;
    /** Quiet rural night background, dBA (estimate: rural nights — 25–35 dBA). */
    public static final double QUIET_NIGHT_A = 30;
    /** Time over which hearing sums short-sound energy, s (temporal integration, ~200 ms). */
    public static final double INTEGRATION_S = 0.2;
    /**
     * ISO 9613-1 air absorption at 20 °C and 70 % humidity, dB/km, at 63 Hz … 8 kHz — same table as
     * {@code tools/build_sounds.py} ({@code AIR_DB_KM}); logarithmic interpolation; below 63 Hz and above 8 kHz, f².
     */
    private static final double[] AIR_HZ = {63, 125, 250, 500, 1000, 2000, 4000, 8000}, AIR_DB_KM = {0.1, 0.3, 1.1, 2.8, 5.0, 9.0, 22.9, 76.6};
    /** Energy integral frequencies, Hz: infrasound to upper hearing limit, logarithmic. */
    private static final double[] F = new double[480];
    private static final double[] A2 = new double[F.length], DF = new double[F.length];
    /** By charge in steps of half a percent: the law is dear. */
    private static final Map<Integer, Double> AUDIBLE = new ConcurrentHashMap<>();

    static {
        double lo = Math.log(1), hi = Math.log(40_000);
        for (int i = 0; i < F.length; i++) F[i] = Math.exp(lo + (hi - lo) * i / (F.length - 1));
        for (int i = 0; i < F.length; i++) {
            double a = aWeight(F[i]);
            A2[i] = a * a;
            // trapezoids on the logarithmic grid
            DF[i] = 0.5 * ((i + 1 < F.length ? F[i + 1] : F[i]) - (i > 0 ? F[i - 1] : F[i]));
        }
    }

    private Exposure() {}

    /**
     * A-weighting (IEC 61672-1), amplitude ratio: R_A(f) = 12194²·f⁴ / ((f² + 20.6²)·√((f² + 107.7²)(f² + 737.9²))·(f² +
     * 12194²)), +2.00 dB — 1 at 1 kHz.
     */
    public static double aWeight(double f) {
        double f2 = f * f;
        double ra = 12194.0 * 12194 * f2 * f2 / ((f2 + 20.6 * 20.6) * Math.sqrt((f2 + 107.7 * 107.7) * (f2 + 737.9 * 737.9)) * (f2 + 12194.0 * 12194));
        return ra * Math.pow(10, 2.0 / 20);
    }

    /**
     * A-energy of the wave at the ear, dB·s (LAE): Friedlander pulse (1 − t/t₊)·e^(−t/t₊) with peak {@code pa} Pa
     * (front is a step: fractional-millisecond rise at harmful pressures does not affect energy), spectrum
     * |P(ω)| = p·t₊·ωt₊ / (1 + (ωt₊)²), E = 2∫A²(f)|P(f)|² df.
     *
     * @param tPlus positive phase at the ear, s
     */
    public static double of(double pa, double tPlus) {
        return 20 * Math.log10(Math.max(pa, 1e-9) / REFERENCE_PA) + 10 * Math.log10(shape(tPlus, 0));
    }

    /**
     * Energy share of a unit-peak wave with phase {@code tPlus} received by hearing (A-weighted), s·Pa²/Pa²;
     * path {@code metres} absorbs high frequencies by ISO 9613-1 (0 — at source).
     */
    private static double shape(double tPlus, double metres) {
        double sum = 0, t = Math.max(1e-6, tPlus);
        for (int i = 0; i < F.length; i++) {
            double wt = 2 * Math.PI * F[i] * t, spectrum = t * wt / (1 + wt * wt);
            double air = metres > 0 ? Math.pow(10, -airDbPerKm(F[i]) * metres / 1000 / 10) : 1;
            sum += A2[i] * spectrum * spectrum * air * DF[i];
        }
        return 2 * sum;
    }

    /** Air absorption at frequency f, dB/km (ISO 9613-1, {@link #AIR_DB_KM}). */
    static double airDbPerKm(double f) {
        if (f <= AIR_HZ[0]) return AIR_DB_KM[0] * (f / AIR_HZ[0]) * (f / AIR_HZ[0]);
        int n = AIR_HZ.length - 1;
        if (f >= AIR_HZ[n]) return AIR_DB_KM[n] * (f / AIR_HZ[n]) * (f / AIR_HZ[n]);
        int i = 0;
        while (f > AIR_HZ[i + 1]) i++;
        double u = Math.log(f / AIR_HZ[i]) / Math.log(AIR_HZ[i + 1] / AIR_HZ[i]);
        return Math.exp(Math.log(AIR_DB_KM[i]) + u * Math.log(AIR_DB_KM[i + 1] / AIR_DB_KM[i]));
    }

    /** The same of a charge of {@code kg} of TNT in free air (over ground: of as much more as the wave is stronger) {@code metres} away, dB·s; the air on the way takes its highs. */
    public static double ofCharge(double kg, double metres) {
        return 20 * Math.log10(Math.max(Shock.peak(metres, kg), 1e-12) / REFERENCE_PA) + 10 * Math.log10(shape(Shock.phase(metres, kg), metres));
    }

    /**
     * How far off it is still heard on a quiet night, m: as much energy as the night gives ({@link #QUIET_NIGHT_A}) in the time the ear sums over
     * ({@link #INTEGRATION_S}), 23 dB·s. An upper estimate, over flat land: what hills, the day's warm ground and rain take, {@link Outdoor} counts. 0: no charge.
     */
    public static double audible(double kg) {
        return kg > 0 ? AUDIBLE.computeIfAbsent((int) Math.rint(200 * Math.log(kg)), k -> solve(Math.exp(k / 200.))) : 0;
    }

    /** Farther than this nobody is told of a blast, m: its sound would be a minute and a half on the way, and haze has closed by then. */
    public static final double FURTHEST = 32_000;

    /**
     * How far off a blast is told of and played, whoever's it is, m: as far as it is heard on a quiet night ({@link #audible}). Its smoke is not seen from further through the
     * haze of clear air ({@code ShownTest.toldAsFarAsItIsHeardOrSeen}); what hills, day, rain and distance leave of both is each client's to work out.
     *
     * @param kg of TNT in free air, more over ground ({@link Shock#GROUND}): what of the charge works in the open
     */
    public static double reach(double kg) {
        // almost every charge is heard there: where its range ends need not be looked for
        return kg >= Ends.KG ? FURTHEST : Math.min(FURTHEST, audible(kg));
    }

    /** As much as a quiet night gives the ear in the time it sums over, dB·s. */
    private static final double NIGHT = QUIET_NIGHT_A + 10 * Math.log10(INTEGRATION_S);

    /** The least charge heard at {@link #FURTHEST}, kg: some hundredths. Looked for once, when first asked. */
    private static final class Ends {
        static final double KG = least();

        private static double least() {
            double lo = 1e-6, hi = 1e6;
            for (int i = 0; i < 60; i++) {
                double mid = Math.sqrt(lo * hi);
                if (ofCharge(mid, FURTHEST) > NIGHT) hi = mid;
                else lo = mid;
            }
            return hi;
        }
    }

    private static double solve(double kg) {
        double threshold = NIGHT, lo = 1, hi = 1e7;
        if (ofCharge(kg, hi) >= threshold) return hi;
        for (int i = 0; i < 60; i++) {
            double mid = Math.sqrt(lo * hi);
            if (ofCharge(kg, mid) > threshold) lo = mid;
            else hi = mid;
        }
        return lo;
    }
}
