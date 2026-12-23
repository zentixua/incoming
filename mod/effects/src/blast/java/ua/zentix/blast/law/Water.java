package ua.zentix.blast.law;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A charge under water and the bodies in it. Water hardly gives, so the shock goes further than in air and hurts far more; near the surface the
 * echo from the air above cuts it short, so a shallow pond is safer than a deep one. Peak and decay: Swisdak 1978, NSWC/WOL/TR 76-116 part II,
 * table 2, for TNT.
 */
public final class Water {
    /** Speed of sound, m/s, and what it makes with the density of water, Pa·s/m. */
    private static final double SOUND = 1500, STIFF = 1.5e6;
    /** Beyond this many metres nothing is counted. */
    public static final int FURTHEST = 64;
    /** Deepest looked for a surface, m: under more water its echo comes when all is over. */
    private static final int DEEP = 24;
    /**
     * Impulse that kills half, Pa·s, of bodies of so many kg: fish of 0.3 kg (Yelverton and others 1975, by Keevin and Hempen 1997). Grows as mass
     * to 0.386 (est.); for a sheep it gives five times the impulse that hurts but never kills (Yelverton 1973), so injury is put at a fifth.
     */
    private static final double DEATH = 230, OF = .3, GROWS = .386, INJURY = .2, DEATH_B = .35, INJURY_B = .5;
    /**
     * Not physical: how many times more a body bears than in life. By the law a TNT kills a swimmer 20 m off, before they know of it; so it is about
     * twice as far as on land.
     */
    private static final double BEARS = 3;
    /** kg in a cubic metre of a body's box: a player is 70. */
    private static final double BOX = 108;
    private static final double WORST = .95, FASTEST = 5;

    private Water() {}

    /** Overpressure at {@code r} m, Pa. */
    static double peak(double r, double kg) {
        return 52.4e6 * Math.pow(Math.cbrt(kg) / Math.max(.3, r), 1.13);
    }

    /** Time the pressure takes to fall to a third, s. */
    static double decay(double r, double kg) {
        double w = Math.cbrt(kg);
        return 8.4e-5 * w * Math.pow(w / Math.max(.3, r), -.23);
    }

    /** Impulse, Pa·s, until the echo of the surface ends it: {@code deep} and {@code at} are the depths of charge and body, m. */
    static double impulse(double r, double kg, double deep, double at) {
        double d = decay(r, kg), echo = (Math.hypot(r, 2 * Math.sqrt(deep * at)) - r) / SOUND;
        return peak(r, kg) * d * (1 - Math.exp(-echo / d));
    }

    /** Whether a liquid fills the place. */
    public static boolean in(Cells cells, double x, double y, double z) {
        return Blast.water(cells.at(Charge.floor(x), Charge.floor(y), Charge.floor(z)));
    }

    /** Metres of water over a place; {@link #DEEP} at most, and so under a roof, which sends no such echo. */
    public static double depth(Cells cells, double x, double y, double z) {
        int bx = Charge.floor(x), by = Charge.floor(y), bz = Charge.floor(z);
        for (int k = 0; k < DEEP; k++) {
            Stuff s = cells.at(bx, by + k, bz);
            if (!Blast.water(s)) return s.solid() ? DEEP : Math.max(.1, by + k - y);
        }
        return DEEP;
    }

    /** Whether there is water all the way: the shock is lost in air and behind a wall. */
    static boolean open(Cells cells, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        int n = (int) Math.ceil(2 * Math.sqrt(dx * dx + dy * dy + dz * dz));
        for (int i = 1; i <= n; i++) if (!in(cells, x + dx * i / n, y + dy * i / n, z + dz * i / n)) return false;
        return true;
    }

    /**
     * What a charge does to a body in the same water.
     *
     * @param volume of the body's box, m³
     * @param luck 0..1, the body's own: the worst dies at the edge of death
     * @param out share of its health it loses (1: it dies) and the speed it is pushed at, m/s
     */
    public static void hit(Cells cells, double x, double y, double z, double kg, double bx, double by, double bz, double volume, double luck, double[] out) {
        out[0] = out[1] = 0;
        double r = Math.sqrt((bx - x) * (bx - x) + (by - y) * (by - y) + (bz - z) * (bz - z));
        if (r > FURTHEST || !in(cells, bx, by, bz) || !open(cells, x, y, z, bx, by, bz)) return;
        out[0] = share(impulse(r, kg, depth(cells, x, y, z), depth(cells, bx, by, bz)), volume, luck);
        out[1] = Math.min(FASTEST, peak(r, kg) / STIFF / 2);
    }

    static double share(double impulse, double volume, double luck) {
        double half = BEARS * DEATH * Math.pow(Math.max(.05, BOX * volume) / OF, GROWS), dies = Harm.part(impulse, half, DEATH_B);
        if (luck < dies) return 1;
        return Math.min(WORST, Math.max(dies, Harm.part(impulse, half * INJURY, INJURY_B) * .6) / Math.max(luck, 1e-9));
    }

    /** The part of a charge {@code deep} m under water that still works in the air above (est.): none from a third of a scaled metre on. */
    public static double vents(double kg, double deep) {
        return Math.max(0, 1 - deep / (.35 * Math.cbrt(kg)));
    }
}
