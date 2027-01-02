package ua.zentix.blast.law;

import ua.zentix.base.api.Shock;

/**
 * The one table from what comes to a body to what it loses: how quick its chest was driven in ({@link Chest}), how quick it was thrown and whether against something, how much heat its skin took, a piece that struck it. Shares of bodies as
 * lognormal curves. Each body has its luck, 0..1: worst luck dies at the edge of death, the rest lose health by how near it was. Asked for all that one burst did to a body together, so front and gas are one harm.
 */
public final class Harm {
    public static final double PSI = 6895;
    /** Death and grave injury of the lungs by a long wave, Pa, at half of the bodies (Glasstone and Dolan 1977, table 12.38), with the spread. Short ones go by {@link Chest}. */
    public static final double LUNG_DEATH = 62 * PSI, LUNG_DEATH_B = .19, LUNG_HURT = 25 * PSI, LUNG_HURT_B = .32;
    /** The same by the speed of the chest, m/s: more than half die over 12.8, grave injury lies from 7.5 to 16.9 (Axelsson and Yelverton 1996); where in that, by the reach of death the game has for a TNT and a creeper in the open. */
    public static final double CHEST_DEATH = 14, CHEST_DEATH_B = .1, CHEST_HURT = 11.5, CHEST_HURT_B = .25;
    /** Death and broken bones by a blow against something, m/s (table 12.49), and by tumbling over open ground (ch. 12; death est., as many times over the blow's as the injury is). */
    public static final double BLOW_DEATH = 16.5, BLOW_DEATH_B = .4, BLOW_HURT = 5.5, BLOW_HURT_B = .12, TUMBLE_HURT = 22.9, TUMBLE_HURT_B = .4, TUMBLE_DEATH = 69;
    /** Burns of the second degree in half of all skins by a short heat, J/m² (fig. 12.64, 4 cal/cm²), and death by burns through the skin over much of the body (est.). */
    public static final double BURN_HURT = 1.67e5, BURN_DEATH = 4e5, BURN_B = .18;
    /** J of a piece that strikes, and the share of a body where it kills (est.). */
    public static final double STRUCK_HURT = 79, STRUCK_DEATH = 150, STRUCK_B = .5, VITAL = .45;
    /** Most a survivor loses. */
    private static final double WORST = .95;
    /** Half the drag area over the mass of a standing human, m²/kg; wider bodies weigh more for their area. */
    public static final double DRAG = .3 / 70, WIDTH = .6;
    /** presentation: a small charge's wave lasts milliseconds and hardly moves a body; seen push over the law's. */
    private static final double PUSH = 4;
    private static final double FASTEST = 16;

    private Harm() {}

    /**
     * What one burst did to a body, by now.
     *
     * @param chest  m/s, the quickest its chest went in
     * @param thrown m/s, what the wind gave it
     * @param meets  something stands in the way it is thrown
     * @param heat   J/m² of its skin
     */
    public record Felt(double chest, double thrown, boolean meets, double heat) {
        public static final Felt NOTHING = new Felt(0, 0, false, 0);

        /** With what the gas did after the front. */
        public Felt and(Felt o) {
            return new Felt(Math.max(chest, o.chest), Math.max(thrown, o.thrown), meets || o.meets, heat + o.heat);
        }
    }

    /** Share of its health a body loses; 1: it dies. */
    public static double share(Felt f, double luck) {
        double dies = either(either(part(f.chest, CHEST_DEATH, CHEST_DEATH_B), f.meets ? part(f.thrown, BLOW_DEATH, BLOW_DEATH_B) : part(f.thrown, TUMBLE_DEATH, BLOW_DEATH_B)), part(f.heat, BURN_DEATH, BURN_B));
        double hurt = either(either(part(f.chest, CHEST_HURT, CHEST_HURT_B), f.meets ? part(f.thrown, BLOW_HURT, BLOW_HURT_B) : part(f.thrown, TUMBLE_HURT, TUMBLE_HURT_B)), part(f.heat, BURN_HURT, BURN_B));
        return loses(dies, hurt, luck);
    }

    /** What a body of that luck loses when so many of all die by it and so many are gravely hurt; 1: it dies. */
    public static double loses(double dies, double hurt, double luck) {
        return luck < dies ? 1 : Math.min(WORST, Math.max(dies, hurt) / Math.max(luck, 1e-9));
    }

    /**
     * Share of bodies gravely hurt by one piece of so many kilograms that strikes at so many metres a second, a splinter as a brick: half by 79 J (DoD 6055.09-M takes that for the threshold; the spread est.). Of several each leaves
     * {@code 1 - hurt} of those before it.
     */
    public static double hurts(double kg, double speed) {
        return part(.5 * kg * speed * speed, STRUCK_HURT, STRUCK_B);
    }

    /** The same of those who die: it has to strike head, chest or belly, and deep. */
    public static double kills(double kg, double speed) {
        return VITAL * part(.5 * kg * speed * speed, STRUCK_DEATH, STRUCK_B);
    }

    /** Speed, m/s, the wind behind the front gives a body {@code width} metres wide. */
    static double thrown(double peak, double seconds, double width) {
        double wind = Shock.wind(peak), rho = Shock.density(peak), k = drag(width), v = 0, dt = seconds / 24;
        for (int i = 0; i < 24 && wind > 0; i++) {
            double t = (i + .5) / 24, f = (1 - t) * Math.exp(-t), u = wind * f - v;
            if (u <= 0) break;
            // closed form of the step: dv = k·rho·u²·dt cannot pass the wind
            double g = k * (Shock.RHO0 + (rho - Shock.RHO0) * f) * u * dt;
            v += u * g / (1 + g);
        }
        return v;
    }

    /** {@link #DRAG} of a body so wide. */
    public static double drag(double width) {
        return DRAG * WIDTH / Math.max(.1, width);
    }

    /** What a front alone does to a body. {@code peak} Pa and {@code impulse} Pa s as they pass it. */
    public static Felt front(double peak, double impulse, double width) {
        if (peak <= 0) return Felt.NOTHING;
        double lasts = lasts(peak, impulse);
        return new Felt(Chest.speed(turned(peak), lasts), thrown(peak, lasts, width), true, 0);
    }

    /** On a body half turned to the wave: its pressure and half its wind's. */
    static double turned(double peak) {
        return peak + .5 * Shock.dynamic(peak);
    }

    /** Speed a body is seen to be pushed at by a front, m/s. */
    public static double push(double peak, double impulse, double width) {
        return peak <= 0 ? 0 : push(thrown(peak, lasts(peak, impulse), width));
    }

    static double push(double thrown) {
        return Math.min(FASTEST, PUSH * thrown);
    }

    /** Length of a pulse that falls off so ({@link Chest#falls}) with this peak and momentum, s. */
    static double lasts(double peak, double impulse) {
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
