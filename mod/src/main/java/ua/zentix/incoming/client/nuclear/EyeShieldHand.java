package ua.zentix.incoming.client.nuclear;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.scene.view.ShaderPack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The player's own arm before their eyes at a nuclear flash ({@link EyeShield}): the skin's arm by the game's own way of drawing it, so other
 * mods' arms take part. Elbow and fingertips are where motion capture has them before
 * the eyes, turned after the ball's place on the screen; what the hand holds goes with it. The light is behind it: the side we see goes dark and its edges burn (presentation: the vanilla hand does not get the ball's light).
 */
public final class EyeShieldHand {
    /** The view these hands were drawn in: a hand's shift must not reach the next one, and the arm is drawn once, with the first hand no other mod draws. */
    private static PoseStack view;
    private static boolean drawn;
    private static float shifted;

    private EyeShieldHand() {}

    /** The hand's own view, whatever the player's: 70 degrees high (GameRenderer.renderItemInHand). */
    private static final double HIGH = Math.tan(Math.toRadians(35));
    /** How far the arm reaches after the ball, as slopes of the view, and how quickly, s. */
    private static final float ASIDE = 0.60f, UP = 0.36f, FOLLOWS = 0.09f;
    /** Where the arm lies now, as slopes from the middle of the view, right and up; the time of it, s. */
    private static float atX, atY;
    private static double atTime = Double.NaN;

    /** The arm goes after the ball, as far as it reaches and not at once. */
    private static void follow() {
        Moment lead = NukeMoment.lead();
        if (lead == null || Double.isNaN(lead.x())) return;
        var window = Minecraft.getInstance().getWindow();
        float x = reach((float) ((lead.x() - 0.5) * 2 * HIGH * window.getWidth() / Math.max(1, window.getHeight())), ASIDE), y = reach((float) ((0.5 - lead.y()) * 2 * HIGH), UP);
        double now = EyeShields.now(), since = now - atTime;
        float k = since >= 0 && since < 0.5 ? 1 - (float) Math.exp(-since / FOLLOWS) : 1;
        atX += (x - atX) * k;
        atY += (y - atY) * k;
        atTime = now;
    }

    private static float reach(float v, float most) {
        return (float) (v / Math.pow(1 + Math.pow(Math.abs(v) / most, 4), 0.25));
    }

    /** Lowest priority, cancelled ones too: a shift made for one hand is always taken back. */
    public static void draw(RenderHandEvent e) {
        if (EyeShields.none() && view == null) return;
        PoseStack pose = e.getPoseStack();
        if (view != pose) {
            shifted = 0;
            drawn = false;
        }
        if (shifted != 0) pose.translate(0, shifted, 0);
        shifted = 0;
        view = e.getHand() == InteractionHand.MAIN_HAND ? pose : null;
        LocalPlayer p = Minecraft.getInstance().player;
        if (e.isCanceled() || p == null || p.isInvisible() || p.isScoping() || IncomingConfig.CLIENT.flashHand.get() == Length.OFF) return;
        EyeShields.Raised r = EyeShields.of(p);
        if (r == null) return;
        if (!drawn && r.much() > 1e-3f) arm(p, r, pose, e);
        drawn = true;
        HumanoidArm side = e.getHand() == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        if (side == r.side() || e.getItemStack().isEmpty()) {
            // the game's own picture of this hand goes down as at a change of item, here behind shut lids, and comes back when the arm has left the picture; so does the other
            // hand when it has nothing to do
            shifted = 0.75f * r.away();
            pose.translate(0, -shifted, 0);
        }
    }

    /** Thickness of the arm, and its length over that: the elbow's end stays off the screen. */
    static final float SIZE = 1.15f, LONGER = 1.6f;

