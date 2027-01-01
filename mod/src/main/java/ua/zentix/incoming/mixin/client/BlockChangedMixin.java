package ua.zentix.incoming.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.RuinsAhead;

/** Sections built ahead of a wave learn of every block changed beside them ({@link RuinsAhead#blockChanged}); what falls out of the client's world past the renderer: {@code Vacated.listen}. */
@Mixin(LevelRenderer.class)
public abstract class BlockChangedMixin {
    @Inject(method = "blockChanged", at = @At("HEAD"), require = 1)
    private void incoming$ahead(BlockGetter level, BlockPos pos, BlockState was, BlockState now, int flags, CallbackInfo ci) {
        RuinsAhead.blockChanged(pos);
    }
}
