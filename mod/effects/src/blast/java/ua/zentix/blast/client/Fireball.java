package ua.zentix.blast.client;

import ua.zentix.blast.run.Shown;

/**
 * Hot gas of a charge while it shines, by kilograms and height alone. It swells in a hundredth of a second, burns out while cooling from 3000 to
 * 1500 K, then rises and cools by the air it draws in (Morton, Taylor and Turner 1956) until it is dark.
 */
final class Fireball {
    /** Heat a kilogram leaves in the cloud, J: tops of real clouds, 92.6·W^¼ m (Church 1969). */
    static final double HEAT = 1.31e6;
    private static final double HOT = 3000, BURNT = 1500, AIR = 288, DARK = 798, G = 9.81, DRAWS = .285, STEP = .01;
    /** Light of a surface, the sunlit white wall is 1, red, green and blue by share of the burning time: visible light of real charges, 0.24 % of their energy (Khristoforov 2014). */
    private static final double[] SHARE = {0, .036, .09, .18, .36, .54, .89, 1}, RED = {1.5, 2.5, 3.6, 5.9, 10, 7.2, 1.1, 0}, GREEN = {.7, 1.2, 1.6, 2.6, 3.7, 2.3, .2, 0},
            BLUE = {.2, .37, .46, .62, .63, .2, 0, 0};

    final double radius, burns, dark;
    private final double foot;
    /** Every {@link #STEP} s after the burning. */
    private final double[] wide = new double[400], up = new double[400], kelvin = new double[400];

    /** @param high over the ground, m */
    Fireball(double kg, double high) {
        radius = Shown.BALL * Math.cbrt(kg);
        burns = .2 * Math.pow(kg, .35);
        // on the ground it is squeezed up, not half buried
        foot = high >= radius ? 0 : .45 * radius * (1 - high / radius);
        double u = radius * radius * radius, m = 0, f = u * G * (1 - AIR / BURNT), h = 0, t = burns;
        int i = 0;
        for (; i < wide.length; i++, t += STEP) {
            wide[i] = Math.cbrt(u);
            up[i] = h;
            kelvin[i] = AIR / (1 - f / u / G);
            if (kelvin[i] < DARK) break;
            double w = m / u;
            u += STEP * 3 * DRAWS * wide[i] * wide[i] * w;
            m += STEP * f;
            h += STEP * w;
        }
        dark = t;
    }

    double radius(double t) {
        return t >= dark ? 0 : t < burns ? radius * (.3 + .7 * (1 - Math.exp(-t / (.05 * burns)))) : at(wide, t);
    }

    /** Of its middle over the charge, m. */
    double rise(double t) {
        return t < burns ? foot * radius(t) / radius : foot + at(up, t);
    }

    double kelvin(double t) {
        return t < burns ? HOT + (BURNT - HOT) * t / burns : t >= dark ? 0 : at(kelvin, t);
    }

    private double at(double[] v, double t) {
        double s = Math.min((t - burns) / STEP, (dark - burns) / STEP - 1e-6);
        int i = (int) Math.max(0, s);
        return v[i] + (v[Math.min(i + 1, v.length - 1)] - v[i]) * Math.max(0, s - i);
    }

    /** Red, green and blue of its surface into {@code out} from {@code at} on. */
    void light(double t, double[] out, int at) {
        double u = t / burns;
        int i = 1;
        while (i < SHARE.length - 1 && SHARE[i] < u) i++;
        double f = Math.clamp((u - SHARE[i - 1]) / (SHARE[i] - SHARE[i - 1]), 0, 1);
        out[at] = RED[i - 1] + (RED[i] - RED[i - 1]) * f;
        out[at + 1] = GREEN[i - 1] + (GREEN[i] - GREEN[i - 1]) * f;
        out[at + 2] = BLUE[i - 1] + (BLUE[i] - BLUE[i - 1]) * f;
    }

    /**
     * How much of it is still fire to the eye, 0..1: what shines less than its own smoke in the light of the sky is smoke.
     *
     * @param sky 1 at noon, near 0 at night
     */
    double fire(double t, double sky) {
        double k = kelvin(t), hot = smooth((k - DARK) / (1200 - DARK));
        if (hot <= 0) return 0;
        // a black body by Wien's law at 555 nm: a hundredth of the white wall at 1260 K; smoke gives back a tenth of the sky
        double over = Math.log(.009) + 25920 * (1 / 1260. - 1 / k) - Math.log(.1 * Math.max(sky, 1e-4));
        return hot * smooth((over + 3.9) / 7.8);
    }

    private static double smooth(double x) {
        double u = Math.clamp(x, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** Picture of the baked fire that shows it: the first {@value #BURNING} burn, the rest cool. */
    double picture(double t) {
        return t < burns ? t / burns * (BURNING - 1) : BURNING - 1 + (PICTURES - BURNING) * Math.clamp((BURNT - kelvin(t)) / (BURNT - DARK), 0, 1);
    }

    static final int PICTURES = 48, BURNING = 32;
}
