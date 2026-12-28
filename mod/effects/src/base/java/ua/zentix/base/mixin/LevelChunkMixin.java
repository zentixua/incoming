package ua.zentix.base.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.Hush;

/** The game finishes a new chunk once and has no event round it; without this mixin a question that meets it takes that work back. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
    @Shadow
    @Final
    Level level;

    @WrapMethod(method = "postProcessGeneration")
    private void zentix$finish(Operation<Void> finish) {
        Hush.aside(level, () -> finish.call());
    }
}
