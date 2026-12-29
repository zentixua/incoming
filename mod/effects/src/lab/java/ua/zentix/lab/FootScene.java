package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.fire.Fires;

/** A log alight on a white post and a burning wall on a white footing: whether flames stay on what burns as the eye moves ({@code walk … aside}, {@code bob}). */
final class FootScene implements LabScene {
    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (int y = 0; y < 2; y++) level.setBlockAndUpdate(at.above(y), Blocks.WHITE_CONCRETE.defaultBlockState());
        level.setBlockAndUpdate(at.above(2), Blocks.OAK_LOG.defaultBlockState());
        for (int x = 0; x < 5; x++) {
            level.setBlockAndUpdate(at.offset(6 + x, 0, 0), Blocks.WHITE_CONCRETE.defaultBlockState());
            for (int y = 1; y < 3; y++) level.setBlockAndUpdate(at.offset(6 + x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
        }
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Fires.light(level, at.above(2), FireScene.cause());
        for (int x = 0; x < 5; x++) for (int y = 1; y < 3; y++) Fires.light(level, at.offset(6 + x, y, 0), FireScene.cause());
    }

    @Override
    public Vec3 eye() {
        return new Vec3(.5, 1.62, -6);
    }

    @Override
    public Vec3 target() {
        return new Vec3(.5, 2.6, .5);
    }
}
