package ua.zentix.base.api;

import net.minecraft.world.phys.Vec3;

/**
 * What goes through an opening just now: a window, a door, a hole in a wall, the mouth of a cave.
 *
 * @param at     its middle
 * @param way    straight out of it, length 1
 * @param area   m²
 * @param wide   its smaller side, m: a slit whistles where a gate of the same area rumbles
 * @param kg     gas a second, kg, air of the place among it; below 0: in, as a room that has blown out breathes back
 * @param kelvin of the gas at rest, before it runs out
 */
public record Vent(Vec3 at, Vec3 way, double area, double wide, double kg, double kelvin) {
    private static final double CP = 1005, R = 287, P = 101_325;
    /** What an edge lets by of a hole: its stream is that much narrower, and quicker. */
    private static final double EDGE = .7;
    /** A mouth lets by no more than gas at its own speed of sound: how many times the open air's the pressure behind it is from then on, and what goes through a square metre then, over p / √(R·T). */
    private static final double FULL = Math.pow(1.2, 3.5), THROUGH = Math.sqrt(1.4) / 1.728;

    /** By so much of itself a stream may be off before it is another one to the ear: sound goes with the seventh power of its speed. And m/s: what is slower is hardly heard over the open air (the mouth of a cave at 30 m: 19 dBA). */
    private static final double OFF = .15, SILENT = 20;

    /** The same opening when {@code share} of the kilograms is left. */
    public Vent times(double share) {
        return new Vent(at, way, area, wide, kg * share, kelvin);
    }

    /**
     * Of the stream once it is at the open air's pressure, m/s, never below 0. So many kilograms need so much speed while it is slower than sound; more than go by at that speed need more pressure behind them, and
     * then the gas spreads before the mouth and is quickened by that alone: far less than in step with its kilograms.
     */
    public double speed() {
        double t = Math.max(kelvin, 100), flux = Math.abs(kg) / (area * EDGE), full = FULL * P * THROUGH / Math.sqrt(R * t);
        if (!(flux > 0)) return 0;
        if (flux > full) return Math.sqrt(2 * CP * t * (1 - Math.pow(FULL * flux / full, -2 / 7.)));
        // what runs is colder than at rest, and so denser
        double a = flux * R / P;
        return CP / a * (Math.sqrt(1 + 2 * a * a * t / CP) - 1);
    }

    /** Of the stream there, kg/m³. */
    public double density() {
        double v = speed();
        return P / (R * (Math.max(kelvin, 100) - v * v / (2 * CP)));
    }

    /** The opening its stream would fill there, m²: wider than the real one when it has spread before the mouth. */
    public double spread() {
        double v = speed();
        return v > 0 ? Math.max(area, Math.abs(kg) / (density() * v * EDGE)) : area;
    }

    /** Whether whoever has been told of {@code told} hears what there is. By its own speed, never by the most it has been: that left the end of a roar to chance. */
    boolean like(Vent told) {
        double is = speed(), was = told.speed();
        if (Math.max(is, was) < SILENT) return true;
        return Math.abs(is - (kg < 0 == told.kg < 0 ? was : -was)) <= OFF * Math.max(is, SILENT) && Math.abs(kelvin / told.kelvin - 1) <= OFF && Math.abs(area / told.area - 1) <= OFF;
    }
}
