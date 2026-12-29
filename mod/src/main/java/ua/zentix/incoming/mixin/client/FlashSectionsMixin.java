package ua.zentix.incoming.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.FlashSections;

/** Kept sections of the game's own renderer are shown before the frame's land is drawn, all of them in one ({@link FlashSections}). */
@Mixin(LevelRenderer.class)
public abstract class FlashSectionsMixin {
    @Inject(method = "compileSections", at = @At("RETURN"))
    private void incoming$show(Camera camera, CallbackInfo ci) {
        FlashSections.showKept();
    }
}
