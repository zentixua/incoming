package ua.zentix.incoming.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import ua.zentix.incoming.client.sodium.BulkQuads;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A mesh written all at once (under a shader pack) is the mesh written vertex by vertex. */
class QuadMeshTest {
    private static final int FACES = 9, COLOR = 0xC0FF8040, LIGHT = 7 << 4 | 11 << 20, OVERLAY = 3 | 10 << 16;

    /** Flat faces at any angle; every third glows, every second is tinted; vertex normals lean away from the face's, as on a smooth body. */
    private static QuadMesh mesh(int faces) {
        Random r = new Random(5);
        List<BakedQuad> quads = new ArrayList<>();
        for (int f = 0; f < faces; f++) {
            Quaternionf turn = new Quaternionf().rotationXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6);
            int[] d = new int[4 * IQuadTransformer.STRIDE];
            float[][] corners = {{0, 0}, {1, 0}, {1.2f, .8f}, {0, 1}};
            for (int k = 0; k < 4; k++) {
                Vector3f p = new Vector3f(corners[k][0], corners[k][1], 0).rotate(turn).add(f, 0, 0), n = new Vector3f(k * .2f - .3f, .1f * k, 1).normalize().rotate(turn);
                int o = k * IQuadTransformer.STRIDE;
                d[o + IQuadTransformer.POSITION] = Float.floatToRawIntBits(p.x);
                d[o + IQuadTransformer.POSITION + 1] = Float.floatToRawIntBits(p.y);
                d[o + IQuadTransformer.POSITION + 2] = Float.floatToRawIntBits(p.z);
                d[o + IQuadTransformer.UV0] = Float.floatToRawIntBits(r.nextFloat());
                d[o + IQuadTransformer.UV0 + 1] = Float.floatToRawIntBits(r.nextFloat());
                d[o + IQuadTransformer.UV2] = f % 3 == 0 ? 15 << 4 : 0;
                d[o + IQuadTransformer.NORMAL] = (int) (n.x * 127) & 0xFF | ((int) (n.y * 127) & 0xFF) << 8 | ((int) (n.z * 127) & 0xFF) << 16;
            }
            quads.add(new BakedQuad(d, f % 2, Direction.UP, null, false));
        }
        return QuadMesh.builder().add(quads, new Matrix4f(), q -> q.getTintIndex() == 1 ? 0x80C0FF : 0xFFFFFF).build();
    }

    @Test
    void writtenAtOnceIsWrittenByVertices() {
        QuadMesh mesh = mesh(FACES);
        assertEquals(FACES, mesh.quads());
        PoseStack stack = new PoseStack();
        stack.translate(30, -4, 7);
        stack.mulPose(new Quaternionf().rotationYXZ(1, .5f, .2f));
        long at = MemoryUtil.nmemAlloc(FACES * QuadMesh.QUAD_BYTES);
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 14)) {
            BufferBuilder one = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            mesh.draw(stack.last(), one, COLOR, LIGHT, OVERLAY);
            // in two pieces, as a long mesh goes
            mesh.write(at, 0, 4, stack.last(), COLOR, LIGHT, OVERLAY);
            mesh.write(at + 4 * QuadMesh.QUAD_BYTES, 4, FACES - 4, stack.last(), COLOR, LIGHT, OVERLAY);
            try (var data = one.buildOrThrow()) {
                ByteBuffer by = data.vertexBuffer();
                assertEquals(FACES * QuadMesh.QUAD_BYTES, by.remaining());
                assertEquals(QuadMesh.VERTEX_BYTES, DefaultVertexFormat.NEW_ENTITY.getVertexSize());
                for (int i = 0; i < by.remaining(); i++) {
                    if (i % QuadMesh.VERTEX_BYTES < 32) assertEquals(by.get(by.position() + i), MemoryUtil.memGetByte(at + i), "vertex " + i / QuadMesh.VERTEX_BYTES + ", byte " + i % QuadMesh.VERTEX_BYTES);
                }
            }
            for (int f = 0; f < FACES; f++) {
                Vector3f across = corner(at, f, 1).sub(corner(at, f, 0)).cross(corner(at, f, 3).sub(corner(at, f, 0))).normalize();
                for (int k = 0; k < 4; k++) {
                    for (int a = 0; a < 3; a++) {
                        assertEquals(across.get(a) * 127, MemoryUtil.memGetByte(at + (4L * f + k) * QuadMesh.VERTEX_BYTES + 32 + a), 1.01, "the face's normal, face " + f + ", vertex " + k);
                    }
                }
            }
        } finally {
            MemoryUtil.nmemFree(at);
        }
    }

    /** A buffer that takes meshes, as Sodium makes the game's; {@code twice}: two in one, the body's and its glowing outline's. */
    private static final class Buffer extends VertexConsumerStub implements VertexBufferWriter {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final Buffer second;

        Buffer(Buffer second) {
            this.second = second;
        }

        @Override
        public void push(MemoryStack stack, long at, int count, VertexFormat format) {
            if (second != null) {
                // as VertexMultiConsumerMixin does: a copy for each
                VertexBufferWriter.copyInto(second, stack, at, count, format);
                VertexBufferWriter.copyInto(new Buffer(null), stack, at, count, format);
            }
            for (int i = 0; i < count * format.getVertexSize(); i++) bytes.write(MemoryUtil.memGetByte(at + i));
        }
    }

    /** The heaviest body there is, with an outline: the copies made on the way do not fill the thread's stack. */
    @Test
    void longMeshGoesWholeIntoTwoBuffers() {
        int faces = 3300;
        QuadMesh mesh = mesh(faces);
        PoseStack.Pose pose = new PoseStack().last();
        Buffer outline = new Buffer(null), body = new Buffer(outline);
        assertTrue(BulkQuads.draw(mesh, pose, body, COLOR, LIGHT, OVERLAY));
        long at = MemoryUtil.nmemAlloc((long) faces * QuadMesh.QUAD_BYTES);
        try {
            mesh.write(at, 0, faces, pose, COLOR, LIGHT, OVERLAY);
            byte[] whole = new byte[faces * QuadMesh.QUAD_BYTES];
            MemoryUtil.memByteBuffer(at, whole.length).get(whole);
            assertArrayEquals(whole, body.bytes.toByteArray());
            assertArrayEquals(whole, outline.bytes.toByteArray());
        } finally {
            MemoryUtil.nmemFree(at);
        }
        assertFalse(BulkQuads.draw(mesh, pose, new VertexConsumerStub(), COLOR, LIGHT, OVERLAY), "one that takes only single vertices is told so");
    }

    /** Sodium 0.8.14 renamed the writer's own methods; its static ones have the same names before and after. */
    @Test
    void asksSodiumOnlyWhatEveryVersionHas() throws IOException {
        ClassNode c = new ClassNode();
        new ClassReader(BulkQuads.class.getName()).accept(c, 0);
        Set<String> asked = new TreeSet<>();
        for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode call && call.owner.startsWith("net/caffeinemc/")) asked.add(call.name);
        assertEquals(Set.of("copyInto", "tryOf"), asked);
    }

    /** Takes single vertices and forgets them. */
    private static class VertexConsumerStub implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static Vector3f corner(long at, int face, int k) {
        long v = at + (4L * face + k) * QuadMesh.VERTEX_BYTES;
        return new Vector3f(MemoryUtil.memGetFloat(v), MemoryUtil.memGetFloat(v + 4), MemoryUtil.memGetFloat(v + 8));
    }
}
