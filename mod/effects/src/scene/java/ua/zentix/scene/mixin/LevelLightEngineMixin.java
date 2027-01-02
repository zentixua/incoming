package ua.zentix.scene.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.light.LateLight;

/** A place changed while its chunk's light waits is looked at again once that is in ({@link LateLight}): the game has no event for either. */
@Mixin(LevelLightEngine.class)
abstract class LevelLightEngineMixin {
    @Shadow @Final protected LevelHeightAccessor levelHeightAccessor;

    @Inject(method = "checkBlock", at = @At("HEAD"))
    private void zentix$looked(BlockPos at, CallbackInfo ci) {
        if (levelHeightAccessor instanceof ClientLevel level) LateLight.looked(level, at);
    }
}
