package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.far.FarTerrain;
import ua.zentix.incoming.client.far.Sightline;
import ua.zentix.incoming.client.fx.layer.PallPass;
import ua.zentix.incoming.nuclear.Detonation;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * fps-0612 (Artem's game 06.12, 21:53): eleven live detonations, 3 × 15 kt and 8 × 300 kt at 1.4–4.4 km, cost the client tick
 * 3.7 ms in {@code PallGround.survey} and 2.0 ms in {@code FireStorm.survey}: every live detonation reread its whole ground every
 * few seconds. This probe ticks both surveys for those eleven detonations over a world like the client's (chunks within render
 * distance 12, LOD tiles to 4 km, unknown beyond; every read is a hash lookup as {@code FarTerrain}/{@code TerrainTiles} make),
 * with a raid's block changes reported each tick and a crater at tick 600, and prints the ms per tick and terrain reads per tick
 * ({@code SURVEYCOST}). It compiles against the code before the fix too (the change log is reached by reflection), so the same
 * file gives the before/after numbers; the {@code SURVEYMAP} checksums of the filled maps and fuel show the shader's inputs equal.
 * Holds the fix: with the maps known the surveys read no more than a small, detonation-independent share of what they read
 * before.
 */
class SurveyCostProbeTest {
    private static final int RENDER_CHUNKS = 12, LOD_BLOCKS = 4096, WARM = 1200, TICKS = 1200;
    /** Raid block changes reported per tick (chunks near the eye: 40 a second). */
    private static final int CHANGES_PER_TICK = 2;

    /** The world's ground as the client knows it: chunks near the eye, 64-block LOD tiles farther, then nothing. */
    static final class World {
        final Long2ObjectOpenHashMap<int[]> chunks = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<int[]> tiles = new Long2ObjectOpenHashMap<>();
        long reads;
        double craterX = Double.NaN, craterZ;

        static double height(double x, double z) {
            return 70 + 25 * Math.sin(x / 613.0) * Math.cos(z / 811.0) + 6 * Math.sin((x + z) / 97.0);
        }

        World() {
            for (int cz = -RENDER_CHUNKS; cz <= RENDER_CHUNKS; cz++) {
                for (int cx = -RENDER_CHUNKS; cx <= RENDER_CHUNKS; cx++) chunks.put(key(cx, cz), column(cx * 16, cz * 16, 16, 1));
            }
            for (int tz = -LOD_BLOCKS / 64; tz < LOD_BLOCKS / 64; tz++) {
                for (int tx = -LOD_BLOCKS / 64; tx < LOD_BLOCKS / 64; tx++) tiles.put(key(tx, tz), column(tx * 64, tz * 64, 64, 1));
            }
        }

        private int[] column(int x0, int z0, int n, int step) {
            int[] h = new int[n * n];
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) h[j * n + i] = (int) height(x0 + i * step, z0 + j * step);
            return h;
        }

        static long key(int a, int b) {
            return (long) a << 32 | (b & 0xFFFFFFFFL);
        }

        /** Top of column (x, z), NaN unknown. */
        double at(int x, int z) {
            reads++;
            int[] c = chunks.get(key(x >> 4, z >> 4));
            if (c != null) return c[(z & 15) * 16 + (x & 15)];
            int[] t = tiles.get(key(Math.floorDiv(x, 64), Math.floorDiv(z, 64)));
            return t == null ? Double.NaN : t[Math.floorMod(z, 64) * 64 + Math.floorMod(x, 64)];
        }

