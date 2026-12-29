package ua.zentix.incoming.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.client.KeptSection;

import java.util.concurrent.CompletableFuture;

/** The rebuild of a section kept back under a nuclear flash fills the kept one's buffers instead of those on screen ({@link KeptSection}). */
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask")
public abstract class FlashRebuildMixin implements KeptSection.Rebuild {
    @Unique
    @Nullable
    private volatile KeptSection incoming$kept;

    @Override
    public void incoming$keep(KeptSection in) {
        incoming$kept = in;
    }

    @WrapOperation(method = "lambda$doTask$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;uploadSectionLayer(Lcom/mojang/blaze3d/vertex/MeshData;Lcom/mojang/blaze3d/vertex/VertexBuffer;)Ljava/util/concurrent/CompletableFuture;"), require = 1)
    private CompletableFuture<Void> incoming$upload(SectionRenderDispatcher builder, MeshData mesh, VertexBuffer shown, Operation<CompletableFuture<Void>> upload,
                                                    @Local(argsOnly = true) RenderType layer) {
        KeptSection kept = incoming$kept;
        // a builder that is over takes nothing in any more
        return kept == null || builder.closed ? upload.call(builder, mesh, shown) : kept.take(layer, mesh, builder.toUpload);
    }

    /** Both ends of the task: a section with blocks, once its layers are on the card, and an empty one at once. */
    @WrapOperation(method = {"doTask", "lambda$doTask$1"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;setCompiled(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$CompiledSection;)V"), require = 2)
    private void incoming$built(SectionRenderDispatcher.RenderSection section, SectionRenderDispatcher.CompiledSection compiled, Operation<Void> show) {
        KeptSection kept = incoming$kept;
        if (kept == null) show.call(section, compiled);
        else kept.built(compiled);
    }
}
