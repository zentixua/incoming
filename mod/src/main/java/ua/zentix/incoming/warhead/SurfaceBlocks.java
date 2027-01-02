package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Cut;

/** Geometry shared by the air wave and excavation; no road/building classification. */
public final class SurfaceBlocks {
    private SurfaceBlocks() {}

    public static boolean solid(ServerLevel level, BlockPos p, BlockState s) {
        return s.getFluidState().isEmpty() && s.isFaceSturdy(level, p, Direction.UP)
                && s.isFaceSturdy(level, p, Direction.DOWN);
    }

    /** Loose earth is sampled as grains; cohesive rock/concrete must retain a sub-block remainder. */
    public static boolean cohesive(BlockState s) {
        return Materials.of(s).cut() != Cut.EARTH;
    }
}
