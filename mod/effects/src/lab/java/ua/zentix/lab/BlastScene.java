package ua.zentix.lab;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.blast.run.Takeover;

/** The game's own TNT under our laws, to look at: in a field, by a house, in a pond. */
record BlastScene(BiConsumer<ServerLevel, BlockPos> builds, Vec3 tnt, Vec3 eye, Vec3 target) implements LabScene {
    private static final Takeover OURS = new Takeover(Base.id("lab_scene"), x -> true);
    private static boolean on;

    static final BlastScene FIELD = new BlastScene((level, at) -> {}, new Vec3(.5, 0, .5), new Vec3(-22, 3, -14), new Vec3(0, 5, 0));
    static final BlastScene HOUSE = new BlastScene((level, at) -> {
        for (int x = 3; x <= 11; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y <= 5; y++) {
            boolean side = x == 3 || x == 11 || z == -4 || z == 4;
            if (y == 5 || side) level.setBlockAndUpdate(at.offset(x, y, z), (y == 5 ? Blocks.OAK_PLANKS : (x + z) % 3 == 0 && y > 0 && y < 3 ? Blocks.GLASS : Blocks.BRICKS).defaultBlockState());
        }
    }, new Vec3(.5, 0, .5), new Vec3(-16, 4, -18), new Vec3(4, 4, 0));
    /** Seen from upwind: the dust of the house goes away from the camera. */
    static final BlastScene INSIDE = new BlastScene(HOUSE.builds, new Vec3(7.5, 0, .5), new Vec3(-14, 5, 20), new Vec3(8, 6, 0));
    /** A brick cottage with a pitched roof round one TNT. */
    static final BlastScene COTTAGE = new BlastScene(BlastScene::cottage, new Vec3(.5, 0, 0), new Vec3(19.5, 8, -27.9), new Vec3(0, 6, 0));
    static final BlastScene POND = pond(3), POOL = pond(1);

    /** So many TNT in one heap: on the grass, on paving, on the ground floor of a tower of fifteen storeys. */
    static BlastScene heap(int tnt, boolean paved, boolean tower) {
        double far = tower ? 110 : 22 * Math.pow(tnt, .25);
        return new BlastScene((level, at) -> {
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-40, -1, -40), at.offset(40, -1, 40))) if (paved) level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            if (tower) House.flats(level, at.offset(-12, 0, -7), 25, 25, 15);
            // under a ceiling it is lower and wider
            int wide = (int) Math.ceil(Math.cbrt(tnt)) + (tower ? 1 : 0), left = tnt - 1;
            // in layers from the ground; the lit one has the middle place
            for (int y = 0; left > 0; y++) for (int x = 0; x < wide; x++) for (int z = 0; z < wide && left > 0; z++) {
                int px = x - wide / 2, pz = z - wide / 2;
                if (px == 0 && y == 0 && pz == 0) continue;
                level.setBlock(at.offset(px, y, pz), Blocks.TNT.defaultBlockState(), 2);
                left--;
            }
        }, new Vec3(.5, 0, .5), new Vec3(-.85 * far, tower ? 12 : 3, -.53 * far), new Vec3(0, tower ? 28 : .25 * far, 0));
    }

    /** A hundred TNT in heaps of four, five blocks apart: one is lit, and they light each other for some seconds. To look at from afar, {@code lab depot cam}. */
    static final BlastScene DEPOT = new BlastScene((level, at) -> {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int i = 0; i < 4; i++)
            if (x != 0 || z != 0 || i > 0) level.setBlock(at.offset(5 * x + i % 2, 0, 5 * z + i / 2), Blocks.TNT.defaultBlockState(), 2);
    }, new Vec3(.5, 0, .5), new Vec3(-90, 6, -60), new Vec3(0, 20, 0));

    /** A monument of concrete, 16 by 4 and 26 high, on a hill over houses, eight TNT at its foot: what stays in the air long after the fall. */
    static final BlastScene MONUMENT = new BlastScene((level, at) -> {
        for (int x = -44; x <= 44; x++) for (int z = -44; z <= 44; z++) {
            int high = hill(x, z);
            for (int y = 0; y < high; y++) level.setBlock(at.offset(x, y, z), (y == high - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
        }
        for (int[] house : new int[][]{{30, -20}, {30, 2}, {30, 24}, {-46, -8}}) House.flats(level, at.offset(house[0], hill(house[0] + 8, house[1] + 6), house[1]), 17, 13, 3);
        int top = hill(0, 0);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, top, 2), at.offset(7, top + 25, 5))) level.setBlock(p, Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), 2);
        for (int i = 1; i < 8; i++) level.setBlock(at.offset(i % 4 - 1, top + i / 4, 1), Blocks.TNT.defaultBlockState(), 2);
    }, new Vec3(-.5, hill(0, 0), 1.5), new Vec3(-52, 20, -44), new Vec3(0, 16, 4));

    private static int hill(int x, int z) {
        return (int) Math.round(13 * Math.exp(-(x * x + z * z) / 450.));
    }

    private static void cottage(ServerLevel level, BlockPos at) {
        BlockPos o = at.offset(-4, 0, -4);
        for (int x = 0; x < 9; x++) for (int z = 0; z < 8; z++) {
            boolean endX = x == 0 || x == 8, endZ = z == 0 || z == 7;
            level.setBlockAndUpdate(o.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
            if (endX || endZ) for (int y = 0; y < 4; y++) {
                boolean window = (y == 1 || y == 2) && (endZ && (x == 2 || x == 6) || endX && (z == 3 || z == 4)), door = z == 0 && x == 4 && y < 2;
                if (!door) level.setBlockAndUpdate(o.offset(x, y, z), (window ? Blocks.GLASS : Blocks.BRICKS).defaultBlockState());
            }
            if (endX) for (int up = 1; up <= Math.min(3, Math.min(z, 7 - z)); up++) level.setBlockAndUpdate(o.offset(x, 4 + up, z), Blocks.BRICKS.defaultBlockState());
        }
        for (int up = 0; up <= 4; up++) for (int x = -1; x <= 9; x++) for (int z : new int[]{up - 1, 8 - up})
            level.setBlockAndUpdate(o.offset(x, 4 + up, z), Blocks.DEEPSLATE_TILES.defaultBlockState());
    }

    private static BlastScene pond(int deep) {
        return new BlastScene((level, at) -> {
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-12, -1 - deep, -12), at.offset(12, -1, 12)))
                level.setBlock(p, (p.getY() < at.getY() - deep || Math.max(Math.abs(p.getX() - at.getX()), Math.abs(p.getZ() - at.getZ())) == 12 ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
        }, new Vec3(.5, -deep, .5), new Vec3(-30, 5, -20), new Vec3(0, 11, 0));
    }

    @Override
    public double lasts() {
        return 9;
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        if (!on) OURS.register(NeoForge.EVENT_BUS);
        on = true;
        builds.accept(level, at);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        PrimedTnt t = new PrimedTnt(level, at.getX() + tnt.x, at.getY() + tnt.y, at.getZ() + tnt.z, null);
        t.setDeltaMovement(Vec3.ZERO);
        t.setFuse(1);
        level.addFreshEntity(t);
    }
}
