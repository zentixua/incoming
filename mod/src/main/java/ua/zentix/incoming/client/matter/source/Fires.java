package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.smoke.FirePlume;

import java.util.List;

/** Fires our strikes leave: burning crater fuel and a failed substation's oil. Heat and soot leave the flame over its height. */
public final class Fires {
    /**
     * Transformer oil burning as a pool: NFPA 92 (2015), table B.5.1, hydrocarbon transformer oil: 0.039 kg/(m²·s), 46.4 MJ/kg (rounded to
     * 46; its note c calls the rate uncertain: two points). Pool area, m², and soot yield 0.06 kg/kg are estimates (est.).
     */
    public static final double OIL_AREA = 2, OIL_WATTS = 0.039 * OIL_AREA * 46e6, OIL_SOOT = 0.06 / 46e6;
    static final double UNEVEN = 0.4;

    private Fires() {}

    /** A substation's oil burning evenly for {@code seconds} s. */
    public static MatterSource substation(double seconds, long seed) {
        return burning(OIL_WATTS, OIL_SOOT, Math.sqrt(OIL_AREA / Math.PI), seconds, seed);
    }

    /** {@code seconds} s of a fire of {@code watts} over a source of radius {@code radius}, m. */
    public static MatterSource burning(double watts, double sootPerJoule, double radius, double seconds, long seed) {
        if (!(watts > 0) || !(seconds > 0)) return MatterSource.NONE;
        Amounts a = Amounts.heat(watts * seconds * FirePlume.CONVECTIVE).plus(Amounts.matter(watts * seconds * sootPerJoule * Grains.SOOT, 0, 0, 0));
        Shape column = Shape.column(0, 0, 0, 0, flame(watts, radius), 0, radius);
        return MatterSource.of(List.of(Emitter.of(a, 0, seconds, 1, new Emitter.Course() {
            @Override
            public double share(double f) {
                return f;
            }

            @Override
            public Shape shape(double f) {
                return column;
            }
        }, Ground.SOIL.dust, UNEVEN, seed)));
    }

    /** Heskestad flame height, m: 0.235·Q^⅖ − 1.02·D, Q in kW, at least half a metre. */
    static double flame(double watts, double radius) {
        return Math.max(0.5, 0.235 * Math.pow(watts / 1e3, 0.4) - 1.02 * 2 * radius);
    }
}
