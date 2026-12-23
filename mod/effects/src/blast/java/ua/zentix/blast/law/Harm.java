package ua.zentix.blast.law;

import ua.zentix.base.api.Shock;

/**
 * What a wave does to a body: Glasstone and Dolan 1977, ch. 12 (lungs by pressure, blows by the speed it is thrown at), shares of
 * bodies as lognormal curves. Each body has its luck, 0..1: worst luck dies at the edge of death, the rest lose health by how near it was.
 */
public final class Harm {
    private static final double PSI = 6895;
    /** Death and grave injury of the lungs, Pa, at half of the bodies (table 12.38), with the spread. */
    private static final double LUNG_DEATH = 62 * PSI, LUNG_DEATH_B = .19, LUNG_HURT = 25 * PSI, LUNG_HURT_B = .32;
    /** Death and broken bones by a blow, m/s (table 12.49). */
    private static final double BLOW_DEATH = 16.5, BLOW_DEATH_B = .4, BLOW_HURT = 5.5, BLOW_HURT_B = .12;
    /** Most a survivor loses. */
    private static final double WORST = .95;
    /** Drag area over mass of a standing human, m²/kg; wider bodies weigh more for their area. */
    private static final double DRAG = .6 / 70, WIDTH = .6;
    /** presentation: a small charge's wave lasts milliseconds and hardly moves a body; seen push over the law's. */
    private static final double PUSH = 4;
    private static final double FASTEST = 16;

    private Harm() {}

    /** Speed, m/s, the wind behind the front gives a body {@code width} metres wide. */
    static double thrown(double peak, double seconds, double width) {
        double wind = Shock.wind(peak), rho = Shock.density(peak), k = .5 * DRAG * WIDTH / Math.max(.1, width), v = 0, dt = seconds / 24;
        for (int i = 0; i < 24 && wind > 0; i++) {
            double t = (i + .5) / 24, f = (1 - t) * Math.exp(-t), u = wind * f - v;
            if (u <= 0) break;
            // closed form of the step: dv = k·rho·u²·dt cannot pass the wind
            double g = k * (Shock.RHO0 + (rho - Shock.RHO0) * f) * u * dt;
            v += u * g / (1 + g);
        }
        return v;
    }

    /** Speed a body is seen to be pushed at, m/s. */
    public static double push(double peak, double impulse, double width) {
        return peak <= 0 ? 0 : Math.min(FASTEST, PUSH * thrown(peak, length(peak, impulse), width));
    }

    /**
     * How many times more pressure lungs bear in a pulse of {@code seconds} than in a long one (Bowen, Fletcher, Richmond 1968, 70 kg:
     * 61.5·(1 + 6.76·T^-1.064) psi, T in ms).
     */
    static double brief(double seconds) {
        return 1 + 6.76 * Math.pow(Math.max(1e-6, seconds * 1000), -1.064);
    }

    /** Share of its health a body loses; 1: it dies. */
    public static double share(double peak, double impulse, double width, double luck) {
        if (peak <= 0) return 0;
        // half turned to the wave: pressure and half the wind's
        double p = peak + .5 * Shock.dynamic(peak), brief = brief(length(peak, impulse)), v = thrown(peak, length(peak, impulse), width);
        // not physical: death with half of the relief, for splinters and thrown earth the law leaves out; so it reaches as far as the game's
        double dies = either(part(p / Math.sqrt(brief), LUNG_DEATH, LUNG_DEATH_B), part(v, BLOW_DEATH, BLOW_DEATH_B));
        if (luck < dies) return 1;
        double hurt = either(part(p / brief, LUNG_HURT, LUNG_HURT_B), part(v, BLOW_HURT, BLOW_HURT_B));
        return Math.min(WORST, Math.max(dies, hurt) / Math.max(luck, 1e-9));
    }

    /** Length of a Friedlander-like pulse with this peak and momentum, s. */
    private static double length(double peak, double impulse) {
        return Math.E * impulse / peak;
    }

    private static double either(double a, double b) {
        return 1 - (1 - a) * (1 - b);
    }

    /** Share of bodies hurt at {@code x} when half are at {@code half}. */
    static double part(double x, double half, double spread) {
        if (x <= 0) return 0;
        double z = Math.log(x / half) / spread, t = 1 / (1 + .2316419 * Math.abs(z));
        if (z < -8) return 0;
        double tail = Math.exp(-.5 * z * z) / Math.sqrt(2 * Math.PI) * t * (.319381530 + t * (-.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
        return z >= 0 ? 1 - tail : tail;
    }
}