        /** A crater: the chunk under (x, z) and its neighbours drop 12 blocks. */
        void crater(int x, int z) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int[] c = chunks.get(key((x >> 4) + dx, (z >> 4) + dz));
                    if (c == null) continue;
                    for (int i = 0; i < c.length; i++) c[i] -= 12;
                    changed((x >> 4) + dx, (z >> 4) + dz);
                }
            }
        }
    }

    private static final Method CHUNK, TICK;

    static {
        Method chunk = null, tick = null;
        try {
            Class<?> c = Class.forName("ua.zentix.incoming.client.far.GroundChanges");
            chunk = c.getMethod("chunk", int.class, int.class);
            tick = c.getMethod("tick");
        } catch (ReflectiveOperationException e) {
            // the code before the fix: it rereads everything and needs no log
        }
        CHUNK = chunk;
        TICK = tick;
    }

    static void changed(int cx, int cz) {
        if (CHUNK == null) return;
        try {
            CHUNK.invoke(null, cx, cz);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void tickChanges() {
        if (TICK == null) return;
        try {
            TICK.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    record Live(Detonation d, PallField pall, PallGround ground, FireStorm storm, BurstWater water) {}

    private static List<Live> detonations() throws InterruptedException {
        List<Live> all = new ArrayList<>();
        double[] kt = {15, 15, 15, 300, 300, 300, 300, 300, 300, 300, 300};
        for (int n = 0; n < kt.length; n++) {
            double r = 1400 + 3000.0 * n / (kt.length - 1), a = 2.399 * n;
            double x = r * Math.cos(a), z = r * Math.sin(a), g = Math.floor(World.height(x, z)) + 1;
            Detonation d = new Detonation(100 + n, new Vec3(x, g + (n % 2 == 0 ? 0 : 300), z), g, kt[n], n % 2 == 0, 0, 0.5f, 6, 20_000,
                    1000 + n, 1, false, 0.35f);
            PallField pall = new PallField(d);
            BurstWater w = new BurstWater();
            w.set(0, 0);
            w.settle(NukeWater.Source.TILES);
            all.add(new Live(d, pall, new PallGround(d, pall), new FireStorm(d, pall), w));
        }
        for (Live l : all) {
            for (int i = 0; i < 1000 && l.storm().grid() == null; i++) Thread.sleep(10);
            assertNotNull(l.storm().grid());
        }
        return all;
    }

    private static final Method GROUND_BUDGET, STORM_BUDGET;
    private static final int GROUND_SHARE, STORM_SHARE;

    static {
        Method g = null, f = null;
        int gs = 0, fs = 0;
        try {
            g = PallGround.class.getDeclaredMethod("survey", double.class, double.class, double.class, Sightline.Heights.class,
                    FarTerrain.Water.class, FarTerrain.Water.class, FarTerrain.Water.class, int.class);
            f = FireStorm.class.getDeclaredMethod("survey", FireStorm.Surface.class, BurstWater.class, Vec3.class, double.class, int.class);
            java.lang.reflect.Field a = PallGround.class.getDeclaredField("TICK_BUDGET"), b = FireStorm.class.getDeclaredField("TICK_BUDGET");
            a.setAccessible(true);
            b.setAccessible(true);
            gs = a.getInt(null);
            fs = b.getInt(null);
            g.setAccessible(true);
            f.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            g = f = null;
        }
        GROUND_BUDGET = g;
        STORM_BUDGET = f;
        GROUND_SHARE = gs;
        STORM_SHARE = fs;
    }

    /**
     * One client tick of both surveys, as {@code ClientNuclear.survey} and {@code FireStorms.tick} call them (after the fix: one
     * budget for rereads, shared evenly, youngest first; here all are the same age); terrain reads counted in the world.
     */
    private static void tick(List<Live> all, World w, Sightline.Heights heights, FarTerrain.Water water, FarTerrain.Water hard,
                             FarTerrain.Water sand, FireStorm.Surface surface, Vec3 eye, double ticks) {
        try {
            int left = GROUND_SHARE;
            for (int i = 0, n = all.size(); i < n; i++) {
                Live l = all.get(i);
                double seen = Math.hypot(eye.x - l.d().burst().x, eye.z - l.d().burst().z);
                if (GROUND_BUDGET == null) l.ground().survey(ticks, 0, seen, heights, water, hard, sand);
                else left -= (int) GROUND_BUDGET.invoke(l.ground(), ticks, 0.0, seen, heights, water, hard, sand, share(left, i, n, PallGround.PER_TICK));
            }
            left = STORM_SHARE;
            for (int i = 0, n = all.size(); i < n; i++) {
                Live l = all.get(i);
                if (STORM_BUDGET == null) l.storm().survey(surface, l.water(), eye, ticks);
                else left -= (int) STORM_BUDGET.invoke(l.storm(), surface, l.water(), eye, ticks, share(left, i, n, FireStorm.SURVEY_CELLS));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code SurveyQueue.share}, copied: the probe also runs on the code before the fix. */
    private static int share(int left, int i, int n, int cap) {
        return Math.min(cap, (left + n - i - 1) / (n - i));
    }

    /** {@link #TICKS} ticks with {@code changes} raid chunks a tick (a crater at tick 600 when raiding): mean ms, p99 ms, reads a tick. */
    private static double[] phase(List<Live> all, World w, Sightline.Heights heights, FarTerrain.Water water, FarTerrain.Water hard,
                                  FarTerrain.Water sand, FireStorm.Surface surface, Vec3 eye, double from, int changes, java.util.Random raid) {
        long reads0 = w.reads;
        long[] nanos = new long[TICKS];
        for (int t = 0; t < TICKS; t++) {
            tickChanges();
            // a raid: blocks change in chunks around the eye, reported as the client reports them
            for (int c = 0; c < changes; c++) changed(raid.nextInt(2 * RENDER_CHUNKS) - RENDER_CHUNKS, raid.nextInt(2 * RENDER_CHUNKS) - RENDER_CHUNKS);
            if (changes > 0 && t == 600) w.crater(150, -90);
            long s = System.nanoTime();
            tick(all, w, heights, water, hard, sand, surface, eye, from + t);
            nanos[t] = System.nanoTime() - s;
        }
        long[] sorted = nanos.clone();
        java.util.Arrays.sort(sorted);
        return new double[]{java.util.Arrays.stream(nanos).average().orElse(0) / 1e6, sorted[TICKS * 99 / 100] / 1e6, (double) (w.reads - reads0) / TICKS};
    }

    @Test
    void elevenDetonationsSurveyOnlyWhatChanges() throws InterruptedException {
        World w = new World();
        Sightline.Heights heights = (x, z) -> w.at(x, z);
        FarTerrain.Water water = (x, z) -> {
            double h = w.at(x, z);
            return Double.isNaN(h) ? Double.NaN : h < 63 ? 1 : 0;
        };
        FarTerrain.Water hard = (x, z) -> {
            double h = w.at(x, z);
            return Double.isNaN(h) ? Double.NaN : h > 90 ? 1 : 0;
        };
        FarTerrain.Water sand = (x, z) -> {
            double h = w.at(x, z);
            return Double.isNaN(h) ? Double.NaN : 0;
        };
        FireStorm.Surface surface = (x, z) -> {
            double h = w.at(x, z);
            if (Double.isNaN(h)) return FireStorm.Surface.UNKNOWN;
            // block by block in chunks, land on tiles
            if (w.chunks.containsKey(World.key(x >> 4, z >> 4))) return Math.floorMod(x * 31 + z * 17, 5) == 0 ? FireStorm.Surface.FUEL : FireStorm.Surface.NONE;
            return FireStorm.Surface.LAND;
        };
        Vec3 eye = new Vec3(0, 80, 0);
        List<Live> all = detonations();
        double ticks = 20 * 300;
        java.util.Random raid = new java.util.Random(7);
        for (int t = 0; t < WARM; t++) {
            tickChanges();
            tick(all, w, heights, water, hard, sand, surface, eye, ticks + t);
        }
        double[] quiet = phase(all, w, heights, water, hard, sand, surface, eye, ticks + WARM, 0, raid);
        double[] busy = phase(all, w, heights, water, hard, sand, surface, eye, ticks + WARM + TICKS, CHANGES_PER_TICK, raid);
        // the crater is learned by both (the old sweep reaches it within 6.4 s)
        for (int t = 0; t < 400; t++) {
            tickChanges();
            tick(all, w, heights, water, hard, sand, surface, eye, ticks + WARM + 2 * TICKS + t);
        }
        String when = CHUNK == null ? "before" : "after";
        System.out.println(String.format(Locale.ROOT, "SURVEYCOST %s, %d detonations, quiet (maps known, nothing changes): %.3f ms/tick mean, %.3f p99; terrain reads %.0f/tick",
                when, all.size(), quiet[0], quiet[1], quiet[2]));
        System.out.println(String.format(Locale.ROOT, "SURVEYCOST %s, %d detonations, raid (%d changed chunks a tick, a crater): %.3f ms/tick mean, %.3f p99; terrain reads %.0f/tick",
                when, all.size(), CHANGES_PER_TICK, busy[0], busy[1], busy[2]));
        // the shader's inputs: filled maps and fuel
        PallPass.Ground out = new PallPass.Ground();
        for (Live l : all) {
            l.ground().fill();
            l.ground().frame(out);
            long h = 1125899906842597L;
            for (int i = 0; i < 128 * 128 * 4; i++) h = 31 * h + Float.floatToIntBits(out.map[i]);
            FireStorm.Grid g = l.storm().grid();
            double half = g.side() * g.cell() / 2;
            long f = 1125899906842597L;
            for (int c : g.index()) {
                double x = l.d().burst().x + (c % g.side() + 0.5) * g.cell() - half, z = l.d().burst().z + (c / g.side() + 0.5) * g.cell() - half;
                f = 31 * f + Double.doubleToLongBits(l.storm().fuelAt(x, z));
            }
            System.out.println(String.format(Locale.ROOT, "SURVEYMAP %d %.0f kt: map %016x fuel %016x", l.d().id(), l.d().yieldKt(), h, f));
        }
        if (CHUNK != null) {
            // before the fix ~25 000 reads a tick for these eleven, quiet or not; a known quiet world now reads only the slow retry of
            // ground still unknown (a few cells a tick per detonation), a raid stays within the shared budget (2 x 128 cells of 16
            // columns, 2 x 128 zone cells of 9 points) whatever the number of detonations
            assertTrue(quiet[2] < 1500, "quiet terrain reads per tick " + quiet[2]);
            assertTrue(busy[2] <= GROUND_SHARE * 16 + STORM_SHARE * 9, "raid terrain reads per tick " + busy[2]);
        }
    }
}
