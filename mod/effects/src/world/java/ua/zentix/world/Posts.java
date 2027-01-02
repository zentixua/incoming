package ua.zentix.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The game keeps where beds, portals and places of work are in a file of its own, and takes that for right when it reads a chunk. One that was brought forward has other blocks than that file knows of: a villager would look for a barrel that is
 * gone, and a portal that is there would lead nowhere.
 */
final class Posts {
    private Posts() {}

    /** What is known of them is what stands there. Server thread; the chunk is in memory. */
    static void asTheyStand(ServerLevel level, LevelChunk c) {
        PoiManager known = level.getPoiManager();
        List<BlockPos> old = known.getInChunk(t -> true, c.getPos(), PoiManager.Occupancy.ANY)
                .filter(r -> PoiTypes.forState(c.getBlockState(r.getPos())).filter(t -> t.equals(r.getPoiType())).isEmpty()).map(r -> r.getPos().immutable()).toList();
        old.forEach(known::remove);
        for (int i = 0; i < c.getSectionsCount(); i++) {
            LevelChunkSection s = c.getSection(i);
            if (s.hasOnlyAir() || !s.maybeHas(PoiTypes::hasPoi)) continue;
            BlockPos o = SectionPos.of(c.getPos(), c.getSectionYFromSectionIndex(i)).origin();
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(15, 15, 15))) {
                BlockState is = s.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
                PoiTypes.forState(is).ifPresent(t -> {
                    if (!known.exists(p, k -> k.equals(t))) known.add(p.immutable(), t);
                });
            }
        }
    }
}
