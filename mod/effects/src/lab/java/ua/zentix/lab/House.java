package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/** Buildings of the lab, of plain game blocks. */
final class House {
    private House() {}

    /** Nobody's event that may do everything. */
    static Cause cause() {
        return Cause.of(Base.id("lab"), null, null, WorldRules.ALL);
    }

    private static void set(ServerLevel l, BlockPos o, int x, int y, int z, BlockState s) {
        l.setBlock(o.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Brick block of flats with concrete floors: {@code w} by {@code d}, storeys four blocks high; walls across every eight blocks. */
    static void flats(ServerLevel l, BlockPos o, int w, int d, int storeys) {
        BlockState brick = Blocks.BRICKS.defaultBlockState(), slab = Blocks.SMOOTH_STONE.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState(), roof = Blocks.DEEPSLATE_TILES.defaultBlockState();
        for (int s = 0; s < storeys; s++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            int y = s * 4;
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = side || x % 8 == 0 && z != d / 2 || z == d / 2 - 2 && x % 8 != 3;
            for (int k = 0; k < 3; k++) if (wall) set(l, o, x, y + k, z, side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? glass : brick);
            set(l, o, x, y + 3, z, s == storeys - 1 ? roof : slab);
        }
    }

    /** A tower with floors, partitions and posts of wood between brick fronts, rooms of five blocks, storeys four high. */
    static void timber(ServerLevel l, BlockPos o, int wide, int storeys) {
        int keep = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int s = 0; s < storeys; s++) for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) {
            boolean side = x == 0 || z == 0 || x == wide - 1 || z == wide - 1, post = x % 6 == 0 && z % 6 == 0, wall = x % 6 == 0 && z % 6 != 3 || z % 6 == 0 && x % 6 != 3;
            BlockState stands = post ? Blocks.OAK_LOG.defaultBlockState() : side ? (x + z) % 6 > 1 ? Blocks.GLASS.defaultBlockState() : Blocks.BRICKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
            if (side || wall) for (int k = 0; k < 3; k++) l.setBlock(o.offset(x, 4 * s + k, z), stands, keep);
            else if ((x * 31 + z * 17 + s * 7) % 100 < 9) l.setBlock(o.offset(x, 4 * s, z), Blocks.BOOKSHELF.defaultBlockState(), keep);
            l.setBlock(o.offset(x, 4 * s + 3, z), (post ? Blocks.OAK_LOG : side ? Blocks.BRICKS : Blocks.SPRUCE_PLANKS).defaultBlockState(), keep);
        }
    }

    /** A wooden house of one room and a loft, with a chest, a torch and a door. */
    static void cottage(ServerLevel l, BlockPos o) {
        BlockState wood = Blocks.OAK_PLANKS.defaultBlockState(), log = Blocks.OAK_LOG.defaultBlockState(), stone = Blocks.COBBLESTONE.defaultBlockState();
        for (int x = 0; x < 9; x++) for (int z = 0; z < 7; z++) {
            boolean side = x == 0 || z == 0 || x == 8 || z == 6, corner = (x == 0 || x == 8) && (z == 0 || z == 6);
            for (int y = 0; y < 4; y++) if (corner) set(l, o, x, y, z, log);
            else if (side && !(z == 0 && x == 4 && y < 2)) set(l, o, x, y, z, y == 0 ? stone : y == 2 && (x + z) % 3 == 0 ? Blocks.GLASS_PANE.defaultBlockState() : wood);
            set(l, o, x, 4, z, wood);
            for (int y = 0; y < 3; y++) if (z == y || z == 6 - y || (x == 0 || x == 8) && z > y && z < 6 - y) set(l, o, x, 5 + y, z, z == y || z == 6 - y ? Blocks.SPRUCE_PLANKS.defaultBlockState() : wood);
            if (z == 3) set(l, o, x, 8, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        set(l, o, 2, 0, 5, Blocks.CHEST.defaultBlockState());
        set(l, o, 7, 2, 3, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST));
    }
}
