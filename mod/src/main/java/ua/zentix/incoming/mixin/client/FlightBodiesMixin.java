package ua.zentix.incoming.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.far.FarFlightView;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.StrikeProjectile;

/**
 * Projectiles in the game's own entity pass, all of them.
 * <p>
 * Why it is ours: the game leaves out an entity whose block stands in a section not built yet. That spares a mob inside a wall not drawn yet; an
 * aircraft at 170 blocks over a chunk that has just come was gone for up to a second. And a body the client has no entity of, too near for the far
 * view's tile, has to be drawn in this very pass: after it a shader pack takes it for sky and lays its haze over it.
 */
@Mixin(LevelRenderer.class)
public abstract class FlightBodiesMixin {
    @Shadow @Final
    private RenderBuffers renderBuffers;

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean incoming$inAnySection(LevelRenderer self, BlockPos pos, Operation<Boolean> compiled, @Local Entity entity) {
        return entity instanceof StrikeProjectile || entity instanceof InterceptorEntity || compiled.call(self, pos);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V"))
    private void incoming$nearBodies(CallbackInfo ci, @Local(argsOnly = true) DeltaTracker time, @Local(argsOnly = true) Camera camera) {
        FarFlightView.near(camera.getPosition(), time.getGameTimeDeltaPartialTick(false), renderBuffers.bufferSource());
    }
}
