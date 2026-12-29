package ua.zentix.incoming.client.fx.smoke;

import org.jetbrains.annotations.Nullable;

import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.HobBlast;

/**
 * Wilson cloud ordinary HE: air is heated at the shock, then cools on isentropic expansion in the negative phase.
 * Condensation requires saturation, not a fixed RH threshold. Birk 2017, doi:10.1016/j.psep.2017.06.017.
 * SI units. Ambient 15°C is the same atmosphere as CloudModel. Aerosol nuclei are assumed available.
 * The negative phase is an estimate: continuation of Friedlander's b=1 profile, limited to half ambient pressure;
 * it is not a measured TNT negative-phase fit. Latent heating is included; droplet growth time is neglected.
 * The existing 20 kPa outer envelope is retained as a conservative rendering estimate, not a universal condensation
 * threshold: the equilibrium calculation alone would predict kilometre-wide clouds at exactly RH=1 and neglect
 * finite droplet growth. Neither this estimate nor the presentation is used by the nuclear cloud.
 */
public final class Condensation {
    private static final int RINGS = 24, DIRECTIONS = 48;
    private static final double P0 = BlastModel.P0 * 1000, T0 = CloudModel.T_AIR_K;
    private static final double RV = 461.5, RD = 287.05, CP = 1005, LV = 2.45e6;
    private static final double DROP_EXTINCTION = CloudModel.DROP_K * (1 - CloudModel.DROP_G);
    @Nullable
    private final ChemicalFront front;
    private final double humidity;
    private final double[] radius = new double[RINGS], volume = new double[RINGS];
    public final double reach, life;

    public Condensation(double kg, boolean surface, double humidity) {
        this.humidity = Math.max(0, Math.min(1, humidity));
        if (kg <= 0 || this.humidity <= 0) {
            front = null;
            reach = life = 0;
            return;
        }
        front = ChemicalFront.cached(kg, surface);
        double low = Math.max(0.5, 0.6 * Math.cbrt(kg));
        double high = BlastModel.rangeForSurfaceOverpressure(20, kg);
        double max = 0, last = 0;
        for (int i = 0; i < RINGS; i++) {
            double a = low * Math.pow(high / low, (double) i / RINGS), b = low * Math.pow(high / low, (i + 1.0) / RINGS);
            double r = Math.sqrt(a * b);
            radius[i] = r;
            volume[i] = (surface ? 2 : 4) * Math.PI / 3 * (b * b * b - a * a * a);
            double phase = BlastModel.chemicalPhaseSeconds(r, kg, surface);
            // Tangential view through the rarefaction shell; below the particle layer's visibility threshold no cloud.
            double tau = DROP_EXTINCTION * water(front.kpa(r), -Math.min(P0 * 0.5, 1000 * front.kpa(r) / Math.exp(2)), this.humidity)
                    * 2 * Math.sqrt(2 * r * 3 * phase * BlastModel.SOUND_SPEED);
            if (tau >= CloudModel.SEEN) {
                max = b;
                last = front.arrivalSeconds(r) + 8 * phase;
            }
        }
        reach = max;
        life = last;
    }

    /** Saturation pressure over water, Pa: Magnus (Alduchov & Eskridge 1996), appropriate near ambient temperature. */
    public static double saturation(double kelvin) {
        double c = kelvin - 273.15;
        return 610.94 * Math.exp(17.625 * c / (243.04 + c));
    }

    /** Dry parcel temperature, K, following a shock of peak kPa and expansion to ambient + deltaPa. */
    public static double temperature(double peakKpa, double deltaPa) {
        double p1 = P0 + 1000 * peakKpa;
        double rho = HobBlast.densityRatio(1000 * peakKpa);
        return T0 * p1 / P0 / rho * Math.pow((P0 + deltaPa) / p1, 2.0 / 7);
    }

