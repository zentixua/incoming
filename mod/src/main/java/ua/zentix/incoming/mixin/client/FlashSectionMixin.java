package ua.zentix.incoming.mixin.client;

import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.FlashSections;
import ua.zentix.incoming.client.KeptSection;

/** A section on screen that a nuclear flash changes is rebuilt beside itself ({@link FlashSections}); what the player changes by hand is not kept back. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class FlashSectionMixin implements KeptSection.Holder {
    @Shadow
    public abstract BlockPos getOrigin();

    @Shadow
    public abstract SectionRenderDispatcher.CompiledSection getCompiled();

    @Shadow
    public abstract boolean isDirtyFromPlayer();

    @Shadow
    public abstract boolean hasAllNeighbors();

    @Unique
    @Nullable
    private KeptSection incoming$kept;

    @Inject(method = "createCompileTask", at = @At("RETURN"))
    private void incoming$keep(RenderRegionCache cache, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection.CompileTask> ci) {
        if (FlashSections.idle() && incoming$kept == null) return;
        // a newer build takes the place of a kept one, shown or kept
        incoming$forget();
        if (getCompiled() == SectionRenderDispatcher.CompiledSection.UNCOMPILED || isDirtyFromPlayer()
                // at the edge of the land the game drops the task
                || !hasAllNeighbors()
                || !FlashSections.holds(getOrigin().getX() >> 4, getOrigin().getZ() >> 4)
                || !(ci.getReturnValue() instanceof KeptSection.Rebuild task)) return;
        incoming$kept = new KeptSection((SectionRenderDispatcher.RenderSection) (Object) this, this);
        task.incoming$keep(incoming$kept);
        FlashSections.KEPT.add(incoming$kept);
    }

    /** The section is to be another one, or goes. */
    @Inject(method = "reset", at = @At("HEAD"))
    private void incoming$reset(CallbackInfo ci) {
        incoming$forget();
    }

    @Override
    public KeptSection incoming$kept() {
        return incoming$kept;
    }

    @Override
    public void incoming$forget() {
        if (incoming$kept == null) return;
        incoming$kept.drop();
        incoming$kept = null;
    }
}
