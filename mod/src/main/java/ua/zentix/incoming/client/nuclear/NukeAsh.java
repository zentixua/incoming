package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.ClientTicks;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.particle.FxBudget;
import ua.zentix.incoming.client.fx.particle.FxPool;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * Ash, scraps of paper and small litter falling around the camera after the nuclear wave — like weather: in a disk around
 * and above the camera, only under open sky (over a roof — onto the roof), carried by the detonation wind. Amount follows the pall above
 * the location ({@link PallField#ashRate}): from settling dust — minutes after the wave; from smoky haze above the burning city — while
 * it burns; paper — where the wave demolished houses, in the first minutes. Slots use their own {@link FxBudget#ASH} group.
 */
public final class NukeAsh {
    private static final RandomSource RANDOM = RandomSource.create();
    /** Radius of the disk around the camera, blocks. */
    static final double RADIUS = 20;
    /** Flakes per tick at the highest ash rate ("Particles: All" setting). */
    static final int MAX_PER_TICK = 14;

    /** Ticks a flake is in the air or lies, at most; the ash of so long ago is still there. */
    static final int LASTS = 420;
    /** The ash that has been falling round the eye is not there yet: after a jump of a replay, at a video export's start, for who joins, or where the camera was put. */
    private static boolean missing = true;
    /** Where the ash was last fed or made; the eye of the last tick that ran, and whether it had leapt there. */
    @Nullable
    private static Vec3 fed, was;
    private static boolean flies;
    /** Ticks since the last frame. */
    private static int since;
    /** Pall at the camera in the last tick. */
    private static double dense;

    private NukeAsh() {}

    /**
     * Tick: {@code rate} — ash above the camera 0..1; {@code sigma} — pall at the camera (small litter falls in dense
     * dust); {@code a} — the detonation whose pall covers the camera (wind, paper).
     */
    static void tick(ClientLevel level, Vec3 cam, double rate, double sigma, @Nullable ClientNuclear.Active a) {
        dense = sigma;
        if (ClientTicks.runs()) {
            flies = leaves(was, cam, 1);
            was = fed = cam;
            since++;
        }
        // while the flakes stand still none is born: they would only pile up
        if (rate <= 0.01 || a == null || level.dimensionType().hasCeiling() || !ClientTicks.runs()) return;
        fall(level, cam, a, Math.round((float) (rate * MAX_PER_TICK * Fx.density(cam))), 0, sigma, paper(a, cam, a.ticks(0)));
    }

    /**
     * Before a frame is drawn, by the eye it is drawn for: a video export draws nothing until its first frame, and ticks know only the eye of the last one. Where the eye has come to, the
     * ash is what fell there before it came.
     */
    static void frame(ClientLevel level, Vec3 cam, List<ClientNuclear.Active> all, float partial) {
        // an export ticks on its way to the first frame without drawing any: that is no slow frame
        if (leaves(fed, cam, FlashbackReplay.exporting() ? 1 : since)) missing = true;
        since = 0;
        // a camera on a fast missile leaves its ash behind in every tick: the next is made where it stops
        if (!missing || flies || all.isEmpty() || level.dimensionType().hasCeiling() || !ready(level, cam)) return;
        if (NukePall.ash(all, cam, partial, 0) <= 0.01) return;
        missing = false;
        fed = cam;
        ClientNuclear.Active over = all.getFirst();
        double most = -1;
        for (ClientNuclear.Active a : all) {
            double ash = NukePall.ash(List.of(a), cam, partial, 0);
            if (ash > most) {
                most = ash;
                over = a;
            }
        }
        FxPool.INSTANCE.drop(FxBudget.ASH);
        int[] born = fallen(back -> NukePall.ash(all, cam, partial, back), Fx.density(cam));
        // the youngest first: a full group refuses what lies on the ground by now
        for (int back = 1; back < born.length; back++) if (born[back] > 0) fall(level, cam, over, born[back], back, dense, paper(over, cam, over.ticks(partial) - back));
    }

    private static double paper(ClientNuclear.Active a, Vec3 cam, double ticks) {
        return a.pall.paperRate(cam.x - a.d.burst().x, cam.z - a.d.burst().z, ticks, NukePall.water(a));
    }

    /** Whether the land round the eye has come: ash falls on nothing else. */
    private static boolean ready(ClientLevel level, Vec3 cam) {
        for (int x = Mth.floor(cam.x - RADIUS) >> 4; x <= Mth.floor(cam.x + RADIUS) >> 4; x++)
            for (int z = Mth.floor(cam.z - RADIUS) >> 4; z <= Mth.floor(cam.z + RADIUS) >> 4; z++) if (!level.getChunkSource().hasChunk(x, z)) return false;
        return true;
    }

    /** Whether the eye was put to another place in so many ticks, and not carried there by an elytra in a slow frame: what fell round it stays behind. */
    static boolean leaves(@Nullable Vec3 was, Vec3 now, int ticks) {
        double most = RADIUS + 3 * ticks;
        return was != null && was.distanceToSqr(now) > most * most;
    }

    /** Flakes born in each of the last {@link #LASTS} ticks, by how many ticks ago. */
    static int[] fallen(DoubleUnaryOperator before, float density) {
        int[] born = new int[LASTS];
        double rate = 0;
        for (int back = 1; back < LASTS; back++) {
            if (back % 20 == 1) rate = before.applyAsDouble(back);
            born[back] = rate <= 0.01 ? 0 : Math.round((float) (rate * MAX_PER_TICK * density));
        }
        return born;
    }

    /** How far a particle of this weight and drag falls a tick in the end, blocks ({@code FxParticle}: the pull, the way, then the drag). */
    static double falls(double gravity, double drag) {
        return gravity / (1 - drag);
    }

    /** {@code n} flakes born {@code back} ticks ago, where they are by now. */
    private static void fall(ClientLevel level, Vec3 cam, ClientNuclear.Active a, int n, int back, double sigma, double paper) {
        Detonation d = a.d;
        // drift follows the detonation wind, weaker near the ground (as with dust)
        double wind = d.blocks(d.windSpeed()) / 20.0 * PallField.DRIFT;
        double wx = Math.cos(d.windDir()) * wind, wz = Math.sin(d.windDir()) * wind;
        for (int i = 0; i < n; i++) {
            double ang = RANDOM.nextDouble() * Mth.TWO_PI, r = RADIUS * Math.sqrt(RANDOM.nextDouble());
            // farther upwind: flakes drift into the disk
            double x = cam.x + Math.cos(ang) * r - wx * 40, z = cam.z + Math.sin(ang) * r - wz * 40;
            double y = cam.y + 4 + RANDOM.nextDouble() * 12;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            LevelChunk chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, false);
            if (chunk == null) continue;
            int roof = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15) + 1;
            y = Math.max(y, roof + 1 + RANDOM.nextDouble() * 4);
            boolean isPaper = RANDOM.nextDouble() < paper * 0.25;
            boolean debris = !isPaper && sigma > PallField.SIGMA_DENSE * 0.3 / d.scale() && RANDOM.nextFloat() < 0.15f;
            Fx.Spec s = Fx.flake(isPaper);
            float drag = isPaper ? 0.88f : debris ? 0.94f : 0.9f, gravity = isPaper ? 0.0025f : debris ? 0.012f : 0.004f;
            double ax = wx * (1 - drag) / drag, az = wz * (1 - drag) / drag;
            int life;
            if (isPaper) {
                s.size(0.12f, 0.12f).color(0xE8E2D4, 0xBDB5A4).spin(0.18f);
                life = 260 + RANDOM.nextInt(160);
            } else if (debris) {
                // small litter: dark, heavier, falls faster
                s.size(0.05f, 0.05f).color(0x2E2822, 0x2E2822).spin(0.25f);
                life = 120 + RANDOM.nextInt(60);
            } else {
                // ash: gray and whitish, darker from burned material
                int c = RANDOM.nextFloat() < 0.4f ? 0xC8C4BE : RANDOM.nextFloat() < 0.5f ? 0x8E8A84 : 0x5A5652;
                s.size(0.035f + 0.03f * RANDOM.nextFloat(), 0.035f + 0.03f * RANDOM.nextFloat()).color(c, c);
                life = 220 + RANDOM.nextInt(160);
            }
            if (back >= life) continue;
            double down = 0.02;
            if (back > 0) {
                down = falls(gravity, drag);
                // the wind has carried it until it lay down
                double flown = Math.min(back, (y - roof) / down);
                x += wx / drag * flown;
                z += wz / drag * flown;
                bx = Mth.floor(x);
                bz = Mth.floor(z);
                chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, false);
                if (chunk == null) continue;
                y = Math.max(chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15) + 1, y - down * back);
                down *= drag;
            }
            s.life(life).aged(back).gravity(gravity).drag(drag).drift(ax, az).vel(wx, -down, wz).budget(FxBudget.ASH).spawn(level, x, y, z);
        }
    }

    static void reset() {
        missing = true;
        fed = was = null;
        flies = false;
        since = 0;
        dense = 0;
    }

    /** Number of living flakes (for the scenario line). */
    static int alive() {
        return FxPool.INSTANCE.live(FxBudget.ASH);
    }
}
