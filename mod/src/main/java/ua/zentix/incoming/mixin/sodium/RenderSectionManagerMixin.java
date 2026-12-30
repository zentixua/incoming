package ua.zentix.incoming.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.UploadResourceBudget;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobResult;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.caffeinemc.mods.sodium.client.world.cloned.ChunkRenderContext;
import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSectionCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.BurntAhead;
import ua.zentix.incoming.client.RuinsAhead;
import ua.zentix.incoming.client.SectionCount;
import ua.zentix.incoming.client.sodium.SectionsAhead;

import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Sections of the ruins are built before the wave brings them ({@code client/RuinsAhead}), by Sodium's own task on its own threads: the task is
 * given copies of the ruined blocks, and its result is kept. When Sodium asks for such a section after its chunk came, it gets the
 * result at once.
 */
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class RenderSectionManagerMixin implements RuinsAhead.Builder {
    @Shadow @Final private ClientLevel level;
    @Shadow @Final private ChunkBuilder builder;
    @Shadow @Final private Long2ReferenceMap<RenderSection> sectionByPosition;
    @Shadow @Final private ConcurrentLinkedDeque<ChunkJobResult<? extends BuilderTaskOutput>> buildResults;
    @Shadow @Final private ClonedChunkSectionCache sectionCache;
    @Shadow private int frame;

    @Shadow
    public abstract ChunkBuilderMeshingTask createRebuildTask(RenderSection render, int frame);

    @Unique
    private final SectionsAhead incoming$store = new SectionsAhead();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void incoming$begin(CallbackInfo ci) {
        if (incoming$settable()) RuinsAhead.builder(this);
    }

    /**
     * A section built ahead is shown with the block entities of its moment, set through {@link BuiltSectionInfoAccess}: without it nothing is built ahead. An accessor whose
     * field Sodium has renamed still lends its type, only its methods are missing, so they are asked for; all are made or none.
     */
    @Unique
    private static boolean incoming$settable() {
        try {
            BuiltSectionInfo.class.getDeclaredMethod("incoming$flags", int.class);
            return true;
        } catch (NoSuchMethodException | LinkageError e) {
            return false;
        }
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void incoming$end(CallbackInfo ci) {
        RuinsAhead.gone(this);
    }

    @WrapOperation(method = "destroy", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkBuilder;shutdown()V"))
    private void incoming$stop(ChunkBuilder threads, Operation<Void> shutdown) {
        incoming$store.end(() -> shutdown.call(threads));
    }

    @Inject(method = "updateChunks", at = @At("HEAD"))
    private void incoming$frame(boolean immediately, CallbackInfo ci) {
        incoming$store.collect();
        RuinsAhead.frame();
    }

    @WrapOperation(method = "createRebuildTask", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;prepare(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/SectionPos;Lnet/caffeinemc/mods/sodium/client/world/cloned/ClonedChunkSectionCache;)Lnet/caffeinemc/mods/sodium/client/world/cloned/ChunkRenderContext;"))
    private ChunkRenderContext incoming$copies(Level level, SectionPos pos, ClonedChunkSectionCache cache, Operation<ChunkRenderContext> prepare) {
        return incoming$store.building ? prepare.call(level, pos, incoming$store.copies(this.level, cache)) : prepare.call(level, pos, cache);
    }

    @Inject(method = "scheduleRebuild", at = @At("HEAD"))
    private void incoming$marked(int x, int y, int z, boolean byPlayer, CallbackInfo ci) {
        SectionCount.marked(SectionPos.asLong(x, y, z));
        BurntAhead.asked(x, y, z);
    }

    @Inject(method = "createRebuildTask", at = @At("RETURN"))
    private void incoming$counted(RenderSection section, int frame, CallbackInfoReturnable<ChunkBuilderMeshingTask> ci) {
        if (!incoming$store.building && ci.getReturnValue() != null) SectionCount.built(section.getPosition().asLong(), !section.isBuilt());
    }

    @Inject(method = "submitSectionTask", at = @At("HEAD"), cancellable = true, require = 1)
    private void incoming$ready(@org.spongepowered.asm.mixin.injection.Coerce Object collector, RenderSection section, int type, UploadResourceBudget budget, boolean blocking, CallbackInfo ci) {
        if (section.isDisposed() || !ChunkUpdateTypes.isRebuild(type)) return;
        ChunkBuildOutput ready = incoming$store.take(level, section, frame);
        if (ready == null) return;
        buildResults.add(ChunkJobResult.successfully(ready));
        SectionCount.ready(section.getPosition().asLong());
        // it is uploaded like any other
        budget.consume(0, ready.getResultSize());
        section.setRunningJob(null);
        section.setLastSubmittedFrame(frame);
        section.clearPendingUpdate();
        ci.cancel();
    }

    @Override
    public void incoming$ahead(int x, int y, int z) {
        RenderSection section = sectionByPosition.get(SectionPos.asLong(x, y, z));
        RuinsAhead.Source source = RuinsAhead.source(x, y, z);
        if (source == null || section == null || !section.isBuilt() || SectionsAhead.modelData(level, x, y, z)) return;
        incoming$store.building = true;
        @Nullable ChunkBuilderMeshingTask task;
        try {
            task = createRebuildTask(section, frame);
        } finally {
            incoming$store.building = false;
        }
        if (task == null) return;
        SectionCount.ahead();
        builder.scheduleTask(task, false, incoming$store.start(source), false);
    }

    @Override
    public boolean incoming$room() {
        // half its threads: the world round the player is built meanwhile
        return incoming$store.room(Math.max(2, builder.getTotalThreadCount() / 2));
    }

    @Override
    public boolean incoming$holds(long section) {
        return incoming$store.holds(section);
    }

    @Override
    public void incoming$forget(long section) {
        incoming$store.forget(section);
    }

    @Override
    public void incoming$forgetBurnt(long section) {
        incoming$store.forgetBurnt(section);
    }

    @Override
    public boolean incoming$holdsBurnt(long section) {
        return incoming$store.holdsBurnt(section);
    }

    @Override
    public void incoming$stale(int x, int y, int z) {
        sectionCache.invalidate(x, y, z);
    }

    @Override
    public void incoming$drop() {
        // called first while the manager is being made
        if (incoming$store != null) incoming$store.drop();
    }

    @Override
    public String toString() {
        return incoming$store.toString();
    }
}
