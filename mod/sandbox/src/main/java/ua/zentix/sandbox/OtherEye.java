package ua.zentix.sandbox;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Field;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** The world by a camera that is not the player's, into a target of its own, as mods of screens, cameras and mirrors draw it. */
final class OtherEye extends Camera {
    /** The first picture of a view has no frames before it. */
    private static final int FRAMES = 3;

    private OtherEye() {}

    static NativeImage look(Minecraft mc, DeltaTracker time, Vec3 eye, Vec3 at) {
        RenderTarget own = mc.getMainRenderTarget(), target = new TextureTarget(own.width, own.height, true, Minecraft.ON_OSX);
        Matrix4f projection = RenderSystem.getProjectionMatrix(); var sorting = RenderSystem.getVertexSorting();
        try {
            main(mc, target);
            var camera = new OtherEye(); Vec3 way = at.subtract(eye);
            camera.setup(mc.level, mc.player, false, false, 1);
            camera.setPosition(eye);
            camera.setRotation((float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z))), 0);
            for (int i = 0; i < FRAMES; i++) camera.draw(mc, time, target);
            return Screenshot.takeScreenshot(target);
        } finally {
            main(mc, own);
            RenderSystem.setProjectionMatrix(projection, sorting);
            own.bindWrite(true);
            target.destroyBuffers();
        }
    }

    private void draw(Minecraft mc, DeltaTracker time, RenderTarget target) {
        target.clear(Minecraft.ON_OSX); target.bindWrite(true);
        Matrix4f turn = new Matrix4f().rotation(rotation().conjugate(new Quaternionf())), projection = mc.gameRenderer.getProjectionMatrix(mc.options.fov().get());
        mc.gameRenderer.resetProjectionMatrix(projection);
        mc.levelRenderer.prepareCullFrustum(getPosition(), turn, projection);
        mc.levelRenderer.renderLevel(time, false, this, mc.gameRenderer, mc.gameRenderer.lightTexture(), turn, projection);
        ClientHooks.dispatchRenderStage(RenderLevelStageEvent.Stage.AFTER_LEVEL, mc.levelRenderer, null, turn, projection, mc.levelRenderer.getTicks(), this, mc.levelRenderer.getFrustum());
    }

    /** The world's passes go back to the game's main target between them. */
    private static void main(Minecraft mc, RenderTarget to) {
        try {
            Field main = Minecraft.class.getDeclaredField("mainRenderTarget"); main.setAccessible(true); main.set(mc, to);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
