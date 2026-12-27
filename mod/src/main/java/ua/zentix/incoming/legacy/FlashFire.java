package ua.zentix.incoming.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.event.level.ChunkEvent;
import ua.zentix.incoming.registry.ModAttachments;

/**
 * Fire of a nuclear flash in a world of 3.15.2 and earlier, saved before the wave came: that version set it without the tick a fire lives by and marked
 * the chunk ({@code flash_layer}). The game never puts out such a fire, so on loading it gets its tick and the mark goes.
 */
public final class FlashFire {
    private FlashFire() {}

    public static void onChunkLoad(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getChunk() instanceof LevelChunk chunk) || !chunk.hasData(ModAttachments.FLASH_LAYER)) return;
        // no tick can be scheduled while the chunk is only being loaded
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount() + 1, () -> {
            if (level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) == chunk) burnOut(level, chunk);
        }));
    }

    /** Ticks for every fire of the chunk, as when it is lit ({@code FireBlock.onPlace}); the mark goes. */
    public static void burnOut(ServerLevel level, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            if (s.hasOnlyAir() || !s.maybeHas(st -> st.getBlock() instanceof BaseFireBlock)) continue;
            int y = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int k = 0; k < 4096; k++) {
                var fire = s.getBlockState(k & 15, k >> 8, k >> 4 & 15).getBlock();
                if (fire instanceof BaseFireBlock)
                    level.scheduleTick(new BlockPos(chunk.getPos().getMinBlockX() + (k & 15), y + (k >> 8), chunk.getPos().getMinBlockZ() + (k >> 4 & 15)), fire, 30 + level.random.nextInt(10));
            }
        }
        chunk.removeData(ModAttachments.FLASH_LAYER);
        chunk.setUnsaved(true);
    }
}
