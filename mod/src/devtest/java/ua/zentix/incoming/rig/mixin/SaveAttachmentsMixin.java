package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

/** What mods hang on chunks, inside the time of the chunks ({@link SaveWatch}). */
@Mixin(ChunkAccess.class)
abstract class SaveAttachmentsMixin {
    @WrapMethod(method = "writeAttachmentsToNBT")
    private CompoundTag incoming$save(HolderLookup.Provider registries, Operation<CompoundTag> save) {
        long t = System.nanoTime();
        CompoundTag tag = save.call(registries);
        SaveWatch.part("chunks.attachments", t);
        return tag;
    }
}
