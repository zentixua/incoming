package ua.zentix.incoming.client.render;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** A weapon's own flight model in the interface, turned to its best side and fitted into a rectangle. */
public final class WeaponView {
    /** Light from above left and towards the viewer, one source, as on the game's items (screen axes, y down). */
    private static final Vector3f KEY = new Vector3f(-0.35f, -0.8f, 0.5f).normalize(), FILL = new Vector3f(0.3f, -0.3f, 0.9f).normalize();
    private static final Map<WeaponType, View> LARGE = new EnumMap<>(WeaponType.class), SMALL = new EnumMap<>(WeaponType.class);
    private static final ProjectilePose POSE = new ProjectilePose();

    static {
        for (WeaponType w : WeaponType.values()) {
            LARGE.put(w, switch (w) {
                case DRONE, SHAHED_238 -> new View(w, 125, 40, 0, false);
                case LOITER -> new View(w, 125, 35, 0, false);
                case MISSILE, KH_101 -> new View(w, 125, 25, 0, false);
                case ROCKET -> new View(w, 130, 20, 0, false);
                case BUNKER -> new View(w, 140, 40, 0, true);
                case NUKE -> new View(w, 95, 8, 0, false);
            });
            SMALL.put(w, switch (w) {
                case DRONE, SHAHED_238 -> new View(w, 125, 40, 0, true);
                case LOITER -> new View(w, 125, 35, 0, true);
                case MISSILE, KH_101 -> new View(w, 125, 30, 28, true);
                case ROCKET -> new View(w, 130, 20, 0, false);
                case BUNKER -> new View(w, 140, 40, 0, true);
                case NUKE -> new View(w, 110, 25, 40, true);
            });
        }
        // in cruise: wings out, booster gone, doors shut
        POSE.phase = FlightPhase.CRUISE;
        POSE.phaseAge = POSE.age = 1000;
        POSE.aimX = POSE.aimZ = 1e6;
    }

    private WeaponView() {}

    /** The model in the rectangle, centred. {@code small}: the simplified parts, for a slot. */
    public static void draw(GuiGraphics g, WeaponType weapon, int x, int y, int w, int h, boolean small) {
        (small ? SMALL : LARGE).get(weapon).draw(g, x, y, w, h, small);
    }

    /** How bright the darkest paint stands in a slot, of 255: twice the slot's dark, so that a charcoal body of a dozen pixels shows its outline. */
    static final float SEEN = 105;

    /**
     * The panel's lamp for a body of this colour: presentation, charcoal paint disappears on the dark panel, so the darker the paint the stronger its lamp;
     * on the large picture, where the eye has the shape anyway, only so far that black stays black.
     */
    static float lamp(int color, boolean small) {
        float paint = 0.2126f * (color >> 16 & 255) + 0.7152f * (color >> 8 & 255) + 0.0722f * (color & 255);
        float lamp = Math.max(1.1f, SEEN / paint);
        return small ? lamp : Math.min(1.7f, lamp);
    }

    private static final class View {
        private final WeaponType weapon;
        private final Quaternionf turn;
        private final boolean coarse;
        /** Extent of the turned model on its screen axes: min x, y, max x, y. */
        private final QuadMesh.Cached<float[]> box = new QuadMesh.Cached<>(this::measure);
        /** The turned model on the card: it stands still, and its vertices written anew each frame were half of what the map cost. */
        private final QuadMesh.Cached<Map<RenderType, VertexBuffer>> layers = new QuadMesh.Cached<>(this::upload);
        private final Map<RenderType, VertexBuffer> uploaded = new LinkedHashMap<>();

        View(WeaponType weapon, float yaw, float pitch, float roll, boolean coarse) {
            this.weapon = weapon;
            this.coarse = coarse;
            turn = new Quaternionf().rotationZ(roll * Mth.DEG_TO_RAD).rotateX(pitch * Mth.DEG_TO_RAD).rotateY(yaw * Mth.DEG_TO_RAD);
        }

        private void parts(PoseStack pose, WeaponModels.Parts to) {
            POSE.coarse = coarse;
            // the Grad is known by its rack, not by one rocket
            if (weapon == WeaponType.ROCKET) to.part(WeaponModels.Mesh.ROCKET_RACK, pose, false);
            else ClientWeaponSpec.of(weapon).airframe(false).model().render(POSE, pose, to);
        }

        private float[] measure() {
            float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            PoseStack pose = new PoseStack();
            pose.mulPose(turn);
            parts(pose, (mesh, at, coarse, alpha) -> mesh.mesh(coarse).extend(at.last().pose(), b));
            return b;
        }

        private Map<RenderType, VertexBuffer> upload() {
            uploaded.values().forEach(VertexBuffer::close);
            uploaded.clear();
            PoseStack pose = new PoseStack();
            // the translucent parts here are flat discs: a body of them would have to be sorted
            // the interface looks down its y axis; the fitting into the rectangle flattens the body, but it is lit as the round one it is
            pose.last().normal().scaling(1, -1, 1);
            pose.mulPose(turn);
            for (RenderType type : new RenderType[]{WeaponModels.PLAIN, WeaponModels.TRANSLUCENT}) {
                try (ByteBufferBuilder bytes = new ByteBufferBuilder(type.bufferSize())) {
                    BufferBuilder to = new BufferBuilder(bytes, type.mode(), type.format());
                    parts(pose, (mesh, at, coarse, alpha) -> {
                        if (mesh.translucent == (type == WeaponModels.TRANSLUCENT)) mesh.mesh(coarse).draw(at.last(), to, QuadMesh.white(alpha), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    });
                    MeshData mesh = to.build();
                    if (mesh == null) continue;
                    VertexBuffer card = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    card.bind();
                    card.upload(mesh);
                    VertexBuffer.unbind();
                    uploaded.put(type, card);
                }
            }
            return uploaded;
        }

        void draw(GuiGraphics g, int x, int y, int w, int h, boolean small) {
            float[] b = box.get();
            float s = Math.min(w / (b[2] - b[0]), h / (b[3] - b[1]));
            g.flush();
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x + w / 2f, y + h / 2f, 100);
            // flat in depth: a long body turned to the viewer must not come out through what is drawn over it
            pose.mulPose(new Matrix4f().scaling(s, -s, s * 0.2f));
            pose.translate(-(b[0] + b[2]) / 2, -(b[1] + b[3]) / 2, 0);
            RenderSystem.setShaderLights(KEY, FILL);
            float lamp = lamp(ClientWeaponSpec.of(weapon).airframe(false).far().color(), small);
            RenderSystem.setShaderColor(lamp, lamp, lamp, 1);
            Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
            // as GuiGraphics.flush sets it round what it sends
            RenderSystem.disableDepthTest();
            layers.get().forEach((type, card) -> {
                type.setupRenderState();
                card.bind();
                card.drawWithShader(view, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
                VertexBuffer.unbind();
                type.clearRenderState();
            });
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            Lighting.setupFor3DItems();
            pose.popPose();
        }
    }
}
