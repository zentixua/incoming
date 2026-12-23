package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;

/** Forty kilograms of petrol on stone: it runs down a step and lights a hut beside it. */
final class PoolScene implements LabScene {
    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (int x = -4; x < 9; x++) for (int z = -4; z < 9; z++) {
            level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            if (z > 2) level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState());
        }
        for (int x = 5; x < 9; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(at.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Consequences.of(FireScene.cause()).heat(level, new Heat.Fall(Heat.Fuel.LIQUID, 40, Vec3.atCenterOf(at.offset(2, 3, 3)), 2.6), FireScene.cause());
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-4, 5, -9);
    }

    @Override
    public Vec3 target() {
        return new Vec3(3, 1, 2);
    }
}
