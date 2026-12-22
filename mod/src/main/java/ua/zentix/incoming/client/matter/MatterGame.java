package ua.zentix.incoming.client.matter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.MatterSource;
import ua.zentix.incoming.client.matter.source.WaterBurst;
import ua.zentix.incoming.util.Wind;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;

/**
 * The engine in the game: its place in the world, its clock and the events that feed it. Off unless {@code -Dincoming.matter=true}
 * while it is proven beside the old models. Render thread.
 */
public final class MatterGame {
    private MatterGame() {}

    public static final boolean ON = Boolean.getBoolean("incoming.matter");
    /** Seconds of one step of the flow. */
    static final float STEP = .05f;
    /** Steps a frame may take before the clock lets the past go. */
    private static final int MOST = 3;
    /** A cloud older than this is not brought back for a joiner, s. */
    private static final double PAST = 600;
    /** The past of the events a joiner got is still being run through. */
    private static boolean past;
    /** Share of the matter shown: 0 while the past runs, then up over a second. */
    static float shown;
    private static double lastNow;
    /** Checks: every step is taken and waited for, however slow the frame. */
    private static final boolean EXACT = Boolean.getBoolean("incoming.matter.exact");

    /** Checks: steps are being taken; the sandbox's server waits, or its clock runs away from a slow renderer. */
    public static volatile boolean stepping;

    private static final class Strike {
        final MatterSource source; final CloudModel model; final Vec3 at; final double ground; final long born, seed; boolean waved;
        Strike(MatterSource source, CloudModel model, Vec3 at, double ground, long born, long seed) { this.source = source; this.model = model; this.at = at; this.ground = ground; this.born = born; this.seed = seed; }
    }

    private static final List<Strike> STRIKES = new ArrayList<>();
    static @Nullable MatterEngine engine;
    private static @Nullable GameBlocks blocks;
    private static int last;
    static int originX, originZ;
    /** Air clock at the engine's time 0, s. */
    private static double start;

    /** A charge that went off {@code age} ticks ago at the point, the ground under it at {@code ground}; {@code model} knows its fireball. */
    public static void strike(BlastSource source, CloudModel model, GroundMaterial material, Vec3 at, double ground, long seed, int age) {
        if (!ON || source.underground()) return;
        last = (int) Math.floor(ground); if (blocks != null) blocks.ground = last;
        Ground g = GameBlocks.kind(material); ClientLevel level = Minecraft.getInstance().level;
        if (g == Ground.SOIL && level != null) g = GameBlocks.kind(level.getBlockState(BlockPos.containing(at.x, ground - .5, at.z))) == Ground.TURF ? Ground.TURF : g;
        Charge c = new Charge(source.chargeKg(), source.explosive().freeCarbon(), source.fuel(), source.fuelKg());
        MatterSource s = g == Ground.WATER ? WaterBurst.of(Charge.bare(c.tnt(), c.freeCarbon()), 0, 2, 0, 0, seed) : Burst.of(c, g, at.y - ground, 0, 0, 0, seed);
        STRIKES.add(new Strike(s, model, at, ground, BlastTime.ticks() - age, seed));
    }

    public static void reset() {
        STRIKES.clear(); shown = 1;
        if (engine != null) { engine.close(); engine = null; }
    }

    static boolean wants() { return ON && (!STRIKES.isEmpty() || engine != null && engine.bricksInUse() > 0); }

    private static final double[] LIGHT = new double[4];

    /** Fireballs that light the matter: a white wall at noon is 1. */
    static List<MatterPicture.Ball> lights() {
        List<MatterPicture.Ball> out = new ArrayList<>();
        for (Strike s : STRIKES) {
            double age = start + engine.time() - s.born / 20.;
            if (age < 0 || !s.model.ready()) continue;
            float r = (float) s.model.ballRadius(age); if (r <= 0) continue;
            s.model.emittedLight(age, LIGHT);
            out.add(new MatterPicture.Ball((float) (s.at.x + s.model.driftX(age) - originX), (float) (s.ground + s.model.ballHeight(age)), (float) (s.at.z + s.model.driftZ(age) - originZ), r, (float) LIGHT[0], (float) LIGHT[1], (float) LIGHT[2]));
        }
        return out;
    }

    /** Brings the matter to this frame's moment. */
    static void advance(ClientLevel level, Vec3 eye, float partial) {
        double now = TickTime.at(BlastTime.ticks(), partial) / 20;
        if (engine == null || engine.bricksInUse() == 0) {
            originX = (int) Math.floor(eye.x / 1024) * 1024; originZ = (int) Math.floor(eye.z / 1024) * 1024;
            if (engine == null) { blocks = new GameBlocks(); blocks.ground = last; engine = new MatterEngine(Integer.getInteger("incoming.matter.bricks", 512), blocks); engine.wait = EXACT; }
            double first = now;
            for (Strike s : STRIKES) first = Math.min(first, s.born / 20.);
            start = Math.max(first, now - PAST) - engine.end(); past = now - first > 1;
        }
        blocks.level = level; blocks.originX = originX; blocks.originZ = originZ;
        Wind w = Wind.at(level.getGameTime());
        engine.law.windX = (float) (w.x() * w.speed() * .45); engine.law.windZ = (float) (w.z() * w.speed() * .45);
        engine.eye((float) (eye.x - originX), (float) eye.y, (float) (eye.z - originZ));
        // a joiner's past runs on coarse cells, unseen, a few steps a frame; a stall of the game is let go instead
        if (past && now - start - engine.end() < 2 * STEP) past = false;
        else if (!past && now - start - engine.end() > 1 && !EXACT) start = now - engine.end() - STEP;
        engine.law.finest = past ? 2 : 0; float step = past ? 2 * STEP : STEP; int most = past ? 10 : MOST;
        shown = past ? 0 : Math.min(1, shown + (float) Math.max(0, now - lastNow)); lastNow = now;
        stepping = EXACT;
        for (int k = 0; (EXACT || k < most) && start + engine.end() + step <= now + 1e-6; k++) {
            List<Release> in = new ArrayList<>(); double t = start + engine.end();
            for (Strike s : STRIKES) {
                double age = t - s.born / 20.;
                if (age + step <= 0) continue;
                engine.law.ground = (float) s.ground;
                for (Emitter e : s.source.emitters()) { Release r = Release.of(e, s.at.x - originX, s.at.y, s.at.z - originZ, Math.max(age, 0), age + step); if (r != null) in.add(r); }
                if (!s.waved && s.source.wave() != null) engine.wave(s.source.wave(), (float) (s.at.x - originX), (float) (s.at.z - originZ), engine.end() - age, s.seed);
                s.waved = true;
            }
            long before = EXACT ? System.nanoTime() : 0;
            engine.begin(step, in); if (EXACT || past) engine.work(1);
            if (EXACT) { org.lwjgl.opengl.GL11.glFinish(); ua.zentix.incoming.Incoming.LOG.info("[matter] step to {} of {}: {} ms, {} bricks", engine.end(), now - start, (System.nanoTime() - before) / 1_000_000, engine.bricksInUse()); }
        }
        stepping = false;
        // the works of a step are shared by the frames until the next one is due; the matter moves on with its velocity meanwhile
        engine.work((now - start - engine.end()) / step);
        engine.picture.since(past ? 0 : (float) Math.clamp(now - start - engine.time(), 0, 2 * step));
        STRIKES.removeIf(s -> start + engine.end() - s.born / 20. > s.source.end());
    }
}
