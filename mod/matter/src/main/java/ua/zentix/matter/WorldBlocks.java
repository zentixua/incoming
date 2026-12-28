package ua.zentix.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.function.BooleanSupplier;

/** The blocks {@link Matter} steps its engine over: the game's ({@link GameBlocks}) or the lab's. */
interface WorldBlocks extends MatterBlocks {
    /** A frame begins; the engine's place 0 is the world's {@code originX}, {@code originZ}. */
    void frame(ClientLevel level, int originX, int originZ, Vec3 eye);
    /** Reads for what the frame asked. */
    default void read() {}
    /** Bricks are made for an event to come over ground of that height. */
    default void expects(double ground) {}
    /** The ground round the place of an event to come is asked for, until {@code enough}. */
    default void await(double x, double z, BooleanSupplier enough) {}
    /** An event at the engine's place over ground of height {@code ground} begins. */
    default void stands(double x, double y, double z, double ground) {}
    /** The air is clean: what stood is forgotten. */
    default void clean() {}
}
