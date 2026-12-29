package ua.zentix.blast.client;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

/**
 * Dust that lies on streets and roofs lies there once: what a wave has lifted the next one does not find. Without it every charge of a row took the whole of
 * it anew, more than its crater gave. Soil and turf are not remembered: there is always more of them under what has gone.
 */
public final class Swept {
    /** Side of a square that is remembered as one, m; how many of them at most. */
    private static final int SIDE = 4, MOST = 1 << 17;
    /** So long after the last wave dust lies there again, ticks: a day of the world (est.). */
    private static final int BACK = 24000;
    /** The client's clock steps back by so many ticks at most when the server lags; what was swept later than that is of another telling. */
    private static final int STEP = 100;

    /** A roof is looked for this far to each side, m, and is higher than this over the charge: a wall or a step beside it is none. */
    private static final int ROOF = 2, LOW = 2;

    /** By square: when it was last swept, and what has been taken of a square metre, m². */
    private final Long2LongOpenHashMap taken = new Long2LongOpenHashMap();

    private static Swept here = new Swept();
    private static WeakReference<ClientLevel> of = new WeakReference<>(null);

    Swept() {
        taken.defaultReturnValue(-1);
    }

    static {
        Scene.emptied(Swept::forget);
    }

    /** All smoke and dust are gone and will be told anew, as when a replay is moved: so is what they took. */
    public static void forget() {
        here = new Swept();
    }

    /** The same source with a wave that lifts only what earlier ones have left round {@code at}; {@code age}: of the event, ticks. Once for each event. */
    public static MatterSource by(ClientLevel level, MatterSource source, Vec3 at, long age) {
        if (source.wave() == null || covered((x, z) -> level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), at)) return source;
        if (!of.refersTo(level)) {
            of = new WeakReference<>(level);
            here = new Swept();
        }
        Front left = here.sweep(source.wave(), Scene.grounds(), at.x, at.z, Math.max(0, level.getGameTime() - age));
        return left == source.wave() ? source : new MatterSource(source.emitters(), left);
    }

    /**
     * Most of what is round the place has a roof or ground over it, as in a cave or a house: what its wave reaches the engine finds, and it is not the street above,
     * which stays as it lies. {@code top}: of the first air under the sky.
     */
    static boolean covered(IntBinaryOperator top, Vec3 at) {
        int under = 0;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (top.applyAsInt(Mth.floor(at.x) + ROOF * i, Mth.floor(at.z) + ROOF * j) > at.y + LOW) under++;
        return under > 4;
    }

    /** What is left for {@code wave} from a point, at tick {@code now}; it is taken by that. */
    Front sweep(Front wave, Map<Dust, Scene.Lies> grounds, double x, double z, long now) {
        int row = -1;
        for (int k = 0; k < wave.kinds().size(); k++) if (grounds.get(wave.kinds().get(k)) == Scene.Lies.SETTLED) row = k;
        if (row < 0) return wave;
        double[] r = wave.r(), lifts = wave.fine()[row], share = new double[r.length], whole = new double[r.length];
        double outer = wave.outer();
        boolean less = false;
        for (int i = Mth.floor((x - outer) / SIDE); i <= Mth.floor((x + outer) / SIDE); i++) for (int j = Mth.floor((z - outer) / SIDE); j <= Mth.floor((z + outer) / SIDE); j++) {
            double away = Math.hypot((i + .5) * SIDE - x, (j + .5) * SIDE - z), at = Math.max(r[0], away);
            // under a charge high in the air the wave takes nothing
            if (at >= outer || away < r[0] - SIDE) continue;
            int n = 0;
            while (r[n + 1] <= at) n++;
            double f = (at - r[n]) / (r[n + 1] - r[n]), wants = Mth.lerp(f, lifts[n], lifts[n + 1]);
            if (!(wants > 0)) continue;
            long key = (long) i << 32 | j & 0xFFFFFFFFL, was = taken.get(key);
            double known = was == -1 || now - (was >>> 32) > BACK ? 0 : Float.intBitsToFloat((int) was), gone = was == -1 || now < (was >>> 32) - STEP || now - (was >>> 32) > BACK ? 0 : Float.intBitsToFloat((int) was), gives = Math.clamp(LandBlast.LIES - gone, 0, wants);
            less |= gives < wants;
            whole[n] += (1 - f) * wants;
            whole[n + 1] += f * wants;
            share[n] += (1 - f) * gives;
            share[n + 1] += f * gives;
            taken.put(key, (Math.max(now, was == -1 ? 0 : was >>> 32) & 0x7FFFFFFF) << 32 | Float.floatToIntBits((float) Math.max(gone + gives, known)) & 0xFFFFFFFFL);
        }
        if (taken.size() > MOST) forget(now);
        if (!less) return wave;
        // nearer than the first square the ground is as that one
        double last = 1;
        for (int n = r.length - 1; n >= 0; n--) share[n] = last = whole[n] > 0 ? share[n] / whole[n] : last;
        double[][] fine = wave.fine().clone(), coarse = wave.coarse().clone();
        for (int k = 0; k < fine.length; k++) if (grounds.get(wave.kinds().get(k)) == Scene.Lies.SETTLED) {
            fine[k] = fine[k].clone();
            coarse[k] = coarse[k].clone();
            for (int n = 0; n < r.length; n++) {
                fine[k][n] *= share[n];
                coarse[k][n] *= share[n];
            }
        }
        return new Front(r, wave.arrival(), wave.duration(), wave.top(), wave.kinds(), wave.dusts(), fine, coarse, wave.mist(), wave.heat(), wave.warm(), wave.ahead(), wave.up());
    }

    /** The oldest go first. */
    private void forget(long now) {
        for (long old = BACK; taken.size() > MOST / 2 && old > 0; old /= 2) {
            long most = old;
            taken.values().removeIf((long was) -> now - (was >>> 32) > most);
        }
        if (taken.size() > MOST) taken.clear();
    }
}
