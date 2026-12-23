package ua.zentix.matter.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.matter.blocks.ClientGas;

/**
 * A block of a client level was set: the engine reads its walls again. After the chunk holds the new state, whoever set it: the server, the
 * player's prediction or its rollback. NeoForge has no event for it. Observes only.
 */
@Mixin(ClientLevel.class)
public abstract class BlockChangeMixin {
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void matter$blockChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        ClientGas.blockChanged((ClientLevel) (Object) this, pos);
    }
}
