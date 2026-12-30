package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearStrikes;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.zip.DeflaterOutputStream;

/**
 * How soon the land a player looks at is burnt in the far picture after 20 kt 4.3 km away ({@link FarLods}). The land is written straight into region files, hills of 62 to 150 blocks over
 * the whole ring (the chunks of one height share their bytes), with the outage's requests for every chunk of it, as in a game. What is in sight is reckoned here from the hills themselves.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FarFirstGameTests {
    private static final int LOW = 60, STEP = 3, KINDS = 32;
    private static final int LIMIT = Integer.getInteger("incoming.farFirst.seconds", 300);

    private FarFirstGameTests() {}

    private static double wave(double x, double z, double length, int salt) {
        double u = x / length, v = z / length;
        int i = Mth.floor(u), j = Mth.floor(v);
        double fx = Mth.smoothstep(u - i), fz = Mth.smoothstep(v - j);
        return Mth.lerp2(fx, fz, knot(i, j, salt), knot(i + 1, j, salt), knot(i, j + 1, salt), knot(i + 1, j + 1, salt));
    }

    private static double knot(int i, int j, int salt) {
        return (Mth.murmurHash3Mixer(i * 73471 + j * 9176 + salt * 131) & 0xFFFF) / 65535.0;
    }

    /** The same hills round the burst wherever a run puts its platforms. */
    private static int midX, midZ;

    /** Kind of the chunk by the height of its ground. */
    private static int kind(int atX, int atZ) {
        int x = atX - midX, z = atZ - midZ;
        double h = .6 * wave(x, z, 90, 1) + .3 * wave(x, z, 34, 2) + .1 * wave(x, z, 11, 3);
        return Mth.clamp((int) ((h - .15) / .7 * KINDS), 0, KINDS - 1);
    }

    static int ground(int x, int z) {
        return LOW + STEP * kind(x, z);
    }

    /** A chunk of that height as the game saves it: rock with ores, dirt, turf, grass, a few trees. */
    private static byte[] saved(ServerLevel level, int kind) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DataOutputStream d = new DataOutputStream(new DeflaterOutputStream(out))) {
            NbtIo.write(ChunkSerializer.write(level, chunk(level, kind)), d);
        }
        return out.toByteArray();
    }

    /** What the light changes of a chunk's ground: turf, grass and the colour of the land. */
    private static long looks(net.minecraft.world.level.chunk.ChunkAccess chunk, int kind) {
        int top = LOW + STEP * kind, n = 0;
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int c = 0; c < 256; c++) {
            if (chunk.getBlockState(p.set(c & 15, top, c >> 4)).is(Blocks.GRASS_BLOCK)) n++;
            if (chunk.getBlockState(p.set(c & 15, top + 1, c >> 4)).is(Blocks.SHORT_GRASS)) n += 1000;
        }
        for (int c = 0; c < 16; c++) if (chunk.getNoiseBiome(c & 3, top >> 2, c >> 2).is(Biomes.PLAINS)) n += 1_000_000;
        return n;
    }

    private static LevelChunk chunk(ServerLevel level, int kind) {
        LevelChunk chunk = new LevelChunk(level, new ChunkPos(0, 0));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new LevelChunkSection(biomes);
            sections[i].fillBiomesFromNoise((x, y, z, s) -> biomes.getHolderOrThrow(Biomes.PLAINS), level.getChunkSource().randomState().sampler(), 0, 0, 0);
        }
        java.util.Random r = new java.util.Random(kind);
        BlockState[] rock = {Blocks.GRANITE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.COAL_ORE.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(),
                Blocks.GRAVEL.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState()};
        int top = LOW + STEP * kind;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            boolean tree = x % 7 == 3 && z % 6 == 2 && r.nextInt(3) == 0;
            for (int y = level.getMinBuildHeight(); y <= top + (tree ? 5 : 1); y++) {
                BlockState s = y > top ? tree ? y < top + 5 ? Blocks.OAK_LOG.defaultBlockState() : Blocks.OAK_LEAVES.defaultBlockState()
                        : r.nextInt(3) == 0 ? Blocks.SHORT_GRASS.defaultBlockState() : Blocks.AIR.defaultBlockState()
                        : y == top ? Blocks.GRASS_BLOCK.defaultBlockState() : y > top - 4 ? Blocks.DIRT.defaultBlockState()
                        : r.nextInt(12) == 0 ? rock[r.nextInt(rock.length)] : y < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
                sections[chunk.getSectionIndex(y)].setBlockState(x, y & 15, z, s, false);
            }
        }
        Heightmap.primeHeightmaps(chunk, ChunkStatus.FULL.heightmapsAfter());
        return chunk;
    }

    /** Region files of the land round {@code c}; chunks of one kind point at the same bytes. */
    private static void write(ServerLevel level, ChunkPos c, int reach) throws IOException {
        byte[] body;
        int[] at = new int[KINDS];
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int k = 0; k < KINDS; k++) {
                byte[] chunk = saved(level, k);
                int sectors = (chunk.length + 5 + 4095) / 4096;
                at[k] = (2 + out.size() / 4096) << 8 | sectors;
                ByteBuffer b = ByteBuffer.allocate(sectors * 4096);
                b.putInt(chunk.length + 1).put((byte) 2).put(chunk);
                out.write(b.array());
            }
            body = out.toByteArray();
        }
        Path folder = ua.zentix.incoming.util.RegionFiles.folder(level);
        Files.createDirectories(folder);
        int x0 = c.x - reach >> 5, x1 = c.x + reach >> 5, z0 = c.z - reach >> 5, z1 = c.z + reach >> 5;
        IntStream.rangeClosed(x0, x1).parallel().forEach(rx -> {
            for (int rz = z0; rz <= z1; rz++) {
                ByteBuffer b = ByteBuffer.allocate(8192 + body.length);
                for (int z = 0; z < 32; z++) for (int x = 0; x < 32; x++) b.putInt(at[kind((rx << 5) + x, (rz << 5) + z)]);
                b.position(8192);
                b.put(body);
                try {
                    Files.write(folder.resolve("r." + rx + "." + rz + ".mca"), b.array());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        });
        Incoming.LOG.info("FAR FIRST land written: {} regions of {} KB", (x1 - x0 + 1) * (z1 - z0 + 1), body.length >> 10);
    }

    /** Whether the ground of a chunk shows over all the hills between it and the eye. */
    static boolean seen(double eyeX, double eyeY, double eyeZ, int x, int z) {
        double tx = x + .5, tz = z + .5, ex = eyeX / 16, ez = eyeZ / 16, far = Math.hypot(tx - ex, tz - ez);
        double slope = (ground(x, z) + 1 - eyeY) / far;
        for (double s = 2; s < far - 1; s++) {
            int cx = Mth.floor(ex + (tx - ex) * s / far), cz = Mth.floor(ez + (tz - ez) * s / far);
            if ((ground(cx, cz) - eyeY) / s > slope) return false;
        }
        return true;
    }

    @GameTest(template = "range", timeoutTicks = 40_000, batch = "far_first", skyAccess = true, manualOnly = true)
    public static void landInSightIsBurntFirst(GameTestHelper h) throws IOException {
        ServerLevel level = h.getLevel();
        ChunkPos zero = new ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        ChunkPos hit = new ChunkPos(zero.x + 3000, zero.z + 40);
        midX = hit.x;
        midZ = hit.z;
        write(level, hit, 380);
        // the highest place within 300 blocks of a point 4.3 km from the burst
        ChunkPos eye = null;
        for (int x = -18; x <= 18; x++) for (int z = -18; z <= 18; z++) {
            ChunkPos p = new ChunkPos(hit.x - 268 + x, hit.z + z);
            if (eye == null || ground(p.x, p.z) > ground(eye.x, eye.z)) eye = p;
        }
        double ex = eye.getMiddleBlockX(), ey = ground(eye.x, eye.z) + 2.6, ez = eye.getMiddleBlockZ();
        Vec3 burst = new Vec3(hit.getMiddleBlockX(), ground(hit.x, hit.z) + 2, hit.getMiddleBlockZ());
        Detonation d = new Detonation(ua.zentix.incoming.nuclear.NuclearEvents.get(level).nextId(), burst, ground(hit.x, hit.z) + 1, 20, true, level.getGameTime(), 0, 0, 20_000, 7, 1f, false,
                (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED);
        double reach = RuinPlanner.scorchReach(d), skip = NuclearPrep.heavyRadius(d) + 16;
        float yaw = (float) Math.toDegrees(Math.atan2(-(burst.x - ex), burst.z - ez));
        // a screen 70 degrees high and 16:9: 102 degrees wide
        LongOpenHashSet view = new LongOpenHashSet(), ring = new LongOpenHashSet();
        for (int x = eye.x - FarLods.FAR_CHUNKS; x <= eye.x + FarLods.FAR_CHUNKS; x++) for (int z = eye.z - FarLods.FAR_CHUNKS; z <= eye.z + FarLods.FAR_CHUNKS; z++) {
            ChunkPos p = new ChunkPos(x, z);
            double from = NuclearPrep.horizontal(p, d);
            if (from <= skip || from > reach) continue;
            ring.add(p.toLong());
            double dx = p.getMiddleBlockX() - ex, dz = p.getMiddleBlockZ() - ez;
            double aside = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - yaw));
            if (aside < 51 && seen(ex, ey, ez, x, z)) view.add(p.toLong());
        }
        // of those only what the light changes is waited for, and only a copy that shows it counts
        long[] green = new long[KINDS];
        DiskShots.Read[] land = new DiskShots.Read[KINDS];
        for (int k = 0; k < KINDS; k++) {
            LevelChunk c = chunk(level, k);
            green[k] = looks(c, k);
            land[k] = DiskShots.parse(level, c.getPos(), ChunkSerializer.write(level, c));
        }
        RuinContext ctx = new RuinContext(level, d);
        int inView = view.size();
        view.removeIf((long c) -> {
            ChunkPos p = new ChunkPos(c);
            DiskShots.Read l = land[kind(p.x, p.z)];
            RuinPlan plan = RuinPlanner.scorch(ctx.scorchGrid(level, ChunkShot.fromDisk(new DiskShots.Read(p, l.minY(), l.states(), l.heights(), null, l.cured()), null, null), Blast.SERVER));
            return !plan.changesForTest();
        });
        Long2LongOpenHashMap came = new Long2LongOpenHashMap();
        RealTicks real = RealTicks.install();
        long[] from = {0};
        int[] twice = {0};
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap sent = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        DhUpdates.testSink(level, (l, chunk) -> {
            int kind = kind(chunk.getPos().x, chunk.getPos().z);
            // a copy with dark lamps may have come before the wave did
            if (from[0] == 0) return;
            if (sent.addTo(chunk.getPos().toLong(), 1) > 0) twice[0]++;
            if (looks(chunk, kind) != green[kind]) came.putIfAbsent(chunk.getPos().toLong(), System.nanoTime() - from[0]);
        });
        look(level, eye, ey, yaw);
        StrikeGameTests.afterTest(h, () -> {
            real.remove();
            DhUpdates.testSink(level, null);
            FarLods.testViewer(level, null);
            NuclearStrikes.resetForTest(level);
        });
        // the outage spreads from the burst outward within five seconds
        long[] dark = ring.toLongArray();
        it.unimi.dsi.fastutil.longs.LongArrays.quickSort(dark, (a, b) -> Double.compare(NuclearPrep.horizontal(new ChunkPos(a), d), NuclearPrep.horizontal(new ChunkPos(b), d)));
        int[] asked = {0};
        long[] waits = new long[LIMIT * 4 + 8];
        java.util.concurrent.atomic.AtomicInteger waited = new java.util.concurrent.atomic.AtomicInteger();
        long[] tick = {0, 0, 0};
        from[0] = System.nanoTime();
        FarLods.scorch(level, d, true);
        Incoming.LOG.info("FAR FIRST ring {} chunks, in sight {}, of them burnt {}", ring.size(), inView, view.size());
        h.assertTrue(view.size() > 1000, "the light burns nothing in sight: the check means nothing");
        ua.zentix.incoming.util.RegionFiles.present(ua.zentix.incoming.util.RegionFiles.folder(level), hit.x, hit.z);
        long[] stats0 = FarLods.get(level).stats();
        h.onEachTick(() -> {
            for (int end = Math.min(dark.length, asked[0] + dark.length / 100 + 1); asked[0] < end; asked[0]++) FarLods.request(level, dark[asked[0]], false);
            long now = System.nanoTime();
            // a player's own chunk asked for now: how long it waits for the disk
            if (level.getGameTime() % 5 == 0 && tick[0] < waits.length) {
                int n = (int) tick[0]++;
                level.getChunkSource().chunkMap.read(new ChunkPos(hit.x + 300 + n % 60, hit.z - 300 + n / 60)).thenRun(() -> {
                    waits[n] = System.nanoTime() - now;
                    waited.incrementAndGet();
                });
            }
            double s = (now - from[0]) / 1e9;
            if (s < tick[1] + 15) return;
            tick[1] += 15;
            long[] st = FarLods.get(level).stats();
            Incoming.LOG.info(String.format(Locale.ROOT, "FAR FIRST %.0f s: in sight %.1f %% of %d; burnt in the ring %.1f %% of %d; sent %d, scorched %d, unchanged %d, twice %d, reading %d, %d a tick; server tick %.2f ms", s,
                    100.0 * count(view, came), view.size(), 100.0 * count(ring, came), ring.size(), st[0] - stats0[0], st[9] - stats0[9], st[2] - stats0[2], twice[0], st[8], FarLods.get(level).paceForTest(),
                    level.getServer().getAverageTickTimeNanos() / 1e6));
            if (s < LIMIT && count(view, came) < .97) return;
            long[] of = Arrays.stream(waits).filter(w -> w > 0).sorted().toArray();
            Incoming.LOG.info(String.format(Locale.ROOT, "FAR FIRST result: 50 %% in sight after %.1f s, 90 %% after %.1f s; a player's chunk read: mean %.2f ms, median %.2f, 95 %% %.2f, 99 %% %.2f, worst %.2f (%d)",
                    after(view, came, .5), after(view, came, .9), Arrays.stream(of).average().orElse(0) / 1e6, of[of.length / 2] / 1e6, of[of.length * 95 / 100] / 1e6, of[of.length * 99 / 100] / 1e6,
                    of[of.length - 1] / 1e6, of.length));
            h.assertTrue(after(view, came, .9) <= 120, "90 % of the land in sight is burnt only after " + after(view, came, .9) + " s");
            h.succeed();
        });
    }

    private static void look(ServerLevel level, ChunkPos at, double y, float yaw) {
        double a = Math.toRadians(yaw);
        FarLods.testViewer(level, at, new FarOrder.Eye(at.getMiddleBlockX(), y, at.getMiddleBlockZ(), -Math.sin(a), Math.cos(a), false,
                FarOrder.near(at.getMiddleBlockX(), y, at.getMiddleBlockZ(), 160, (x, z) -> ground(x >> 4, z >> 4))));
    }

    private static double count(LongOpenHashSet of, Long2LongOpenHashMap came) {
        int n = 0;
        for (long c : of) if (came.containsKey(c)) n++;
        return n / (double) of.size();
    }

    /** Seconds until this share of them had come; the limit if it never did. */
    private static double after(LongOpenHashSet of, Long2LongOpenHashMap came, double share) {
        long[] t = of.longStream().filter(came::containsKey).map(came::get).sorted().toArray();
        int n = (int) Math.ceil(of.size() * share);
        return t.length < n ? 9999 : t[n - 1] / 1e9;
    }
}
