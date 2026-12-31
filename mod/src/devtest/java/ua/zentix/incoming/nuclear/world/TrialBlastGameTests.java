package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.trial.OneFront;

/**
 * The trial of one blast for every size (docs/design/laws/trial-blast.md) in a loaded world, beside today's two ways on the same city. Log only, runs only
 * alone: {@code -PgametestOnly=trial_blast_same} and {@code trial_blast_ticks}; lines {@code TRIAL}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TrialBlastGameTests {
    private TrialBlastGameTests() {}

    /** Share of a nuclear yield that is in its wave as in the wave of so much TNT (Kinney-Graham against Brode, 0.34 to 100 psi: 0.41 to 0.70): what the nuke's planner is given for TNT. */
    private static final double NUCLEAR = .55;

    /** What the causes bring: TNT on the ground, or a nuclear burst there with its own pressure and its own longer push. The front does not know which. */
    private static OneFront.Wave tnt(double tonnes) {
        return OneFront.Wave.tnt(Shock.GROUND * 1000 * tonnes);
    }

    private static OneFront.Wave nuclear(double tonnes) {
        double kt = tonnes / 1000;
        return new OneFront.Wave() {
            @Override
            public double peak(double r) {
                return 6895 * ua.zentix.incoming.nuclear.model.HobBlast.psi(r, 0, kt);
            }

            @Override
            public double impulse(double r) {
                return peak(r) * ua.zentix.incoming.nuclear.model.BlastModel.positivePhaseSeconds(r, kt) / 2;
            }
        };
    }

    /** When the front of a wave comes to every metre, s. */
    private static float[] arrival(OneFront.Wave w, int metres) {
        float[] at = new float[metres + 1];
        for (int m = 1; m <= metres; m++) at[m] = (float) (at[m - 1] + 1 / Shock.front(w.peak(m - .5)));
        return at;
    }

    /** The city as its snapshots have it: any thread. */
    private static final class Shots implements OneFront.Land {
        private final Long2ObjectOpenHashMap<ChunkShot> shots = new Long2ObjectOpenHashMap<>();
        private final ConcurrentHashMap<Long, Stuff[]> sections = new ConcurrentHashMap<>();
        private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[]{Long.MIN_VALUE, null});
        private Blast.PropsView view;
        private int low = 60;
        /** Of the world, not of what is built in it: a mast far off must change nothing here. */
        private int high = 319;

        void take(LevelChunk c) {
            ChunkShot s = ChunkShot.take(c, null, null);
            shots.put(c.getPos().toLong(), s);
        }

        @Override
        public Stuff at(int x, int y, int z) {
            ChunkShot s = shots.get(ChunkPos.asLong(x >> 4, z >> 4));
            if (s == null || y < s.minY) return Stuff.UNKNOWN;
            int i = y - s.minY >> 4;
            if (i >= s.sections) return Stuff.AIR;
            long key = BlockPos.asLong(x >> 4, i, z >> 4);
            Object[] l = last.get();
            Stuff[] of;
            if ((Long) l[0] == key) of = (Stuff[]) l[1];
            else {
                of = sections.computeIfAbsent(key, k -> {
                    ChunkShot.Sec p = s.props(i, view);
                    Stuff[] out = new Stuff[4096];
                    for (int n = 0; n < 4096; n++) out[n] = p.get(n).stuff();
                    return out;
                });
                l[0] = key;
                l[1] = of;
            }
            return of[(y - s.minY & 15) << 8 | (z & 15) << 4 | x & 15];
        }

        @Override
        public int top(int x, int z) {
            ChunkShot s = shots.get(ChunkPos.asLong(x >> 4, z >> 4));
            return s == null ? low - 1 : s.surface[(z & 15) << 4 | x & 15];
        }

        @Override
        public int low() {
            return low;
        }

        @Override
        public int high() {
            return high;
        }
    }

    private static String f(String s, Object... a) {
        return String.format(Locale.ROOT, s, a);
    }

    /** The same towers in every run, at one place of the world. */
    private static ChunkPos city(ServerLevel level, int r, int low, int at) {
        ChunkPos mid = new ChunkPos(at, at);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            ChunkPos pos = new ChunkPos(mid.x + x, mid.z + z);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, RuinSettleScaleGameTests.building(level, pos, new ChunkPos(x, z), low)));
        }
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
        return mid;
    }

    private static Detonation burst(int id, Vec3 at, double kt, long now) {
        return new Detonation(id, at, 65, kt, true, now, 0, 0, 20000, 42, 1f, false, 0.35f, 0, false);
    }

    private static boolean alone(GameTestHelper h, String batch) {
        if (System.getProperty("incoming.gametest.only", "").equals(batch)) return true;
        h.succeed();
        return false;
    }

    /** The same burst over the same city by the three ways: what each breaks by its wave, before anything falls. */
    @GameTest(template = "range", batch = "trial_blast_same", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void sameCityThreeWays(GameTestHelper h) {
        if (!alone(h, "trial_blast_same")) return;
        ServerLevel level = h.getLevel();
        int r = 5, all = r + 3;
        ChunkPos mid = city(level, all, 5, 90_000);
        for (int x = -all; x <= all; x++) for (int z = -all; z <= all; z++) level.getChunk(mid.x + x, mid.z + z);
        Shots land = new Shots();
        long t0 = System.nanoTime();
        for (int x = -all; x <= all; x++) for (int z = -all; z <= all; z++) land.take(level.getChunk(mid.x + x, mid.z + z));
        Incoming.LOG.info("TRIAL snapshots on the server's thread: {} ms a chunk", f("%.3f", (System.nanoTime() - t0) / 1e6 / ((2 * all + 1) * (2 * all + 1))));
        land.view = Blast.publish();
        int mx = mid.getMiddleBlockX(), mz = mid.getMiddleBlockZ();
        // away in blocks from the middle of the city, tonnes: in the city itself; then far bursts that give it about 15, 8, 5 and 2 psi
        List<double[]> bursts = new ArrayList<>(List.of(new double[]{0, 1}, new double[]{0, 100}));
        for (double kt : new double[]{10, 1000}) for (double psi : new double[]{15, 8, 5, 2}) bursts.add(new double[]{ua.zentix.incoming.nuclear.model.HobBlast.rangeFor(psi, 0, kt), kt * 1000});
        for (int pass = 0; pass < 2; pass++) for (double[] b : bursts) {
            int away = (int) b[0];
            Vec3 at = new Vec3(mx + away + .5, 65.5, mz + .5);
            // the list says whose it is: TNT in the city, nuclear bursts afar
            boolean nuclear = away > 0;
            OneFront.Wave wave0 = nuclear ? nuclear(b[1]) : tnt(b[1]);
            double kt = nuclear ? b[1] / 1000 : b[1] / 1000 / NUCLEAR;
            Detonation d = burst(900 + away, at, kt, level.getGameTime());
            RuinContext ctx = new RuinContext(level, d);
            LongOpenHashSet nuke = new LongOpenHashSet(), one = new LongOpenHashSet(), wave = new LongOpenHashSet();
            long tn = 0, tc = 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                ChunkPos p = new ChunkPos(mid.x + x, mid.z + z);
                RuinContext.Grid g = ctx.grid(level, p, false);
                RuinWindow w = new RuinWindow(p, g.minY(), g.maxY(), g.window(0, 0), g.view());
                long s = System.nanoTime();
                Blast alone = Blast.solve(w, d, true, false);
                tn += System.nanoTime() - s;
                for (int k : alone.removed()) nuke.add(BlockPos.asLong(p.getMinBlockX() + (k & 15), level.getMinBuildHeight() + (k >>> RuinPlan.SECTION_SHIFT << 4) + (k >> 8 & 15), p.getMinBlockZ() + (k >> 4 & 15)));
                s = System.nanoTime();
                Collapse.solve(g);
                tc += System.nanoTime() - s;
            }
            long s = System.nanoTime();
            OneFront front = new OneFront(land, mx + away, 65, mz, wave0, OneFront.reach(wave0, true));
            OneFront.Out out = (x, y, z, m) -> {
                if (Math.abs((x >> 4) - mid.x) <= r && Math.abs((z >> 4) - mid.z) <= r) one.add(BlockPos.asLong(x, y, z));
            };
            front.field(out);
            long tf = System.nanoTime() - s, tk = 0;
            int n = 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (front.far(mid.x + x, mid.z + z)) {
                s = System.nanoTime();
                front.chunk(mid.x + x, mid.z + z, out);
                tk += System.nanoTime() - s;
                n++;
            }
            double tw = 0;
            if (away == 0) {
                ua.zentix.blast.law.Wave w = new ua.zentix.blast.law.Wave();
                s = System.nanoTime();
                w.run(land, mx + .5, 65.5, mz + .5, Shock.GROUND * 1000 * b[1], null, (x, y, z, t, vx, vy, vz) -> wave.add(BlockPos.asLong(x, y, z)));
                tw = (System.nanoTime() - s) / 1e6;
                w.free();
            }
            if (pass == 0) continue;
            int chunks = (2 * r + 1) * (2 * r + 1);
            Incoming.LOG.info("TRIAL {} t, {} blocks away, {} psi in the middle | nuke's planner: {} ms a chunk for the wave, {} with the fall, breaks {} | one front: fields {} ms, {} MB, {} ms a chunk, breaks {} | both {}{}", f("%.0f", b[1]), away, f("%.1f", d.psi(new Vec3(mx, 66, mz))),
                    f("%.1f", tn / 1e6 / chunks), f("%.1f", tc / 1e6 / chunks), kinds(land, nuke), f("%.0f", tf / 1e6), f("%.0f", front.bytes() / 1e6), f("%.1f", n == 0 ? 0 : tk / 1e6 / n), kinds(land, one), common(land, nuke, one),
                    away == 0 ? " | the ordinary wave: " + f("%.0f", tw) + " ms, breaks " + kinds(land, wave) + ", of these the one front too " + common(land, wave, one) + ", the nuke's too " + common(land, wave, nuke) : "");
            if (away == 0) for (int ring = 0; ring < 5; ring++) {
                int lo = ring * 16, hi = lo + 16;
                Incoming.LOG.info("TRIAL   {} t, {} to {} m: ordinary {}, one front {}, nuke's {}", f("%.0f", b[1]), lo, hi, ring(wave, mx, mz, lo, hi), ring(one, mx, mz, lo, hi), ring(nuke, mx, mz, lo, hi));
            }
        }
        h.succeed();
    }

    private static long ring(LongOpenHashSet s, int x, int z, int lo, int hi) {
        return s.longStream().filter(l -> {
            double d = Math.hypot(BlockPos.getX(l) - x, BlockPos.getZ(l) - z);
            return d >= lo && d < hi;
        }).count();
    }

    private static String kinds(Shots land, LongOpenHashSet s) {
        long panes = s.longStream().filter(l -> land.at(BlockPos.getX(l), BlockPos.getY(l), BlockPos.getZ(l)).form() == Stuff.Form.PANE).count();
        return s.size() + " (" + panes + " panes)";
    }

    private static String common(Shots land, LongOpenHashSet a, LongOpenHashSet b) {
        LongOpenHashSet c = new LongOpenHashSet(a);
        c.retainAll(b);
        return kinds(land, c);
    }

    /**
     * 10 kt beside a loaded city of 25 × 25 chunks, worked by the one front in the background and written by the ruins' own writer as the front comes: what the
     * server's thread pays, how far the blocks lag, how many change a tick. {@code -Dtrial.half}: every other two chunks are not in memory.
     */
    @GameTest(template = "range", batch = "trial_blast_ticks", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void ticksOfOneFront(GameTestHelper h) {
        if (!alone(h, "trial_blast_ticks")) return;
        ServerLevel level = h.getLevel();
        int r = 12;
        ChunkPos mid = city(level, r + 1, 5, 95_000);
        // {tonnes, blocks from the middle, half of the chunks unknown, charges, nuclear}
        double[][] runs = {{1e4, 700, 0, 1, 1}, {1e4, 700, 1, 1, 1}, {1e6, 3000, 0, 1, 1}, {100, 0, 0, 1, 0}, {1, 0, 0, 1, 0}, {.02, 0, 0, 1, 0}, {.02, 0, 0, 100, 0}, {1, 0, 0, 20, 0}};
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, ticks::remove);
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        ExecutorService pool = Executors.newFixedThreadPool(threads, k -> {
            Thread t = new Thread(k, "trial");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        StrikeGameTests.afterTest(h, pool::shutdownNow);
        Run[] run = {null};
        int[] next = {0}, rest = {60};
        h.onEachTick(() -> {
            if (run[0] != null) {
                if (!run[0].tick()) return;
                run[0] = null;
                if (next[0] == runs.length) {
                    h.succeed();
                    return;
                }
                // whole again; then the ticks this took are caught up with before the next burst, or its front would run ahead of the clock
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) restore(level, mid, x, z);
                rest[0] = 80;
            }
            if (rest[0]-- > 0) return;
            run[0] = new Run(level, mid, r, runs[next[0]++], pool, threads);
        });
    }

    private static void restore(ServerLevel level, ChunkPos mid, int x, int z) {
        LevelChunk c = level.getChunk(mid.x + x, mid.z + z), fresh = RuinSettleScaleGameTests.building(level, c.getPos(), new ChunkPos(x, z), 5);
        for (int i = 0; i < c.getSections().length; i++) c.getSections()[i] = fresh.getSections()[i];
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(c, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        c.getSkyLightSources().fillFrom(c);
    }

    private static final class Run {
        /** The server's thread gives the blast so much of a tick, ns. */
        private static final long BUDGET = 10_000_000;
        final ServerLevel level;
        final double[] of;
        final long began;
        final AtomicLong busy = new AtomicLong();
        final ConcurrentHashMap<Long, LongArrayList> ready = new ConcurrentHashMap<>();
        final List<long[]> due = new ArrayList<>();
        final LongArrayList mine = new LongArrayList(), whole = new LongArrayList(), lag = new LongArrayList(), changed = new LongArrayList();
        final double snapshot;
        volatile double fields = -1;
        volatile long bytes;
        volatile int jobs = -1;
        final java.util.concurrent.atomic.AtomicInteger did = new java.util.concurrent.atomic.AtomicInteger();
        volatile Throwable failed;
        int ticks, written;
        long blocks;

        Run(ServerLevel level, ChunkPos mid, int r, double[] of, ExecutorService pool, int threads) {
            this.level = level;
            this.of = of;
            began = level.getGameTime();
            Shots land = new Shots();
            int charges = (int) of[3], x0 = mid.getMiddleBlockX() + (int) of[1], z0 = mid.getMiddleBlockZ();
            OneFront.Wave wave = of[4] > 0 ? nuclear(of[0]) : tnt(of[0]);
            int reach = OneFront.reach(wave, true);
            List<LevelChunk> near = new ArrayList<>();
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                LevelChunk c = level.getChunk(mid.x + x, mid.z + z);
                double d = Math.hypot(Math.max(0, Math.abs(c.getPos().getMiddleBlockX() - x0) - 8), Math.max(0, Math.abs(c.getPos().getMiddleBlockZ() - z0) - 8));
                if (d > reach + (charges > 1 ? 130 : 24) || of[2] > 0 && Math.floorMod(c.getPos().x, 4) > 1) continue;
                near.add(c);
            }
            long t = System.nanoTime();
            for (LevelChunk c : near) land.take(c);
            land.view = Blast.publish();
            snapshot = (System.nanoTime() - t) / 1e6;
            float[] arrival = arrival(wave, reach + 400);
            for (LevelChunk c : near) {
                double d = Double.MAX_VALUE;
                for (int i = 0; i < charges; i++) d = Math.min(d, Math.hypot(c.getPos().getMiddleBlockX() - x0 - place(i, charges, true), c.getPos().getMiddleBlockZ() - z0 - place(i, charges, false)));
                due.add(new long[]{c.getPos().toLong(), (long) (20 * arrival[(int) Math.min(arrival.length - 1, d)])});
            }
            due.sort(Comparator.comparingLong(a -> a[1]));
            long t1 = System.nanoTime();
            ConcurrentHashMap<Long, java.util.Set<Long>> gone = new ConcurrentHashMap<>();
            OneFront.Out out = (x, y, z, m) -> gone.computeIfAbsent(ChunkPos.asLong(x >> 4, z >> 4), k -> ConcurrentHashMap.newKeySet()).add(BlockPos.asLong(x, y, z));
            var left = new java.util.concurrent.atomic.AtomicInteger(charges);
            OneFront[] fronts = new OneFront[charges];
            for (int i = 0; i < charges; i++) {
                int n = i;
                pool.execute(() -> guard(() -> {
                    fronts[n] = new OneFront(land, x0 + place(n, charges, true), 65, z0 + place(n, charges, false), wave, reach);
                    fronts[n].field(out);
                    if (left.decrementAndGet() > 0) return;
                    fields = (System.nanoTime() - t1) / 1e6;
                    for (OneFront f : fronts) bytes += f.bytes();
                    jobs = due.size();
                    for (long[] d : due) pool.execute(() -> guard(() -> {
                        for (OneFront f : fronts) if (f.far(ChunkPos.getX(d[0]), ChunkPos.getZ(d[0]))) f.chunk(ChunkPos.getX(d[0]), ChunkPos.getZ(d[0]), out);
                        var s = gone.get(d[0]);
                        ready.put(d[0], s == null ? new LongArrayList() : new LongArrayList(s));
                        did.incrementAndGet();
                    }));
                }));
            }
        }

        private static int place(int i, int charges, boolean x) {
            return charges == 1 ? 0 : 24 * ((x ? i % 10 : i / 10) - 5);
        }

        private void guard(Runnable r) {
            long t = System.nanoTime();
            try {
                r.run();
            } catch (Throwable e) {
                failed = e;
                throw e;
            } finally {
                busy.addAndGet(System.nanoTime() - t);
            }
        }

        /** True: over. */
        boolean tick() {
            if (failed != null) throw new IllegalStateException(failed);
            long t = System.nanoTime(), n = 0;
            ticks++;
            while (written < due.size() && System.nanoTime() - t < BUDGET) {
                long[] d = due.get(written);
                if (d[1] > ticks) break;
                LongArrayList at = ready.get(d[0]);
                if (at == null) break;
                written++;
                lag.add(ticks - d[1]);
                if (at.isEmpty()) continue;
                LevelChunk c = level.getChunk(ChunkPos.getX(d[0]), ChunkPos.getZ(d[0]));
                List<BlockState> was = new ArrayList<>(at.size());
                for (int i = 0; i < at.size(); i++) was.add(c.getBlockState(BlockPos.of(at.getLong(i))));
                RuinPlan.of(c, at, was, Collections.nCopies(at.size(), Blocks.AIR.defaultBlockState())).put(level, c);
                n += at.size();
            }
            mine.add(System.nanoTime() - t);
            // the first ticks hold the city's repair
            if (ticks > 3) whole.add(level.getServer().getTickTimesNanos()[Math.floorMod(level.getServer().getTickCount() - 1, 100)]);
            if (n > 0) changed.add(n);
            blocks += n;
            if (written < due.size() || ticks < 20) {
                if (ticks > 2400) {
                    Incoming.LOG.info("TRIAL TICKS {} t x{}: not over after two minutes, {} chunks of {} written", of[0], (int) of[3], written, due.size());
                    return true;
                }
                return false;
            }
            Incoming.LOG.info("TRIAL TICKS {} t x{}, {} blocks from the middle{}: {} chunks; snapshots {} ms of the server's thread in one tick; fields {} ms, {} MB; threads busy {} s, ready with the last chunk; writing {} blocks: a tick with writes {} ms at the middle, {} at most, {} ms in all; blocks a tick {} at most; the blocks lag the front by {} ticks at the middle, {} at 95 %, {} at most; the server's whole tick {} ms at the middle, {} at 95 %, {} at most",
                    of[0], (int) of[3], (int) of[1], of[2] > 0 ? ", half of the chunks unknown" : "", due.size(), f("%.1f", snapshot), f("%.0f", fields), bytes / 1_000_000, f("%.1f", busy.get() / 1e9), blocks,
                    f("%.1f", part(mine, .5)), f("%.1f", part(mine, 1)), f("%.0f", mine.longStream().sum() / 1e6), changed.longStream().max().orElse(0), (long) (part(lag, .5) * 1e6), (long) (part(lag, .95) * 1e6), (long) (part(lag, 1) * 1e6),
                    f("%.0f", part(whole, .5)), f("%.0f", part(whole, .95)), f("%.0f", part(whole, 1)));
            return true;
        }

        private static double part(LongArrayList l, double share) {
            long[] a = l.toLongArray();
            Arrays.sort(a);
            return a.length == 0 ? 0 : a[(int) Math.min(a.length - 1, share * a.length)] / 1e6;
        }
    }
}
