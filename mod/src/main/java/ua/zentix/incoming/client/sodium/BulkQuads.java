package ua.zentix.incoming.client.sodium;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import org.lwjgl.system.MemoryStack;
import ua.zentix.incoming.client.render.QuadMesh;

/**
 * A whole mesh into an entity buffer at once, through Sodium's interface for mods ({@code sodium.api.vertex}): the way its own entity models go. Iris
 * (which cannot be there without Sodium) widens it to its entity format by itself, the glowing outline takes it too. Under a shader pack only.
 */
public final class BulkQuads {
    /** Faces at once: 9 KB of the thread's 64 KB stack, of which a consumer of two buffers (the glowing outline) takes four times as much. */
    private static final int AT_ONCE = 64;

    private BulkQuads() {}

    /** @return false: this consumer takes only single vertices, nothing is written */
    public static boolean draw(QuadMesh mesh, PoseStack.Pose pose, VertexConsumer vc, int color, int light, int overlay) {
        VertexBufferWriter writer = VertexBufferWriter.tryOf(vc);
        if (writer == null) return false;
        for (int first = 0, all = mesh.quads(); first < all; first += AT_ONCE) {
            int count = Math.min(AT_ONCE, all - first);
            // a frame of the stack for each piece: a consumer of two buffers leaves its copies there until the frame ends
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long at = stack.nmalloc(4, count * QuadMesh.QUAD_BYTES);
                mesh.write(at, first, count, pose, color, light, overlay);
                // not the writer's own method: Sodium 0.8.14 gave it another name
                VertexBufferWriter.copyInto(writer, stack, at, 4 * count, DefaultVertexFormat.NEW_ENTITY);
            }
        }
        return true;
    }
}
