package ua.zentix.incoming.client.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.util.Wind;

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
    /** Checks: every step is taken and waited for, however slow the frame. */
    private static final boolean EXACT = Boolean.getBoolean("incoming.matter.exact");

    private record Strike(double x, double y, double z, double ground, double kg, long born) {}

    private static final List<Strike> STRIKES = new ArrayList<>();
    static @Nullable MatterEngine engine;
    private static @Nullable GameBlocks blocks;
    private static int last;
    static int originX, originZ;
    /** Air clock at the engine's time 0, s. */
    private static double start;

    /** A charge of {@code kg} at the point, the ground under it at {@code ground}. */
    public static void strike(Vec3 at, double ground, double kg) {
        if (ON && kg > 0) { if (blocks != null) blocks.ground = (int) Math.floor(ground); last = (int) Math.floor(ground); STRIKES.add(new Strike(at.x, at.y, at.z, ground, kg, BlastTime.ticks())); }
    }

    public static void reset() {
        STRIKES.clear();
        if (engine != null) { engine.close(); engine = null; }
    }

    static boolean wants() { return ON && (!STRIKES.isEmpty() || engine != null && engine.bricksInUse() > 0); }

    /** Brings the matter to this frame's moment. */
    static void advance(ClientLevel level, Vec3 eye, float partial) {
        double now = TickTime.at(BlastTime.ticks(), partial) / 20;
        if (engine == null || engine.bricksInUse() == 0) {
            originX = (int) Math.floor(eye.x / 1024) * 1024; originZ = (int) Math.floor(eye.z / 1024) * 1024;
            if (engine == null) { blocks = new GameBlocks(); blocks.ground = last; engine = new MatterEngine(Integer.getInteger("incoming.matter.bricks", 512), blocks); engine.wait = EXACT; }
            start = STRIKES.isEmpty() ? now : Math.min(now, STRIKES.getFirst().born / 20.) ; start -= engine.time();
        }
        blocks.level = level; blocks.originX = originX; blocks.originZ = originZ;
        Wind w = Wind.at(level.getGameTime());
        engine.law.windX = (float) (w.x() * w.speed() * .45); engine.law.windZ = (float) (w.z() * w.speed() * .45);
        engine.eye((float) (eye.x - originX), (float) eye.y, (float) (eye.z - originZ));
        if (now - start - engine.time() > 30) start = now - engine.time() - STEP;
        for (int k = 0; (EXACT || k < MOST) && start + engine.time() + STEP <= now + 1e-6; k++) {
            List<MatterSource> in = new ArrayList<>(); List<float[]> waves = new ArrayList<>(); double t = start + engine.time();
            for (Strike s : STRIKES) {
                float age = (float) (t - s.born / 20.);
                if (age < 0) continue;
                engine.law.ground = (float) s.ground;
                float[] wave = RoughStrike.at(in, (float) (s.x - originX), (float) s.ground, (float) (s.z - originZ), age, 1, (float) s.kg);
                if (wave != null) waves.add(wave);
            }
            engine.step(STEP, in, waves.isEmpty() ? null : waves.getLast());
        }
        STRIKES.removeIf(s -> start + engine.time() - s.born / 20. > 5);
    }
}
