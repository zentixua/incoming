package ua.zentix.together;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** What sets the house on fire: a hearth with a carpet too near it, books and a bed of wool. Plain blocks, nobody tells the fire what they are. */
final class Hearthside {
    /** the carpet's edge a spark fell on */
    static final BlockPos[] LIT = {new BlockPos(11, 0, 5), new BlockPos(11, 0, 6)};

    static void build(ServerLevel l, BlockPos o) {
        BlockState stone = Blocks.COBBLESTONE.defaultBlockState();
        for (int y = 0; y < 15; y++) for (int x = 10; x <= 12; x++) if (y < 3 || x == 11) put(l, o, x, y, 7, stone); put(l, o, 11, 1, 7, Blocks.CAMPFIRE.defaultBlockState()); put(l, o, 11, 0, 7, stone);
        for (int x = 9; x <= 12; x++) for (int z = 3; z <= 6; z++) put(l, o, x, 0, z, Blocks.RED_WOOL.defaultBlockState());
        for (int y = 1; y < 4; y++) for (int x = 8; x < 10; x++) put(l, o, x, y, 7, Blocks.BOOKSHELF.defaultBlockState());
        for (int z = 6; z < 8; z++) put(l, o, 13, 1, z, Blocks.WHITE_WOOL.defaultBlockState());
        for (int x = 2; x < 5; x++) put(l, o, x, 5, 6, Blocks.WHITE_WOOL.defaultBlockState());
    }
    private static void put(ServerLevel l, BlockPos o, int x, int y, int z, BlockState s) { l.setBlock(o.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
}
