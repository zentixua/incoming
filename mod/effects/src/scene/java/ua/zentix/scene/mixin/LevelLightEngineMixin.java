package ua.zentix.scene.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.scene.light.LightAside;

/** While the client's engine works on another thread nobody else may touch it: what changes it waits in {@link LightAside}, what reads it reads the light it showed last. A server's engine never is aside. */
@Mixin(LevelLightEngine.class)
abstract class LevelLightEngineMixin implements LightAside.Engine {
    @Shadow
    @Final
    @Nullable
    private LightEngine<?, ?> blockEngine, skyEngine;

    @Unique
    @Nullable
    private volatile LightAside zentix$aside;

    @Override
    public void zentix$aside(@Nullable LightAside now) {
        zentix$aside = now;
    }

    @Override
    public boolean zentix$own() {
        return blockEngine != null || skyEngine != null;
    }

    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void zentix$check(BlockPos at, CallbackInfo ci) {
        LightAside a = zentix$aside;
        if (a != null && a.waits(at)) ci.cancel();
    }

    @Unique
    private void zentix$waits(CallbackInfo ci, Runnable what) {
        LightAside a = zentix$aside;
        if (a != null && a.waits(what)) ci.cancel();
    }

    @Unique
    private LevelLightEngine zentix$this() {
        return (LevelLightEngine) (Object) this;
    }

    @Inject(method = "runLightUpdates", at = @At("HEAD"), cancellable = true)
    private void zentix$run(CallbackInfoReturnable<Integer> ci) {
        LightAside a = zentix$aside;
        if (a != null && a.waits()) ci.setReturnValue(0);
    }

    @Inject(method = "hasLightWork", at = @At("HEAD"), cancellable = true)
    private void zentix$busy(CallbackInfoReturnable<Boolean> ci) {
        if (zentix$aside != null) ci.setReturnValue(true);
    }

    @Inject(method = "updateSectionStatus", at = @At("HEAD"), cancellable = true)
    private void zentix$status(SectionPos at, boolean empty, CallbackInfo ci) {
        if (zentix$aside != null) zentix$waits(ci, () -> zentix$this().updateSectionStatus(at, empty));
    }

    @Inject(method = "setLightEnabled", at = @At("HEAD"), cancellable = true)
    private void zentix$enabled(ChunkPos at, boolean on, CallbackInfo ci) {
        if (zentix$aside != null) zentix$waits(ci, () -> zentix$this().setLightEnabled(at, on));
    }

    @Inject(method = "propagateLightSources", at = @At("HEAD"), cancellable = true)
    private void zentix$sources(ChunkPos at, CallbackInfo ci) {
        if (zentix$aside != null) zentix$waits(ci, () -> zentix$this().propagateLightSources(at));
    }

    @Inject(method = "queueSectionData", at = @At("HEAD"), cancellable = true)
    private void zentix$data(LightLayer layer, SectionPos at, @Nullable DataLayer data, CallbackInfo ci) {
        if (zentix$aside != null) zentix$waits(ci, () -> zentix$this().queueSectionData(layer, at, data));
    }

    @Inject(method = "retainData", at = @At("HEAD"), cancellable = true)
    private void zentix$retain(ChunkPos at, boolean on, CallbackInfo ci) {
        if (zentix$aside != null) zentix$waits(ci, () -> zentix$this().retainData(at, on));
    }
}
