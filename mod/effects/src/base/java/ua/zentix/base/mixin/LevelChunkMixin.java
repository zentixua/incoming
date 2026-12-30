package ua.zentix.base.mixin;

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
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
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

    /** The one place all changes of a block in a world go through, and no event is there. Without it what is kept by {@link Became} is only renewed by its age. */
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void zentix$became(BlockPos at, BlockState is, boolean moved, CallbackInfoReturnable<BlockState> was) {
        if (was.getReturnValue() != null && level instanceof ServerLevel l) Became.tell(l, at, was.getReturnValue(), is);
    }

    /** Fences join, water starts. */
    @WrapMethod(method = "postProcessGeneration")
    private void zentix$finish(Operation<Void> finish) {
        Hush.aside(level, () -> finish.call());
    }
}