    private static void arm(LocalPlayer p, EyeShields.Raised r, PoseStack pose, RenderHandEvent e) {
        boolean left = r.side() == HumanoidArm.LEFT;
        float m = left ? -1 : 1, much = r.much();
        float[] c = r.pose();
        follow();
        // the capture lies over the middle of the view: turned to where the ball is
        Quaternionf after = new Quaternionf().rotateY(-(float) Math.atan(atX) * r.up()).rotateX((float) Math.atan(atY) * r.up());
        Vector3f[] ends = EyeShield.forearm(c, much, left, after);
        Vector3f elbow = ends[0], tip = ends[1];
        // y of the arm's box: from the elbow to the hand. The fist is turned so that a blade in it stands up in the picture, not along the look (presentation); its roll about
        // that is the actor's
        Vector3f y = new Vector3f(tip).sub(elbow).normalize(), z = new Vector3f(-y.y, y.x, 0).mul(m).add(0, 0, 0.35f).fma(0.3f * much, r.roll());
        z.fma(-z.dot(y), y).normalize();
        Quaternionf turn = new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(y).cross(z), y, z));

        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        float middle = (left ? 1 : -1) * (slim ? 0.5f : 1) / 16;
        pose.pushPose();
        pose.translate(tip.x, tip.y, tip.z);
        pose.mulPose(turn);
        pose.pushPose();
        pose.scale(SIZE, SIZE * LONGER, SIZE);
        pose.translate(-middle, -10 / 16f, 0);
        // the game's arm hangs from the shoulder, a little outward (PlayerRenderer.renderHand): back to its own axis
        pose.mulPose(new Quaternionf().rotationZ((left ? 1 : -1) * 0.1f));
        pose.translate((left ? -1 : 1) * 5 / 16f, -2 / 16f, 0);

        // while it hides the ball its near side is in the arm's own shadow and the light burns round it, also when the eye has got used to the light (presentation)
        float glare = Math.max(glare(), 0.9f * r.up());
        int light = dimmed(e.getPackedLight(), 1 - 0.84f * glare);
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p);
        PlayerModel<?> model = renderer.getModel();
        ModelPart part = left ? model.leftArm : model.rightArm;
        // the game sets it to 0 when it draws the arm; a mod that draws its own arm instead leaves it, and our edges would not fit that one
        part.xRot = 1;
        MultiBufferSource to = e.getMultiBufferSource();
        // a shader pack lights the hand by its own sun, and our glare comes after it: there the skin itself is darkened
        if (ShaderPack.on()) {
            MultiBufferSource plain = to;
            float k = 1 - 0.8f * glare;
            to = type -> new Shaded(plain.getBuffer(type), k);
        }
        if (left) renderer.renderLeftHand(pose, to, light, p);
        else renderer.renderRightHand(pose, to, light, p);
        if (glare > 0.02f && part.xRot == 0 && !ShaderPack.on()) {
            Edges edges = new Edges(e.getMultiBufferSource().getBuffer(Edges.TYPE.apply(p.getSkin().texture())), glare, ball());
            edges.of(part, pose);
            edges.of(left ? model.leftSleeve : model.rightSleeve, pose);
        }
        pose.popPose();
        ItemStack held = left == (p.getMainArm() == HumanoidArm.LEFT) ? p.getMainHandItem() : p.getOffhandItem();
        // once: where another mod draws the main hand itself, ours comes with the other hand's event, and the item is that mod's
        if (!held.isEmpty() && (e.getHand() == InteractionHand.MAIN_HAND) == (held == p.getMainHandItem())) {
            // in the fist as on the body others see (ItemInHandLayer)
            pose.scale(SIZE, SIZE, SIZE);
            pose.translate(0, -10 / 16f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(0, 0.125f, -0.625f);
            Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(p, held,
                    left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose, to, light);
        }
        pose.popPose();
    }

    /** Share of the light at the eye that is the ball's, 0..1. */
    static float glare() {
        double ball = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) ball += NukeLight.camera(a).light();
        double x = ball * NukeLight.bodyExposure();
        return (float) (x / (1 + x));
    }

    /** Way from the eye to the brightest ball, in the world's axes: a hand's pose turns the view back into them (GameRenderer.renderItemInHand). */
    private static Vector3f ball() {
        double most = -1;
        Vector3f way = new Vector3f(0, 0, 1);
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            double light = NukeLight.camera(a).light();
            if (light <= most) continue;
            most = light;
            way = a.d.burst().subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()).toVector3f();
        }
        return way;
    }

    private static int dimmed(int light, float k) {
        return Math.round((light & 0xFFFF) * k) | Math.round((light >>> 16) * k) << 16;
    }

    /**
     * The burning edges: along every edge of the arm where a face we see meets one we do not, the light behind comes round it. Takes the arm's
     * and the sleeve's own quads as the model gives them, any skin's; where the sleeve is cut out of the skin there is no light on it either.
     */
    private static final class Edges implements VertexConsumer {
        /** Light added by the vertex's colour alone, where the skin is there: the game's outline shader over the arm. */
        static final Function<ResourceLocation, RenderType> TYPE = Util.memoize(Added::type);
        /** Share of a face's width the light reaches in. */
        private static final float IN = 0.26f;
        private static final int PARTS = 12;
        /** The light comes round an edge until the face beyond it is turned to the eye by so much (cosine): it fades and never switches while the arm rolls. */
        private static final double ROUND = 0.25;

        private record Corner(Vector3f at, float u, float v) {
            Corner to(Corner o, float k) {
                return new Corner(new Vector3f(at).lerp(o.at, k), u + (o.u - u) * k, v + (o.v - v) * k);
            }
        }

        private final VertexConsumer out;
        private final float glare;
        private final Vector3f ball;
        private final List<Corner> corners = new ArrayList<>(24);
        /** How each face is turned to the eye, cosine; 0 its rim, below that it is not seen. */
        private final List<Float> facing = new ArrayList<>(6);

        Edges(VertexConsumer out, float glare, Vector3f ball) {
            this.out = out;
            this.glare = glare;
            this.ball = ball;
        }

        void of(ModelPart part, PoseStack pose) {
            corners.clear();
            facing.clear();
            part.render(pose, this, 0, 0);
            for (int q = 0; q < facing.size(); q++) {
                if (facing.get(q) <= 0) continue;
                for (int i = 0; i < 4; i++) {
                    Corner a = corners.get(4 * q + i), b = corners.get(4 * q + (i + 1 & 3));
                    float round = beyond(q, a.at, b.at);
                    if (round > 0) strip(a, b, corners.get(4 * q + (i + 2 & 3)), corners.get(4 * q + (i + 3 & 3)), round);
                }
            }
        }

        /** How much of the light comes round this edge from the face beyond it: 1 it is turned away. */
        private float beyond(int q, Vector3f a, Vector3f b) {
            for (int o = 0; o < facing.size(); o++) {
                if (o == q) continue;
                boolean hasA = false, hasB = false;
                for (int i = 0; i < 4; i++) {
                    Vector3f v = corners.get(4 * o + i).at;
                    hasA |= v.distanceSquared(a) < 1e-8f;
                    hasB |= v.distanceSquared(b) < 1e-8f;
                }
                if (hasA && hasB) return 1 - (float) EyeShield.smooth(facing.get(o) / ROUND);
            }
            return 0;
        }

        private void strip(Corner a, Corner b, Corner overB, Corner overA, float round) {
            // as wide on the long faces as on the hand's end: a thin burning line, and its glow on the skin
            float in = IN * Math.min(1, a.at.distance(b.at) / a.at.distance(overA.at));
            band(a, b, a.to(overA, 0.3f * in), b.to(overB, 0.3f * in), 0.9f * round);
            band(a, b, a.to(overA, in), b.to(overB, in), 0.6f * round);
        }

        private void band(Corner a, Corner b, Corner inA, Corner inB, float bright) {
            for (int i = 0; i < PARTS; i++) {
                float k = i / (float) PARTS, l = (i + 1) / (float) PARTS;
                put(a.to(b, k), bright);
                put(a.to(b, l), bright);
                put(inA.to(inB, l), 0);
                put(inA.to(inB, k), 0);
            }
        }

        private void put(Corner c, float bright) {
            // strongest and whitest beside the ball; a thin glow of the lit air along the rest
            float near = c.at.angle(ball), k = (float) Math.exp(-near * near / 0.2f), g = 1.15f * bright * glare * (0.30f + 0.70f * k);
            // a hair nearer to the eye than the arm itself
            out.addVertex(c.at.x * 0.998f, c.at.y * 0.998f, c.at.z * 0.998f).setUv(c.u, c.v).setColor(g, g * (0.52f + 0.30f * k), g * (0.16f + 0.30f * k), 1);
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (corners.size() % 4 == 0) facing.add(-(x * nx + y * ny + z * nz) / (float) Math.sqrt((x * x + y * y + z * z) * (nx * nx + ny * ny + nz * nz)));
            corners.add(new Corner(new Vector3f(x, y, z), u, v));
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** The same vertices, their colour times {@code k}. */
    private record Shaded(VertexConsumer to, float k) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { to.setColor((int) (r * k), (int) (g * k), (int) (b * k), a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { to.setNormal(x, y, z); return this; }
    }

    /** Only the door to the render states, which are a render type's own. */
    private abstract static class Added extends RenderType {
        private Added() {
            super("", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType type(ResourceLocation skin) {
            return create("incoming_eye_shield_edge", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
                    CompositeState.builder().setShaderState(RENDERTYPE_OUTLINE_SHADER).setTextureState(new TextureStateShard(skin, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
    }
}
