package ua.zentix.together.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.matter.blocks.ClientGas;

/** The volume engine hears of every block the client changes. */
@Mixin(ClientLevel.class) public abstract class BlockHeard {
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void together$heard(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) { ClientGas.blockChanged((ClientLevel) (Object) this, pos); }
}
