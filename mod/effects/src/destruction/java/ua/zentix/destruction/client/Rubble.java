package ua.zentix.destruction.client;

import ua.zentix.destruction.run.Collapse;
import ua.zentix.matter.source.Amounts;

/**
 * Dust of what breaks by falling, by the energy that broke it: the one place where that energy becomes matter, for the falls of this library and for
 * whoever knows of a fall only its mass and height. New surface of broken stone goes with the energy spent on it (Rittinger).
 */
public final class Rubble {
    /**
     * m² of extinction the air holds for a joule that broke something: 0.032 m²/kg after a fall of 8 m. A section of a nine-storey house then
     * leaves a cloud in which one sees 10-20 m, as in street footage of collapsed buildings; more stands for long where the wind does not reach,
     * and looks as if it rose from an empty place ({@code docs/design/matter/sources.md}, Collapse).
     */
    static final double DUST = .032 / (9.81 * 8);
    /** Of it dust that hangs for minutes; the rest falls at about a metre a second, so a place clears once nothing falls there any more (est.). */
    private static final double FINE = .4;
    /** Air driven out from under what falls, m⁴/s a joule: a floor of 480 kg/m² that falls 8 m pushes its 8 m³ aside at half its speed (est.). */
    private static final double PUSH = 1 / 13000.;

    private Rubble() {}

    /** Of {@code joules} that broke something. */
    static Amounts dust(double joules) {
        return Amounts.matter(0, joules * DUST * FINE, joules * DUST * (1 - FINE), 0);
    }

    /** Air it drives, whatever it is made of. */
    static Amounts push(double joules) {
        return Amounts.outward(joules * PUSH);
    }

    /** Of {@code kg} that came down {@code fall} m. */
    public static Amounts fallen(double kg, double fall) {
        double joules = kg * Math.min(Amounts.G * fall, Collapse.FINEST);
        return dust(joules).plus(push(joules));
    }
}
