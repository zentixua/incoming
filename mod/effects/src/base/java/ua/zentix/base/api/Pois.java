package ua.zentix.base.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Beds, bells and workplaces the world has no record of: builds pasted past {@code setBlock} (WorldEdit, map tools). The game logs an error for
 * each such block that goes, so they are written down just before.
 */
public final class Pois {
    private static final Direction[] DIRECTIONS = Direction.values();

    private Pois() {}

    /** Call before the block goes: the game takes it off the record after that. */
    public static void known(ServerLevel level, BlockPos at, BlockState state) {
        if (!Plain.place(state)) return;
        PoiTypes.forState(state).ifPresent(type -> {
            if (level.getPoiManager().getType(at).isEmpty()) level.getPoiManager().add(at, type);
        });
    }

    /** The same for it and its neighbours: a bed's other half and a bell go with what held them. */
    public static void knownAround(ServerLevel level, BlockPos at, BlockState state) {
        known(level, at, state);
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction d : DIRECTIONS) {
            n.setWithOffset(at, d);
            LevelChunk chunk = level.getChunkSource().getChunkNow(n.getX() >> 4, n.getZ() >> 4);
            if (chunk == null) continue;
            BlockState s = chunk.getBlockState(n);
            if (Plain.place(s)) known(level, n.immutable(), s);
        }
    }
}
