package ua.zentix.scene.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.scene.Glow;

/** A place lit by a lamp of the scene shines as a block of that light would. Where another mod has replaced the engine, lamps light smoke only. */
@Mixin(BlockLightEngine.class)
abstract class BlockLightEngineMixin {
    @ModifyReturnValue(method = "getEmission", at = @At("RETURN"))
    private int zentix$lamp(int own, long at, BlockState state) {
        return ((LightEngine<?, ?>) (Object) this).chunkSource.getLevel() instanceof ClientLevel ? Math.max(own, Glow.at(at)) : own;
    }
}
