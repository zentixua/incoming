package ua.zentix.incoming.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RenderShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;

/** Debris tumbles in flight; block drawn as a falling block. */
public class DebrisRenderer extends EntityRenderer<DebrisEntity> {
    public DebrisRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.4f;
    }

    private final WeaponModels.Buffers parts = new WeaponModels.Buffers();
    /** Mesh bounds, once per mesh (a scan of every vertex: 13k for the B-2). */
    private final java.util.EnumMap<WeaponModels.Mesh, float[]> bounds = new java.util.EnumMap<>(WeaponModels.Mesh.class);

    @Override
    public void render(DebrisEntity e, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        WreckPart part = e.part();
        if (part != null) {
            renderPart(e, part, partialTick, pose, buffers, packedLight);
            super.render(e, entityYaw, partialTick, pose, buffers, packedLight);
            return;
        }
        BlockState state = e.blockState();
        if (state.getRenderShape() != RenderShape.MODEL) return;
        float t = e.age() + partialTick;
        boolean airborne = !e.onGround();
        pose.pushPose();
        // Presentation only: conventional loose material is centimetre-sized, not a one-metre block.
        float size = e.isChip() ? 0.16f + (e.getId() & 3) * 0.035f : 1;
        shadowRadius = 0.4f * size;
        pose.translate(0, size * 0.5, 0);
        if (airborne) pose.mulPose(new Quaternionf().rotationXYZ(t * e.spinX * 0.0175f, 0, t * e.spinZ * 0.0175f));
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, packedLight, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
        super.render(e, entityYaw, partialTick, pose, buffers, packedLight);
    }

    /**
     * A part of the weapon's own model at its real size, around its own middle: tumbling in flight, lying where it landed at a yaw of
     * its own (from the entity id) with its lowest point on the ground.
     */
    private void renderPart(DebrisEntity e, WreckPart part, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        WeaponModels.Mesh mesh = WeaponModels.Mesh.valueOf(part.name());
        float[] b = bounds.computeIfAbsent(mesh, WeaponModels.Mesh::bounds);
        float cx = (b[0] + b[3]) / 2, cy = (b[1] + b[4]) / 2, cz = (b[2] + b[5]) / 2;
        float half = Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2])) / 2;
        shadowRadius = Math.min(4f, 0.6f * half);
        pose.pushPose();
        if (!e.onGround()) {
            float t = e.age() + partialTick;
            pose.translate(0, half, 0);
            pose.mulPose(new Quaternionf().rotationXYZ(t * e.spinX * 0.0175f, (e.getId() & 15) * 0.39f, t * e.spinZ * 0.0175f));
        } else {
            pose.mulPose(new Quaternionf().rotationY((e.getId() & 15) * 0.39f));
            pose.translate(0, cy - b[1], 0);
        }
        pose.translate(-cx, -cy, -cz);
        parts.into(buffers, light).part(mesh, pose, false);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DebrisEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
