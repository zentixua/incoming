package ua.zentix.together.api;

import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The only way a part changes the world. It asks whoever guards the place, and never loads a chunk. */
public final class BlockWriter {
    /** Claim mods answer here; everything is allowed without one. */
    public static BiPredicate<Cause, BlockPos> guard = (c, p) -> true;

    private final ServerLevel level; private final Cause cause; public int changes, refused;
    public BlockWriter(ServerLevel level, Cause cause) { this.level = level; this.cause = cause; }

    public boolean may(BlockPos p) { return cause.may().breaks() && guard.test(cause, p) && level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null; }

    public boolean set(BlockPos p, BlockState s) {
        if (!may(p)) { refused++; return false; }
        if (!level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) return false;
        changes++; return true;
    }
}
