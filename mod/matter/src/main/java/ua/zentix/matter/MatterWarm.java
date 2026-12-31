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
import java.util.ArrayList;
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
    private static int left = STEPS, turn;
    /** Frames after which it no longer waits for a program that does not come. */
    private static final int PATIENCE = 900;
    private static int frames;
    /** Once every program has run it ends sooner where the processor draws, ns. */
    private static final long MOST = 3_000_000_000L;
    private static long spent, drawn;
    private static @Nullable MatterEngine engine;
    private static @Nullable GameBlocks blocks;
    private static MatterPicture.@Nullable Screen screen;
    private static int distance, flames;
    private static @Nullable MatterSight sight;

    /**
     * Client tick before the session's first event, once the programs are there: a small engine takes a step with a burst at the eye and marches it on a
     * tiny screen nobody sees. That runs the game's own reading of blocks, which only this thread may do, and makes the driver finish its programs,
     * {@link Firsts#FEW} a frame: a new one beyond that is left out, and the steps go on until all have run. An event that comes meanwhile waits for
     * that ({@link #waits}), and what is left of the steps then is dropped.
     */
    static void rehearse(@Nullable ClientLevel level, Surroundings around) { rehearse(level, around, 0); }

    /**
     * {@code met}: what can run without a world has run. Until then no world is asked for, so that it begins in the menu, needs no chunk and is not begun anew as a world comes: no event of a world's first seconds waits for it longer than it must.
     * After that the steps go once more, in the world, for its blocks. {@code bare}: the engine there is was made without one.
     */
    private static boolean met, bare;

    /** Of a frame while an event waits, ns: at one piece a frame a blast in the first seconds after a player came in stood for seconds without its smoke. */
    private static final long WAITED = 25_000_000;

    private static void rehearse(@Nullable ClientLevel world, Surroundings around, long time) {
        if (left == 0 || met && world == null || !anew()) return;
        waited = time > 0;
        ClientLevel level = met ? world : null; boolean done = false;
        BlockPos p = level == null ? NOWHERES : Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
        if (level != null && level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) { stop(); return; }
        MatterCalls.begin(); int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM); GlKeep keep = new GlKeep(); keep.clear();
        long began = System.nanoTime(); MatterGl.FIRSTS.begin(Minecraft.getInstance().getFrameTimeNs() / 1e6);
        try { step(level, p, around); while (left > 0 && !all() && System.nanoTime() - began < time && MatterGl.FIRSTS.more()) step(level, p, around); spent += System.nanoTime() - began; frames++; if (level == null) done = all() || frames > PATIENCE || MatterGl.FIRSTS.stuck(); else if (spent > MOST && all() || frames > PATIENCE || !all() && MatterGl.FIRSTS.stuck()) left = 0; } catch (RuntimeException | OutOfMemoryError x) {
            Matter.LOG.warn("[matter] rehearsal given up", x); left = 0; if (engine == null) MatterGl.freeMemory();       // half an engine; there is no other
        } finally {
            if (left == 0 || done) stop(); keep.restore(); GL20C.glUseProgram(program); MatterGl.FIRSTS.end((System.nanoTime() - began) / 1e6); if (left == 0 && level != null) told();
            MatterCalls.mark("rehearsal"); MatterCalls.end(l -> Matter.LOG.info("[matter] rehearsal {}: {}", left, l)); if (left == 0) MatterCalls.clear(); }
        if (!done) return;
        met = true; left = STEPS; frames = 0; spent = 0; List<String> never = MatterGl.strangers();
        Matter.LOG.info("[matter] met {} a world: {}{}", world == null ? "before" : "in", MatterGl.FIRSTS.words(), never.isEmpty() ? "" : "; not yet: " + String.join(" ", never)); MatterGl.FIRSTS.again();
    }

    /**
     * Open air over even ground wherever the player stands: under the Nether's roof or deep in a mine the engine makes no brick, and hardly a program would run. The game's
     * blocks are still read, for that code runs here first too; what they say is not used.
     */
    record Meadow(MatterBlocks of, float ground) implements MatterBlocks {
        @Override public float height(float x, float z) { of.height(x, z); return ground; }
        @Override public ua.zentix.matter.source.Dust kind(float x, float z) { of.kind(x, z); return Dust.EARTH; }
        @Override public boolean full(int x, int y, int z) { of.full(x, y, z); return false; }
        @Override public boolean solid(int level, int bx, int by, int bz) { of.solid(level, bx, by, bz); return false; }
        @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { of.fill(level, bx, by, bz, out); for (int i = 0; i < out.capacity(); i += 4) out.putInt(i, -1); return true; }
        @Override public boolean ready(int level, int bx, int by, int bz, java.util.function.BooleanSupplier enough) { return of.ready(level, bx, by, bz, enough); }
        @Override public void release(int level, int bx, int by, int bz) { of.release(level, bx, by, bz); }
    }

    /** Where it stands without a world, all the way: the eye comes from the menu into the world meanwhile. */
    private static final BlockPos NOWHERES = new BlockPos(0, 64, 0);
    /** No world at all. */
    private static final MatterBlocks NOWHERE = new MatterBlocks() {
        @Override public float height(float x, float z) { return 0; }
        @Override public Dust kind(float x, float z) { return Dust.EARTH; }
        @Override public boolean full(int x, int y, int z) { return false; }
        @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
        @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
    };

    /** Whether this is another frame than the last one asked in: a slow frame owes several ticks. */
    static boolean anew() { long f = Minecraft.getInstance().getFrameTimeNs(); boolean other = f != drawn; drawn = f; return other; }

    /** Nothing of it is left to do. */
    static boolean over() { return left == 0 && engine == null; }

    /** Every program has run. */
    private static boolean all() { return MatterGl.strangers().isEmpty(); }

    private static void told() {
        List<String> never = MatterGl.strangers(); Matter.LOG.info("[matter] rehearsal over: {}{}", MatterGl.FIRSTS.words(), never.isEmpty() ? "" : "; never ran: " + String.join(" ", never));
    }

    /** A frame of an event that came before every program has run: one more frame of the rehearsal; false: the event may begin. */
    static boolean waits(ClientLevel level, Surroundings around) {
        if (left == 0) return false;
        if (all()) { left = 0; told(); stop(); return false; }
        rehearse(level, around, WAITED); if (engine == null && ++frames > PATIENCE) left = 0;       // the ground under the eye may never come
        return left > 0;
    }

    private static void step(@Nullable ClientLevel level, BlockPos p, Surroundings around) {
        if (engine == null) {
            if (!MatterEngine.stock(BRICKS, 2)) return;
            // grass is known by itself: any other block is the first to ask the game's own lists of materials, 14 ms once
            bare = level == null; if (!bare) ClientGas.land().kind(net.minecraft.world.level.block.Blocks.BRICKS.defaultBlockState());
            left = STEPS; turn = 0; blocks = bare ? null : new GameBlocks(false); engine = new MatterEngine(BRICKS, new Meadow(bare ? NOWHERE : blocks, p.getY())); engine.vast = true; screen = new MatterPicture.Screen(32, 18);
            distance = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_R32F, 32 * 18); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, distance); GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, GL30C.GL_R32F, 32, 18);
            flames = MatterGl.flat(GL30C.GL_RGBA16F, 32, 18);
            // everything 100 m away
            int bound = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), frame = GL30C.glGenFramebuffers(); GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, frame);
            GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, distance, 0); GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[]{100, 0, 0, 0});
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, bound); GL30C.glDeleteFramebuffers(frame); return;
        }
        int x = Math.floorDiv(p.getX(), 1024) * 1024, z = Math.floorDiv(p.getZ(), 1024) * 1024; float ex = p.getX() - x, ey = p.getY(), ez = p.getZ() - z;
        if (!bare) { blocks.frame(level, x, z, Vec3.atCenterOf(p)); blocks.roofed();       // the longer way of reading
            land(ex, ez); if (!waited) wide(ex, ez); MatterCalls.mark("land"); }
        engine.eye(ex, ey, ez); engine.law.ground = ey; engine.law.confinement = .1f;      // its program is there for a host that wants it
        engine.whole = new float[]{ex, ey + 2, ez, 2, .5f}; engine.rolls = new float[]{0, 1, 0, 2}; engine.smalls = new float[]{1};        // and a cloud that rises as one ring has some of its own
        // a step takes some frames, as in the game
        if (engine.busy()) { if (!bare) blocks.read(); prepare(); if (turn > 1 && !all()) draw(ex, ey, ez); return; }
        if (light) { light = false; if (!bare) around.sky(new Matter.Frame(level, Vec3.atCenterOf(p), 0, new Matrix4f(), 32, 18, false, 1, distance, 0, 0, null, null, new float[3])); MatterCalls.mark("sky"); return; }
        if (turn > 0) draw(ex, ey, ez);
        light = true; if (turn % STEPS == 0) engine.wave(new Front(new double[]{1, 60}, new double[]{0, 2}, new double[]{1, 1}, new double[]{2, 2}, List.of(Dust.EARTH), new double[][]{{.3, .3}}, new double[][]{{.1, .1}}, new double[][]{{0, 0}}, new double[2], 1).thrown(new double[]{5, 5}, new double[]{9, 9}), ex, ez, 0, 1);
        Amounts a = Amounts.matter(5, 10, 2, 0).plus(Amounts.heat(2e5)).plus(Amounts.push(0, 40, 0));
        // a slab falls through it every other step: the programs with a body are others than those without
        Solid.Pose at = new Solid.Pose(); at.x = ex; at.y = ey + 3; at.z = ez; at.vy = -4; at.wx = 1; at.when = engine.end() + STEP;
        engine.solids((turn & 2) == 0 ? new ArrayList<>() : new ArrayList<>(List.of(new Bodies.Held(Solid.box(3, 1, 3), at))));
        if (!MatterGl.FIRSTS.met("filled")) engine.change();
        if ((turn & 1) == 0) engine.shifts.hurry();      // and those with the slow laws are others again
        engine.begin(STEP, List.of(new Release(ex, ey + 2, ez, Shape.ball(0, 0, 0, 2), a, .5f, turn, Dust.EARTH, false)));
        if (!bare) for (int i = 0; i < 8; i++) { blocks.walls(ex + i, ey + 1, ez); blocks.open(ex + i, ey + 1, ez, ex + i, ey + 20 + turn, ez + 30); }
        if (!bare) blocks.read();
        share = 0; prepare(); turn++; if (left > 1 || all()) left--;
    }

    /** Places of the ground asked by now. */
    private static int asked;
    /** Asks the ground round the eye, out to where only the map or far terrain knows it, as the first matter and its wave will. The answers are not kept: the way of reading is met here, not there. */
    private static void land(float ex, float ez) {
        long from = System.nanoTime();
        do { double r = 24 * Math.pow(1.05, asked % 80), a = 2.4 * asked++; float x = ex + (float) (r * Math.cos(a)), z = ez + (float) (r * Math.sin(a)); blocks.height(x, z); blocks.kind(x, z); } while (System.nanoTime() - from < LOOK);
    }
    /** An event waits for the rehearsal. */
    private static boolean waited;

    /**
     * The surfaces under the widest cells round the eye. A great burst's first step asks for hundreds of thousands of them, more than all else that prepares it: met for the first time that takes
     * about twice as long as later, a dozen frames more at {@link Matter#BLIND} each, and the first burst of a session had its dust later than the next.
     */
    private static void wide(float ex, float ez) { long from = System.nanoTime(); blocks.await(ex, ez, () -> System.nanoTime() - from > LOOK); }

    /** A frame's time for each of the two, ns. */
    private static final long LOOK = 1_000_000;

    /** Share of the step the frames have come to. */
    private static double share;
    private static boolean light;
    private static int drawings;

    private static void prepare() { share += .5; engine.slice = 2_500_000; engine.work(share); engine.slice = 0; }

    private static void draw(float ex, float ey, float ez) {
        engine.picture.shine(0, 1, 0, List.of());
        Matrix4f rays = new Matrix4f().perspective(1, 16 / 9f, .1f, 1000).lookAlong(0, 0, 1, 0, 1, 0).invert();
        float lit = (drawings++ & 1) == 0 ? 1 : .05f;       // by day and by night: the picture has programs of its own for each
        MatterPicture.View view = new MatterPicture.View(ex, ey + 2, ez - 15, rays.get(new float[16]), null, .06f, new float[]{lit, lit, lit}, new float[]{.3f * lit, .4f * lit, .5f * lit}, new float[]{.62f, .5f, .37f}, new float[]{1e-4f, 2e-5f, 0, 1 / 1200f},
                new float[]{.5f, .6f, .7f}, null, 1, new float[3], STEP, turn);
        engine.picture.frontless = (drawings & 8) != 0; engine.picture.plain = (drawings & 4) == 0;      // with and without the levels of clouds kilometres high
        engine.picture.draw(view, new MatterPicture.Behind(distance, 0, 0, 0, null, 0, null, (drawings & 2) == 0 ? null : new Matter.Shine(flames, distance, flames, distance)), screen);
        if (!MatterGl.FIRSTS.met(MatterLay.NAME)) lay();
        // the log's own question to the card has a program too
        if (sight == null) sight = new MatterSight();
        sight.tell(engine); if (!MatterGl.FIRSTS.met("sight")) sight.ask(engine, view, distance, screen, "");
    }

    /** Lays the tiny picture on a frame of its own. */
    private static void lay() {
        int bound = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), frame = GL30C.glGenFramebuffers(), t = MatterGl.flat(GL11C.GL_RGBA8, screen.width, screen.height);
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, frame); GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, t, 0);
        MatterLay.lay(screen, 1, screen.width, screen.height); GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, bound); GL30C.glDeleteFramebuffers(frame); MatterGl.free(t);
    }

    /** An event has come. What is left of the steps is dropped, once every program has run. */
    static void end() { if (left > 0 && all()) { left = 0; told(); } if (left == 0) stop(); }

    /** Leaves nothing of the rehearsal on the card or of the world here: at its end, and before an event, which needs the reader of blocks. */
    static void stop() {
        if (engine != null) { engine.close(); engine = null; blocks = null; ClientGas.close(); }
        if (screen != null) { screen.close(); screen = null; }
        if (sight != null) { sight.close(); sight = null; }
        if (distance != 0) { MatterGl.free(distance, flames); distance = flames = 0; }
    }

    /** Some sum, so that nothing is left out as unused. */
    static double run(int rounds) {
        ByteBuffer cells = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(ByteOrder.nativeOrder()); int[] words = new int[MatterGrid.WORDS]; double sum = 0;
        for (int i = 0; i < rounds; i++) {
            int seed = i;
            for (int l = 0; l < MatterGrid.LEVELS; l++) {
                Brick b = new Brick(0, l, i, 0, -i, i);
                GameBlocks.estimate(l, i, 0, -i, (x, z) -> 3 + (x * 31 + z * 17 + seed & 7), (i & 7) == 0 ? (x, y, z) -> (x + y + z & 3) == 0 : null, cells);
                MatterGrid.read(b, true, cells); b.walls = MatterEngine.walls(cells); b.under = MatterEngine.under(cells); b.clear = MatterEngine.clear(b, cells); b.shut = MatterEngine.shut(b, cells); b.write(words, 0, 0, 0, 0); sum += words[7] + b.clear + b.shut;
            }
            if (i % 20 == 0) sum += Waves.rehearse(i) + Rooms.rehearse(i);
            for (int k = 0; k < 64; k++) sum += Unevenness.ground(.6, seed, k * 3.7, i * 1.3);
        }
        return sum;
    }
}
