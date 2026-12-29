package ua.zentix.incoming.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.far.FarFlightView;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.ShaderPack;
import ua.zentix.incoming.client.fx.Exhaust;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.entity.StrikeProjectile;

/**
 * Projectile: {@link WeaponModels} model rotated by heading and pitch, plus roll in turns. Position arrives each
 * tick and interpolates smoothly between ticks. Engine jet behind nozzle ({@link PlumeRenderer}); its light
 * (glare, veil, and core from render-distance edge) belongs to {@code client.far.FarFlightView}.
 */
public class StrikeProjectileRenderer<T extends StrikeProjectile> extends EntityRenderer<T> {
    private final ClientWeaponSpec.ClientAirframe airframe;
    /** Frame pose: renderer draws entities one by one on the render thread. */
    private final ProjectilePose state = new ProjectilePose();
    private final WeaponModels.Buffers parts = new WeaponModels.Buffers();

    public StrikeProjectileRenderer(EntityRendererProvider.Context ctx, ClientWeaponSpec.ClientAirframe airframe) {
        super(ctx);
        this.airframe = airframe;
        this.shadowRadius = 0;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        if (!entity.isActive() || entity instanceof BunkerBusterEntity b && b.isDrilling()) return;
        // from an entity's coming to its first point on the path the far view still draws it, in another place
        boolean own = !FxViews.secondary(entityRenderDispatcher.camera);
        if (own && FarFlightView.draws(entity.getUUID(), partialTick)) return;
        Quaternionf rotation = state.set(entity, partialTick).rotation(new Quaternionf());
        pose.pushPose();
        pose.mulPose(rotation);
        // Simplified parts where nobody can tell them, as in the distance: a raid's forty bodies were a third of the render thread, each vertex written
        // anew every frame, under a shader pack a second time for its shadow.
        state.coarse = FarModels.coarse(airframe.far().size(), entityRenderDispatcher.camera, state);
        // near the edge of the loaded world the far view has it, as long as it has a tile for it (FarView.bodyShare)
        FlightTrack track = FlightTracks.get(entity.getUUID());
        Vec3 eye = entityRenderDispatcher.camera.getPosition();
        boolean far = own && track != null && track.tiled() && FarView.bodyShare(state.x - eye.x, state.y - eye.y, state.z - eye.z, airframe.far().size(),
                Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0, ShaderPack.on()) >= 1;
        if (!far) airframe.model().render(state, pose, parts.into(buffers, packedLight));
        Exhaust.Plume plume = Exhaust.plume(entity, partialTick);
        if (plume != null) {
            // From 0.8 render distance the same plume's distant light replaces the jet (FarFlightView): by the edge, where
            // Minecraft and shader pack fog eat the entity, that light already represents the plume.
            Vec3 at = entity.getPosition(partialTick);
            double world = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0;
            float near = (float) (1 - FarView.farShare(at.distanceTo(entityRenderDispatcher.camera.getPosition()), world));
            if (near > 0) PlumeRenderer.render(plume.dimmed(near), entity, rotation, at);
        }
        // Hot booster nozzle: beneath plume, visible during thrust decay as fire fades; no distant replacement (nozzle spans
        // fractions of a pixel), so full strength as on the separated booster; otherwise it would flare on separation near render edge.
        Exhaust.Hot hot = Exhaust.hot(entity, partialTick);
        if (hot != null) {
            Vec3 at = entity.getPosition(partialTick);
            Vector3f n = new Vector3f((float) hot.at().x(), (float) hot.at().y(), (float) hot.at().z()).rotate(rotation);
            PlumeRenderer.glow(hot.shine(), entity, rotation, at.add(n.x, n.y, n.z), 1);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        // Model exceeds entity bounds: test expanded volume; beyond its range the distant visual owns the body
        // (FarView.entityReach: beyond frame's far plane the model would be clipped).
        return entity.isActive() && frustum.isVisible(entity.getBoundingBox().inflate(24))
                && entity.position().distanceToSqr(x, y, z) < Math.pow(FarView.entityReach(FarView.depthFar()), 2);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
