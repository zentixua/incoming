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
 * @param speed  of the stream, m/s, never below 0
 * @param kelvin of the gas
 * @param soot   kg of soot in a kg of it
 * @param dust   kg of dust that hangs in a kg of it
 */
public record Vent(Vec3 at, Vec3 way, double area, double wide, double kg, double speed, double kelvin, double soot, double dust) {
    /** The same opening when {@code share} of the stream is left: what drives it drives kilograms and speed alike. */
    public Vent times(double share) {
        return new Vent(at, way, area, wide, kg * share, speed * Math.abs(share), kelvin, soot, dust);
    }

    /** Of the gas at the air's own pressure, kg/m³. */
    public double density() {
        return 101_325 / (287 * Math.max(kelvin, 100));
    }
}
