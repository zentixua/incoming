package ua.zentix.incoming.client.matter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.BlastTime;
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
    /** Checks: every step is taken and waited for, however slow the frame. */
    private static final boolean EXACT = Boolean.getBoolean("incoming.matter.exact");

    private static final class Strike {
        final MatterSource source; final Vec3 at; final double ground; final long born, seed; boolean waved;
        Strike(MatterSource source, Vec3 at, double ground, long born, long seed) { this.source = source; this.at = at; this.ground = ground; this.born = born; this.seed = seed; }
    }

    private static final List<Strike> STRIKES = new ArrayList<>();
    static @Nullable MatterEngine engine;
    private static @Nullable GameBlocks blocks;
    private static int last;
    static int originX, originZ;
    /** Air clock at the engine's time 0, s. */
    private static double start;

    /** A charge going off at the point, the ground under it at {@code ground}. */
    public static void strike(BlastSource source, GroundMaterial material, Vec3 at, double ground, long seed) {
        if (!ON || source.underground()) return;
        last = (int) Math.floor(ground); if (blocks != null) blocks.ground = last;
        Ground g = GameBlocks.kind(material); ClientLevel level = Minecraft.getInstance().level;
        if (g == Ground.SOIL && level != null) g = GameBlocks.kind(level.getBlockState(BlockPos.containing(at.x, ground - .5, at.z))) == Ground.TURF ? Ground.TURF : g;
        Charge c = new Charge(source.chargeKg(), source.explosive().freeCarbon(), source.fuel(), source.fuelKg());
        MatterSource s = g == Ground.WATER ? WaterBurst.of(Charge.bare(c.tnt(), c.freeCarbon()), 0, 2, 0, 0, seed) : Burst.of(c, g, at.y - ground, 0, 0, 0, seed);
        STRIKES.add(new Strike(s, at, ground, BlastTime.ticks(), seed));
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
            List<Release> in = new ArrayList<>(); double t = start + engine.time();
            for (Strike s : STRIKES) {
                double age = t - s.born / 20.;
                if (age + STEP <= 0) continue;
                engine.law.ground = (float) s.ground;
                for (Emitter e : s.source.emitters()) { Release r = Release.of(e, s.at.x - originX, s.at.y, s.at.z - originZ, Math.max(age, 0), age + STEP); if (r != null) in.add(r); }
                if (!s.waved && s.source.wave() != null) engine.wave(s.source.wave(), (float) (s.at.x - originX), (float) (s.at.z - originZ), engine.time() - age, s.seed);
                s.waved = true;
            }
            engine.step(STEP, in);
        }
        STRIKES.removeIf(s -> start + engine.time() - s.born / 20. > s.source.end());
    }
}
