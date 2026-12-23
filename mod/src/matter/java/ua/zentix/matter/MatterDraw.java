package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The pass over a view's frame: steps the matter to it, marches it at half resolution, lays it over the frame. */
final class MatterDraw {
    private final Matter matter;
    /** The player's view. */
    final MatterView own = new MatterView();

    MatterDraw(Matter matter) { this.matter = matter; }

    private boolean failed;
    private int composite, shownAt = -2, vao;
    private long second;
    private MatterEngine lit;
    private double litAt;

    private MatterCost cost;
    MatterCost cost() { return cost == null ? cost = new MatterCost(matter.around) : cost; }

    private boolean ready;

    /** Client tick: compiles one more of its programs until all are there, so that no event waits for them. */
    void prepare() {
        if (ready || failed || !GL.getCapabilities().OpenGL43 || !MatterWarm.anew()) return;
        MatterWarm.begin();
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            if (!MatterEngine.prepare()) { composite = composite == 0 ? MatterGl.picture("lay.vsh", "lay.fsh") : composite; ready = true; }
        } catch (RuntimeException x) { off(String.valueOf(x.getMessage()), Surroundings.Failure.BROKEN, x); } finally { GL20.glUseProgram(program); }
    }

    boolean failed() { return failed; }

    /** All its programs are there. */
    boolean ready() { return ready && !failed; }

    void draw(MatterView in, Matter.Frame f) {
        in.drawn = false;
        if (failed || f.distance() < 0) return;
        if (!GL.getCapabilities().OpenGL43) { off("needs OpenGL 4.3, this driver has " + GL11.glGetString(GL11.GL_VERSION), Surroundings.Failure.NO_GL, null); return; }
        MatterCalls.card(l -> Matter.LOG.info("[matter] {}", l)); MatterCalls.begin(); GlKeep keep = new GlKeep(); keep.clear(); MatterCalls.mark("keep");
        try {
            if (cost().off()) { off(cost().why(), Surroundings.Failure.STALLED, null); return; }
            Vec3 eye = f.eye(); cost().begin(f.own()); MatterCalls.mark("cost");
            // the player's view steps the matter, the others look at it
            if (f.own()) matter.advance(f.level(), eye, f.partial());
            MatterEngine e = matter.engine; if (f.own() && e != null && matter.readsSky()) { matter.around.sky(f); MatterCalls.mark("sky"); return; }
            if (e != null && e.bricksInUse() == 0) lost(e, f);
            if (e == null || e.bricksInUse() == 0 || e.preparing() && !e.seen()) return;
            int width = f.width(), height = f.height(); MatterPicture.Screen screen = in.screen;
            if (screen == null || screen.width != width || screen.height != height) { if (screen != null) screen.close(); MatterGl.forgetErrors(); in.screen = screen = null; in.screen = screen = new MatterPicture.Screen(width, height); MatterGl.check("a view of " + width + " x " + height); }
            Matrix4f rays = new Matrix4f(f.camera()).invert();
            MatterCalls.mark(null); Surroundings.Sky sky = matter.around.sky(f); MatterCalls.mark("sky"); float[] light = sky.sun(); Vector3f way = sky.toSun();
            // no sun in the Nether or under the ground's horizon (what stands high may still see it): no shadow
            e.picture.sunShare = light[0] + light[1] + light[2] > 0 ? MatterPicture.SUN_SHARE : 0;
            Surroundings.Near n = sky.open();
            MatterPicture.Open open = n == null ? null : new MatterPicture.Open(n.texture(), (float) (n.x() - matter.originX), n.y(), (float) (n.z() - matter.originZ),
                    Math.floorMod(n.x(), n.across()), Math.floorMod(n.y(), n.up()), Math.floorMod(n.z(), n.across()), n.day());
            // the solution, its bricks and the lights change by steps; the sun no faster
            if (e != lit || e.time() != litAt) { e.picture.shine(way.x, way.y, way.z, matter.lights(f.exposure()), n != null && n.lamps() ? open : null,
                    (float) (eye.x - matter.originX), (float) eye.y, (float) (eye.z - matter.originZ)); lit = e; litAt = e.time(); }
            Vector3f a = ray(rays, 0, 0), b = ray(rays, 0, 4f / screen.height);
            long time = System.nanoTime(); double shown = matter.shownAt(); float moved = (float) Math.clamp(shown - in.lastShown, 0, 1);
            // a jump of the eye leaves nothing of the past to use
            Vec3 wasEye = in.wasEye; if (wasEye != null && jumped(wasEye.distanceTo(eye), Math.min((time - in.last) / 1e9, 1))) wasEye = null;
            float sees = f.level().getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15f;
            in.outside = in.outside < 0 || wasEye == null ? sees : sees + (in.outside - sees) * (float) Math.exp(-(time - in.last) / .3e9);
            in.last = time; in.lastShown = shown;
            float[] before = wasEye == null ? null : in.was.translate((float) (eye.x - wasEye.x), (float) (eye.y - wasEye.y), (float) (eye.z - wasEye.z)).get(new float[16]);
            MatterPicture.View view = new MatterPicture.View((float) (eye.x - matter.originX), (float) eye.y, (float) (eye.z - matter.originZ), rays.get(new float[16]), before, a.angle(b),
                    new float[]{light[0] * 1.6f, light[1] * 1.6f, light[2] * 1.6f}, sky.sky(), new float[]{.62f, .5f, .37f}, sky.air(), sky.haze(), in.outside, f.fog(), moved, in.frame++ & 1023);
            e.picture.draw(view, new MatterPicture.Behind(f.distance(), f.glass(), f.glass() == 0 ? 0 : f.distance(), 0, open, f.among(), f.places()), screen);
            in.was.set(f.camera()); in.wasEye = eye;
            GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
            MatterGl.mark(null); lay(screen); MatterGl.mark("lay");
            in.drawn = true;
            tell(e, f, view, screen); MatterCalls.mark("tell");
        } catch (RuntimeException | OutOfMemoryError x) {
            off(String.valueOf(x.getMessage()), Surroundings.Failure.BROKEN, x);
        } finally {
            if (cost != null) cost.end(matter.past());
            keep.restore(); MatterCalls.mark("restore"); MatterCalls.end(l -> Matter.LOG.info("[matter] {}", l));
            if (matter.exact()) { List<String> left = keep.differs(new GlKeep()); if (!left.isEmpty()) Matter.LOG.error("[matter] left changed: {}", left); }
        }
    }

    /** The matter is off until the game restarts: one line in the log and one for the player, and nothing of it stays on the card. */
    private void off(String why, Surroundings.Failure kind, @Nullable Throwable x) {
        failed = true; matter.reset(); MatterGl.freeAll();
        if (x == null) Matter.LOG.warn("[matter] off for this session: {}", why); else Matter.LOG.error("[matter] off for this session: {}", why, x);
        matter.around.off(kind);
    }

    /** Whether the player's view still holds its pictures. */
    boolean holds() { return own.screen != null; }

    /** Frees what the player's view keeps. */
    void release() { own.close(); lit = null; if (sight != null) sight.close(); sight = null; }

    /** Whether the eye was put elsewhere since the last frame, {@code seconds} ago: faster than anything flies that carries a camera. */
    static boolean jumped(double metres, double seconds) { return metres > Math.max(8, 1000 * seconds); }

    private static Vector3f ray(Matrix4f m, float x, float y) { return m.transformProject(new Vector3f(x, y, 1)).normalize(); }

    private void lay(MatterPicture.Screen screen) {
        if (composite == 0) composite = MatterGl.picture("lay.vsh", "lay.fsh");
        if (shownAt == -2) shownAt = GL20.glGetUniformLocation(composite, "SHOWN");
        if (vao == 0) vao = GL30.glGenVertexArrays();
        GL20.glUseProgram(composite); GL20.glUniform1f(shownAt, matter.shown); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 2); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.others); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 1); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.shadow); GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.picture);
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
    private static final boolean TELL = Boolean.getBoolean("matter.exact");
    /** In every game: a line each second while an event is younger than this, s, then one in {@link #RARE}. */
    private static final double FRESH = 15, RARE = 10;
    private @Nullable MatterSight sight;

    /** Seconds between the lines when the youngest event is {@code young} s old. */
    static double every(double young, boolean tell) { return TELL || tell || young < FRESH ? 1 : RARE; }

    /** The line of a young event of which nothing at all is left. */
    private void lost(MatterEngine e, Matter.Frame f) {
        long now = System.nanoTime(); double young = matter.youngest();
        if (!f.own() || matter.past() || !(e.given > 1) || !(young < FRESH) || now - second < every(young, matter.around.tells()) * 1e9) return;
        second = now; Matter.LOG.info(String.format(Locale.ROOT, "[matter] t=%.2f bricks=0 given=%.0f: nothing is held", e.time(), e.given));
    }

    /** The state of the matter in the log: enough to tell from a player's log alone whether smoke that is missing was lost, or is there and not drawn. */
    private void tell(MatterEngine e, Matter.Frame f, MatterPicture.View v, MatterPicture.Screen screen) {
        if (e.fault != null) { Matter.LOG.warn("{}, bricks {} {}", e.fault, e.bricksInUse(), Arrays.toString(e.bricksByLevel())); e.fault = null; }
        if (!f.own() || matter.past()) return;
        String line = sight == null ? null : sight.tell(e); if (line != null) Matter.LOG.info(line);
        long now = System.nanoTime();
        if (now - second < every(matter.youngest(), matter.around.tells()) * 1e9 || !(Math.max(e.totals[0] + e.totals[1] + e.totals[2], e.given) > 1)) return;
        second = now; if (sight == null) sight = new MatterSight();
        sight.ask(e, v, f.distance(), screen, String.format(Locale.ROOT, "[matter] t=%.2f bricks=%d %s matter=%.0f/%.0f/%.0f soot given=%.0f dust given=%.0f raised=%.0f top=%.0f divergence=%.2f speed=%.0f bounded=%d broken=%d wind=%.1f/%.1f gpu=%.1f ms cells=%.2f tight=%.2f read=%.2f s ago refused=%d full=%d eye=%.0f/%.0f/%.0f held=%d MB behind=%.2f",
                e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.givenThen, e.dustThen, e.raised, e.top, e.worstDivergence, e.topSpeed, e.bounded, e.broken, e.law.windX, e.law.windZ,
                cost().last, cost().coarser, e.tight(), e.time() - e.read, e.grid.refused, e.grid.full(), v.eyeX(), v.eyeY(), v.eyeZ(), MatterGl.held() >> 20, matter.behind));
    }
}
