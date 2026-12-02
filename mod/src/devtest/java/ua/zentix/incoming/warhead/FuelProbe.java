package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.incoming.nuclear.model.PulseIgnition;

/** Test access to package-private ignition: the fuel fireball's class of a block ({@link Craters#fuel}) and fire placement. */
public final class FuelProbe {
    private FuelProbe() {}

    public static PulseIgnition.Fuel fireball(ServerLevel level, BlockPos at, BlockState s) {
        return Craters.fuel(level, at, s, Direction.UP);
    }

    /** {@link Warheads#igniteAt}: fire at an air block, only in ready chunks. */
    public static boolean ignite(ServerLevel level, BlockPos at) {
        return Warheads.igniteAt(level, at);
    }
}
