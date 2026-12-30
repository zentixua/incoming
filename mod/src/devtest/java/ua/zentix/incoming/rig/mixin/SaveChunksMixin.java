package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

/** Chunks in a save ({@link SaveWatch}). */
@Mixin(ChunkMap.class)
abstract class SaveChunksMixin {
    @WrapMethod(method = "saveAllChunks")
    private void incoming$saveAll(boolean flush, Operation<Void> save) {
        long t = System.nanoTime();
        save.call(flush);
        SaveWatch.part("chunks", t);
    }

    @WrapMethod(method = "save")
    private boolean incoming$save(ChunkAccess chunk, Operation<Boolean> save) {
        boolean saved = save.call(chunk);
        if (saved) SaveWatch.chunk();
        return saved;
    }
}
