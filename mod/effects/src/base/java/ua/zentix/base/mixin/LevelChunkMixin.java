package ua.zentix.base.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.Hush;

/** The game finishes a new chunk once and has no event round it; without this mixin a question that meets it undoes that work. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
    @Shadow
    @Final
    Level level;

    /** Animals and whatever else was generated with the chunk come into the world. */
    @WrapMethod(method = "runPostLoad")
    private void zentix$bring(Operation<Void> bring) {
        Hush.aside(level, () -> bring.call());
    }

    /** Fences join, water starts. */
    @WrapMethod(method = "postProcessGeneration")
    private void zentix$finish(Operation<Void> finish) {
        Hush.aside(level, () -> finish.call());
    }
}
