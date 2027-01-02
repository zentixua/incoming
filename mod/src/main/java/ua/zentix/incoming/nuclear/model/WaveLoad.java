package ua.zentix.incoming.nuclear.model;

import ua.zentix.base.api.Shock;

/**
 * What a kiloton-scale wave does to one face, in the two loads the strength law
 * ({@link ua.zentix.destruction.law.Break}) is asked with. The wave of a charge ends in milliseconds and one triangular
 * pulse describes it; this one lasts for a good part of a second, and in that time it goes round whatever it hit
 * (UFC 3-340-02, 2-15.3; Glasstone 1977, 4.06–4.49):
 * <ol>
 * <li><b>the blow</b> ({@link #blow}): the reflected pressure on the face turned to the burst, until relief from the edges
 * clears it ({@link #clearing}) down to the hold;</li>
 * <li><b>the hold</b>: through the positive phase a closed room is pressed by the whole overpressure from
 * outside, on every side ({@link #closed}); a thing with the wave on both its sides feels only the wind
 * ({@link #free}).</li>
 * </ol>
 *
 * @param peak    incident overpressure, Pa
 * @param dynamic pressure of the wind behind the front along the ground, Pa
 * @param phase   positive phase, s
 */
public record WaveLoad(double peak, double dynamic, double phase) {
    /** Net drag of a flat face across the wind: front 1.0, back −0.3 (UFC 3-340-02, 2-15.3). */
    public static final double DRAG = 1.3;
    /** Largest clearing size, m: half the width of an ordinary house front or its height, whichever is less (est.). */
    public static final double FRONT = 10;

    /** Time in which a wall that is about to fail gives way, s: √(2·x·m/R) of a brick or concrete wall is 0.05–0.1 (est.). */
    public static final double GIVES = .1;

    /** Until the reflected pressure on a face of size {@code size} m has cleared, s: 3·S/U. */
    public double clearing(double size) {
        return 3 * Math.min(FRONT, Math.max(.5, size)) / Shock.front(peak);
    }

    /**
     * The blow as an impulse of the incident wave, Pa·s (the law reflects it itself): the reflected excess until it clears,
     * and under it {@code hold} Pa for as long as a wall takes to give.
     */
    public double blow(double size, double hold) {
        double face = Shock.reflected(peak), excess = Math.max(0, face - hold) * Math.min(phase, clearing(size)) / 2;
        return (excess + hold * Math.min(phase / 2, GIVES)) * peak / face;
    }

    /** Pressure on a closed room's wall or roof, Pa; {@code cos} — how far the face is turned to the burst. */
    public double closed(double cos) {
        return peak + Math.max(0, cos) * dynamic;
    }

    /** Pressure that pushes a thing the wave flows round, Pa. */
    public double free() {
        return DRAG * dynamic;
    }

    /** What a thing {@code size} m wide that stands on nothing gets on a square metre of its face, Pa·s: the blow until it has cleared, the wind from then on. */
    public double push(double size) {
        return Math.max(0, Shock.reflected(peak) - free()) * Math.min(phase, clearing(size)) / 2 + held(free());
    }

    /** Impulse of a pressure held through the phase, Pa·s. */
    public double held(double pressure) {
        return pressure * phase / 2;
    }

    /**
     * Height, m, at which a column {@code thick} m thick buckles under its own weight with nothing beside it (Greenhill 1881:
     * H³ = 7.84·E·I/(ρ·g·A)); E/ρ of masonry, 3 GPa over 1800 kg/m³ (est.).
     */
    public static double standsAlone(double thick) {
        return Math.cbrt(7.84 * 3e9 / (1800 * 9.81) * thick * thick / 12);
    }

    /**
     * Whether the wind bends off a tall narrow thing standing free: a cantilever {@code height} m tall whose section
     * bears {@code moment} N·m per metre of width.
     */
    public boolean bendsOff(double height, double moment) {
        return free() * height * height / 2 >= moment;
    }
}
