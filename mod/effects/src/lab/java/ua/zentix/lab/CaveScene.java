package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/**
 * So many kilograms at the end of a cave in a hill, seen and heard from before its mouth: the blow, the roar of the gas that leaves, a short breath back, smoke that drifts out. By the burst itself: with {@code -Plaw=new} its law says what goes
 * through the mouth; without, as it was before there was one.
 */
record CaveScene(double kg) implements LabScene {
    /** The hall behind, the passage before it, from the mouth inwards, and its size. */
    private static final int PASSAGE = 8, HALL = 30, WIDE = 19, HIGH = 10, GATE = 3;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        int deep = PASSAGE + HALL;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(0, 0, -WIDE - 12), at.offset(deep + 12, HIGH + 7, WIDE + 12))) {
            int x = p.getX() - at.getX(), y = p.getY() - at.getY(), z = p.getZ() - at.getZ();
            double slope = HIGH + 7 - .5 * Math.max(0, Math.abs(z) - 11) - .8 * Math.max(0, 5 - x) - .8 * Math.max(0, x - deep);
            if (y > slope) continue;
            boolean passage = x < PASSAGE && Math.abs(z) <= 1 && y < GATE, hall = x >= PASSAGE && x < deep && Math.abs(z) * 2 <= WIDE && y < HIGH;
            level.setBlock(p, (passage || hall ? Blocks.AIR : y > slope - 1 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Detonation.of(Vec3.atLowerCornerOf(at).add(PASSAGE + HALL / 2., 1, .5), kg, House.cause()).go(level);
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-28, 3, -13);
    }

    @Override
    public Vec3 target() {
        return new Vec3(0, 3, 0);
    }

    @Override
    public double lasts() {
        return 12;
    }
}
