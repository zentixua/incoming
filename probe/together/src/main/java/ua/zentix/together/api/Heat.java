package ua.zentix.together.api;

import net.minecraft.world.phys.Vec3;

/** Heat an event gives to whoever takes it. */
public sealed interface Heat {
    /** A flash and hot gas: {@code joules} spread from {@code at}; a surface in sight gets its share by distance. */
    record Pulse(Vec3 at, double joules) implements Heat {}
    /** Something burning that lands: {@code kg} of it at a place. */
    record Fuel(Vec3 at, double kg) implements Heat {}
}
