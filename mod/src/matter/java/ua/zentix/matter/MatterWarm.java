package ua.zentix.matter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * What the render thread computes for new bricks and for a wave's ground, run before the first event: Java compiles a method only after many runs,
 * and until then a brick takes 1 to 7 ms instead of 0.1, so the first event of a session would stop the picture. {@link #run} touches neither the world nor the card.
 */
final class MatterWarm {
    private MatterWarm() {}

    private static boolean begun;
    /** Bricks of each level; as many as make the compiler take the methods whole. */
    private static final int ROUNDS = 400;

    /** Starts it once a session, behind everything else. */
    static void begin() {
        if (begun) return;
        begun = true; Thread t = new Thread(() -> run(ROUNDS), "matter warm-up"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }

    /** Steps the rehearsal takes, one a client tick, and its bricks. */
    private static final int STEPS = 40, BRICKS = 128;
    private static final float STEP = .05f;
    private static int left = STEPS;
    /** It ends sooner where the processor draws, ns. */
    private static final long MOST = 3_000_000_000L;
    private static long spent, ended;
    private static @Nullable MatterEngine engine;
    private static @Nullable GameBlocks blocks;
    private static MatterPicture.@Nullable Screen screen;
    private static int distance;
    private static @Nullable MatterSight sight;

    /**
     * Client tick before the session's first event, once the programs are there: a small engine takes a step with a burst at the eye and marches it on a
     * tiny screen nobody sees. That runs the game's own reading of blocks, which only this thread may do, and makes the driver finish its programs.
     */
    static void rehearse(@Nullable ClientLevel level, Surroundings around) {
        // the ticks a slow frame owes come at once: they would make the next one slower still
        if (left == 0 || System.nanoTime() - ended < 5_000_000) return;
        BlockPos p = Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
        if (level == null || level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) { stop(); return; }
        MatterCalls.begin(); int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM); GlKeep keep = new GlKeep(); keep.clear();
        long began = System.nanoTime();
        try { step(level, p, around); spent += System.nanoTime() - began; if (spent > MOST) left = 0; } catch (RuntimeException | OutOfMemoryError x) {
            Matter.LOG.warn("[matter] rehearsal given up", x); left = 0; if (engine == null) MatterGl.freeMemory();       // half an engine; there is no other
        } finally { if (left == 0) stop(); keep.restore(); GL20C.glUseProgram(program); MatterCalls.mark("rehearsal"); MatterCalls.end(l -> Matter.LOG.info("[matter] rehearsal {}: {}", left, l)); if (left == 0) MatterCalls.clear(); ended = System.nanoTime(); }
    }

    private static void step(ClientLevel level, BlockPos p, Surroundings around) {
        if (engine == null) {
            if (!MatterEngine.stock(BRICKS, 2)) return;
            left = STEPS; blocks = new GameBlocks(false); engine = new MatterEngine(BRICKS, blocks); screen = new MatterPicture.Screen(32, 18);
            distance = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_R32F, 32 * 18); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, distance); GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, GL30C.GL_R32F, 32, 18);
            // everything 100 m away
            int bound = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), frame = GL30C.glGenFramebuffers(); GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, frame);
            GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, distance, 0); GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[]{100, 0, 0, 0});
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, bound); GL30C.glDeleteFramebuffers(frame); return;
        }
        int x = Math.floorDiv(p.getX(), 1024) * 1024, z = Math.floorDiv(p.getZ(), 1024) * 1024; float ex = p.getX() - x, ey = p.getY(), ez = p.getZ() - z;
        blocks.frame(level, x, z, Vec3.atCenterOf(p)); engine.eye(ex, ey, ez); engine.law.ground = ey;
        // a step takes some frames, as in the game
        if (engine.busy()) { blocks.read(); prepare(); return; }
        if (light) { light = false; around.sky(new Matter.Frame(level, Vec3.atCenterOf(p), 0, new Matrix4f(), 32, 18, false, 1, distance, 0, 0, null, new float[3])); MatterCalls.mark("sky"); return; }
        if (left < STEPS) draw(ex, ey, ez);
        light = true; if (left == STEPS) engine.wave(new Front(new double[]{1, 60}, new double[]{0, 2}, new double[]{1, 1}, new double[]{2, 2}, List.of(Dust.EARTH), new double[][]{{.3, .3}}, new double[][]{{.1, .1}}, new double[][]{{0, 0}}, new double[2], 1), ex, ez, 0, 1);
        Amounts a = Amounts.matter(5, 10, 2, 0).plus(Amounts.heat(2e5)).plus(Amounts.push(0, 40, 0));
        engine.begin(STEP, List.of(new Release(ex, ey + 2, ez, Shape.ball(0, 0, 0, 2), a, .5f, left, Dust.EARTH, false)));
        blocks.read(); share = 0; prepare(); left--;
    }

    /** Share of the step the frames have come to. */
    private static double share;
    private static boolean light;

    private static void prepare() { share += .5; engine.slice = 2_500_000; engine.work(share); engine.slice = 0; }

    private static void draw(float ex, float ey, float ez) {
        engine.picture.shine(0, 1, 0, List.of());
        Matrix4f rays = new Matrix4f().perspective(1, 16 / 9f, .1f, 1000).lookAlong(0, 0, 1, 0, 1, 0).invert();
        float lit = (left & 1) == 0 ? 1 : .05f;       // by day and by night: the picture has programs of its own for each
        MatterPicture.View view = new MatterPicture.View(ex, ey + 2, ez - 15, rays.get(new float[16]), null, .06f, new float[]{lit, lit, lit}, new float[]{.3f * lit, .4f * lit, .5f * lit}, new float[]{.62f, .5f, .37f}, new float[]{1e-4f, 2e-5f, 0, 1 / 1200f},
                new float[]{.5f, .6f, .7f}, new float[3], STEP, left);
        engine.picture.draw(view, new MatterPicture.Behind(distance, 0, 0, 0, null, 0, null), screen);
        // the log's own question to the card has a program too
        if (sight == null) { sight = new MatterSight(); sight.ask(engine, view, distance, screen, ""); }
    }

    /** The first real event does the rest itself. */
    static void end() { left = 0; stop(); }

    /** Leaves nothing of the rehearsal on the card or of the world here: at its end, and before an event, which needs the reader of blocks. */
    static void stop() {
        if (engine != null) { engine.close(); engine = null; blocks = null; ClientGas.close(); }
        if (screen != null) { screen.close(); screen = null; }
        if (sight != null) { sight.close(); sight = null; }
        if (distance != 0) { MatterGl.free(distance); distance = 0; }
    }

    /** Some sum, so that nothing is left out as unused. */
    static double run(int rounds) {
        ByteBuffer cells = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(ByteOrder.nativeOrder()); int[] words = new int[MatterGrid.WORDS]; double sum = 0;
        for (int i = 0; i < rounds; i++) {
            int seed = i;
            for (int l = 0; l < MatterGrid.LEVELS; l++) {
                Brick b = new Brick(0, l, i, 0, -i, i);
                GameBlocks.estimate(l, i, 0, -i, (x, z) -> 3 + (x * 31 + z * 17 + seed & 7), (i & 7) == 0 ? (x, y, z) -> (x + y + z & 3) == 0 : null, cells);
                MatterGrid.read(b, true, cells); b.walls = MatterEngine.walls(cells); b.clear = MatterEngine.clear(b, cells); b.write(words, 0, 0, 0, 0); sum += words[7] + b.clear;
            }
            for (int k = 0; k < 64; k++) sum += Unevenness.ground(.6, seed, k * 3.7, i * 1.3);
        }
        return sum;
    }
}
