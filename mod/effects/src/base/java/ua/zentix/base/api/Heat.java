package ua.zentix.base.api;

import net.minecraft.world.phys.Vec3;

/** Heat an event gives to whoever takes it ({@link Consequences#heat}). */
public sealed interface Heat {
    /**
     * Light and hot gas at once.
     *
     * @param at      where it comes from: a wall shades what is behind it
     * @param joules  all it gives
     * @param seconds how long it lasts
     * @param reach   beyond this it lights nothing, m
     * @param burst   kg of TNT that went off there and sent a front and hot gas; 0: it only shone
     */
    record Pulse(Vec3 at, double joules, double seconds, double reach, double burst) implements Heat {
        public Pulse(Vec3 at, double joules, double seconds, double reach) {
            this(at, joules, seconds, reach, 0);
        }

        /** J/m² on a surface that faces it from {@code r} m, nothing between. */
        public double on(double r) {
            return r > reach ? 0 : joules / (4 * Math.PI * Math.max(r * r, .25));
        }
    }

    /** What burning thing it is that lands. */
    enum Fuel {
        /** Runs and floats: petrol, oil. */
        LIQUID,
        /** Glowing pieces: embers, burning wood. */
        EMBERS,
        /** Burns by itself and hot: propellant, thermite. */
        CHARGE
    }

    /**
     * Something burning that lands.
     *
     * @param kg     how much
     * @param spread radius it is strewn over, m
     */
    record Fall(Fuel fuel, double kg, Vec3 at, double spread) implements Heat {}
}
