package ua.zentix.incoming.mixin.voxy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import ua.zentix.incoming.client.Quiet;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * While a nuclear wave passes ({@link Quiet}) Voxy makes its far meshes on few threads: it takes as many as there are, and they push the
 * render thread off its core. Voxy's own means is used: a service may have a limiter that says "not now", and its jobs wait in its queue.
 * Checked on Voxy 0.2.16; without the target nothing happens.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.common.thread.Service", remap = false)
public abstract class FarMeshesWaitMixin {
    @Shadow @Final String name;
    @Shadow @Final @Mutable BooleanSupplier limiter;
    @Unique private final AtomicInteger incoming$running = new AtomicInteger();

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void incoming$limit(CallbackInfo ci) {
        if (!"Section mesh generation service".equals(name)) return;
        BooleanSupplier own = limiter;
        limiter = () -> (own == null || own.getAsBoolean()) && !Quiet.far(incoming$running.get());
    }

    @Inject(method = "runJob", at = @At("HEAD"), require = 0)
    private void incoming$begin(CallbackInfoReturnable<Boolean> cir) {
        incoming$running.incrementAndGet();
    }

    @Inject(method = "runJob", at = @At("RETURN"), require = 0)
    private void incoming$end(CallbackInfoReturnable<Boolean> cir) {
        incoming$running.decrementAndGet();
    }
}
