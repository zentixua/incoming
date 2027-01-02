package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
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
    private int width, height;
    private long second;

    private MatterCost cost;
    MatterCost cost() { return cost == null ? cost = new MatterCost(matter.around) : cost; }

    private boolean ready;

    private final Handing handing = new Handing();

    /** Client tick, and a frame of an event that is there before them: goes on with what the loading left undone. */
    void prepare() {
        if (failed || !Card.here().able()) return;
        if (refused != null) { off(String.valueOf(refused.getMessage()), Surroundings.Failure.BROKEN, refused); return; }
        MatterWarm.begin(); if (!ready && MatterWarm.anew()) try { ready = hand(); } catch (RuntimeException | OutOfMemoryError x) { off(String.valueOf(x.getMessage()), Surroundings.Failure.BROKEN, x); }
    }

    /** What was refused while the game loaded: the player is told in the first tick, for no language is there yet. */
    private @Nullable Throwable refused;
    private java.util.concurrent.@Nullable CompletableFuture<Void> loaded;
    /** When the loading began to wait for them, ns; 0: it does not. */
    private long awaited;
    /** Between two turns while the game loads, ms: its bar and its window go on; how long it waits for them at most, ns. */
    private static final long PAUSE = 20, MOST = 60_000_000_000L;

    /** Begins with them while the game loads. A driver may hold the thread for seconds in a call, whatever it says of threads of its own, and a second context with it (NVIDIA): only behind the loading bar nobody sees that. */
    void load() { if (loaded == null) { loaded = new java.util.concurrent.CompletableFuture<>(); go(); } }

    /** Done once all are there, or {@link #MOST} from now. */
    java.util.concurrent.CompletableFuture<Void> loaded() { load(); if (awaited == 0) awaited = System.nanoTime(); return loaded; }

    private void go() {
        if (!Card.here().able() || failed || loaded.isDone()) { loaded.complete(null); return; }
        try { ready = ready || hand(); } catch (Throwable x) { refused = x; }       // the loading must end
        boolean late = !ready && refused == null && awaited != 0 && System.nanoTime() - awaited > MOST; if (late) Matter.LOG.warn("[matter] the programs are not all there after a minute: the game goes on, the rest is made in its ticks");
        if (ready || refused != null || late) { loaded.complete(null); return; }
        java.util.concurrent.CompletableFuture.delayedExecutor(PAUSE, java.util.concurrent.TimeUnit.MILLISECONDS, net.minecraft.client.Minecraft.getInstance()).execute(this::go);
    }

    /** Gives the driver more of the programs, as many at once as {@link Handing} lets; true: all are there. */
    private boolean hand() {
        long from = System.nanoTime(); if (first == 0) first = from;
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            // it is waited for: nothing may stand before it at the driver's
            if (MatterGl.drawer(MatterLay.NAME) == 0) { MatterLay.prepare(); if (!MatterGl.apart()) return false; }
            boolean all = handing.on(MatterEngine::prepare, MatterGl::coming, MatterGl.apart(), () -> System.nanoTime() - from);
            if (all) Matter.LOG.info("[matter] {}; all there {} s after the first, {} ms of {}", MatterGl.compiled(), Math.round((System.nanoTime() - first) / 1e8) / 10., Math.round((held + System.nanoTime() - from) / 1e6), "the game's thread");
            return all;
        } finally { GL20.glUseProgram(program); held += System.nanoTime() - from; }
    }
    /** When the first was given, and what that took of the thread, ns. */
    private long first, held;

    boolean failed() { return failed; }

    /** All its programs are there. */
    boolean ready() { return ready && !failed; }

    /** The size pictures were last made ahead for. */
    private int @Nullable [] stocked;

    /** Makes a few of the pictures of the player's view ahead of its first matter; false: there are more. At 2560x1600 they are 125 MB, too much for the frame that shows it. */
    boolean stock(int most) {
        if (width == 0) { var window = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget(); width = window.width; height = window.height; }      // nothing was drawn yet
        if (width == 0 || own.screen != null && own.screen.width == width && own.screen.height == height) return true;
        MatterGl.forgetErrors(); boolean more = true; int[][] all = MatterPicture.Screen.textures(width, height);
        if (stocked != null && (stocked[0] != width || stocked[1] != height)) MatterGl.unstock(MatterPicture.Screen.textures(stocked[0], stocked[1])); stocked = new int[]{width, height};
        for (int i = 0; i < most && more; i++) more = MatterGl.stock(all);
        if (more) { MatterGl.check("a view of " + width + " x " + height); return false; }
        if (own.screen != null) own.screen.close();
        own.screen = null; own.screen = new MatterPicture.Screen(width, height); MatterGl.check("a view of " + width + " x " + height); return true;
    }

    /** Makes ahead what the first line for the log needs; false: there is more to make. */
    boolean sight() { if (sight == null) { sight = new MatterSight(); return false; } return sight.stock(); }

    /** Tells the engine which way the player's view looks and how wide it is, by the corners of its picture. */
    private static void looks(MatterEngine e, Matrix4f camera) {
        Matrix4f rays = new Matrix4f(camera).invert(); Vector3f mid = way(rays, 0, 0), up = way(rays, 0, 1), corner = way(rays, 1, 1); e.view(mid.x, mid.y, mid.z, (float) Math.tan(mid.angle(up)), (float) Math.tan(Math.min(mid.angle(corner), 1.5f)));
    }
    private static Vector3f way(Matrix4f rays, float x, float y) { org.joml.Vector4f v = rays.transform(new org.joml.Vector4f(x, y, 1, 1)); return new Vector3f(v.x / v.w, v.y / v.w, v.z / v.w).normalize(); }

    void draw(MatterView in, Matter.Frame f) {
        boolean was = in.drawn; in.drawn = false; if (f.own()) { width = f.width(); height = f.height(); }
        if (failed || f.distance() < 0) return;
        if (!Card.here().able()) { off(Card.here().why(), Surroundings.Failure.NO_GL, null); return; }
        MatterCalls.card(l -> Matter.LOG.info("[matter] {}", l)); MatterCalls.begin(); GlKeep keep = new GlKeep(); keep.clear(); MatterCalls.mark("keep");
        try {
            if (stalled()) return;
            Vec3 eye = f.eye(); cost().begin(f.own()); if (MatterCalls.on) MatterCalls.queued = cost().queued(); MatterCalls.mark("cost");
            // the player's view steps the matter, the others look at it
            if (f.own() && matter.engine != null) looks(matter.engine, f.camera());
            if (f.own()) matter.advance(f.level(), eye, f.partial(), true);
            MatterEngine e = matter.engine; if (f.own() && e != null && matter.readsSky()) { matter.around.sky(f); MatterCalls.mark("sky"); return; }
            if (e != null && e.bricksInUse() == 0) lost(e, f);
            if (e == null || e.bricksInUse() == 0 || e.preparing() && !e.seen()) return;
            if (!f.own()) e.looks((float) (eye.x - matter.originX), (float) eye.y, (float) (eye.z - matter.originZ));
            Matrix4f rays = new Matrix4f(f.camera()).invert();
            MatterCalls.mark(null); Surroundings.Sky sky = matter.around.sky(f); MatterCalls.mark("sky"); if (f.own()) { e.air[0] = sky.air()[0] + sky.air()[1] + sky.air()[2]; e.air[1] = sky.air()[3]; } float[] light = sky.sun(); Vector3f way = sky.toSun();
            // no sun in the Nether or under the ground's horizon (what stands high may still see it): no shadow
            e.picture.sunShare = light[0] + light[1] + light[2] > 0 ? MatterPicture.SUN_SHARE : 0;
            Surroundings.Near n = sky.open();
            MatterPicture.Open open = n == null ? null : new MatterPicture.Open(n.texture(), (float) (n.x() - matter.originX), n.y(), (float) (n.z() - matter.originZ),
                    Math.floorMod(n.x(), n.across()), Math.floorMod(n.y(), n.up()), Math.floorMod(n.z(), n.across()), n.day());
            // the solution, its bricks and the lights change by steps; the sun no faster
            if (matter.due()) e.picture.shine(way.x, way.y, way.z, matter.lights(f.exposure()), n != null && n.lamps() ? open : null,
                    (float) (eye.x - matter.originX), (float) eye.y, (float) (eye.z - matter.originZ));
            cost().picture(e.costs.worked());
            if (Double.isNaN(e.picture.at()) || !e.picture.lit()) return;
            matter.show(); int width = f.width(), height = f.height(); MatterPicture.Screen screen = in.screen;
            boolean takes = in.size.takes(width, height, System.nanoTime()) || matter.exact() || !matter.around.live() || !was;
            if (screen == null || screen.width != width || screen.height != height) {
                // while the window is being drawn to a size the smoke is the last picture at another scale
                if (screen != null && !takes && Resting.alike(width, height, screen.width, screen.height)) { MatterLay.lay(screen, matter.shown, width, height); in.drawn = true; return; }
                if (screen != null) screen.close(); MatterGl.forgetErrors(); in.screen = screen = null; in.screen = screen = new MatterPicture.Screen(width, height); MatterGl.check("a view of " + width + " x " + height);
            }
            screen.rays(cost().rays());
            Vector3f a = ray(rays, 0, 0), b = ray(rays, 0, 4f / screen.height);
            long time = System.nanoTime(); double shown = matter.shownAt(); float moved = (float) Math.clamp(shown - in.lastShown, 0, 1);
            // a jump of the eye leaves nothing of the past to use
            Vec3 wasEye = in.wasEye; if (wasEye != null && jumped(wasEye.distanceTo(eye), Math.min((time - in.last) / 1e9, 1))) wasEye = null;
            float sees = f.level().getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15f;
            in.outside = in.outside < 0 || wasEye == null ? sees : sees + (in.outside - sees) * (float) Math.exp(-(time - in.last) / .3e9);
            in.last = time; in.lastShown = shown;
            float[] before = wasEye == null ? null : in.was.translate((float) (eye.x - wasEye.x), (float) (eye.y - wasEye.y), (float) (eye.z - wasEye.z)).get(new float[16]);
            MatterPicture.View view = new MatterPicture.View((float) (eye.x - matter.originX), (float) eye.y, (float) (eye.z - matter.originZ), rays.get(new float[16]), before, a.angle(b),
                    new float[]{light[0] * 1.6f, light[1] * 1.6f, light[2] * 1.6f}, sky.sky(), new float[]{.62f, .5f, .37f}, sky.air(), sky.haze(), sky.round(), in.outside, f.fog(), moved, in.frame++ & 1023);
            int world = f.shine() == null ? f.distance() : f.shine().behind();
            e.edge(f.edge()); e.picture.draw(view, new MatterPicture.Behind(world, f.glass(), f.glass() == 0 ? 0 : f.distance(), 0, open, f.among(), f.places(), f.shine()), screen);
            in.was.set(f.camera()); in.wasEye = eye;
            GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
            MatterGl.mark(null); MatterLay.lay(screen, matter.shown, width, height); MatterGl.mark("lay");
            in.drawn = true;
            tell(e, f, view, screen); MatterCalls.mark("tell");
        } catch (RuntimeException | OutOfMemoryError x) {
            off(String.valueOf(x.getMessage()), Surroundings.Failure.BROKEN, x);
        } finally {
            // what the frame did since its last mark is not the restoring's
            MatterCalls.mark(null); if (cost != null) cost.end(matter.past()); MatterCalls.mark("cost");
            keep.restore(); MatterCalls.mark("restore"); if (MatterCalls.on && cost != null) MatterCalls.left = cost.queued(); MatterCalls.end(l -> Matter.LOG.info("[matter] {}", l));
            if (matter.exact()) { List<String> left = keep.differs(new GlKeep()); if (!left.isEmpty()) Matter.LOG.error("[matter] left changed: {}", left); }
        }
    }

    /** Moves the matter on where no frame is drawn; all of GL is left as it was. */
    void unseen(ClientLevel level, Vec3 eye) {
        if (failed || !Card.here().able()) return;
        MatterCalls.begin(); GlKeep keep = new GlKeep(); keep.clear();
        try {
            if (stalled()) return;
            cost().begin(false); matter.advance(level, eye, 0, false);
        } catch (RuntimeException | OutOfMemoryError x) {
            off(String.valueOf(x.getMessage()), Surroundings.Failure.BROKEN, x);
        } finally { if (cost != null) cost.end(true); keep.restore(); MatterCalls.mark("unseen"); MatterCalls.end(l -> Matter.LOG.info("[matter] unseen: {}", l)); }
    }

    /** Whether the card stalled. Its answers are read first: the frame that hears of a stall sent another whole one after it, and the game stood for five seconds more. */
    private boolean stalled() {
        cost().read(); if (!cost().off()) return false;
        rest = Rest.after(rest); off(cost().why(), rest == null ? Surroundings.Failure.STALLED : Surroundings.Failure.RESTS, null); return true;
    }

    /** The matter lies still after a stall; null: it does not, or for good. */
    private @Nullable Rest rest;

    /**
     * A stall may be another program's, or the driver's own, and is no word on the card for good. The matter comes back by itself once enough time has gone and the game has run smoothly in every one of the last frames,
     * with its coarsest cells; a card that stalls again waits longer, and after the third time it is off until the game restarts, for each trial may cost the player a second. Only the thread's clock is asked: nothing runs on the card for it.
     */
    static final class Rest {
        /** Seconds off after the first stall, doubled after each; how often it comes back; the frames in a row that have to be short, ms, before it does. */
        static final double FIRST = 60, SHORT = 50; static final int TIMES = 2, CALM = 600;
        private final int time; private long began, last; private int calm; private boolean over;
        private Rest(int time) { this.time = time; }

        /** The rest after another stall, {@code was} the one before it; null: there is none any more. */
        static @Nullable Rest after(@Nullable Rest was) { int n = was == null ? 0 : was.time + 1; return n < TIMES ? new Rest(n) : null; }

        /** A frame of the game at {@code now}, ns; true once: it is over. */
        boolean over(long now) {
            if (over) return false;
            if (began == 0) began = now; calm = now - last < SHORT * 1e6 ? calm + 1 : 0; last = now; return over = calm >= CALM && now - began >= FIRST * 1e9 * (1 << time);
        }
    }

    /** A frame of the game is drawn: whether the matter comes back after a stall. */
    void rests() {
        if (!failed || rest == null || !rest.over(System.nanoTime())) return;
        failed = false; cost().back(); Matter.LOG.info("[matter] back after a stall of the card, in its coarsest cells"); matter.around.back();
    }

    /** The matter is off: one line in the log and one for the player, and nothing of it stays on the card but, where it may come back, its programs. */
    private void off(String why, Surroundings.Failure kind, @Nullable Throwable x) {
        boolean back = kind == Surroundings.Failure.RESTS; if (!back) rest = null;
        failed = true; matter.reset(); if (!back) MatterGl.freeAll();
        if (x == null) Matter.LOG.warn("[matter] off {}: {}", back ? "until the card is calm" : "for this session", why); else Matter.LOG.error("[matter] off for this session: {}", why, x);
        matter.around.off(kind);
    }

    /** Whether the player's view still holds its pictures. */
    boolean holds() { return own.screen != null; }

    /** Frees what the player's view keeps. */
    void release() { own.close(); if (sight != null) sight.close(); sight = null; }

    /** Whether the eye was put elsewhere since the last frame, {@code seconds} ago: faster than anything flies that carries a camera. */
    static boolean jumped(double metres, double seconds) { return metres > Math.max(8, 1000 * seconds); }

    private static Vector3f ray(Matrix4f m, float x, float y) { return m.transformProject(new Vector3f(x, y, 1)).normalize(); }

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
        if (e.fault != null) { Matter.LOG.warn("{}, bricks {} {}; {}", e.fault, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.where(matter.originX, matter.originZ, false)); e.fault = null; }
        String cell = e.named(matter.originX, matter.originZ); if (cell != null && !cell.isEmpty()) Matter.LOG.warn("[matter] RUNAWAY, the fastest {}", cell);
        if (!f.own() || matter.past()) return;
        String line = sight == null ? null : sight.tell(e); if (line != null) Matter.LOG.info(line);
        long now = System.nanoTime();
        if (now - second < every(matter.youngest(), matter.around.tells()) * 1e9 || !(Math.max(e.totals[0] + e.totals[1] + e.totals[2], e.given) > 1)) return;
        second = now; if (sight == null) sight = new MatterSight();
        sight.ask(e, v, f.shine() == null ? f.distance() : f.shine().behind(), screen, String.format(Locale.ROOT, "[matter] t=%.2f bricks=%d %s matter=%.0f/%.0f/%.0f soot given=%.0f dust given=%.0f raised=%.0f born=%.0f/%.0f settled=%.0f/%.0f dispersed=%.0f/%.0f missing=%.1f/%.1f%% top=%.0f divergence=%.2f speed=%.0f bounded=%d broken=%d wind=%.1f/%.1f gpu=%.1f ms cells=%.2f rays=%.2f steps=%s tight=%.2f aside=%s read=%.2f s ago refused=%d full=%d eye=%.0f/%.0f/%.0f held=%d MB behind=%.2f works=%s ms",
                e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.givenThen, e.dustThen, e.raised, e.gave[0], e.gave[1], e.settled[0], e.settled[1], e.dispersed(0), e.dispersed(1), 100 * e.missing(0), 100 * e.missing(1), e.top, e.worstDivergence, e.topSpeed, e.bounded, e.broken, e.law.windX, e.law.windZ,
                cost().last, cost().coarser, cost().rays(), cost().rare() ? "rare" : "all", e.tight(), e.giving(), e.time() - e.read, e.grid.refused, e.grid.full(), v.eyeX(), v.eyeY(), v.eyeZ(), MatterGl.held() >> 20, matter.behind, e.costs));
    }
}
