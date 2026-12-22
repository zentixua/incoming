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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.Daylight;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.client.fx.layer.Empty3D;
import ua.zentix.incoming.client.fx.layer.FxViews;
import ua.zentix.incoming.client.fx.layer.OpenAir;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.client.nuclear.NukePall;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The matter engine's pass in the effects layer: steps it to the frame, marches it at half resolution, lays it over the frame. */
public final class MatterPass {
    private MatterPass() {}

    private static boolean failed;
    private static int composite, shownAt = -2, vao, frame;
    private static long second, last;
    /** Time of the matter shown in the view's last frame, s: the past is found by how far it moved since, not by how long the frame took. */
    private static double lastShown;
    private static MatterPicture.Screen screen;
    private static MatterEngine lit;
    private static double litAt;
    /** Last frame's camera: its projection and its eye. */
    private static final Matrix4f was = new Matrix4f();
    private static Vec3 wasEye;
    private static final float[] PLACES = new float[8 * MushroomField.MUSHROOMS];

    private static MatterCost cost;
    static MatterCost cost() { return cost == null ? cost = new MatterCost() : cost; }

    private static boolean ready;

    /** Client tick: compiles one more of its programs until all are there, so that no blast waits for them. */
    static void prepare() {
        if (ready || failed || !GL.getCapabilities().OpenGL43) return;
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            if (!MatterEngine.prepare()) { composite = composite == 0 ? MatterGl.picture("lay.vsh", "lay.fsh") : composite; ready = true; }
        } catch (RuntimeException x) { off(String.valueOf(x.getMessage()), "failed", x); } finally { GL20.glUseProgram(program); }
    }

    /** The engine cannot run here. */
    public static boolean failed() { return failed; }

    /** Texture unit of the matter's front volume in the layer's programs, past the cached ones as {@code OpenAir}'s. */
    private static final int FRONT_UNIT = 19, SEEN_UNIT = 20;
    private static boolean drawn;

    /** What a secondary view keeps of its own: its pictures and its last frame ({@code FxViews}). */
    public static final class ViewState {
        private MatterPicture.Screen screen; private int frame; private long last; private double lastShown; private boolean drawn; private Vec3 wasEye; private final Matrix4f was = new Matrix4f();

        public void swap() {
            var s = MatterPass.screen; MatterPass.screen = screen; screen = s;
            int f = MatterPass.frame; MatterPass.frame = frame; frame = f;
            long l = MatterPass.last; MatterPass.last = last; last = l;
            double t = MatterPass.lastShown; MatterPass.lastShown = lastShown; lastShown = t;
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
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + SEEN_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, on ? screen.picture : 0);
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "MatterFront"), FRONT_UNIT);
        int seen = Uniform.glGetUniformLocation(s.getId(), "MatterSeen"); if (seen >= 0) Uniform.uploadInteger(seen, SEEN_UNIT);
        ProgramManager.glUseProgram(program);
    }

    public static boolean wants() { return !failed && MatterGame.wants(); }

    /**
     * @param scene world distance behind each pixel, of the nearest see-through surface in green ({@code SceneDepth})
     * @param glass light and transmittance of that surface, 0 where the frame has none
     * @param pall  the frame's nuclear clouds, light and transmittance, 0: none
     * @param exposure the eye's adaptation, for fires ({@link FarView#exposure()}); the sun and the sky come adapted
     * @param far   colour of the world's fog: what distance fades to
     * @param fog   that fog's reach where it is thick ({@code FxFrame.Fog#thick})
     */
    public static void draw(ClientLevel level, int scene, int glass, int pall, Matrix4f viewProjection, Vec3 eye, float partial, double exposure, float[] far, float[] fog) {
        drawn = false;
        if (failed || scene < 0) return;
        if (!GL.getCapabilities().OpenGL43) { off("needs OpenGL 4.3, this driver has " + GL11.glGetString(GL11.GL_VERSION), "no_gl", null); return; }
        MatterCalls.begin(); GlKeep keep = new GlKeep(); keep.clear(); MatterCalls.mark("keep");
        try {
            if (cost().off()) { off(cost().why(), "gpu_off", null); return; }
            cost().begin(!FxViews.secondary()); MatterCalls.mark("cost");
            // the player's view steps the matter, the others look at it
            if (!FxViews.secondary()) MatterGame.advance(level, eye, partial);
            MatterEngine e = MatterGame.engine;
            if (e != null && e.bricksInUse() == 0) lost(e);
            if (e == null || e.bricksInUse() == 0) return;
            var target = Minecraft.getInstance().getMainRenderTarget(); int width = FxViews.width(target.width), height = FxViews.height(target.height);
            if (screen == null || screen.width != width || screen.height != height) { if (screen != null) screen.close(); MatterGl.forgetErrors(); screen = new MatterPicture.Screen(width, height); MatterGl.check("a view of " + width + " x " + height); }
            float[] sun = new float[3], light = new float[3], sky = new float[3]; NukePall.sun(level, eye, partial, sun);
            Vector3f s = FarView.sky(Minecraft.getInstance().gameRenderer.lightTexture(), level, partial, new Vector3f());
            float[] whole = new float[3]; for (int c = 0; c < 3; c++) whole[c] = (float) Math.pow(Math.max(s.get(c), 0), 2.2);
            Daylight.part(sun[1], sun[2], whole, light, sky);
            // no sun in the Nether or under the ground's horizon (a detonation's top may still see it): no shadow
            e.picture.sunShare = light[0] + light[1] + light[2] > 0 ? MatterPicture.SUN_SHARE : 0;
            Vector3f way = new Vector3f(sun[0], sun[1], 0).normalize(); Matrix4f rays = new Matrix4f(viewProjection).invert();
            // the solution, its bricks and the fireballs change by steps; the sun no faster
            if (e != lit || e.time() != litAt) { e.picture.shine(way.x, way.y, way.z, MatterGame.lights(exposure)); lit = e; litAt = e.time(); }
            Sight.Air air = Sight.Air.at(eye.y - ClientAir.now().sea(), Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial)));
            float[] haze = new float[3]; for (int c = 0; c < 3; c++) haze[c] = (float) Math.pow(Math.max(far[c], 0), 2.2);
            int[] low = new int[3]; MatterCalls.mark(null); int around = OpenAir.around(level, eye, low); MatterCalls.mark("open air"); float day = 0; for (int c = 0; c < 3; c++) day += (sky[c] + light[c] * Math.max(sun[1], 0)) / 3;
            MatterPicture.Open open = around == 0 ? null : new MatterPicture.Open(around, (float) (low[0] - MatterGame.originX), low[1], (float) (low[2] - MatterGame.originZ),
                    Math.floorMod(low[0], OpenAir.SIZE_XZ), Math.floorMod(low[1], OpenAir.SIZE_Y), Math.floorMod(low[2], OpenAir.SIZE_XZ), day);
            Vector3f a = ray(rays, 0, 0), b = ray(rays, 0, 4f / screen.height);
            long time = System.nanoTime(); double shown = MatterGame.shownAt(); float moved = (float) Math.clamp(shown - lastShown, 0, 1);
            // a jump of the eye leaves nothing of the past to use
            if (wasEye != null && jumped(wasEye.distanceTo(eye), Math.min((time - last) / 1e9, 1))) wasEye = null;
            last = time; lastShown = shown;
            float[] before = wasEye == null ? null : was.translate((float) (eye.x - wasEye.x), (float) (eye.y - wasEye.y), (float) (eye.z - wasEye.z)).get(new float[16]);
            if (pall != 0) MushroomField.places(eye, partial, PLACES);
            MatterPicture.View view = new MatterPicture.View((float) (eye.x - MatterGame.originX), (float) eye.y, (float) (eye.z - MatterGame.originZ), rays.get(new float[16]), before, a.angle(b),
                    new float[]{light[0] * 1.6f, light[1] * 1.6f, light[2] * 1.6f}, sky, new float[]{.62f, .5f, .37f}, new float[]{(float) air.haze(), (float) air.clean(), (float) air.weather(), (float) (1 / Sight.HAZE_HEIGHT)}, haze, fog, moved, frame++ & 1023);
            e.picture.draw(view, new MatterPicture.Behind(scene, glass, glass == 0 ? 0 : scene, 0, open, pall, PLACES), screen);
            was.set(viewProjection); wasEye = eye;
            GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
            MatterCalls.mark(null); lay(); MatterCalls.mark("lay");
            drawn = true;
            tell(e, view, scene);
        } catch (RuntimeException | OutOfMemoryError x) {
            off(String.valueOf(x.getMessage()), "failed", x);
        } finally {
            if (cost != null) cost.end(MatterGame.past());
            keep.restore(); MatterCalls.mark("restore"); MatterCalls.end(l -> Incoming.LOG.info("[matter] {}", l));
            if (MatterGame.exact()) { List<String> left = keep.differs(new GlKeep()); if (!left.isEmpty()) Incoming.LOG.error("[matter] left changed: {}", left); }
        }
    }

    /** The matter is off until the game restarts: one line in the log and one for the player, and nothing of it stays on the card. */
    private static void off(String why, String line, @Nullable Throwable x) {
        failed = true; MatterGame.reset(); MatterGl.freeAll();
        if (x == null) Incoming.LOG.warn("[matter] off for this session: {}", why); else Incoming.LOG.error("[matter] off for this session: {}", why, x);
        Component what = Component.translatable("incoming.matter.what");
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("incoming.matter." + line, what).withStyle(ChatFormatting.YELLOW));
    }

    /** Whether the player's view still holds its pictures. */
    static boolean holds() { return screen != null; }

    /** Frees what the player's view keeps; the next frame with matter makes it anew. */
    static void release() {
        if (screen != null) screen.close();
        screen = null; lit = null; wasEye = null; drawn = false;
        if (sight != null) sight.close(); sight = null;
    }

    /** Whether the eye was put elsewhere since the last frame, {@code seconds} ago: faster than anything flies that carries a camera. */
    static boolean jumped(double metres, double seconds) { return metres > Math.max(8, 1000 * seconds); }

    private static Vector3f ray(Matrix4f m, float x, float y) { return m.transformProject(new Vector3f(x, y, 1)).normalize(); }

    private static void lay() {
        if (composite == 0) composite = MatterGl.picture("lay.vsh", "lay.fsh");
        if (shownAt == -2) shownAt = GL20.glGetUniformLocation(composite, "SHOWN");
        if (vao == 0) vao = GL30.glGenVertexArrays();
        GL20.glUseProgram(composite); GL20.glUniform1f(shownAt, MatterGame.shown); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 2); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.others); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 1); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.shadow); GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.picture);
        GlStateManager._glBindVertexArray(vao); GlStateManager._disableDepthTest(); GlStateManager._depthMask(false); GlStateManager._disableCull(); GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE); GlStateManager._colorMask(true, true, true, false); GlStateManager._viewport(0, 0, screen.width, screen.height);
        // the rest of the frame is as it was
        int[] a = screen.area; boolean cut = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST); int[] was = new int[4]; GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, was);
        if (!cut) GL11.glEnable(GL11.GL_SCISSOR_TEST); GL11.glScissor(a[0], a[1], Math.max(a[2] - a[0], 0), Math.max(a[3] - a[1], 0));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL11.glScissor(was[0], was[1], was[2], was[3]); if (!cut) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        BufferUploader.invalidate();
    }

    /** Checks: a line each second as long as there is matter. */
    private static final boolean TELL = Boolean.getBoolean("incoming.matter.exact") || Boolean.getBoolean("incoming.nukeDiag");
    /** In every game: a line each second while an event is younger than this, s, then one in {@link #RARE}. */
    private static final double FRESH = 15, RARE = 10;
    private static @Nullable MatterSight sight;

    /** Seconds between the lines when the youngest event is {@code young} s old. */
    static double every(double young) { return TELL || young < FRESH ? 1 : RARE; }

    /** The line of a young event of which nothing at all is left. */
    private static void lost(MatterEngine e) {
        long now = System.nanoTime(); double young = MatterGame.youngest();
        if (FxViews.secondary() || MatterGame.past() || !(e.given > 1) || !(young < FRESH) || now - second < every(young) * 1e9) return;
        second = now; Incoming.LOG.info(String.format(Locale.ROOT, "[matter] t=%.2f bricks=0 given=%.0f: nothing is held", e.time(), e.given));
    }

    /** The state of the matter in the log: enough to tell from a player's log alone whether smoke that is missing was lost, or is there and not drawn. */
    private static void tell(MatterEngine e, MatterPicture.View v, int scene) {
        if (FxViews.secondary() || MatterGame.past()) return;
        String line = sight == null ? null : sight.tell(e); if (line != null) Incoming.LOG.info(line);
        long now = System.nanoTime();
        if (now - second < every(MatterGame.youngest()) * 1e9 || !(Math.max(e.totals[0] + e.totals[1] + e.totals[2], e.given) > 1)) return;
        second = now; if (sight == null) sight = new MatterSight();
        sight.ask(e, v, scene, screen, String.format(Locale.ROOT, "[matter] t=%.2f bricks=%d %s matter=%.0f/%.0f/%.0f given=%.0f top=%.0f divergence=%.2f speed=%.0f broken=%d wind=%.1f/%.1f gpu=%.1f ms cells=%.2f tight=%.2f read=%.2f s ago refused=%d full=%d eye=%.0f/%.0f/%.0f held=%d MB",
                e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.given, e.top, e.worstDivergence, e.topSpeed, e.broken, e.law.windX, e.law.windZ,
                cost().last, cost().coarser, e.tight(), e.time() - e.read, e.grid.refused, e.grid.full(), v.eyeX(), v.eyeY(), v.eyeZ(), MatterGl.held() >> 20));
    }
}
