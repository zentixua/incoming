package ua.zentix.scene.mixin;

import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightEngine.class)
interface LightEngineAccessor {
    @Accessor("chunkSource")
    LightChunkGetter zentix$source();
}
