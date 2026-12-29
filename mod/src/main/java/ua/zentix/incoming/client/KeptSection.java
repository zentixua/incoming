package ua.zentix.incoming.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What a section of the game's own renderer was rebuilt to while the one on screen stays ({@link FlashSections}): buffers of its own, so that its builder is
 * free at once and showing it is a change of names, not an upload. Render thread, but for {@link #take} and {@link #built}.
 */
public final class KeptSection {
    /** A rebuild whose result is kept; the game's rebuild task implements it ({@code mixin/client/FlashRebuildMixin}). */
    public interface Rebuild {
        void incoming$keep(KeptSection in);
    }

    /** A section that may have one; the game's section implements it ({@code mixin/client/FlashSectionMixin}). */
    public interface Holder {
        @Nullable
        KeptSection incoming$kept();

        /** The one on screen stays as it is: what was kept is out of date. */
        void incoming$forget();
    }

    public final RenderSection section;
    private final Holder holder;
    private final Map<RenderType, VertexBuffer> buffers = new HashMap<>();
    @Nullable
    private volatile CompiledSection compiled;
    private boolean gone;
    /** Layers on their way to the card. */
    private final AtomicInteger waiting = new AtomicInteger();

    public KeptSection(RenderSection section, Holder holder) {
        this.section = section;
        this.holder = holder;
    }

    /** A newer build has taken its place, or the section is another one by now. */
    public boolean stale() {
        return holder.incoming$kept() != this;
    }

    /** Its section keeps nothing any more. */
    public void leave() {
        if (stale()) drop();
        else holder.incoming$forget();
    }

    /**
     * A layer of the rebuilt section, from its builder's thread. The builder's memory is one of a few, and the game takes it back only with the next frame's uploads:
     * a view of some hundred sections took seconds at a few a frame. So the vertices wait in memory of their own and the builder goes on at once.
     */
    public CompletableFuture<Void> take(RenderType layer, MeshData mesh, Queue<Runnable> uploads) {
        // sorted see-through faces keep their second buffer in the builder: the game's way
        if (mesh.indexBuffer() != null) return CompletableFuture.runAsync(() -> upload(layer, mesh), uploads::add);
        ByteBuffer from = mesh.vertexBuffer();
        ByteBufferBuilder memory = new ByteBufferBuilder(from.remaining());
        MemoryUtil.memCopy(MemoryUtil.memAddress(from), memory.reserve(from.remaining()), from.remaining());
        MeshData copy = new MeshData(memory.build(), mesh.drawState());
        mesh.close();
        waiting.incrementAndGet();
        uploads.add(() -> {
            try {
                upload(layer, copy);
            } finally {
                memory.close();
                waiting.decrementAndGet();
            }
        });
        return CompletableFuture.completedFuture(null);
    }

    private void upload(RenderType layer, MeshData mesh) {
        if (gone) {
            mesh.close();
            return;
        }
        VertexBuffer buffer = buffers.computeIfAbsent(layer, l -> new VertexBuffer(VertexBuffer.Usage.STATIC));
        buffer.bind();
        buffer.upload(mesh);
        VertexBuffer.unbind();
    }

    /** All its layers are made. Any thread. */
    public void built(CompiledSection compiled) {
        this.compiled = compiled;
    }

    /** Still at the builder or on its way to the card. */
    public boolean building() {
        return compiled == null || waiting.get() > 0;
    }

    /** It takes the place of the section on screen. */
    public void show() {
        CompiledSection now = compiled;
        if (now != null && !gone) {
            // a sort of the faces on screen, still at the builder, would put its order into the new buffer
            if (section.lastResortTransparencyTask != null) {
                section.lastResortTransparencyTask.cancel();
                section.lastResortTransparencyTask = null;
            }
            buffers.forEach((layer, buffer) -> {
                VertexBuffer was = section.buffers.put(layer, buffer);
                if (was != null) was.close();
            });
            buffers.clear();
            section.setCompiled(now);
        }
        drop();
    }

    public void drop() {
        gone = true;
        buffers.values().forEach(VertexBuffer::close);
        buffers.clear();
    }
}
