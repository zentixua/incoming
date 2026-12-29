package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.scene.view.FxViews;

import java.util.Arrays;

/**
 * Shadows the nuclear balls cast on the world, for {@link NukePass}: how much of each ball's disc every point of the frame sees. Not from the frame's own depth (what is off the
 * screen would cast nothing, and a shadow came and went with the turn of the head): rays go over the heights of the land ({@link BallGround}) and near the eye through the
 * blocks themselves ({@link Solids}, {@link SolidShapes}), both of which stand in the world; mobs and players are boxes.
 * <p>
 * Three passes, all of OpenGL 3.2: {@code fx_nuke_shadow} at half resolution, four rays a texel in all however many balls shine, one of them a frame while it is one ball (the rest are the last
 * frames', found again by their place in the world); {@code fx_nuke_soft} lays four by four
 * texels together, and the first runs again for the eye alone ({@link #eye}: the hand). Without the programs or their pictures the light has no shadows.
 */
final class BallShadow {
    private BallShadow() {}

    /** What reading the land may take of a frame while a ball shines, and while a missile is still on its way, ns; {@link Solids} has its own. */
    private static final long SHINES = 500_000, FLIES = 300_000;
    /** A slow frame reads for the several it stands for: this share of the time since the last. */
    private static final double OWED = .03;
    private static long lastFrame;
    /** The land this far round, chunks, is there before shadows are whole. */
    private static final int AT_ONCE = 8;
    /** How far round the eye a ray goes through the blocks themselves, blocks ({@code ballRay}). */
    static final int SEES = 78, SEES_UP = 38;
    /** Bodies at most, parts of each, texels a body in the table, and how far from the eye they are looked for, blocks. */
    static final int BODIES = 16, PARTS = 3, ROWS = 2 + 2 * PARTS, REACH = 96;

    /** What the last frames asked is of use to this one no longer than so, ns. */
    private static final long PAST = 2_000_000_000L;
    /** Reading the land never takes more of a frame, however long the last one was, ns: 3 % of a second made the next one longer still. */
    private static final long MOST = 1_500_000;

    @Nullable static ShaderInstance rays, soft;
    private static Targets targets = new Targets();
    private static int bodies = -1, counted;
    private static final float[] TABLE = new float[BODIES * ROWS * 4];
    /** This frame has a picture of shadows; how much they are there. */
    private static boolean drawn;
    private static float strength;
    /** The picture is one ball's: its alpha says where one read is enough ({@code fx_nuke_soft}). */
    private static boolean alone;

    /** Side of the eye's own picture: a texel for each of the 64 places of the disc. Four rays a texel, one after another, were so few threads of so long a wait that the whole card stood by. */
    private static final int EYE = 8;

    private static final class Targets {
        /** The rays, those laid together, the eye's own; the rays of the frame before, which change places with the first. */
        final int[] picture = {-1, -1, -1, -1}, buffer = {-1, -1, -1, -1};
        int w, h;
        boolean broken;
        /** The frame before: its way from a place to the screen, its eye, when it was; 0: none that is of use. Frames counted, for the ray each asks. */
        final Matrix4f before = new Matrix4f();
        Vec3 eye = Vec3.ZERO, ball = Vec3.ZERO;
        float radius;
        long when;
        int frame;

