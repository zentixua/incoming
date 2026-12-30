package ua.zentix.incoming.mixin.level;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.RuinsAhead;
import ua.zentix.incoming.client.far.GroundChanges;

/**
 * A block the server changed in a client chunk (single and section updates both arrive here): ground surveys that keep
 * what they read ({@code PallGround}, {@code FireStorm}) read that chunk's samples again, and {@link RuinsAhead#told}
 * keeps it for a chunk whose houses are hidden. NeoForge has no client block-change
 * event. Observes only; the change itself is untouched.
 */
@Mixin(ClientLevel.class)
public abstract class ClientBlockChangeMixin {
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void incoming$groundChanged(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        GroundChanges.block(pos.getX(), pos.getZ());
        RuinsAhead.told(pos, state);
    }
}
