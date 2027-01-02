package ua.zentix.destruction.law;

import ua.zentix.base.api.Shock;

/**
 * What a front brings to a body that stands by itself and is narrow: a trunk, a mast. The wave is round it at once, so what was thrown back from its face is gone after three of its half widths at the speed of the front, and from then on only the
 * air that streams past pushes (clearing and drag, UFC 3-340-02, 2-15). Close by, where the whole push is shorter than that, it gets all of it. It is as wide as its stuff is thick.
 * <p>
 * A lone trunk of a quarter of a metre, five to eight blocks tall, so goes 41 to 50 m from 7.7 t of TNT, the charge that clears a wood for helicopters to some 40 m; 4 to 5 m from 50 kg, one or two from a block of TNT. Nothing is fitted.
 */
public final class Slender {
    /** Of a round body (Hoerner). */
    private static final double DRAG = 1.2;
    private static final double AIR = 101_325;

    private Slender() {}

    /**
     * @param peak Pa and {@code push} Pa s of the wave there
     * @return Pa and Pa s along its way, for a whole face of a block: a round body has no faces
     */
    public static double[] gets(Stuff s, double peak, double push) {
        if (!(peak > 0)) return new double[2];
        double wide = s.thickness(), on = Break.onFace(peak, 1), lasts = 2 * push / peak, clear = Math.min(lasts, 1.5 * wide / Shock.front(peak)), left = 1 - clear / lasts;
        double wind = 2.5 * peak * peak / (peak + 7 * AIR);
        return new double[]{on * wide, wide * (on * clear * (1 + left) / 2 + DRAG * wind * lasts * left * left / 3)};
    }
}
