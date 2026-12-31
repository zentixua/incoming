package ua.zentix.blast.law;

import ua.zentix.destruction.law.Cells;

/** How strong an explosion is: kilograms of TNT, and how much of it works into the open side. */
public final class Charge {
    /**
     * Game number, not physical: kg of TNT in an explosion of game power 1. The cube makes the reach of the real wave, which grows as
     * ∛W, grow as the game's own, which grows as the power. .3 puts death in the open where the game has it: TNT (power 4) 19 kg,
     * creeper (3) 8 kg.
     */
    public static final double PER_POWER = .3;
    /**
     * Stronger ones count as this, kg, for blocks, bodies, gas, sound and light alike: the laws look no further than a street. A power of 69 has it, or 5200 TNT that
     * go off as one. Whoever adds charges together asks {@link #held}, so no part of a blast is of another charge than the rest. Only the push on
     * lit TNT, items and carts is the game's, by its power.
     */
    public static final double MOST = 1e5;
    /** Part of the charge a solid surface beside it turns back: over ground 1.8 charges in all (TM 5-1300 has 1.7-1.8 on soil). */
    private static final double TURNED = .8;

    private Charge() {}

    public static double ofPower(double power) {
        return held(PER_POWER * power * power * power);
    }

    /** So many kilograms as the laws count them. */
    public static double held(double kg) {
        return Math.min(MOST, kg);
    }

    /**
     * Share of a charge {@code deep} m under a face that comes out of it as a wave and fire: whole on the face, none from the depth on at which
     * nothing is thrown out either, 1 m for the cube root of its kilograms (est.).
     */
    public static double vents(double kg, double deep) {
        double left = Math.max(0, 1 - Math.max(0, deep) / Math.cbrt(kg));
        return left * left * left;
    }

    /**
     * The charge in free air that gives the same wave on the open side: a surface within half a scaled metre mirrors the charge, one on
     * each of the three axes at most. In the air 1, on the ground 1.8, by a wall on the ground 3.2 times the charge.
     */
    public static double working(Cells cells, double x, double y, double z, double kg) {
        double far = Math.max(.75, .5 * Math.cbrt(kg)), all = kg;
        for (int axis = 0; axis < 3; axis++) all *= 1 + TURNED * Math.max(side(cells, x, y, z, axis, 1, far), side(cells, x, y, z, axis, -1, far));
        return all;
    }

    /** Share of a surface on one side: five looks, one from the charge and four a step beside. */
    private static double side(Cells cells, double x, double y, double z, int axis, int way, double far) {
        double step = far * .7, hit = 0, looks = 0;
        for (int k = 0; k < 5; k++) {
            double u = k == 1 ? step : k == 2 ? -step : 0, v = k == 3 ? step : k == 4 ? -step : 0;
            double px = axis == 0 ? x : x + u, py = axis == 1 ? y : axis == 0 ? y + u : y + v, pz = axis == 2 ? z : z + v;
            if (k > 0 && cells.at(floor(px), floor(py), floor(pz)).solid()) continue;
            looks++;
            for (double r = 0; r <= far; r += .25) {
                if (!cells.at(floor(axis == 0 ? px + way * r : px), floor(axis == 1 ? py + way * r : py), floor(axis == 2 ? pz + way * r : pz)).solid()) continue;
                hit++;
                break;
            }
        }
        return hit / looks;
    }

    static int floor(double v) {
        return (int) Math.floor(v);
    }
}
