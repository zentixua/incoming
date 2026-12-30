package ua.zentix.blast.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.blast.law.Fireball;
import ua.zentix.matter.Matter;
import ua.zentix.scene.Scene;
import ua.zentix.scene.view.TrueEye;
import ua.zentix.scene.view.NoZeros;

/**
 * Draws fireballs: 48 pictures of a simulated fire, each flowing into the next along its motion, behind the smoke that stands before it. After the
 * volume, for the volume does not know of them.
 */
final class FireDraw {
    /** A sheet of pictures, 4 a row, and under them the motion to the next, 8 a row. */
    private static final int WIDTH = 1024, HEIGHT = 3840, PICTURE = 256, MOTION = 128, FLOWS_FROM = 3072;
    /** Past the units the game keeps track of. */
    private static final int FRONT_UNIT = 19, PICTURE_UNIT = 20;
    /** Half the size of a picture in radii of the ball at some of the pictures: later ones show the soot round it. */
    private static final float[] AT = {0, 5, 24, 31, 47}, HALF = {1.39f, 1.57f, 1.57f, 1.85f, 2.33f};
    /** The glare reaches this many halves of a picture. */
    private static final float GLARE = 2.2f;

    /** One ball as it is now; {@code ground}: height of what it stands on. */
    record Ball(Vec3 at, double ground, double radius, double picture, double fire, double bright) {}

    private @Nullable ShaderInstance shader;
    private @Nullable DynamicTexture sheet;

    void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Base.id("fireball"), DefaultVertexFormat.POSITION_TEX), s -> shader = s);
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
        // read now, with all other pictures, not in the frame of the first explosion
        if (sheet != null) sheet.close();
        sheet = sheet();
    }

    private static DynamicTexture sheet() {
        NativeImage all = new NativeImage(WIDTH, HEIGHT, true);
        for (int i = 0; i < Fireball.PICTURES; i++) {
            put(all, "fireball", i, i % 4 * PICTURE, i / 4 * PICTURE);
            put(all, "fireballv", i, i % 8 * MOTION, FLOWS_FROM + i / 8 * MOTION);
        }
        NoZeros.speck(WIDTH, HEIGHT, all::getPixelRGBA, all::setPixelRGBA);
        DynamicTexture made = new DynamicTexture(all);
        made.setFilter(true, false);
        return made;
    }

    private static void put(NativeImage all, String name, int i, int x, int y) {
        var at = Base.id(String.format(Locale.ROOT, "textures/fireball/%s_%02d.png", name, i));
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(at); NativeImage one = NativeImage.read(in)) {
            one.copyRect(all, 0, 0, x, y, one.getWidth(), one.getHeight(), false, false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void draw(RenderLevelStageEvent e, List<Ball> balls) {
        ShaderInstance s = shader;
        if (balls.isEmpty() || s == null || sheet == null) return;
        // what is moved nearer goes towards the eye, which the sway of a walk moves off the camera
        Vec3 eye = TrueEye.of(e).at();
        balls.sort((a, b) -> Double.compare(b.at.distanceToSqr(eye), a.at.distanceToSqr(eye)));
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.setProjectionMatrix(e.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, sheet.getId());
        var target = Minecraft.getInstance().getMainRenderTarget();
        s.safeGetUniform("Screen").set((float) target.width, (float) target.height);
        front(s);
        for (Ball b : balls) one(e, s, eye, b);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void one(RenderLevelStageEvent e, ShaderInstance s, Vec3 eye, Ball b) {
        Vector3f c = b.at.subtract(eye).toVector3f();
        float far = c.length(), half = (float) b.radius * half((float) b.picture) * GLARE;
        if (far < .1f) return;
        // stands nearer by half its radius and as much smaller: the ground does not cut it in two
        float nearer = Math.max(.3f, 1 - .5f * (float) b.radius / far);
        c.mul(nearer);
        float high = (float) (eye.y + c.y - b.ground);
        Vector3f up = e.getModelViewMatrix().transformDirection(new Vector3f(0, half, 0)).mul(nearer);
        half *= nearer;
        Vec3 off = eye.subtract(e.getCamera().getPosition());
        e.getModelViewMatrix().transformPosition(c.add((float) off.x, (float) off.y, (float) off.z));
        s.safeGetUniform("Picture").set((float) b.picture);
        s.safeGetUniform("Fire").set((float) b.fire);
        s.safeGetUniform("Bright").set((float) b.bright);
        s.safeGetUniform("Glare").set(GLARE);
        // what fills the ball is not before it
        s.safeGetUniform("Far").set(Math.max(.3f, far - (float) b.radius));
        s.safeGetUniform("Up").set(up.x, up.y, up.z, high);
        s.safeGetUniform("Fades").set(.3f * (float) b.radius);
        BufferBuilder q = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        q.addVertex(c.x - half, c.y - half, c.z).setUv(0, 1);
        q.addVertex(c.x + half, c.y - half, c.z).setUv(1, 1);
        q.addVertex(c.x + half, c.y + half, c.z).setUv(1, 0);
        q.addVertex(c.x - half, c.y + half, c.z).setUv(0, 0);
        BufferUploader.drawWithShader(q.buildOrThrow());
    }

    static float half(float picture) {
        int i = 1;
        while (i < AT.length - 1 && AT[i] < picture) i++;
        return Mth.clampedLerp(HALF[i - 1], HALF[i], (picture - AT[i - 1]) / (AT[i] - AT[i - 1]));
    }

    /** The smoke before a point, from the engine. */
    private static void front(ShaderInstance s) {
        Matter.Seen seen = Scene.seen();
        s.safeGetUniform("Smoke").set(seen == null ? 0 : seen.shown());
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + FRONT_UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, seen == null ? 0 : seen.front());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + PICTURE_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, seen == null ? 0 : seen.picture());
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        // set each time: a 3D and a flat texture may not share a unit even unused
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "MatterFront"), FRONT_UNIT);
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "MatterSeen"), PICTURE_UNIT);
        ProgramManager.glUseProgram(program);
    }
}
