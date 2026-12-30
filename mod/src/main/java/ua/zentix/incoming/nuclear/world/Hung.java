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
                at.getMaxBlockX() + 2, level.getMaxBuildHeight(), at.getMaxBlockZ() + 2), e -> !e.isRemoved() && ready(level, e) && !e.survives());
    }

    /** Whether its wall can be looked at: asked of a chunk that is not in memory the server would load it at once, and the client has air there. The game looks itself later. */
    private static boolean ready(Level level, HangingEntity e) {
        AABB wall = e.getBoundingBox().inflate(1);
        for (int x = (int) Math.floor(wall.minX) >> 4; x <= (int) Math.floor(wall.maxX) >> 4; x++) for (int z = (int) Math.floor(wall.minZ) >> 4; z <= (int) Math.floor(wall.maxZ) >> 4; z++) {
            if (level.getChunkSource().getChunkNow(x, z) == null) return false;
        }
        return true;
    }

    /** The chunk's ruins are written: they go as the game lets them go, their items with them. */
    static void fall(ServerLevel level, ChunkPos at) {
        for (HangingEntity e : loose(level, at)) {
            e.discard();
            e.dropItem(null);
        }
    }
}
