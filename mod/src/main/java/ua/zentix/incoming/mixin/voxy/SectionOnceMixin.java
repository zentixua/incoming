package ua.zentix.incoming.mixin.voxy;

import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.VoxySections;

/**
 * Voxy takes a copy of the whole section for each block that goes at a section's edge, on the render thread in the frame of the hit: a falling
 * house takes hundreds of copies of the same few sections. The section is taken once, when it has settled ({@link VoxySections}).
 * Checked on Voxy 0.2.16; without the target nothing happens.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.common.world.service.VoxelIngestService", remap = false)
public abstract class SectionOnceMixin {
    @Inject(method = "rawIngest(Lme/cortex/voxy/commonImpl/WorldIdentifier;Lnet/minecraft/world/level/chunk/LevelChunkSection;III"
            + "Lnet/minecraft/world/level/chunk/DataLayer;Lnet/minecraft/world/level/chunk/DataLayer;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void incoming$once(@Coerce Object world, LevelChunkSection section, int x, int y, int z, DataLayer block, DataLayer sky,
                                      CallbackInfoReturnable<Boolean> cir) {
        if (world != null && VoxySections.waits(world, section, x, y, z, block, sky)) cir.setReturnValue(true);
    }
}
