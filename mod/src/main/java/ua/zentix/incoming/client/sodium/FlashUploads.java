package ua.zentix.incoming.client.sodium;

import net.caffeinemc.mods.sodium.client.gl.arena.GlBufferArena;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.RenderDevice;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionMeshParts;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vertices of the sections that wait to be shown together ({@code client/FlashSections}) go to Sodium's buffers as each is built; the frame that shows them only says
 * where they lie. Uploaded with it, a whole view would come to the card in that one frame. Render thread.
 */
public final class FlashUploads {
    /** Sodium's upload takes what is already there; its region manager implements it ({@code mixin/sodium/FlashUploadMixin}), or nothing is uploaded ahead. */
    public interface Takes {}

    private final Map<NativeBuffer, PendingUpload> there = new IdentityHashMap<>();
    /** The one in use: a new renderer has a new one. */
    @Nullable
    private static FlashUploads now;

    public FlashUploads() {
        now = this;
    }

    /** The sections' vertices to the card, unseen. */
    public void ahead(List<ChunkBuildOutput> built) {
        if (built.isEmpty()) return;
        CommandList commands = RenderDevice.INSTANCE.createCommandList();
        Map<RenderRegion, List<PendingUpload>> byRegion = new IdentityHashMap<>();
        for (ChunkBuildOutput output : built) for (BuiltSectionMeshParts mesh : output.meshes.values()) {
            PendingUpload upload = new PendingUpload(mesh.getVertexData());
            there.put(mesh.getVertexData(), upload);
            byRegion.computeIfAbsent(output.render.getRegion(), r -> new ArrayList<>()).add(upload);
        }
        byRegion.forEach((region, uploads) -> {
            GlBufferArena arena = region.createResources(commands).getGeometryArena();
            if (arena.upload(commands, uploads.stream(), region.getFillFractionInv())) {
                // a larger buffer: what is drawn lies elsewhere now
                region.refreshTesselation(commands);
                region.clearAllCachedBatches();
            }
        });
    }

    /** The upload of these vertices, already done; null: they are still to go. */
    @Nullable
    public static PendingUpload take(NativeBuffer vertices) {
        return now == null ? null : now.there.remove(vertices);
    }

    /** A result that is not to be shown after all, or has been: what of it was not taken leaves the card. */
    public void forget(BuilderTaskOutput output) {
        if (!(output instanceof ChunkBuildOutput built)) return;
        for (BuiltSectionMeshParts mesh : built.meshes.values()) {
            PendingUpload upload = there.remove(mesh.getVertexData());
            if (upload != null) upload.getResult().delete();
        }
    }

    /** The renderer goes, and its buffers with it. */
    public void end() {
        there.clear();
    }
}
