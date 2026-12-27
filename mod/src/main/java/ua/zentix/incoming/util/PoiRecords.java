package ua.zentix.incoming.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;

/**
 * POI positions (beds, villager job sites, bells) absent from world POI data. Vanilla does not register buildings
 * inserted outside {@code setBlock} (WorldEdit, map schematics, Sable craft assembled directly in sections); removing
 * such a block through the world ({@code ServerLevel.onBlockStateChange} → {@code PoiManager.remove}) logs PoiSection
 * “POI data mismatch: never registered” per block: over a hundred lines in an evening of salvos on a city map.
 */
public final class PoiRecords {
    private PoiRecords() {}

    /**
     * Register POI for block {@code state} at {@code pos} if absent. Call before world removal: data removal runs as a
     * server task after block change and will find the entry.
     */
    public static void recordIfMissing(ServerLevel level, BlockPos pos, BlockState state) {
        PoiTypes.forState(state).ifPresent(type -> {
            if (level.getPoiManager().getType(pos).isEmpty()) level.getPoiManager().add(pos, type);
        });
    }
}