    /** Condensed water, kg/m³ of expanded air, including the latent heat released to that parcel. */
    public static double water(double peakKpa, double deltaPa, double rh) {
        if (deltaPa >= 0 || rh <= 0) return 0;
        double p = P0 + deltaPa, dry = temperature(peakKpa, deltaPa);
        double vapor = Math.max(0, Math.min(1, rh)) * saturation(T0) * p / P0;
        if (vapor <= saturation(dry)) return 0;
        double rho = p / (RD * dry), lo = dry, hi = T0 + 100;
        for (int i = 0; i < 24; i++) {
            double t = 0.5 * (lo + hi), m = Math.max(0, (vapor - saturation(t)) / (RV * t));
            if (t - dry < LV * m / (rho * CP)) lo = t;
            else hi = t;
        }
        double t = 0.5 * (lo + hi);
        return Math.max(0, (vapor - saturation(t)) / (RV * t));
    }

    /** Rarefaction only, no water before the local positive phase is over. */
    public double density(double r, double seconds) {
        if (front == null) return 0;
        double plus = BlastModel.chemicalPhaseSeconds(r, front.tntKg, front.surface);
        double x = (seconds - front.arrivalSeconds(r)) / plus;
        if (x <= 1 || x >= 8) return 0;
        double peak = front.kpa(r), under = Math.min(P0 * 0.5, 1000 * peak * (x - 1) * Math.exp(-x));
        // Smooth truncation of the very weak tail; pressure returns to ambient.
        double tail = Math.min(1, 8 - x);
        return water(peak, -under * tail * tail * (3 - 2 * tail), humidity);
    }

    /**
     * The fog at {@code seconds} round (x, y, z): one ball of it ({@link ThinSmoke#fog}) a direction, holding the water of every shell there at
     * its middle radius. The pressure history is the ambient air's, not the hot products' in the ball of radius {@code ball} at
     * (bx, by, bz) from the point: what lies in it is left out, smoothly over the fog's own width (shape estimate).
     */
    public void draw(double seconds, double x, double y, double z, double bx, double by, double bz, double ball, ThinSmoke.Strips out) {
        draw(seconds, x, y, z, bx, by, bz, ball, (px, py, pz, sigma, area) -> ThinSmoke.fog(out, px, py, pz, sigma, area, seconds));
    }

    /** The same as lines. */
    public void lines(double seconds, double x, double y, double z, double bx, double by, double bz, double ball, ThinSmoke.Lines out) {
        float w = ThinSmoke.WATER;
        draw(seconds, x, y, z, bx, by, bz, ball, (px, py, pz, sigma, area) -> ThinSmoke.ball(out, px, py, pz, sigma, area, seconds, w, w, w, px, py, pz));
    }

    private interface Balls { void ball(double x, double y, double z, double sigma, double area); }

    private void draw(double seconds, double x, double y, double z, double bx, double by, double bz, double ball, Balls out) {
        if (front == null || seconds <= 0 || seconds >= life || reach <= 0) return;
        double sum = 0, mean = 0, square = 0;
        for (int j = 0; j < RINGS && radius[j] <= reach; j++) {
            double w = density(radius[j], seconds) * volume[j];
            sum += w;
            mean += w * radius[j];
            square += w * radius[j] * radius[j];
        }
        if (!(sum > 0)) return;
        mean /= sum;
        // as wide as the water lies along the ray, and wide enough that neighbours join
        double sigma = Math.max(Math.sqrt(Math.max(0, square / sum - mean * mean)), 0.14 * mean), area = sum * DROP_EXTINCTION / DIRECTIONS;
        for (int i = 0; i < DIRECTIONS; i++) {
            double vertical = (i + 0.5) / DIRECTIONS;
            if (!front.surface) vertical = 2 * vertical - 1;
            double horizontal = Math.sqrt(1 - vertical * vertical), az = i * Math.PI * (3 - Math.sqrt(5));
            double px = mean * horizontal * Math.cos(az), py = mean * vertical, pz = mean * horizontal * Math.sin(az);
            double d = Math.sqrt((px - bx) * (px - bx) + (py - by) * (py - by) + (pz - bz) * (pz - bz)), cold = Math.clamp((d - ball) / sigma, 0, 1);
            out.ball(x + px, y + py, z + pz, sigma, area * cold * cold * (3 - 2 * cold));
        }
    }
}
