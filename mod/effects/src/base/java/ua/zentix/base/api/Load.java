package ua.zentix.base.api;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A blast's push on one block, before anything reflects it.
 *
 * @param peak    overpressure, Pa
 * @param impulse of the positive phase, Pa·s
 * @param seconds length of that phase
 * @param way     unit vector the push goes; {@link Vec3#ZERO}: gas that presses from everywhere in a room
 * @param face    the face it meets first; null with no way
 */
public record Load(double peak, double impulse, double seconds, Vec3 way, @Nullable Direction face) {
    /** {@code kg} TNT that lies on the face of a block, or stands in it. */
    public record Contact(double kg, Vec3 at, Direction face) {}

    /** The push as a function of place, for wide sweeps such as glass. Any thread; allocates nothing. */
    public interface Field {
        /** Fills {@code out} with peak (Pa), impulse (Pa·s) and arrival (s); false: nothing comes there. */
        boolean at(double x, double y, double z, double[] out);

        /** Beyond this from its middle nothing matters, m. */
        double reach();

        Vec3 middle();
    }
}
