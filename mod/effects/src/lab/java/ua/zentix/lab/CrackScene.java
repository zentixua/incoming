package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.destruction.game.Cracks;

/** A wall of logs and planks, cracked the more the further to one side; with a fire before them or without. */
record CrackScene(boolean fire) implements LabScene {
    private static final Block[] OF = {Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.OAK_LOG};

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (int x = -4; x < 6; x++) for (int y = 0; y < 8; y++) level.setBlockAndUpdate(at.offset(x, y, 0), OF[y / 2].defaultBlockState());
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        for (int x = -4; x < 6; x++) for (int y = 0; y < 8; y++) if (y % 2 == 0) Cracks.set(level, at.offset(x, y, 0), (x + 4.5f) / 10);
        // burning fuel before the lower half
        if (fire) Consequences.of(FireScene.cause()).heat(level, new Heat.Fall(Heat.Fuel.LIQUID, 8, Vec3.atBottomCenterOf(at).add(0, .2, -1), 4), FireScene.cause());
    }

    @Override
    public Vec3 eye() {
        return new Vec3(1, 4, -13);
    }

    @Override
    public Vec3 target() {
        return new Vec3(1, 4, 0);
    }
}
