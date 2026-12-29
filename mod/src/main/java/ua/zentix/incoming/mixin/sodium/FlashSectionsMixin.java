package ua.zentix.incoming.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.UploadResourceBudget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.FlashSections;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sodium's rebuilt sections of the land a nuclear flash burns are kept until all in sight are there ({@link FlashSections}): their results wait before
 * the upload, and go to the card in one frame. Reason for the hook: Sodium has no way to show a set of sections together.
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
    @Unique
    private boolean incoming$over;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void incoming$begin(CallbackInfo ci) {
        FlashSections.sodium = true;
    }

    @Inject(method = "submitSectionTask", at = @At("RETURN"))
    private void incoming$building(@Coerce Object collector, RenderSection section, int type, UploadResourceBudget budget, boolean blocking, CallbackInfo ci) {
        if (!FlashSections.idle() && section.getRunningJob() != null && incoming$holds(section)) incoming$building.add(section);
    }

    @Inject(method = "collectChunkBuildResults", at = @At("RETURN"))
    private void incoming$keep(CallbackInfoReturnable<ArrayList<BuilderTaskOutput>> ci) {
        if (incoming$over || FlashSections.idle() && incoming$kept.isEmpty()) return;
        FlashSections.shows();
        ArrayList<BuilderTaskOutput> results = ci.getReturnValue();
        for (var it = results.iterator(); it.hasNext(); ) {
            if (!(it.next() instanceof ChunkBuildOutput built)) continue;
            incoming$building.remove(built.render);
            if (!incoming$holds(built.render)) continue;
            it.remove();
            incoming$kept.add(built);
            // free for the next build, if something in it changes meanwhile
            if (built.submitTime >= built.render.getLastSubmittedFrame()) built.render.setRunningJob(null);
        }
        boolean show = FlashSections.frame(incoming$allBuilt(), 2);
        for (var it = incoming$kept.iterator(); it.hasNext(); ) {
            BuilderTaskOutput kept = it.next();
            if (!show && incoming$holds(kept.render)) continue;
            it.remove();
            // the oldest first: of two results for a section Sodium takes the later one
            results.add(kept);
        }
    }

    @Unique
    private boolean incoming$allBuilt() {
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
    }
}
