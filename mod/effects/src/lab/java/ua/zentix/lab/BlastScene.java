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
    static final BlastScene POND = pond(3), POOL = pond(1);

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
