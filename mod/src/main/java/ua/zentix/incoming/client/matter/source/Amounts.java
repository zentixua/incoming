package ua.zentix.incoming.client.matter.source;

/**
 * What is given to the air, in the solver's own units; amounts of a whole emitter or of one time step.
 * <p>
 * Matter is its extinction area, m² (mass × mass extinction): divided by a volume it is the extinction, 1/m, the solver carries, and
 * advection keeps its integral. Heat is buoyancy, m⁴/s² (∫b dV, b = g·ΔT/T): B = g·Q/(ρ·c_p·T). Gas is the volume the air is pushed
 * aside by, m³. Push is kinematic momentum, m⁴/s (momentum over air density).
 *
 * @param soot    soot, m²
 * @param fine    dust up to 40 µm, which hangs, m²
 * @param coarse  dust and grains above it, which fall at about a metre a second, m²
 * @param mist    fine water drops and snow powder, white, m²
 * @param grains  thrown grains of soil and drops of a water column, m²: too heavy to be carried, they fly their arc and fall at metres a
 *                second. An engine without a falling kind of matter leaves them out: as {@code coarse} they would hang for minutes
 * @param heat    buoyancy, m⁴/s²
 * @param gas     gas volume at air pressure, m³
 * @param pushX   push east, m⁴/s
 * @param pushY   push up
 * @param pushZ   push south
 * @param outward push away from the shape's axis, summed over directions, m⁴/s
 */
public record Amounts(double soot, double fine, double coarse, double mist, double grains, double heat, double gas, double pushX, double pushY, double pushZ,
                      double outward) {
    /** Gravity, m/s², and the air near the ground: density, kg/m³, heat capacity, J/(kg·K), temperature, K. */
    public static final double G = 9.80665, RHO = 1.225, CP = 1005, T = 288.15;
    public static final Amounts NONE = new Amounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static Amounts matter(double soot, double fine, double coarse, double mist) {
        return new Amounts(soot, fine, coarse, mist, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Heat of {@code joules} left in the air, and the volume it makes: at constant pressure V = Q/(ρ·c_p·T) = B/g. */
    public static Amounts heat(double joules) {
        double b = G * joules / (RHO * CP * T);
        return new Amounts(0, 0, 0, 0, 0, b, b / G, 0, 0, 0, 0);
    }

    public static Amounts grains(double grains) {
        return new Amounts(0, 0, 0, 0, grains, 0, 0, 0, 0, 0, 0);
    }

    public static Amounts gas(double volume) {
        return new Amounts(0, 0, 0, 0, 0, 0, volume, 0, 0, 0, 0);
    }

    public static Amounts push(double x, double y, double z) {
        return new Amounts(0, 0, 0, 0, 0, 0, 0, x, y, z, 0);
    }

    public static Amounts outward(double push) {
        return new Amounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, push);
    }

    public Amounts plus(Amounts o) {
        return new Amounts(soot + o.soot, fine + o.fine, coarse + o.coarse, mist + o.mist, grains + o.grains, heat + o.heat, gas + o.gas, pushX + o.pushX,
                pushY + o.pushY, pushZ + o.pushZ, outward + o.outward);
    }

    public Amounts times(double k) {
        return new Amounts(soot * k, fine * k, coarse * k, mist * k, grains * k, heat * k, gas * k, pushX * k, pushY * k, pushZ * k, outward * k);
    }

    /** All matter the air carries, m² of extinction. */
    public double matter() {
        return soot + fine + coarse + mist;
    }

    public boolean isNone() {
        return equals(NONE);
    }
}
