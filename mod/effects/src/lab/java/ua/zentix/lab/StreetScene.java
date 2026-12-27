package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/** A charge of a town strike on the paving of a street between houses with flat roofs. */
record StreetScene() implements LabScene {
    private static final int FAR = 48, KG = 50;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (int x = -FAR; x <= FAR; x++) for (int z = -16; z <= 16; z++) {
            int off = Math.abs(z);
            put(level, at.offset(x, -1, z), off <= 4 ? Blocks.GRAY_CONCRETE : Blocks.SMOOTH_STONE);
            if (off < 7) continue;
            int in = Math.floorMod(x, 16), storeys = 2 + Math.floorMod(Math.floorDiv(x, 16) * 5 + (z > 0 ? 1 : 0), 3);
            for (int y = 0; y < storeys * 4; y++) {
                boolean wall = off == 7 || off == 16 || in == 0 || in == 8, floor = y % 4 == 3;
                if (floor) put(level, at.offset(x, y, z), Blocks.LIGHT_GRAY_CONCRETE);
                else if (wall) put(level, at.offset(x, y, z), (off == 7 || off == 16) && y % 4 == 1 && in % 4 > 1 ? Blocks.GLASS : Blocks.BRICKS);
            }
        }
    }

    private static void put(ServerLevel level, BlockPos at, Block block) {
        level.setBlock(at, block.defaultBlockState(), 2);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Detonation.of(Vec3.atBottomCenterOf(at).add(0, .1, 0), KG, FireScene.cause()).go(level);
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-30, 1.7, 2);
    }

    @Override
    public Vec3 target() {
        return new Vec3(0, 4, 0);
    }
}
