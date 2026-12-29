package ua.zentix.incoming.client.matter;

import ua.zentix.matter.Matter;
import ua.zentix.matter.MatterView;
import ua.zentix.matter.Surroundings;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.fx.layer.Empty3D;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.OwnLight;
import ua.zentix.incoming.client.nuclear.NukeBall;
import ua.zentix.scene.view.SceneDepth;

/** The matter engine's place in our effects layer: what the layer knows of the frame goes to it, and what lies in front goes back to the layer. */
public final class MatterPass {
    private MatterPass() {}

    /** Texture unit of the matter's front volume in the layer's programs, past the cached ones as {@code OpenAir}'s. */
    private static final int FRONT_UNIT = 19, SEEN_UNIT = 20, OTHERS_UNIT = 21;
    private static final float[] PLACES = new float[8 * NukeBall.BALLS];
    /** Colour of the world's fog in the frame, as shown: what distance fades to. */
    static float[] far = new float[4];
    /** The eye's adaptation the frame's fires are shown at. */
    static double exposure = 1;
    /** The view being drawn. */
    private static MatterView view = MatterGame.MATTER.view();

    /** What a secondary view keeps of its own ({@code FxViews}). */
    public static final class ViewState {
        private MatterView its = new MatterView();

        public void swap() { MatterView v = view; view = its; its = v; }

        public void close() { its.close(); }
    }

    /** The engine cannot run here. */
    public static boolean failed() { return MatterGame.MATTER.failed(); }

    /** Why there is no smoke or dust here, as the player is told; null: there is. Known before the first strike where the driver is the reason. */
    public static @Nullable Component missing() {
        Surroundings.Failure why = OurSurroundings.off != null ? OurSurroundings.off : GL.getCapabilities().OpenGL43 ? null : Surroundings.Failure.NO_GL;
        return why == null ? null : OurSurroundings.said(why);
    }

    /** {@link Matter#describe} (the bench reads it once a second). */
    public static String describe() { return MatterGame.MATTER.describe(); }

    /** {@link Matter#drawn}. */
    public static void drawn() { MatterGame.MATTER.drawn(); }

    public static boolean wants() { return MatterGame.MATTER.wants(); }

    /**
     * @param scene world distance behind each pixel, of the nearest see-through surface in green ({@code SceneDepth})
     * @param glass light and transmittance of that surface, 0 where the frame has none
     * @param pall  the frame's fireballs, light and transmittance, 0: none
     * @param exposure the eye's adaptation, for fires ({@link FarView#exposure()}); the sun and the sky come adapted
     * @param far   colour of the world's fog: what distance fades to
     * @param fog   that fog's reach where it is thick ({@code FxFrame.Fog#thick})
     */
    public static void draw(ClientLevel level, int scene, int glass, int pall, Matrix4f viewProjection, Vec3 eye, float partial, double exposure, float[] far, float[] fog) {
        var target = Minecraft.getInstance().getMainRenderTarget(); MatterPass.far = far; MatterPass.exposure = exposure;
        if (pall != 0) NukeBall.places(eye, partial, PLACES);
        MatterGame.MATTER.draw(view, new Matter.Frame(level, eye, partial, viewProjection, FxViews.width(target.width), FxViews.height(target.height), !FxViews.secondary(), exposure, scene, glass, pall, PLACES, OwnLight.take(), fog));
    }

    /** The matter in front of a depth to the layer's quads ({@code matter_front.glsl}); call before the program draws. */
    public static void bindFront(ShaderInstance s) { bindFront(s, Empty3D.texture(), 0); }

    /** With {@code front} and {@code picture} bound where the frame has no matter; returns the share of the matter that is shown ({@code MatterFrontOn}). */
    public static float bindFront(ShaderInstance s, int front, int picture) {
        Matter.Seen seen = MatterGame.MATTER.seen(view);
        float shown = seen != null ? seen.shown() : 0f;
        s.safeGetUniform("MatterFrontOn").set(shown);
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + FRONT_UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, seen != null ? seen.front() : front);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + SEEN_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, seen != null ? seen.picture() : picture);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + OTHERS_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, seen != null ? seen.others() : picture);
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "MatterFront"), FRONT_UNIT);
        int at = Uniform.glGetUniformLocation(s.getId(), "MatterSeen"); if (at >= 0) Uniform.uploadInteger(at, SEEN_UNIT);
        at = Uniform.glGetUniformLocation(s.getId(), "MatterOthers"); if (at >= 0) Uniform.uploadInteger(at, OTHERS_UNIT);
        ProgramManager.glUseProgram(program);
        return shown;
    }
}
