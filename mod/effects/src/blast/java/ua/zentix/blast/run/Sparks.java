package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.BaseFireBlock;

/** Fire of an explosion that lights, whether or not it breaks blocks. */
final class Sparks {
    /** Laid no further, blocks: the rest of a field spreads by itself. */
    private static final int FURTHEST = 24;

    private Sparks() {}

    /**
     * As the game does it: a third of the free places on firm ground within its reach.
     *
     * @param filter takes out of a list places that are protected
     */
    static void lay(ServerLevel level, Explosion x, Consumer<List<BlockPos>> filter) {
        int r = (int) Math.ceil(Math.min(x.radius(), FURTHEST));
        BlockPos c = BlockPos.containing(x.center());
        List<BlockPos> places = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r)))
            if (p.distSqr(c) <= r * r && level.random.nextInt(3) == 0 && free(level, p)) places.add(p.immutable());
        filter.accept(places);
        for (BlockPos p : places) if (free(level, p)) level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.isLoaded(p) && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender(level, p.below());
    }
}
