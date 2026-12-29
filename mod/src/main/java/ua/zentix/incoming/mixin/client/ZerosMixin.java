package ua.zentix.incoming.mixin.client;

import com.mojang.blaze3d.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.view.Zeros;

/** Not to be merged: every clear of the game is looked at. */
@Mixin(GlStateManager.class)
abstract class ZerosMixin {
    @Inject(method = "_clear", at = @At("HEAD"), remap = false)
    private static void incoming$before(int mask, boolean error, CallbackInfo ci) { if ((mask & 0x4000) != 0) Zeros.look("before a clear"); }

    @Inject(method = "_clear", at = @At("TAIL"), remap = false)
    private static void incoming$after(int mask, boolean error, CallbackInfo ci) { if ((mask & 0x4000) != 0) Zeros.clear("the game's clear"); }
}
