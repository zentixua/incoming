package ua.zentix.incoming.client.fx.probe;

import java.util.function.DoubleUnaryOperator;

/**
 * A room as one well-mixed zone fed through its openings (NIST CFAST's compartment, one zone): the indoor concentration is
 * the outdoor concentration at the openings convolved with k exp(−k τ), k = Q / V ({@code docs/design/smoke-matter.md}
 * section 6). Closed form, no state: exact for an outdoor history that is linear between nodes. Minecraft-free.
 */
public final class BoxModel {
    private BoxModel() {}

    /** Outdoor history node spacing, s, and the longest history read, s. */
    public static final double NODE = 2, HORIZON = 600;
    /** Single-sided wind ventilation (Warren and Parkins 1985): Q = 0.025 A U; floor 0.05 m/s through the opening (est.). */
    static final double WIND_SHARE = 0.025, CALM_SPEED = 0.05;

    /** Exchange rate k = Q / V, 1/s, of a room of {@code volume} m^3 with {@code opening} m^2 of openings in wind {@code wind} m/s. */
    public static double rate(double volume, double opening, double wind) {
        if (volume <= 0 || opening <= 0) return 0;
        return Math.max(WIND_SHARE * opening * wind, CALM_SPEED * opening) / volume;
    }

    /**
     * Indoor concentration now for exchange rate {@code k}, the outdoor concentration {@code outdoorAgo(τ)} τ seconds ago
     * (read at nodes {@link #NODE} apart back to the horizon; beyond it the last node holds).
     */
    public static double indoor(double k, DoubleUnaryOperator outdoorAgo) {
        if (k <= 0) return 0;
        double h = NODE, horizon = Math.min(HORIZON, Math.max(h, 7 / k));
        double sum = 0, c0 = outdoorAgo.applyAsDouble(0), t0 = 0;
        double eh = Math.exp(-k * h), seg1 = (1 - eh * (1 + k * h)) / k;
        while (t0 < horizon - 1e-9) {
            double t1 = t0 + h, c1 = outdoorAgo.applyAsDouble(t1), e0 = Math.exp(-k * t0);
            // integral over [t0, t1] of (c0 + (c1 − c0)(τ − t0)/h) k e^(−kτ) dτ
            sum += c0 * e0 * (1 - eh) + (c1 - c0) / h * e0 * seg1;
            c0 = c1;
            t0 = t1;
        }
        return sum + c0 * Math.exp(-k * t0);
    }

    /** Time for a sealed-then-opened room under a constant outdoor concentration to reach half of it, s: ln 2 / k. */
    public static double halfTime(double k) {
        return k > 0 ? Math.log(2) / k : Double.POSITIVE_INFINITY;
    }

    /** {@link #indoor} for an outdoor concentration that was 0 until {@code since} seconds ago and {@code c} since. */
    public static DoubleUnaryOperator stepFor(double since, double c) {
        return ago -> ago <= since ? c : 0;
    }
}
