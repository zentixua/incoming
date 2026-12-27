package ua.zentix.scene;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Bodies that are neither blocks nor entities, for the shadow map of a shader pack: Iris asks for blocks and entities only, and what is drawn at a stage of the
 * level casts nothing. Without a pack nobody asks.
 */
public final class Shadows {
    private Shadows() {}

    public interface Caster {
        /** Draws it as the sun sees it: places are from {@code eye}, turned by {@code pose}; the caller ends the buffers. */
        void draw(MultiBufferSource buffers, PoseStack.Pose pose, Frustum view, Vec3 eye);
    }

    /** Ours: Iris keeps what goes into the game's own until the player's view is drawn. */
    @Nullable
    private static MultiBufferSource.BufferSource buffers;
    private static final List<Caster> CASTERS = new ArrayList<>();

    /** While the game starts. */
    public static synchronized void add(Caster c) {
        CASTERS.add(c);
    }

    /** One buffer a kind of block: with one for all every change of kind between two pieces would be a draw of its own. */
    private static MultiBufferSource.BufferSource ours() {
        var by = new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>();
        for (RenderType t : new RenderType[] {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()}) by.put(t, new ByteBufferBuilder(1 << 16));
        return MultiBufferSource.immediateWithBuffers(by, new ByteBufferBuilder(1 << 16));
    }

    /** From {@code IrisShadowMixin}. */
    public static void draw(PoseStack.Pose pose, Frustum view, Vec3 eye) {
        if (buffers == null) buffers = ours();
        for (Caster c : CASTERS) c.draw(buffers, pose, view, eye);
        buffers.endBatch();
    }
}
