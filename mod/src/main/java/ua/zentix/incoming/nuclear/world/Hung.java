package ua.zentix.incoming.nuclear.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Paintings and item frames whose wall the wave has taken: the game looks for the wall once in a hundred ticks, and till then they hung in the air. */
public final class Hung {
    private Hung() {}

    /** In a chunk and just beside it, for a picture hangs before its wall. Both sides. */
    public static List<HangingEntity> loose(Level level, ChunkPos at) {
        return level.getEntitiesOfClass(HangingEntity.class, new AABB(at.getMinBlockX() - 1, level.getMinBuildHeight(), at.getMinBlockZ() - 1,
                at.getMaxBlockX() + 2, level.getMaxBuildHeight(), at.getMaxBlockZ() + 2), e -> !e.isRemoved() && !e.survives());
    }

    /** The chunk's ruins are written: they go as the game lets them go, their items with them. */
    static void fall(ServerLevel level, ChunkPos at) {
        for (HangingEntity e : loose(level, at)) {
            e.discard();
            e.dropItem(null);
        }
    }
}
