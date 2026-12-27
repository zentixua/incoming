package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.nuclear.model.DustModel;

/** Mass extinctions, m²/kg, of the engine's kinds of matter, from the size bins of {@link DustModel} (geometric optics k = 3Q/(2ρd)). */
public final class Grains {
    static final double G = 9.80665;
    /** Bins up to this one hang (3, 15, 40 µm: at most 0.12 m/s); the rest (120, 400 µm) fall. */
    static final int FINE_BINS = 3;
    /** Extinction of a kilogram of the whole bin mixture carried by its fine and its coarse bins. */
    public static final double MIX_FINE, MIX_COARSE;
    /** A kilogram of the small-particle mode (3 and 15 µm, what COMBIC's lofted fractions count), and of the coarse bins alone. */
    public static final double SMALL, COARSE;
    /** Settling speed the coarse kind falls at, m/s: its bins' mean by extinction. */
    public static final double COARSE_SETTLE;
    /** Soot and mist drops of radius r (geometric optics, 3/(2ρr)). */
    public static final double SOOT = CloudModel.SOOT_K;

    static {
        double fine = 0, coarse = 0, coarseMass = 0, fall = 0;
        for (int i = 0; i < DustModel.bins(); i++) {
            double k = DustModel.extinction(i) * DustModel.share(i);
            if (i < FINE_BINS) fine += k;
            else {
                coarse += k;
                coarseMass += DustModel.share(i);
                fall += k * DustModel.settling(i);
            }
        }
        MIX_FINE = fine;
        MIX_COARSE = coarse;
        COARSE = coarse / coarseMass;
        COARSE_SETTLE = fall / coarse;
        SMALL = (DustModel.extinction(0) * DustModel.share(0) + DustModel.extinction(1) * DustModel.share(1)) / (DustModel.share(0) + DustModel.share(1));
    }

    private Grains() {}

    /** Drops of radius {@code r}, m: m²/kg. */
    static double drops(double r) {
        return 3 / (2 * 1000 * r);
    }
}
