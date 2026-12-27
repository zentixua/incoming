package ua.zentix.incoming.mixin.sodium;

import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.sodium.SectionsAhead;

/** A section copied from the second version of the world ({@code client/RuinsAhead}) has that version's light, not the world's. */
@Mixin(value = ClonedChunkSection.class, remap = false)
public abstract class ClonedChunkSectionMixin {
    @Inject(method = "copyLightArray", at = @At("HEAD"), cancellable = true)
    private static void incoming$ruined(Level level, LightLayer type, SectionPos pos, CallbackInfoReturnable<DataLayer> cir) {
        DataLayer light = SectionsAhead.light(type);
        if (light != null) cir.setReturnValue(light);
    }
}
