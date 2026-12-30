package ua.zentix.incoming.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.UploadResourceBudget;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.FlashSections;
import ua.zentix.incoming.client.sodium.FlashUploads;
import ua.zentix.incoming.client.sodium.SectionsAhead;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sodium's rebuilt sections of the land a nuclear flash burns are kept until all in sight are there ({@link FlashSections}): their results wait before
 * Sodium takes them, and are taken up in one frame, their vertices on the card since they were built ({@link FlashUploads}). Reason for the hook: Sodium has no way to show a set of
 * sections together.
 */
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class FlashSectionsMixin {
    @Shadow
    private Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists;

    @Unique
    private final List<BuilderTaskOutput> incoming$kept = new ArrayList<>();
    /** Sections given to the builder whose result is to be kept. */
    @Unique
    private final Set<RenderSection> incoming$building = new HashSet<>();
    /** What the player changes by hand is not kept back: places of such sections, and once at the builder the sections. */
    @Unique
    private final LongOpenHashSet incoming$byHand = new LongOpenHashSet();
    @Unique
    private final Set<RenderSection> incoming$free = new HashSet<>();
    @Unique
    private final FlashUploads incoming$uploads = new FlashUploads();
    /** Results given to Sodium in this frame. */
    @Unique
    private final List<BuilderTaskOutput> incoming$given = new ArrayList<>();
    @Unique
    private boolean incoming$over;
    /** Until then in this frame the builders are given more than Sodium's own share; 0: not now. */
    @Unique
    private long incoming$until;
    /** Of what was built ahead goes to the card a frame, bytes: it is there all at once, and a card's own transfer has a price too (est.). */
    @Unique
    private static final long incoming$AT_ONCE = 6L << 20;
    @Shadow
    @Final
    private RenderRegionManager regions;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void incoming$begin(CallbackInfo ci) {
        FlashSections.sodium = true;
    }

    @Inject(method = "updateChunks", at = @At("HEAD"))
    private void incoming$frame(boolean immediately, CallbackInfo ci) {
        incoming$until = FlashSections.idle() ? 0 : System.nanoTime() + FlashSections.share();
    }

    /**
     * Sodium gives its builders a frame's work at a time, some twenty sections: a burnt view took a dozen frames. Their results wait here anyway, so while the land burns
     * they get as many as a small part of the frame can prepare.
     */
    @WrapOperation(method = "submitSectionTasks(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/estimation/UploadResourceBudget;Lnet/caffeinemc/mods/sodium/client/render/chunk/TaskQueueType;)V",
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;hasBudgetRemaining()Z"))
    private boolean incoming$more(ChunkJobCollector collector, Operation<Boolean> has) {
        return has.call(collector) || incoming$until != 0 && SectionsAhead.taken() < incoming$AT_ONCE && System.nanoTime() < incoming$until;
    }

    @WrapOperation(method = "submitSectionTasks(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/estimation/UploadResourceBudget;Lnet/caffeinemc/mods/sodium/client/render/chunk/TaskQueueType;)V",
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/estimation/UploadResourceBudget;isAvailable()Z"))
    private boolean incoming$moreUploads(UploadResourceBudget budget, Operation<Boolean> has) {
        return has.call(budget) || incoming$until != 0 && SectionsAhead.taken() < incoming$AT_ONCE && System.nanoTime() < incoming$until;
    }

    @Inject(method = "scheduleRebuild", at = @At("HEAD"))
    private void incoming$changed(int x, int y, int z, boolean byPlayer, CallbackInfo ci) {
        if (byPlayer && !FlashSections.idle() && FlashSections.holds(x, z)) incoming$byHand.add(SectionPos.asLong(x, y, z));
    }

    @Inject(method = "submitSectionTask", at = @At("RETURN"))
    private void incoming$building(@Coerce Object collector, RenderSection section, int type, UploadResourceBudget budget, boolean blocking, CallbackInfo ci) {
        if (!incoming$byHand.isEmpty() && section.getRunningJob() != null && incoming$byHand.remove(section.getPosition().asLong())) incoming$free.add(section);
        else if (!FlashSections.idle() && section.getRunningJob() != null && incoming$holds(section)) incoming$building.add(section);
    }

    @Inject(method = "collectChunkBuildResults", at = @At("RETURN"))
    private void incoming$keep(CallbackInfoReturnable<ArrayList<BuilderTaskOutput>> ci) {
        if (incoming$over || FlashSections.idle() && incoming$kept.isEmpty()) return;
        FlashSections.shows();
        ArrayList<BuilderTaskOutput> results = ci.getReturnValue();
        List<ChunkBuildOutput> built = new ArrayList<>();
        for (var it = results.iterator(); it.hasNext(); ) {
            if (!(it.next() instanceof ChunkBuildOutput now)) continue;
            incoming$building.remove(now.render);
            boolean free = incoming$free.remove(now.render);
            if (!free && !incoming$holds(now.render)) continue;
            incoming$kept.removeIf(was -> {
                if (was.render != now.render || was.submitTime > now.submitTime) return false;
                incoming$uploads.forget(was);
                was.destroy();
                return true;
            });
            if (free) continue;
            it.remove();
            incoming$kept.add(now);
            built.add(now);
            // free for the next build, if something in it changes meanwhile
            if (now.submitTime >= now.render.getLastSubmittedFrame()) now.render.setRunningJob(null);
        }
        // see-through faces of the section on screen, sorted anew as the camera moved: taken up, they would be the later result and Sodium would drop the kept build for good
        if (!incoming$kept.isEmpty()) results.removeIf(sorted -> {
            if (sorted instanceof ChunkBuildOutput || incoming$kept.stream().noneMatch(k -> k.render == sorted.render)) return false;
            sorted.destroy();
            if (sorted.submitTime >= sorted.render.getLastSubmittedFrame()) sorted.render.setRunningJob(null);
            return true;
        });
        if (regions instanceof FlashUploads.Takes) incoming$uploads.ahead(built);
        boolean show = FlashSections.frame(incoming$allBuilt(), 2);
        for (var it = incoming$kept.iterator(); it.hasNext(); ) {
            BuilderTaskOutput kept = it.next();
            if (!show && incoming$holds(kept.render)) continue;
            it.remove();
            // the oldest first: of two results for a section Sodium takes the later one
            results.add(kept);
            incoming$given.add(kept);
        }
    }

    /** What Sodium did not take after all: a newer result was there, or the section is gone. */
    @Inject(method = "uploadChunks", at = @At("RETURN"))
    private void incoming$taken(CallbackInfo ci) {
        incoming$given.forEach(incoming$uploads::forget);
        incoming$given.clear();
    }

    @Unique
    private boolean incoming$allBuilt() {
        incoming$free.removeIf(RenderSection::isDisposed);
        if (FlashSections.idle()) incoming$byHand.clear();
        incoming$building.removeIf(s -> s.isDisposed() || s.getRunningJob() == null);
        if (!incoming$building.isEmpty()) return false;
        for (ArrayDeque<RenderSection> list : taskLists.values()) for (RenderSection s : list) if (s.getPendingUpdate() != 0 && incoming$holds(s)) return false;
        return true;
    }

    /** A section new to the client is shown as it comes. */
    @Unique
    private static boolean incoming$holds(RenderSection section) {
        return section.isBuilt() && !section.isDisposed() && FlashSections.holds(section.getChunkX(), section.getChunkZ());
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void incoming$end(CallbackInfo ci) {
        incoming$over = true;
        incoming$kept.forEach(BuilderTaskOutput::destroy);
        incoming$kept.clear();
        incoming$building.clear();
        incoming$free.clear();
        incoming$byHand.clear();
        incoming$uploads.end();
    }
}
