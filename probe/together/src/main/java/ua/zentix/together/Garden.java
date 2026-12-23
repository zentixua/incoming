package ua.zentix.together;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;

/** Round the house: grass, a path, a fence, a few trees far enough not to matter. */
final class Garden {
    static void plant(ServerLevel l, BlockPos o) {
        Random r = new Random(4);
        for (int i = 0; i < 700; i++) { int x = r.nextInt(90) - 38, z = r.nextInt(90) - 40; if (x > -3 && x < 18 && z > -3 && z < 12) continue; l.setBlock(o.offset(x, 0, z), (r.nextInt(9) == 0 ? Blocks.OXEYE_DAISY : r.nextInt(12) == 0 ? Blocks.POPPY : Blocks.SHORT_GRASS).defaultBlockState(), 2 | 16); }
        for (int z = -1; z > -14; z--) for (int x = 10; x < 12; x++) if (r.nextInt(6) > 0) { l.setBlock(o.offset(x, -1, z), Blocks.DIRT_PATH.defaultBlockState(), 2 | 16); l.setBlock(o.offset(x, 0, z), Blocks.AIR.defaultBlockState(), 2 | 16); }
        for (int[] t : new int[][]{{-26, 26, 6}, {-14, 33, 7}, {4, 36, 6}, {27, 30, 7}, {36, 18, 6}, {17, 38, 5}, {-36, 12, 6}, {42, 34, 7}}) tree(l, o.offset(t[0], 0, t[1]), t[2], r);
    }
    private static void tree(ServerLevel l, BlockPos p, int h, Random r) {
        for (int y = h - 3; y <= h + 1; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) { int w = y > h - 1 ? 1 : 2; if (Math.abs(x) > w || Math.abs(z) > w || Math.abs(x) == w && Math.abs(z) == w && r.nextInt(3) > 0) continue; l.setBlock(p.offset(x, y, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2 | 16); }
        for (int y = 0; y < h; y++) l.setBlock(p.above(y), Blocks.OAK_LOG.defaultBlockState(), 2 | 16);
    }
}
