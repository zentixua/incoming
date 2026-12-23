package ua.zentix.lab;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/** A bomb goes off in the rock over one end of a lit corridor and breaks into it, seen from the other end. */
record BunkerScene(double kg) implements LabScene {
    private static final int TOP = 14, DEEP = 7;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-12, 0, -10), at.offset(28, TOP - 1, 10))) {
            int x = p.getX() - at.getX(), y = p.getY() - at.getY(), z = p.getZ() - at.getZ();
            boolean room = x >= -3 && x <= 23 && Math.abs(z) <= 2 && y >= 1 && y <= 4;
            level.setBlock(p, (!room ? Blocks.STONE : y == 4 && z == 0 && Math.floorMod(x, 6) == 1 ? Blocks.SEA_LANTERN : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        BlockPos o = at.above(TOP);
        Detonation.of(Vec3.atBottomCenterOf(o), kg, House.cause()).on(Direction.DOWN, DEEP).flying(new Vec3(0, -1, 0), List.of(o.below(), o.below(2), o.below(3), o.below(4), o.below(5), o.below(6), o.below(7))).go(level);
    }

    @Override
    public Vec3 eye() {
        return new Vec3(22.5, 2.6, .5);
    }

    @Override
    public Vec3 target() {
        return new Vec3(0, 2.6, .5);
    }

    @Override
    public double lasts() {
        return 6;
    }
}
