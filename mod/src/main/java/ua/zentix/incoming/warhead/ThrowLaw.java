package ua.zentix.incoming.warhead;

import ua.zentix.incoming.nuclear.model.BlastModel;

/**
 * Launch and flight of a wall piece a conventional blast broke, without Minecraft. Metres, kilograms, seconds, pascals.
 * <p>
 * Launch: the momentum balance of an impulsively loaded frangible panel (Baker et al., <i>Explosion Hazards and
 * Evaluation</i>, 1983, ch. 6; DOE/TIC-11268), v₀ = i/(ρ·d), with the impulse the wall receives, its resistance and
 * break-up energy taken as small (an upper bound):
 * <ul>
 *   <li>a wave meets a wall face-on: the reflected impulse, taken as the incident impulse times the Rankine–Hugoniot
 *   reflection ratio of pressure (est.: the reflected pulse keeps the incident duration; the UFC 3-340-02 reflected
 *   impulse charts give 2–8 times the incident impulse over the same range);</li>
 *   <li>room gases push a wall until it has moved its own thickness and the gases vent around it (the frangible-cover
 *   model: the wall is the vent): a panel under a held pressure P reaches v = √(2·P/ρ) over its thickness, and no more
 *   than the room's own venting allows, P·τ/(ρ·d); a wall the wave already threw gets the same work from them
 *   ({@link #pushed}).</li>
 * </ul>
 * Flight: a point mass under gravity and quadratic drag, C<sub>d</sub> {@link #CD} (DDESB Technical Paper 21 rev. 2, §4.9.6:
 * brick or concrete debris), on a tumbling piece {@link #FRAGMENT_M} across and as thick as its element (at most
 * {@link #FRAGMENT_M}), whose mean presented area is a quarter of its surface (Cauchy): a board piece meets far more
 * air per kilogram than a brick.
 */
public final class ThrowLaw {
    /** Gravity, m/s². */
    static final double G = 9.81;
    /** Air density, kg/m³. */
    static final double AIR = 1.2;
    /** Debris drag coefficient (DDESB TP 21 §4.9.6, brick and concrete). */
    static final double CD = 0.6;
    /** Piece size, m (est.: broken masonry and concrete, 10–30 cm pieces; boards break along their length into pieces of this order). */
    static final double FRAGMENT_M = 0.2;

    private ThrowLaw() {}

    /** Reflected over incident pressure at a face-on wall for incident overpressure {@code kpa} (Rankine–Hugoniot, γ = 1.4). */
    static double reflection(double kpa) {
        double p = Math.max(0, kpa), p0 = BlastModel.P0;
        return 2 * (7 * p0 + 4 * p) / (7 * p0 + p);
    }

    /** Launch speed of a wall element (density {@code density} kg/m³, {@code thickness} m) broken by a wave of incident {@code kpa} and impulse {@code impulse} Pa·s, m/s. */
    static double waveSpeed(double kpa, double impulse, double density, double thickness) {
        if (!(impulse > 0) || !(density > 0) || !(thickness > 0)) return 0;
        return impulse * reflection(kpa) / (density * thickness);
    }

    /** Launch speed of a wall element pushed out by room gases at {@code kpa} venting over {@code seconds}, m/s. */
    static double gasSpeed(double kpa, double seconds, double density, double thickness) {
        if (!(kpa > 0) || !(density > 0) || !(thickness > 0)) return 0;
        double held = Math.sqrt(2 * kpa * 1000 / density);
        return Double.isFinite(seconds) ? Math.min(held, kpa * 1000 * seconds / (density * thickness)) : held;
    }

    /**
     * Outward speed of a wall element already moving out at {@code along} m/s (thrown by the wave) once room gases at
     * {@code kpa} venting over {@code seconds} have pushed it, m/s: the same two bounds as from rest, the work of the held
     * pressure over the wall's thickness (½·v² = ½·along² + P/ρ) and the room's venting impulse (v = along + P·τ/(ρ·d)).
     */
    static double pushed(double along, double kpa, double seconds, double density, double thickness) {
        double v0 = Math.max(0, along);
        if (!(kpa > 0) || !(density > 0) || !(thickness > 0)) return v0;
        double held = Math.sqrt(v0 * v0 + 2 * kpa * 1000 / density);
        return Double.isFinite(seconds) ? Math.min(held, v0 + kpa * 1000 * seconds / (density * thickness)) : held;
    }

    /**
     * Drag deceleration per speed squared of a piece of {@code density} kg/m³ from an element {@code thickness} m thick:
     * ½·ρ_air·C_d·A/m, with a piece a × a × d (a = {@link #FRAGMENT_M}, d = min(thickness, a)) presenting on average a
     * quarter of its surface, A/m = (a² + 2·a·d) / (2·ρ·a²·d), 1/m.
     */
    static double drag(double density, double thickness) {
        double a = FRAGMENT_M, d = Math.min(a, Math.max(1e-3, thickness));
        return 0.5 * AIR * CD * (a * a + 2 * a * d) / (2 * density * a * a * d);
    }

    /** A piece in flight: position and velocity (y up), advanced in steps no longer than {@code maxStep} metres. */
    static final class Flight {
        double x, y, z, vx, vy, vz, t;
        private final double k;

        Flight(double x, double y, double z, double vx, double vy, double vz, double density, double thickness) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.k = drag(density, thickness);
        }

        /** One step of at most {@code maxStep} m and {@code maxSeconds} s (semi-implicit Euler). */
        void step(double maxStep, double maxSeconds) {
            double v = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double dt = Math.min(maxSeconds, v > 0 ? maxStep / v : maxSeconds);
            double a = k * v;
            vx -= a * vx * dt;
            vz -= a * vz * dt;
            vy -= (a * vy + G) * dt;
            x += vx * dt;
            y += vy * dt;
            z += vz * dt;
            t += dt;
        }
    }
}
