package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.fire.Fires;

/** A meadow of 180 by 180 m under logs, all of them alight, seen from its middle: far more fire than a card without OpenGL 4.4 can be given ({@code GameFire}). */
final class WideFireScene implements LabScene {
    private static final int HALF = 90;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-HALF, -1, -HALF), at.offset(HALF - 1, -1, HALF - 1))) level.setBlock(p, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-HALF, -1, -HALF), at.offset(HALF - 1, -1, HALF - 1))) Fires.light(level, p.immutable(), FireScene.cause());
    }

    @Override
    public Vec3 eye() {
        return new Vec3(0, 4, 0);
    }

    @Override
    public Vec3 target() {
        return new Vec3(40, 2, 40);
    }
}
