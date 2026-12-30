package ua.zentix.incoming.client.fx;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.util.List;
import java.util.Locale;

/**
 * Burning nuclear city fire visible to the client: burning blocks of local chunks near detonations (ruin circle plus
 * {@link #NUKE_MARGIN} blocks beyond it, where {@code NukeAfter} counts fire for roar and inward wind), as the library of fires
 * tells them ({@link Fires#seen}), grouped by chunk every {@link #PERIOD} ticks: fires change over minutes. The mod does not
 * count fire outside detonations. No detonation means no count.
 * <p>
 * This fire lets burning-city sound place nearby fire at its actual position, and scale the distant model ({@code FireField})
 * to actual burning (client does not know server fire settings: fires may be disabled/extinguished).
 */
public final class FireWatch {
    /** Ticks between counts. */
    private static final int PERIOD = 20;
    /** Blocks beyond the ruin circle: how far {@code NukeAfter} counts detonation fire. */
    public static final double NUKE_MARGIN = 64;
    /** Chunk → (fire count << 32) | sum of fire heights above world bottom. */
    private static final Long2LongOpenHashMap SEEN = new Long2LongOpenHashMap();
    @Nullable
    private static ClientLevel level;
    private static int total, wait;
    /** Cost since last scenario line: time in counts, count of counts, longest (ns). */
    private static long spent, counts, slowest;

    private FireWatch() {}

    /** Fire near nuclear detonations within {@code radius} chunks of camera chunk, counted anew when it is time. */
    public static void tick(ClientLevel lvl, int cx, int cz, int radius) {
        if (lvl != level) reset();
        level = lvl;
        List<ClientNuclear.Active> nukes = ClientNuclear.detonations();
        if (nukes.isEmpty()) {
            clear();
            return;
        }
        if (--wait > 0) return;
        wait = PERIOD;
        long t0 = System.nanoTime();
        int n = nukes.size();
        double[] bx = new double[n], bz = new double[n], reach = new double[n];
        for (int j = 0; j < n; j++) {
            ClientNuclear.Active a = nukes.get(j);
            bx[j] = a.d.burst().x;
            bz[j] = a.d.burst().z;
            reach[j] = a.d.ruinRadius() + NUKE_MARGIN;
        }
        clear();
        Box box = box(bx, bz, reach, cx, cz, radius);
        if (box == null) return;
        int bottom = lvl.getMinBuildHeight();
        Fires.seen(lvl, at -> {
            int x = BlockPos.getX(at) >> 4, z = BlockPos.getZ(at) >> 4;
            if (box.has(x, z)) SEEN.addTo(ChunkPos.asLong(x, z), 1L << 32 | BlockPos.getY(at) - bottom);
        });
        for (var it = SEEN.long2LongEntrySet().fastIterator(); it.hasNext(); ) {
            Long2LongMap.Entry e = it.next();
            if (nuclear(bx, bz, reach, ChunkPos.getX(e.getLongKey()), ChunkPos.getZ(e.getLongKey()))) total += (int) (e.getLongValue() >>> 32);
            else it.remove();
        }
        long dt = System.nanoTime() - t0;
        spent += dt;
        counts++;
        slowest = Math.max(slowest, dt);
    }

    private static void clear() {
        SEEN.clear();
        total = 0;
    }

    /** Inclusive chunk bounds. */
    record Box(int x0, int z0, int x1, int z1) {
        boolean has(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    /**
     * Bounds of chunks intersecting detonation circles (center {@code bx, bz}, radius {@code reach}, blocks), within the square
     * {@code radius} chunks from camera chunk; {@code null} if none.
     */
    @Nullable
    static Box box(double[] bx, double[] bz, double[] reach, int cx, int cz, int radius) {
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (int j = 0; j < bx.length; j++) {
            x0 = Math.min(x0, Math.floorDiv((int) Math.floor(bx[j] - reach[j]), 16));
            z0 = Math.min(z0, Math.floorDiv((int) Math.floor(bz[j] - reach[j]), 16));
            x1 = Math.max(x1, Math.floorDiv((int) Math.floor(bx[j] + reach[j]), 16));
            z1 = Math.max(z1, Math.floorDiv((int) Math.floor(bz[j] + reach[j]), 16));
        }
        x0 = Math.max(x0, cx - radius);
        z0 = Math.max(z0, cz - radius);
        x1 = Math.min(x1, cx + radius);
        z1 = Math.min(z1, cz + radius);
        return x0 > x1 || z0 > z1 ? null : new Box(x0, z0, x1, z1);
    }

    /** Chunk (x, z) intersects a detonation circle: center within radius plus chunk half-diagonal. */
    static boolean nuclear(double[] bx, double[] bz, double[] reach, int x, int z) {
        double mx = x * 16 + 8, mz = z * 16 + 8;
        for (int j = 0; j < bx.length; j++) {
            double r = reach[j] + 12, dx = mx - bx[j], dz = mz - bz[j];
            if (dx * dx + dz * dz <= r * r) return true;
        }
        return false;
    }

    /** Fire by chunk. */
    public interface Visitor {
        void fire(double x, double y, double z, int count);
    }

    public static void forEach(Visitor v) {
        if (level == null) return;
        int minY = level.getMinBuildHeight();
        for (Long2LongMap.Entry e : SEEN.long2LongEntrySet()) {
            long key = e.getLongKey(), val = e.getLongValue();
            int count = (int) (val >>> 32);
            v.fire(ChunkPos.getX(key) * 16 + 8, minY + (double) (val & 0xFFFFFFFFL) / count, ChunkPos.getZ(key) * 16 + 8, count);
        }
    }

    public static int total() {
        return total;
    }

    public static void reset() {
        clear();
        wait = 0;
        level = null;
    }

    /** For the {@code SCENARIO} line: cost of a count since last line (mean/longest, ms) and total fire; resets counters. */
    public static String describe() {
        String s = counts == 0 ? "watch -" : String.format(Locale.ROOT, "watch %.3f/%.3f ms/count fire %d", spent / 1e6 / counts, slowest / 1e6, total);
        spent = counts = slowest = 0;
        return s;
    }
}
