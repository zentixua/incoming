package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.nuclear.model.FuelPool;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

/** Fires our strikes leave: burning crater fuel and a failed substation's oil. Heat and soot leave the flame over its height. */
public final class Fires {
    /**
     * Transformer oil burning as a pool: NFPA 92 (2015), table B.5.1, hydrocarbon transformer oil: 0.039 kg/(m²·s), 46.4 MJ/kg (rounded to
     * 46; its note c calls the rate uncertain: two points). Pool area, m², and soot yield 0.06 kg/kg are estimates (est.).
     */
    public static final double OIL_AREA = 2, OIL_WATTS = 0.039 * OIL_AREA * 46e6, OIL_SOOT = 0.06 / 46e6;
    static final double UNEVEN = 0.4;

    private Fires() {}

    /** Fuel burning out in a crater. */
    public static MatterSource pool(FuelPool pool, long seed) {
        if (!(pool.seconds() > 0)) return MatterSource.NONE;
        int n = 24;
        double[] sum = new double[n + 1];
        for (int i = 1; i <= n; i++) sum[i] = sum[i - 1] + 0.5 * (pool.share(pool.seconds() * (i - 1) / n) + pool.share(pool.seconds() * i / n));
        return fire(pool.watts() * sum[n] * pool.seconds() / n, pool.fuel().sootYield / pool.fuel().heatJPerKg, pool.radius(), pool.seconds(), n,
                f -> sum[(int) Math.round(f * n)] / sum[n], f -> pool.watts() * Math.max(pool.share(f * pool.seconds()), 0.05), seed);
    }

    /** A substation's oil burning evenly for {@code seconds} s. */
    public static MatterSource substation(double seconds, long seed) {
        if (!(seconds > 0)) return MatterSource.NONE;
        return fire(OIL_WATTS * seconds, OIL_SOOT, Math.sqrt(OIL_AREA / Math.PI), seconds, 1, f -> f, f -> OIL_WATTS, seed);
    }

    /** {@code seconds} s of a fire of {@code watts} over a source of radius {@code radius}, m. */
    public static MatterSource burning(double watts, double sootPerJoule, double radius, double seconds, long seed) {
        if (!(watts > 0) || !(seconds > 0)) return MatterSource.NONE;
        return fire(watts * seconds, sootPerJoule, radius, seconds, 1, f -> f, f -> watts, seed);
    }

    private static MatterSource fire(double joules, double sootPerJoule, double radius, double seconds, int n, DoubleUnaryOperator share,
                                     DoubleUnaryOperator watts, long seed) {
        Amounts a = Amounts.heat(joules * FirePlume.CONVECTIVE).plus(Amounts.matter(joules * sootPerJoule * Grains.SOOT, 0, 0, 0));
        return MatterSource.of(List.of(Emitter.of(a, 0, seconds, n, new Emitter.Course() {
            @Override
            public double share(double f) {
                return share.applyAsDouble(f);
            }

            @Override
            public Shape shape(double f) {
                return Shape.column(0, 0, 0, 0, flame(watts.applyAsDouble(f), radius), 0, radius);
            }
        }, Ground.SOIL.dust, UNEVEN, seed)));
    }

    /** Heskestad flame height, m: 0.235·Q^⅖ − 1.02·D, Q in kW, at least half a metre. */
    static double flame(double watts, double radius) {
        return Math.max(0.5, 0.235 * Math.pow(watts / 1e3, 0.4) - 1.02 * 2 * radius);
    }
}