        boolean ready(int w, int h) {
            if (picture[0] >= 0 && w == this.w && h == this.h) return !broken;
            this.w = w; this.h = h; broken = false; when = 0;
            int before = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            for (int i = 0; i < 4; i++) {
                if (picture[i] < 0) { picture[i] = NukePass.texture(GlConst.GL_NEAREST); buffer[i] = GlStateManager.glGenFramebuffers(); }
                GlStateManager._bindTexture(picture[i]);
                GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, i == 0 || i == 3 ? GL11.GL_RGBA16 : GL11.GL_RGBA8, i == 2 ? EYE : w, i == 2 ? EYE : h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
                if (i == 2) { GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 3); GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST); GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D); }
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, buffer[i]);
                GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, picture[i], 0);
                broken |= GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
            }
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before);
            if (broken) Incoming.LOG.error("Nuclear light: pictures of shadows {}×{} not created, the ball casts none", w, h);
            return !broken;
        }

        void close() {
            for (int i = 0; i < 4; i++) {
                if (picture[i] >= 0) GlStateManager._deleteTexture(picture[i]);
                if (buffer[i] >= 0) GlStateManager._glDeleteFramebuffers(buffer[i]);
                picture[i] = buffer[i] = -1;
            }
        }
    }

    /** What a secondary view keeps of its own. */
    static final class ViewState {
        private Targets its = new Targets();

        void swap() { Targets t = targets; targets = its; its = t; }

        void close() { its.close(); }
    }

    static boolean on() { return IncomingConfig.CLIENT.ballShadows.get() && BallTimes.way != BallTimes.Way.OFF && rays != null && soft != null; }

    /**
     * Before the layer's passes: the land and the blocks round the eye while a ball lights the world, and already while a warhead is on its way, so that at the flash
     * it is there. Nothing at any other time. {@code blocks}: an ordinary fire has the blocks read for this frame already.
     */
    static void prepare(ClientLevel level, Vec3 eye, boolean lit, boolean blocks) {
        // another view reads the player's maps: they are the world's
        long now = System.nanoTime(), owed = FxViews.secondary() || lastFrame == 0 ? 0 : Math.min((long) (OWED * (now - lastFrame)), MOST);
        if (!FxViews.secondary()) { lastFrame = now; BallTimes.frame(); }
        boolean read = !FxViews.secondary() && (lit || !ClientNuclear.approaches().entries().isEmpty()) && on();
        if (BallTimes.way == BallTimes.Way.NO_READING) return;
        long from = BallTimes.now();
        CardNames.open("land read");
        if (read) BallGround.update(level, eye, Math.max(lit ? SHINES : FLIES, owed));
        CardNames.close();
        BallTimes.took(BallTimes.LAND, from);
        FrameChain.mark("light: reading land");
        from = BallTimes.now();
        CardNames.open("blocks read");
        if ((lit || read) && !blocks && on()) Solids.update(level, eye, Math.max(lit ? Solids.FILL_NANOS : FLIES, owed));
        CardNames.close();
        BallTimes.took(BallTimes.SOLIDS, from);
    }

    /** The frame's shadows; false: none, the light goes by the open sky alone. The caller puts its framebuffer and viewport back. */
    static boolean draw(NukePass.Frame f, int scene, Matrix4f inverse, Vector3f forward, ClientLevel level, Vec3 eye, float partial, int w, int h) {
        drawn = false;
        // what is not read yet holds nothing back: till all of it is, the open sky says what part of the beam comes in (ball_light.glsl)
        strength = (float) Mth.smoothstep(Mth.clamp((BallGround.read(AT_ONCE) * Solids.read(SEES, SEES_UP) - .8) / .2, 0, 1));
        boolean rehearsal = f == NukePass.NONE && !FxViews.secondary();
        if (rehearsal && on()) { BallGround.update(level, eye, 0); Solids.update(level, eye); }
        if (!on() || strength <= 0 && !rehearsal || !targets.ready((w + 1) / 2, (h + 1) / 2)) return false;
        ShaderInstance a = rays, b = soft;
        int balls = 0;
        Vector4f c = new Vector4f();
        for (int i = 0; i < 4; i++) if (f.balls.getColumn(i, c).w > 0) balls++;
        long from = BallTimes.now();
        CardNames.open("bodies");
        counted = bodies(level, eye, partial);
        CardNames.close();
        BallTimes.took(BallTimes.BODIES, from); from = BallTimes.now();
        FrameChain.mark("light: bodies");
        int timed = FxViews.secondary() ? -1 : BallTimes.RAYS.begin();
        RenderSystem.disableBlend();

        RenderSystem.setShaderTexture(1, scene);
        RenderSystem.setShaderTexture(2, BallGround.texture(0)); RenderSystem.setShaderTexture(5, BallGround.texture(1)); RenderSystem.setShaderTexture(6, BallGround.texture(2));
        RenderSystem.setShaderTexture(7, SolidShapes.texture());
        BallTimes.Way way = BallTimes.way;
        boolean once = way != BallTimes.Way.SHIPPED && way.ordinal() < BallTimes.Way.OPEN.ordinal();
        view(a, f, inverse, forward);
        if (way == BallTimes.Way.NO_RAYS) a.safeGetUniform("PallBalls").set(new Matrix4f().zero());
        a.safeGetUniform("BallUnder").set(f.ballUnder.x, f.ballUnder.y, f.ballUnder.z, f.ballUnder.w);
        Vec3 mid = BallGround.middle();
        a.safeGetUniform("BallMapAt").set((float) wrapped(eye.x), (float) eye.y, (float) wrapped(eye.z), way == BallTimes.Way.ONE_STEP ? -1e6f : (float) (BallGround.highest() - eye.y));
        a.safeGetUniform("BallMapMid").set((float) (mid.x - eye.x), 0f, (float) (mid.z - eye.z), 0f);
        Solids.bind(a);
        boolean one = balls == 1 && !once;
        long now = System.nanoTime();
        int swap = targets.picture[0]; targets.picture[0] = targets.picture[3]; targets.picture[3] = swap;
        swap = targets.buffer[0]; targets.buffer[0] = targets.buffer[3]; targets.buffer[3] = swap;
        RenderSystem.setShaderTexture(0, targets.picture[3]);
        a.safeGetUniform("BallBefore").set(new Matrix4f(targets.before).translate((float) (eye.x - targets.eye.x), (float) (eye.y - targets.eye.y), (float) (eye.z - targets.eye.z)));
        f.balls.getColumn(0, c);
        Vec3 ball = eye.add(c.x, c.y, c.z);
        boolean fast = way.ordinal() >= BallTimes.Way.EACH.ordinal(), known = one && targets.when != 0 && (fast || now - targets.when < PAST);
        double by = known ? (ball.distanceTo(targets.ball) + Math.abs(c.w - targets.radius)) / c.w : 0, dt = fast ? 1 / 60. : (now - targets.when) / 1e9;
        boolean rested = known && way != BallTimes.Way.EACH && rests(by, dt);
        float past = !one ? 0 : !known ? 1 : 1 + (rested ? frames(2 * by, 2 * dt) : frames(by, dt));
        a.safeGetUniform("BallRest").set(rested ? way == BallTimes.Way.CARRIED ? 2f : 1f : 0f, targets.frame & 1);
        for (int i = 2; i >= 0; i -= 2) {
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.buffer[i]);
            RenderSystem.viewport(0, 0, i == 2 ? EYE : targets.w, i == 2 ? EYE : targets.h);
            a.safeGetUniform("BallCount").set((float) balls, i == 2 ? 1f : 0f, i == 2 ? 0f : past, rested ? RAY[targets.frame & 7] : targets.frame & 3);
            CardNames.open(i == 2 ? "rays, the eye's" : "rays");
            NukePass.quad(a, false);
            CardNames.close();
        }
        alone = one;
        targets.when = one ? now : 0; targets.eye = eye; targets.ball = ball; targets.radius = c.w; targets.frame++;
        new Matrix4f(inverse).invert(targets.before);
        // the mean of all the eye's rays, for one read a pixel
        CardNames.open("mean of the eye's rays");
        if (way != BallTimes.Way.NO_MEAN) { GlStateManager._bindTexture(targets.picture[2]); GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D); }
        CardNames.close();
        Solids.unbind();
        BallTimes.RAYS.end(timed);
        FrameChain.mark("light: rays");
        timed = FxViews.secondary() ? -1 : BallTimes.SOFT.begin();

        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.buffer[1]);
        RenderSystem.setShaderTexture(1, scene); RenderSystem.setShaderTexture(2, targets.picture[0]); RenderSystem.setShaderTexture(5, bodies);
        view(b, f, inverse, forward);
        b.safeGetUniform("BallBodies").set((float) counted, one ? 1f : 0f, 0f, 0f);
        CardNames.open("filter");
        if (way != BallTimes.Way.NO_FILTER) NukePass.quad(b, false);
        CardNames.close();
        BallTimes.SOFT.end(timed);
        FrameChain.mark("light: filter");
        BallTimes.took(BallTimes.CALLS, from);
        return drawn = !rehearsal;
    }

    /** The longest a texel's mean lasts, s, and how much of its radius the ball may change meanwhile. */
    private static final double LASTS = .2, CHANGES = .08;

    /**
     * Of how many frames a texel's answer is the mean. Many while all stands still, or the ray that changes from frame to frame would be seen as a flicker; of the last .2 s at most, or a fallen house would
     * go on casting its shadow, but of four, which hold all the places of the disc; fewer while the ball changes, by {@code by} of its radius since the last frame, {@code dt} s ago: its past would shade as a smaller ball does.
     */
    static float frames(double by, double dt) { return (float) Mth.clamp(Math.min(CHANGES / Math.max(by, 1e-6), Math.max(LASTS / Math.max(dt, 1e-3), 4)), 1, 16); }

    /** The ray each of eight frames asks while squares rest: all four over every second frame, and as soon as four can be over all of them. */
    static final int[] RAY = {0, 2, 1, 3, 2, 0, 3, 1};

    /** Whether every second square may rest: a texel then has half as many answers, and all four places of the disc must still fit into the time its mean may last ({@link #frames}). */
    static boolean rests(double by, double dt) { return 2 * dt * 4 <= LASTS && 2 * by * 4 <= CHANGES; }

    /** A small picture of its own, for a program's first draw. */
    static int spare() { return targets.buffer[2]; }

    private static double wrapped(double x) { return x - Math.floor(x / BallGround.PERIOD) * BallGround.PERIOD; }

    private static void view(ShaderInstance s, NukePass.Frame f, Matrix4f inverse, Vector3f forward) {
        s.safeGetUniform("InvViewProj").set(inverse); s.safeGetUniform("PallForward").set(forward.x, forward.y, forward.z); s.safeGetUniform("PallBalls").set(f.balls);
    }

    /** The shadows to the program that lights the world or the hand; {@code none}: a texture to stand in for them. */
    static void bind(ShaderInstance s, int none) {
        RenderSystem.setShaderTexture(5, drawn ? targets.picture[BallTimes.way == BallTimes.Way.NO_FILTER ? 0 : 1] : none); RenderSystem.setShaderTexture(6, drawn ? targets.picture[2] : none);
        s.safeGetUniform("BallShade").set(drawn ? 1f : 0f, strength, alone ? 1f : 0f, 0f);
    }

    static void none() { drawn = false; }

    /**
     * Mobs, players (the viewer's own body too), boats and the like nearest to the eye, into the table; how many. The last of a crowd fade in and out with their distance,
     * so that none jumps in as another comes nearer.
     */
    private static int bodies(ClientLevel level, Vec3 eye, float partial) {
        Entity[] all = new Entity[BODIES + 1];
        double[] far = new double[BODIES + 1];
        Arrays.fill(far, REACH * REACH);
        for (Entity e : level.entitiesForRendering()) {
            if (e.isInvisible() || e.isSpectator() || e instanceof HangingEntity || e.getBbWidth() < .3f && e.getBbHeight() < .3f) continue;
            double d = e.distanceToSqr(eye);
            if (d >= far[BODIES]) continue;
            int i = BODIES;
            for (; i > 0 && far[i - 1] > d; i--) { far[i] = far[i - 1]; all[i] = all[i - 1]; }
            far[i] = d; all[i] = e;
        }
        int n = 0;
        double last = Math.sqrt(far[BODIES]);
        Arrays.fill(TABLE, 0);
        for (int i = 0; i < BODIES && all[i] != null; i++) {
            float there = (float) Mth.clamp((last - Math.sqrt(far[i])) / (.1 * last), 0, 1);
            if (there > 0) body(all[i], eye, partial, there, n++);
        }
        if (n == 0) return 0;
        if (bodies < 0) bodies = NukePass.texture(GlConst.GL_NEAREST);
        GlStateManager._bindTexture(bodies);
        BallGround.packed();
        if (BallTimes.way == BallTimes.Way.BODIES_KEPT) GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, BODIES, ROWS, GL11.GL_RGBA, GL11.GL_FLOAT, TABLE);
        else GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, BODIES, ROWS, 0, GL11.GL_RGBA, GL11.GL_FLOAT, TABLE);
        return n;
    }

    /** A body in up to three boxes: a standing man is legs, trunk with arms, and head; anything else its legs, half of whose width is air, and the rest. */
    private static void body(Entity e, Vec3 eye, float partial, float there, int i) {
        double x = Mth.lerp(partial, e.xOld, e.getX()) - eye.x, y = Mth.lerp(partial, e.yOld, e.getY()) - eye.y, z = Mth.lerp(partial, e.zOld, e.getZ()) - eye.z;
        float w = e.getBbWidth() / 2, h = e.getBbHeight();
        put(i, 0, x, y + h / 2, z, (float) Math.sqrt(2 * w * w + h * h / 4) + .3f);
        // the point is on the body itself within this box
        put(i, 7, w + .35f, h / 2 + .15f, 0, 0);
        boolean stands = e instanceof LivingEntity && (e.getPose() == Pose.STANDING || e.getPose() == Pose.CROUCHING);
        if (stands && h > 1.4f && h > 2.2f * w * 1.1f) {
            part(i, 0, x, y, z, .42f * w * 2, 0, .4f * h, there);
            part(i, 1, x, y, z, .8f * w * 2 * .85f, .4f * h, .78f * h, there);
            part(i, 2, x, y, z, .42f * w * 2, .78f * h, 1.04f * h, there);
        } else if (stands) {
            part(i, 0, x, y, z, w, 0, .35f * h, .5f * there);
            part(i, 1, x, y, z, w, .35f * h, h, there);
        } else part(i, 0, x, y, z, w, 0, h, there);
    }

    private static void part(int i, int k, double x, double y, double z, float half, float from, float to, float there) {
        put(i, 1 + 2 * k, x, y + (from + to) / 2, z, half);
        put(i, 2 + 2 * k, (to - from) / 2, there, 0, 0);
    }

    private static void put(int i, int row, double a, double b, double c, float d) {
        int at = 4 * (row * BODIES + i);
        TABLE[at] = (float) a; TABLE[at + 1] = (float) b; TABLE[at + 2] = (float) c; TABLE[at + 3] = d;
    }

    static String describe() {
        return String.format(java.util.Locale.ROOT, "shadows %s %.2f, bodies %d, %s", drawn ? "drawn" : "none", strength, counted, BallGround.describe());
    }
}
