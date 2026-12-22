package ua.zentix.incoming.client.matter;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.client.fx.layer.Empty3D;
import ua.zentix.incoming.client.fx.layer.FxViews;
import ua.zentix.incoming.client.fx.layer.OpenAir;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.client.nuclear.NukePall;

import java.util.Arrays;
import java.util.Locale;

/** The matter engine's pass in the effects layer: steps it to the frame, marches it at half resolution, lays it over the frame. */
public final class MatterPass {
    private MatterPass() {}

    private static boolean failed;
    private static int composite, vao, frame;
    private static long second, last;
    private static MatterPicture.Screen screen;
    private static MatterEngine lit;
    private static double litAt;
    /** Last frame's camera: its projection and its eye. */
    private static final Matrix4f was = new Matrix4f();
    private static Vec3 wasEye;
    private static final float[] PLACES = new float[8 * MushroomField.MUSHROOMS];
    /** 3D, buffer and image units the engine binds. */
    private static final int VOLUMES = 11, FLATS = 10, IMAGES = 3, BUFFERS = 7;

    private static MatterCost cost;
    static MatterCost cost() { return cost == null ? cost = new MatterCost() : cost; }

    /** Off until the game restarts, nothing of it kept on the card; the player is told once. */
    private static void fail() {
        failed = true; MatterGame.reset();
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("incoming.matter.off").withStyle(ChatFormatting.YELLOW));
    }

    private static boolean ready;

    /** Client tick: compiles one more of its programs until all are there, so that no blast waits for them. */
    static void prepare() {
        if (ready || failed || !GL.getCapabilities().OpenGL43) return;
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            if (!MatterEngine.prepare()) { composite = composite == 0 ? MatterGl.picture("lay.vsh", "lay.fsh") : composite; ready = true; }
        } catch (RuntimeException x) { Incoming.LOG.error("[matter] off", x); fail(); } finally { GL20.glUseProgram(program); }
    }

    /** The engine cannot run here. */
    static boolean failed() { return failed; }

    /** Texture unit of the matter's front volume in the layer's programs, past the cached ones as {@code OpenAir}'s. */
    private static final int FRONT_UNIT = 19;
    private static boolean drawn;

    /** What a secondary view keeps of its own: its pictures and its last frame ({@code FxViews}). */
    public static final class ViewState {
        private MatterPicture.Screen screen; private int frame; private long last; private boolean drawn; private Vec3 wasEye; private final Matrix4f was = new Matrix4f();

        public void swap() {
            var s = MatterPass.screen; MatterPass.screen = screen; screen = s;
            int f = MatterPass.frame; MatterPass.frame = frame; frame = f;
            long l = MatterPass.last; MatterPass.last = last; last = l;
            boolean d = MatterPass.drawn; MatterPass.drawn = drawn; drawn = d;
            Vec3 e = MatterPass.wasEye; MatterPass.wasEye = wasEye; wasEye = e;
            Matrix4f m = new Matrix4f(MatterPass.was); MatterPass.was.set(was); was.set(m);
        }

        public void close() { if (screen != null) screen.close(); screen = null; }
    }

    /** The matter in front of a depth to the layer's quads ({@code matter_front.glsl}); call before the program draws. */
    public static void bindFront(ShaderInstance s) {
        boolean on = drawn && wants() && screen != null;
        s.safeGetUniform("MatterFrontOn").set(on ? MatterGame.shown : 0f);
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + FRONT_UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, on ? screen.front() : Empty3D.texture());
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "MatterFront"), FRONT_UNIT);
        ProgramManager.glUseProgram(program);
    }

    public static boolean wants() { return !failed && MatterGame.wants(); }

    /**
     * @param scene world distance behind each pixel, of the nearest see-through surface in green ({@code SceneDepth})
     * @param glass light and transmittance of that surface, 0 where the frame has none
     * @param pall  the frame's nuclear clouds, light and transmittance, 0: none
     * @param exposure the eye's adaptation, for fires ({@link FarView#exposure()}); the sun and the sky come adapted
     * @param far   colour of the world's fog: what distance fades to
     */
    public static void draw(ClientLevel level, int scene, int glass, int pall, Matrix4f viewProjection, Vec3 eye, float partial, double exposure, float[] far) {
        drawn = false;
        if (failed || scene < 0) return;
        if (!GL.getCapabilities().OpenGL43) { Incoming.LOG.warn("[matter] needs OpenGL 4.3"); fail(); return; }
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), unpack = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int[] volumes = new int[VOLUMES], flats = new int[FLATS];
        for (int i = 0; i < VOLUMES; i++) { GL13.glActiveTexture(GL13.GL_TEXTURE0 + i); volumes[i] = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D); if (i < FLATS) flats[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D); }
        int[] skip = {GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS), GL11.glGetInteger(GL12.GL_UNPACK_IMAGE_HEIGHT), GL11.glGetInteger(GL12.GL_UNPACK_SKIP_IMAGES)};
        int[] names = {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES};
        for (int n : names) GL11.glPixelStorei(n, 0);
        int buffer = GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING); GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        try {
            if (cost().off()) { fail(); return; }
            cost().begin();
            // the player's view steps the matter, the others look at it
            if (!FxViews.secondary()) MatterGame.advance(level, eye, partial);
            MatterEngine e = MatterGame.engine;
            if (e == null || e.bricksInUse() == 0) return;
            var target = Minecraft.getInstance().getMainRenderTarget(); int width = FxViews.width(target.width), height = FxViews.height(target.height);
            if (screen == null || screen.width != width || screen.height != height) { if (screen != null) screen.close(); screen = new MatterPicture.Screen(width, height); }
            float[] sun = new float[6], sky = new float[3]; NukePall.sun(level, eye, partial, sun);
            Vector3f s = FarView.sky(Minecraft.getInstance().gameRenderer.lightTexture(), level, partial, new Vector3f());
            for (int c = 0; c < 3; c++) { float lin = (float) Math.pow(Math.max(s.get(c), 0), 2.2); sky[c] = Math.max(lin - sun[3 + c] * Math.max(sun[1], 0), .1f * lin); }
            Vector3f way = new Vector3f(sun[0], sun[1], 0).normalize(); Matrix4f rays = new Matrix4f(viewProjection).invert();
            // the solution, its bricks and the fireballs change by steps; the sun no faster
            if (e != lit || e.time() != litAt) { e.picture.shine(way.x, way.y, way.z, MatterGame.lights(exposure)); lit = e; litAt = e.time(); }
            Sight.Air air = Sight.Air.at(eye.y - ClientAir.now().sea(), Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial)));
            float[] haze = new float[3]; for (int c = 0; c < 3; c++) haze[c] = (float) Math.pow(Math.max(far[c], 0), 2.2);
            int[] low = new int[3]; int around = OpenAir.around(level, eye, low); float day = 0; for (int c = 0; c < 3; c++) day += (sky[c] + sun[3 + c] * Math.max(sun[1], 0)) / 3;
            MatterPicture.Open open = around == 0 ? null : new MatterPicture.Open(around, (float) (low[0] - MatterGame.originX), low[1], (float) (low[2] - MatterGame.originZ),
                    Math.floorMod(low[0], OpenAir.SIZE_XZ), Math.floorMod(low[1], OpenAir.SIZE_Y), Math.floorMod(low[2], OpenAir.SIZE_XZ), day);
            Vector3f a = ray(rays, 0, 0), b = ray(rays, 0, 4f / screen.height);
            // a jump of the eye leaves nothing of the past to use
            if (wasEye != null && wasEye.distanceToSqr(eye) > 64) wasEye = null;
            float[] before = wasEye == null ? null : was.translate((float) (eye.x - wasEye.x), (float) (eye.y - wasEye.y), (float) (eye.z - wasEye.z)).get(new float[16]);
            if (pall != 0) MushroomField.places(eye, partial, PLACES);
            long time = System.nanoTime(); float seconds = Math.clamp((time - last) / 1e9f, 0, 1); last = time;
            e.picture.draw(new MatterPicture.View((float) (eye.x - MatterGame.originX), (float) eye.y, (float) (eye.z - MatterGame.originZ), rays.get(new float[16]), before, a.angle(b),
                    new float[]{sun[3] * 1.6f, sun[4] * 1.6f, sun[5] * 1.6f}, sky, new float[]{.62f, .5f, .37f}, new float[]{(float) air.haze(), (float) air.clean(), (float) air.weather(), (float) (1 / Sight.HAZE_HEIGHT)}, haze, seconds, frame++ & 1023), new MatterPicture.Behind(scene, glass, glass == 0 ? 0 : scene, 0, open, pall, PLACES), screen);
            was.set(viewProjection); wasEye = eye;
            GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
            lay();
            drawn = true;
            tell(e);
        } catch (RuntimeException x) {
            Incoming.LOG.error("[matter] off", x); fail();
        } finally {
            cost().end();
            for (int i = 0; i < VOLUMES; i++) { GL13.glActiveTexture(GL13.GL_TEXTURE0 + i); GL11.glBindTexture(GL12.GL_TEXTURE_3D, volumes[i]); if (i < FLATS) GL11.glBindTexture(GL11.GL_TEXTURE_2D, flats[i]); }
            for (int i = 0; i < IMAGES; i++) GL42.glBindImageTexture(i, 0, 0, false, 0, GL15.GL_READ_ONLY, GL30.GL_RGBA16F);
            GL13.glActiveTexture(unit);
            GL20.glUseProgram(program); GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, unpack); for (int i = 0; i < names.length; i++) GL11.glPixelStorei(names[i], skip[i]);
            GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
            for (int i = 0; i < BUFFERS; i++) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, i, 0);
        }
    }

    private static Vector3f ray(Matrix4f m, float x, float y) { return m.transformProject(new Vector3f(x, y, 1)).normalize(); }

    private static void lay() {
        if (composite == 0) composite = MatterGl.picture("lay.vsh", "lay.fsh");
        if (vao == 0) vao = GL30.glGenVertexArrays();
        int[] view = new int[4]; GL11.glGetIntegerv(GL11.GL_VIEWPORT, view);
        GL20.glUseProgram(composite); GL20.glUniform1f(GL20.glGetUniformLocation(composite, "SHOWN"), MatterGame.shown); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 2); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.others); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 1); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.shadow); GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.picture);
        GlStateManager._glBindVertexArray(vao); GlStateManager._disableDepthTest(); GlStateManager._depthMask(false); GlStateManager._disableCull(); GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE); GlStateManager._colorMask(true, true, true, false); GlStateManager._viewport(0, 0, screen.width, screen.height);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._viewport(view[0], view[1], view[2], view[3]); GlStateManager._colorMask(true, true, true, true); GlStateManager._disableBlend(); GlStateManager._enableDepthTest();
        GlStateManager._glBindVertexArray(0); BufferUploader.invalidate();
    }

    private static final boolean TELL = MatterGame.ON || Boolean.getBoolean("incoming.matter.exact") || Boolean.getBoolean("incoming.nukeDiag");

    private static void tell(MatterEngine e) {
        if (!TELL) return;
        long now = System.nanoTime();
        if (now - second < 1_000_000_000L) return;
        second = now;
        Incoming.LOG.info(String.format(Locale.ROOT, "[matter] t=%.2f bricks=%d %s matter=%.0f/%.0f/%.0f top=%.0f divergence=%.2f speed=%.0f broken=%d wind=%.1f/%.1f gpu=%.1f ms cells=%.2f", e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.top, e.worstDivergence, e.topSpeed, e.broken, e.law.windX, e.law.windZ, cost().last, cost().coarser));
    }
}
