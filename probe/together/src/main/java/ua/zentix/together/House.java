package ua.zentix.together;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/** The scene: a wooden house of two floors, 15 by 9, posts of log, stairs for a roof. Nobody tells the parts that it is a house. */
final class House {
    static final int W = 15, D = 9, H = 4;
    /** Where the TNT stands, from the low corner: one end of the ground floor. */
    static final Vec3 TNT = new Vec3(3.5, 1.5, 4.5);

    static BoundingBox box(BlockPos o) { return new BoundingBox(o.getX() - 22, o.getY(), o.getZ() - 22, o.getX() + W + 21, o.getY() + 23, o.getZ() + D + 21); }

    static void build(ServerLevel l, BlockPos o) {
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), wall = Blocks.SPRUCE_PLANKS.defaultBlockState(), floor = Blocks.OAK_PLANKS.defaultBlockState();
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) put(l, o, x, 0, z, x == 0 || z == 0 || x == W - 1 || z == D - 1 ? Blocks.COBBLESTONE.defaultBlockState() : floor);
        for (int s = 0; s < 2; s++) for (int k = 1; k <= H; k++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            int y = s * H + k; boolean ex = x == 0 || x == W - 1, ez = z == 0 || z == D - 1, post = ez && x % 7 == 0 || ex && z == 4 || x == 7 && z == 4;
            if (k == H) { put(l, o, x, y, z, ez ? log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X) : ex || x == 7 ? log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z) : floor); continue; }
            if (post) { put(l, o, x, y, z, log); continue; }
            if (!ex && !ez) { if (x == 7 && z != 2 && z != 6) put(l, o, x, y, z, wall); continue; }
            if (s == 0 && z == 0 && x == 10 && k < 3) continue;                                       // the door
            boolean glass = k == 2 && (ez ? x % 7 == 2 || x % 7 == 3 || x % 7 == 5 : z == 2 || z == 6);
            put(l, o, x, y, z, glass ? Blocks.GLASS.defaultBlockState() : wall);
        }
        BlockState stair = Blocks.DARK_OAK_STAIRS.defaultBlockState();
        for (int i = 0; i <= 5; i++) for (int x = -1; x <= W; x++) {
            int y = 2 * H + i;
            if (i == 5) { put(l, o, x, y, 4, Blocks.DARK_OAK_SLAB.defaultBlockState()); continue; }
            if (i == 0 && x >= 0 && x < W) { put(l, o, x, y, -1, stair.setValue(StairBlock.FACING, Direction.SOUTH)); put(l, o, x, y, D, stair.setValue(StairBlock.FACING, Direction.NORTH)); continue; }
            if (i == 0) continue;
            put(l, o, x, y, i - 1, stair.setValue(StairBlock.FACING, Direction.SOUTH)); put(l, o, x, y, D - i, stair.setValue(StairBlock.FACING, Direction.NORTH));
        }
        for (int x : new int[]{0, W - 1}) for (int i = 1; i <= 4; i++) for (int z = i; z < D - i; z++) put(l, o, x, 2 * H + i, z, i == 2 && z == 4 ? Blocks.GLASS.defaultBlockState() : wall);
    }
    private static void put(ServerLevel l, BlockPos o, int x, int y, int z, BlockState s) { l.setBlock(o.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
}
