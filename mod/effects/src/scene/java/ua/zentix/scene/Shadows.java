package ua.zentix.scene;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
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

    /** From {@code IrisShadowMixin}. */
    public static void draw(PoseStack.Pose pose, Frustum view, Vec3 eye) {
        if (buffers == null) buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        for (Caster c : CASTERS) c.draw(buffers, pose, view, eye);
        buffers.endBatch();
    }
}
