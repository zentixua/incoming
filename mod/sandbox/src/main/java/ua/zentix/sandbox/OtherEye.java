package ua.zentix.sandbox;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.reflect.Field;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** The world by a camera that is not the player's, into a target of its own, as mods of screens, cameras and mirrors draw it. */
final class OtherEye extends Camera {
    /** The first picture of a view has no frames before it. */
    private static final int FRAMES = 3;
    /** Land that is not built by then is missing, ns. */
    private static final long LONGEST = 10_000_000_000L;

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
            var sections = new Sections(mc.levelRenderer);
            try {
                // what this eye sees may not be built yet, and each part that is shows the next
                long until = System.nanoTime() + LONGEST; for (int done = 0; done < 3 && System.nanoTime() < until; done = mc.levelRenderer.hasRenderedAllSections() ? done + 1 : 0) { camera.draw(mc, time, target); sections.found(); }
                for (int i = 0; i < FRAMES; i++) camera.draw(mc, time, target);
            } finally { sections.back(); }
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

    /**
     * Which sections of the world an eye sees is found by the game in the background, in one place for all who look. Without one of its own for this eye the player's next pictures were drawn from what had been
     * found for the other: by a far one the ground at their feet was missing. Mods of screens keep one for each of their cameras (Vista).
     */
    private static final class Sections {
        private static final String[] KEPT = {"sectionOcclusionGraph", "visibleSections", "prevCamX", "prevCamY", "prevCamZ", "prevCamRotX", "prevCamRotY"};
        private final LevelRenderer of;
        private final Object[] players = new Object[KEPT.length];
        private final SectionOcclusionGraph its = new SectionOcclusionGraph();

        Sections(LevelRenderer of) {
            this.of = of;
            for (int i = 0; i < KEPT.length; i++) players[i] = value(LevelRenderer.class, of, KEPT[i]);
            its.waitAndReset((ViewArea) value(LevelRenderer.class, of, "viewArea"));
            set(KEPT[0], its); set(KEPT[1], new ObjectArrayList<>()); for (int i = 2; i < KEPT.length; i++) set(KEPT[i], Double.MIN_VALUE);
        }

        /** Waits for what the first picture asked for. */
        void found() {
            try { if (value(SectionOcclusionGraph.class, its, "fullUpdateTask") instanceof Future<?> task) task.get(); }
            catch (InterruptedException | ExecutionException e) { throw new IllegalStateException(e); }
        }

        void back() {
            for (int i = 0; i < KEPT.length; i++) set(KEPT[i], players[i]);
            // a section built meanwhile was told to the other
            ((SectionOcclusionGraph) players[0]).invalidate();
        }

        private void set(String name, Object to) {
            try { field(LevelRenderer.class, name).set(of, to); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }

        private static Object value(Class<?> in, Object of, String name) {
            try { return field(in, name).get(of); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }

        private static Field field(Class<?> in, String name) throws ReflectiveOperationException { Field f = in.getDeclaredField(name); f.setAccessible(true); return f; }
    }

    /** The world's passes go back to the game's main target between them. */
    private static void main(Minecraft mc, RenderTarget to) {
        try {
            Field main = Minecraft.class.getDeclaredField("mainRenderTarget"); main.setAccessible(true); main.set(mc, to);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
