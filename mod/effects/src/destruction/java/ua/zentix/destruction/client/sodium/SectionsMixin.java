package ua.zentix.destruction.client.sodium;

import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.destruction.client.Drawn;

/** Sodium keeps its sections to itself: which of their builds is drawn ({@link Drawn}) is only read. Without Sodium, or with one that lacks what it reads, it is not applied ({@code SodiumHooks}). */
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SectionsMixin implements Drawn.Sections {
    @Shadow @Final private Long2ReferenceMap<RenderSection> sectionByPosition;

    @Shadow
    public abstract boolean isSectionVisible(int x, int y, int z);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void zentix$made(CallbackInfo ci) {
        Drawn.sodium = this;
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void zentix$gone(CallbackInfo ci) {
        if (Drawn.sodium == this) Drawn.sodium = null;
    }

    @Override
    public int asked(long section, int looks) {
        RenderSection s = sectionByPosition.get(section);
        if (s == null || !s.isBuilt() || looks > 2 && !isSectionVisible(s.getChunkX(), s.getChunkY(), s.getChunkZ())) return Drawn.NOTHING;
        return ChunkUpdateTypes.isRebuild(s.getPendingUpdate()) ? Drawn.WAITS : s.getLastSubmittedFrame();
    }

    @Inject(method = "scheduleRebuild", at = @At("HEAD"), cancellable = true)
    private void zentix$held(int x, int y, int z, boolean important, CallbackInfo ci) {
        if (Drawn.held(x, y, z)) ci.cancel();
    }

    @Override
    public int begun(long section) {
        RenderSection s = sectionByPosition.get(section);
        return s == null ? Integer.MAX_VALUE : s.getLastSubmittedFrame();
    }

    @Override
    public int shown(long section) {
        RenderSection s = sectionByPosition.get(section);
        return s == null ? Integer.MAX_VALUE : s.getLastUploadFrame();
    }
}
