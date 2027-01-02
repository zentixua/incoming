package ua.zentix.base.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.base.api.Became;
import ua.zentix.base.inside.Hush;

/** The game finishes a new chunk once and has no event round it; without this mixin a question that meets it undoes that work. And it tells of changed blocks. */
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

    /**
     * The one place all changes of a block in a world go through, and no event is there. Told before the block's own code runs ({@code onRemove}, {@code onPlace}), which may look at the world again or change
     * the place once more. Without it what is kept by {@link Became} is only renewed by its age.
     */
    @ModifyExpressionValue(method = "setBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState zentix$became(BlockState was, BlockPos at, BlockState is, boolean moved) {
        if (was != is && level instanceof ServerLevel l) Became.tell(l, at, was, is);
        return was;
    }

    /** Fences join, water starts. */
    @WrapMethod(method = "postProcessGeneration")
    private void zentix$finish(Operation<Void> finish) {
        Hush.aside(level, () -> finish.call());
    }
}
