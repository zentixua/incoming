package ua.zentix.incoming.util;

import ua.zentix.world.Made;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.work.GiveWay;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongPredicate;

/**
 * World terrain survey without chunk loading — {@link Terrain.Source#DISK} and {@link Terrain.Source#GENERATOR}
 * for {@link Terrain.Allowed#RELIEF}: flight sees terrain along its entire path, not only ready chunks.
 * <ul>
 *   <li>In-memory unready chunk (awaiting unload, downgraded at visibility edge, {@link Terrain#inMemory}): its heightmap
 *   immediately, the same data that will go to disk.</li>
 *   <li>Disk chunk: its file's {@code Heightmaps} field, read by chunk I/O thread ({@code chunkScanner}, same
 *   as {@link DiskStatus#scan} headers), without parsing/loading the chunk. Also supplies not-yet-written data
 *   ({@code IOWorker.pendingWrites}); unloaded chunk writes enter its queue before subsequent reads.
 *   Only chunks with final blocks ({@link Made#blocksFinal}) in 1.18+ format qualify.</li>
 *   <li>Chunk absent/partially generated on disk: generator terrain ({@code ChunkGenerator.getBaseHeight}, no
 *   trees or structures, at least sea level), on a Minecraft background thread: grid nodes every {@link #GENERATOR_STEP}
 *   blocks; column uses maximum of its cell's four nodes. Upper estimate for smooth slopes, lower for
 *   forests (generator knows no crowns): approximation, not a map.</li>
 * </ul>
 * Tick waits for neither disk nor generator: first chunk query requests survey, returns null (“unknown yet”); answer
 * arrives at tick end ({@link #publish}). In-memory chunks answer themselves; on leaving memory ({@code ChunkEvent.Unload}),
 * leave their heightmap with the survey — same as disk data: no answer gap even for one tick, regardless of
 * when vanilla unloads them (in spare tick time), and old disk answers cannot replace it. An order lives while
 * flights keep asking for it ({@link #expire}). Per-world state,
 * unsaved ({@link ModAttachments#TERRAIN_SURVEY}).
 */
public final class TerrainSurvey {
    /** Generator terrain-node spacing, blocks: ~3 ms per node, average ~4 new nodes per chunk. */
    public static final int GENERATOR_STEP = 8;
    /**
     * Reads submitted to chunk I/O at once per world: same queue loads player chunks, so hundreds of reads
     * would delay them. Other requests wait in their own queue; admission drops none (otherwise neighboring flights
     * and disk speed would decide whose request is accepted), only an order nobody asks for any more expires.
     */
    public static final int MAX_READS = 64;
    /** Maximum queued requests (memory bound; expiry keeps a raid over unexplored land well below it). */
    static final int MAX_QUEUED = 8192;
    /** Generator chunks computed at once: one shared Minecraft thread, leaving others for worldgen; next starts immediately on completion. */
    static final int GENERATOR_WORKERS = 1;
    /**
     * Most that is held of each kind of map, in heights of two bytes, {@link Heights#weight}: 32 MB, some 50,000 chunks read from the disk or 180,000 made by the
     * generator (unloads occur without flights too; memory must be bounded from the start). It has to hold what a raid asks for, or each chunk is forgotten before
     * its next use and made again: 2550 drones from all sides need 130,000 at a time, which fit where nobody has been; over land read from the disk fewer do.
     */
    static final int MAX_HELD = 1 << 24;
    /** Ticks of unknown chunk after generator error; queries do not extend retry inhibition. */
    static final int RETRY_TICKS = 200;
    /** Forget chunks not queried for this many ticks. */
    static final int FORGET_TICKS = 6000;
    /**
     * Longest interval between a flight's repeated asks for a chunk it still needs: lookahead preorders run every
     * this many ticks ({@code StrikeProjectile.surveyAhead}), relief sensors every few ticks while the column is in their
     * corridor. Also the period of the expiry sweep ({@link #expire}).
     */
    public static final int RENEW_TICKS = 20;
    /**
     * An order not asked again for this many ticks is dropped before it is read or generated: no flight needs it any
     * more (it landed, or flew past the chunk). Three renew periods, so one late or skipped ask never drops a live need.
     */
    static final int LEASE_TICKS = 3 * RENEW_TICKS;
    /** Clear node memory when generator node count exceeds this (≈1.5 MB). */
    static final int MAX_POINTS = 65_536;

    /**
     * Known heightmaps: map kind → chunk → columns, last asked at the end. Not by {@code Long}: its hash of a chunk's number is x ^ z, the same for
     * whole diagonals, and a raid's chunks lay in a few long buckets.
     */
    private final Map<Heightmap.Types, Known> known = new EnumMap<>(Heightmap.Types.class);

    /** The maps of one kind; those not used for longest go first when there are too many. */
    private static final class Known {
        /** Chunks of a page's side, as a power of two: those of a flight's corridor lie side by side in one or two, a look at each goes nowhere else in memory. */
        private static final int PAGE = 5;

        private static final class Page {
            /** As {@link Heights#weight}: a reference has four bytes. */
            static final int WEIGHT = 2 << 2 * PAGE;
            final Heights[] at = new Heights[1 << 2 * PAGE];
            int filled;
        }

        /** By last use. */
        private final Long2ObjectLinkedOpenHashMap<Heights> maps = new Long2ObjectLinkedOpenHashMap<>();
        private final Long2ObjectOpenHashMap<Page> pages = new Long2ObjectOpenHashMap<>();
        private long lastKey;
        @Nullable
        private Page last;
        private int held;

        @Nullable
        private Page page(int x, int z) {
            long key = ChunkPos.asLong(x >> PAGE, z >> PAGE);
            if (last == null || lastKey != key) {
                last = pages.get(key);
                lastKey = key;
            }
            return last;
        }

        private static int in(int x, int z) {
            int mask = (1 << PAGE) - 1;
            return (z & mask) << PAGE | x & mask;
        }

        @Nullable
        Heights get(int x, int z) {
            Page page = page(x, z);
            return page == null ? null : page.at[in(x, z)];
        }

        /** In use at {@code now}: it goes behind all others, once in {@link #RENEW_TICKS} however many flights ask. */
        @Nullable
        Heights use(long chunk, long now) {
            Heights h = get(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
            if (h != null && now - h.used >= RENEW_TICKS) {
                h.used = now;
                maps.getAndMoveToLast(chunk);
            }
            return h;
        }

        void put(long chunk, Heights h) {
            remove(chunk);
            maps.putAndMoveToLast(chunk, h);
            int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
            Page page = page(x, z);
            if (page == null) {
                pages.put(lastKey, page = last = new Page());
                held += Page.WEIGHT;
            }
            page.at[in(x, z)] = h;
            page.filled++;
            held += h.weight();
            while (held > MAX_HELD) remove(maps.firstLongKey());
        }

        void remove(long chunk) {
            Heights old = maps.remove(chunk);
            if (old == null) return;
            held -= old.weight();
            int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
            Page page = page(x, z);
            page.at[in(x, z)] = null;
            if (--page.filled > 0) return;
            pages.remove(lastKey);
            held -= Page.WEIGHT;
            last = null;
        }

        /** Few at a time, every tick: a raid leaves a hundred thousand. */
        void forgetUnused(long since) {
            for (int i = 0; i < 128 && !maps.isEmpty() && maps.get(maps.firstLongKey()).used < since; i++) remove(maps.firstLongKey());
        }
    }

    /** Requested: map kind → chunk → request token, on the server thread; one taken out is not {@link Order#live} any more, and its answer is discarded. */
    private final Map<Heightmap.Types, Long2ObjectOpenHashMap<Order>> pending = new EnumMap<>(Heightmap.Types.class);
    /** Disk reads in flight (for {@link #settle}). */
    private final Queue<CompletableFuture<?>> reads = new ConcurrentLinkedQueue<>();
    /** Chunks without disk heightmaps awaiting generator (I/O enqueues, background thread computes, {@link #pump}). */
    private final Orders toGenerate = new Orders();
    /** Generator computations in flight (for {@link #settle}). */
    private final Queue<CompletableFuture<?>> generating = new ConcurrentLinkedQueue<>();
    private final AtomicInteger workers = new AtomicInteger();
    private final AtomicInteger reading = new AtomicInteger();
    /** Requests awaiting read (server thread): sensor queries first, preorders afterward. */
    private final Orders toRead = new Orders();

    /**
     * Tagged chunk request (awaiting read or generator). {@code asked}: game tick of the latest query or preorder for
     * it, renewed by every repeat ({@link #order}); orders without demand for {@link #LEASE_TICKS} expire.
     */
    static final class Order {
        final Heightmap.Types type;
        final long chunk;
        volatile boolean urgent;
        volatile long asked;
        /** Still wanted ({@link #pending} holds it); read by the threads of the disk and the generator. */
        volatile boolean live = true;

        Order(Heightmap.Types type, long chunk, boolean urgent, long asked) {
            this.type = type;
            this.chunk = chunk;
            this.urgent = urgent;
            this.asked = asked;
        }
    }

    /**
     * Two FIFOs with promotion of already waiting requests; I/O and generator threads also access the queue. FIFO by
     * first ask: a waiting order unasked for a lease is dropped ({@link #expire}), and among those still asked the
     * oldest is the one its flight has been nearest to longest (a chunk enters the lookahead far ahead and is asked
     * until the flight passes it).
     */
    static final class Orders {
        private final Map<Order, Order> urgent = new LinkedHashMap<>(), later = new LinkedHashMap<>();

        synchronized boolean add(Order o) {
            if (urgent.containsKey(o) || later.containsKey(o)) return true;
            if (size() >= MAX_QUEUED) return false;
            (o.urgent ? urgent : later).put(o, o);
            return true;
        }

        synchronized void promote(Order o) {
            o.urgent = true;
            if (later.remove(o) != null) urgent.put(o, o);
        }

        synchronized void remove(Order o) {
            urgent.remove(o);
            later.remove(o);
        }

        synchronized Order poll() {
            Map<Order, Order> q = urgent.isEmpty() ? later : urgent;
            var i = q.keySet().iterator();
            if (!i.hasNext()) return null;
            Order o = i.next();
            i.remove();
            return o;
        }

        /** Remove and return waiting orders last asked before {@code before}. */
        synchronized List<Order> expire(long before) {
            List<Order> gone = new ArrayList<>();
            for (Map<Order, Order> q : List.of(urgent, later))
                q.keySet().removeIf(o -> {
                    if (o.asked >= before) return false;
                    gone.add(o);
                    return true;
                });
            return gone;
        }

        synchronized int size() {
            return urgent.size() + later.size();
        }

        synchronized boolean isEmpty() {
            return size() == 0;
        }
    }
    private final java.util.Set<Heightmap.Types> asked = java.util.EnumSet.of(Heightmap.Types.MOTION_BLOCKING);
    /** Generator terrain nodes: (x / step, z / step) → first air. */
    private final Map<Long, Integer> points = new ConcurrentHashMap<>();

    /** For {@link ModAttachments#TERRAIN_SURVEY}. */
    public TerrainSurvey() {
        for (Heightmap.Types t : Heightmap.Types.values()) {
            known.put(t, new Known());
            pending.put(t, new Long2ObjectOpenHashMap<>());
        }
    }

    public static TerrainSurvey get(ServerLevel level) {
        return level.getData(ModAttachments.TERRAIN_SURVEY);
    }

    /**
     * First air in chunk columns and its source; {@code used} is last query tick. Null {@code y}: disk chunk
     * has final blocks but no usable heightmap (pre-1.18 format or length mismatching world height): unknown terrain,
     * generator unsuitable — world built by another generator or changed since.
     */
    static final class Heights implements Relief.Chunk {
        /** By squares of the same height: a column each from a chunk's own map, {@link #GENERATOR_STEP} blocks wide from the generator. */
        @Nullable
        private final short[] y;
        /** Of a square's side, as a power of two. */
        private final int shift;
        private final int top;
        final Terrain.Source source;
        long used;
        private long retryAt = Long.MAX_VALUE;

        /** @param y 256 columns or fewer squares, x + side · z */
        Heights(@Nullable int[] y, Terrain.Source source, long used) {
            this.source = source;
            this.used = used;
            int top = Integer.MIN_VALUE;
            if (y == null) {
                this.y = null;
                shift = 0;
            } else {
                this.y = new short[y.length];
                for (int i = 0; i < y.length; i++) {
                    this.y[i] = (short) y[i];
                    top = Math.max(top, y[i]);
                }
                shift = 4 - Integer.numberOfTrailingZeros(y.length) / 2;
            }
            this.top = top;
        }

        boolean known() {
            return y != null;
        }

        /** What it holds, in heights of two bytes; the objects and the table round them are some 64 more. */
        int weight() {
            return 64 + (y == null ? 0 : y.length);
        }

        @Override
        public int applyAsInt(int x, int z) {
            return y[(x & 15) >> shift | (z & 15) >> shift << 4 - shift];
        }

        @Override
        public int top() {
            return top;
        }
    }

    /** Background-thread request answer: publish to known maps at world-tick end ({@link #publish}). */
    private record Answer(Order order, Heights heights, boolean retry) {}

    /** Answers received since previous tick end. */
    private final Queue<Answer> answers = new ConcurrentLinkedQueue<>();

    /**
     * Survey column surface (first air above {@code type} heightmap); null if still unknown (survey
     * requested). {@link Terrain#estimate} reads ready chunks itself before survey. Server thread only; no chunk loading.
     */
    @Nullable
    public Terrain.Surface at(ServerLevel level, Heightmap.Types type, int x, int z) {
        Terrain.View view = view(level, type, x >> 4, z >> 4);
        return view == null ? null : view.at(x, z);
    }

    /** The same sources and requests as {@link #at}, without resolving the chunk or creating Surface per column. */
    @Nullable
    Terrain.View view(ServerLevel level, Heightmap.Types type, int cx, int cz) {
        long chunk = ChunkPos.asLong(cx, cz);
        if (level.dimensionType().hasCeiling()) return null;
        if (!asked.contains(type)) asked.add(type);
        LevelChunk memory = Terrain.inMemory(level, chunk);
        if (memory != null) return new Terrain.View((x, z) -> memory.getHeight(type, x & 15, z & 15) + 1, Terrain.Source.DISK);
        Heights h = cached(type, chunk, level.getGameTime());
        if (h != null) return h.known() ? new Terrain.View(h, h.source) : null;
        request(level, type, chunk, true);
        return null;
    }

    /**
     * What the survey holds of a chunk, or null. It holds none of a chunk in memory: the map is forgotten as the chunk comes ({@link #onChunkLoad}) and given
     * back as it goes ({@link #onChunkUnload}), so an answer here needs no look into the game's own tables. Server thread only.
     */
    @Nullable
    Relief.Chunk held(Heightmap.Types type, int cx, int cz, long now) {
        Heights h = cached(type, ChunkPos.asLong(cx, cz), now);
        return h != null && h.known() ? h : null;
    }

    /**
     * Preorder chunks along horizontal segment {@code from → to} (plus one neighbor on each side:
     * corridor over path is wider than a line), so answers are ready when projectile arrives. Server thread only.
     */
    public void ahead(ServerLevel level, Heightmap.Types type, Vec3 from, Vec3 to) {
        if (level.dimensionType().hasCeiling()) return;
        long now = level.getGameTime();
        corridor(from, to, (cx, cz) -> {
            long c = ChunkPos.asLong(cx, cz);
            // the game's own tables last: a swarm asks for the same chunks over and over
            if (!settled(type, cx, cz, now) && !Terrain.ready(level, cx, cz) && Terrain.inMemory(level, c) == null) order(type, c, false, now);
        });
        submit(level, MAX_READS);
    }

    /** A preorder of this chunk has nothing to do: its map is held, it is ordered already (the order is renewed), or no preorder is taken now. */
    boolean settled(Heightmap.Types type, int cx, int cz, long now) {
        if (known.get(type).get(cx, cz) != null) return true;
        Order waiting = pending.get(type).get(ChunkPos.asLong(cx, cz));
        if (waiting == null) return pendingCount() >= MAX_QUEUED / 2;
        waiting.asked = now;
        return true;
    }

    /** A chunk of the {@link #corridor}. */
    @FunctionalInterface
    interface Each {
        void at(int chunkX, int chunkZ);
    }

    /** Chunks along {@code from → to} and their neighbours, in order: at each step only those the step before did not have. */
    static void corridor(Vec3 from, Vec3 to, Each each) {
        ChunkPos[] was = {null};
        GridWalk.walk(from.x, from.z, to.x, to.z, 16, (cx, cz) -> {
            for (int x = cx - 1; x <= cx + 1; x++)
                for (int z = cz - 1; z <= cz + 1; z++) if (was[0] == null || was[0].getChessboardDistance(x, z) > 1) each.at(x, z);
            was[0] = new ChunkPos(cx, cz);
            return true;
        });
    }

    private void request(ServerLevel level, Heightmap.Types type, long chunk, boolean urgent) {
        order(type, chunk, urgent, level.getGameTime());
        submit(level, MAX_READS);
    }

    /**
     * One live request per chunk and map kind; total limit includes waiting for generator answer. A repeat renews the
     * order's lease ({@link #LEASE_TICKS}).
     */
    @Nullable
    Order order(Heightmap.Types type, long chunk, boolean urgent, long now) {
        Long2ObjectOpenHashMap<Order> waiting = pending.get(type);
        Order existing = waiting.get(chunk);
        if (existing != null) {
            if (existing.asked != now) existing.asked = now;
            // once is enough: wherever it waits next, it goes among the urgent ones by itself
            if (urgent && !existing.urgent) {
                toRead.promote(existing);
                toGenerate.promote(existing);
            }
            return existing;
        }
        // Half the slots reserved for sensor queries: preorders cannot displace a newly needed column.
        if (pendingCount() >= (urgent ? MAX_QUEUED : MAX_QUEUED / 2)) return null;
        Order order = new Order(type, chunk, urgent, now);
        waiting.put(chunk, order);
        toRead.add(order);
        return order;
    }

    @Nullable
    Heights cached(Heightmap.Types type, long chunk, long now) {
        Heights h = known.get(type).use(chunk, now);
        if (h != null && now >= h.retryAt) {
            forget(chunk);
            return null;
        }
        return h;
    }

    /** Takes an order out, if it is still wanted (server thread). */
    private boolean drop(Order o) {
        if (!o.live) return false;
        o.live = false;
        pending.get(o.type).remove(o.chunk);
        return true;
    }

    /** Submit queued requests to I/O while fewer than {@code limit} reads are in flight (server thread). */
    private void submit(ServerLevel level, int limit) {
        while (reading.get() < limit) {
            Order o = toRead.poll();
            if (o == null) return;
            if (o.live) read(level, o);
        }
    }

    private void read(ServerLevel level, Order o) {
        reading.incrementAndGet();
        CollectFields fields = DiskStatus.fields(new FieldSelector(HEIGHTMAPS, LongArrayTag.TYPE, o.type.getSerializationKey()));
        int minY = level.getMinBuildHeight(), height = level.getHeight();
        ChunkPos at = new ChunkPos(o.chunk);
        // never-saved region: absent, without creating its file
        CompletableFuture<Void> scan = RegionFiles.present(RegionFiles.folder(level), at.x, at.z)
                ? level.getChunkSource().chunkMap.chunkScanner().scanChunk(at, fields) : CompletableFuture.completedFuture(null);
        reads.add(scan.handle((v, e) -> {
            reading.decrementAndGet();
            CompoundTag tag = e == null && fields.getResult() instanceof CompoundTag t ? t : null;
            int[] y = tag == null ? null : decode(tag, o.type, minY, height);
            if (y != null) {
                finish(o, y, Terrain.Source.DISK, false);
            } else if (e != null) {
                // Read failure does not prove chunk absence: generator could invent terrain for someone else's world.
                finish(o, null, Terrain.Source.UNKNOWN, true);
                Incoming.LOG.warn("Terrain survey: reading chunk {} failed", new ChunkPos(o.chunk), e);
            } else if (tag != null && Made.of(tag).blocksFinal()) {
                finish(o, null, Terrain.Source.UNKNOWN, false);
            } else if (o.live) {
                if (toGenerate.add(o)) pump(level);
                else finish(o, null, Terrain.Source.UNKNOWN, true);
            }
            return null;
        }));
    }

    /** Heightmap field in chunk file ({@code ChunkSerializer.HEIGHTMAPS_TAG}). */
    private static final String HEIGHTMAPS = "Heightmaps";

    /**
     * Request answer (any thread) goes to queue: world-tick end publishes it to known maps ({@link #publish}). Otherwise
     * a mid-tick answer would reach one sensor-corridor column but not its same-chunk neighbor, making flight depend
     * on disk speed.
     */
    void finish(Order o, @Nullable int[] y, Terrain.Source source, boolean retry) {
        answers.add(new Answer(o, new Heights(y, source, 0), retry));
    }

    /**
     * Answers become visible together at tick end; old requests cannot replace a departing chunk's map, nor does one stay for a chunk in memory
     * ({@code loaded}): that reads its own heights, and {@link #held} is asked before them.
     */
    void publish(long now, LongPredicate loaded) {
        for (Answer a; (a = answers.poll()) != null; ) {
            Order o = a.order;
            if (!drop(o) || loaded.test(o.chunk)) continue;
            a.heights.used = now;
            if (a.retry) a.heights.retryAt = now + RETRY_TICKS;
            remember(o.type, o.chunk, a.heights);
        }
    }

    void remember(Heightmap.Types type, long chunk, Heights h) {
        known.get(type).put(chunk, h);
    }

    /**
     * First air in 256 columns from chunk-file fields ({@link DiskStatus#fields} and {@code type} heightmap); null if
     * map absent/untrustworthy: nonfinal blocks, pre-1.18 format (heights relative to a different world bottom), length
     * mismatching world height. Packing like {@code Heightmap}: {@code ceil(log2(world height + 1))} bits per column, value:
     * first air minus world bottom, column {@code x + 16 z}.
     */
    @Nullable
    static int[] decode(CompoundTag tag, Heightmap.Types type, int minY, int worldHeight) {
        if (!Made.of(tag).blocksFinal() || tag.contains("Level", Tag.TAG_COMPOUND)) return null;
        CompoundTag maps = tag.getCompound(HEIGHTMAPS);
        if (!maps.contains(type.getSerializationKey(), Tag.TAG_LONG_ARRAY)) return null;
        SimpleBitStorage storage;
        try {
            storage = new SimpleBitStorage(Mth.ceillog2(worldHeight + 1), 256, maps.getLongArray(type.getSerializationKey()));
        } catch (SimpleBitStorage.InitializationException e) {
            return null;
        }
        int[] y = new int[256];
        for (int i = 0; i < 256; i++) y[i] = storage.get(i) + minY;
        return y;
    }

    /**
     * Generator for chunks without disk heightmaps: at most {@link #GENERATOR_WORKERS} at once; next starts immediately
     * after previous completion (from any thread). While the server's thread waits for a chunk none starts in a world where we hold areas ({@link GiveWay}): the thread is the one that
     * makes it; the next world tick goes on.
     */
    private void pump(ServerLevel level) {
        while (!toGenerate.isEmpty()) {
            int w = workers.get();
            if (w >= GENERATOR_WORKERS || GiveWay.waiting(level)) return;
            if (!workers.compareAndSet(w, w + 1)) continue;
            Order job = toGenerate.poll();
            if (job == null) {
                workers.decrementAndGet();
                return;
            }
            if (!job.live) {
                workers.decrementAndGet();
                continue;
            }
            generating.add(CompletableFuture.supplyAsync(() -> generate(level, job.chunk), Util.backgroundExecutor()).handle((y, e) -> {
                // Enqueue answer before freeing worker: settle cannot miss an unpublished result.
                if (job.live) {
                    if (y != null) finish(job, y, Terrain.Source.GENERATOR, false);
                    else {
                        finish(job, null, Terrain.Source.UNKNOWN, true);
                        Incoming.LOG.warn("Terrain survey: generator relief for chunk {} failed; retry in {} ticks", new ChunkPos(job.chunk), RETRY_TICKS, e);
                    }
                }
                workers.decrementAndGet();
                pump(level);
                return null;
            }));
        }
    }

    /** World-tick end: publish incoming answers to known maps ({@link #publish}), forget old data. */
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.hasData(ModAttachments.TERRAIN_SURVEY)) return;
        TerrainSurvey s = get(level);
        s.reads.removeIf(CompletableFuture::isDone);
        s.generating.removeIf(CompletableFuture::isDone);
        long now = level.getGameTime();
        s.publish(now, c -> Terrain.inMemory(level, c) != null);
        if (now % RENEW_TICKS == 0) s.expire(now);
        s.submit(level, MAX_READS);
        s.pump(level);
        for (Known k : s.known.values()) k.forgetUnused(now - FORGET_TICKS);
        if (now % 1200 == 0) {
            if (s.points.size() > MAX_POINTS) s.points.clear();
        }
    }

    /**
     * Drop waiting orders nobody asked for in {@link #LEASE_TICKS} (server thread): the flights that wanted them landed
     * or flew on, so reading or generating them would only delay the chunks flights still ask for. Orders already being
     * read or generated finish (at most {@link #MAX_READS} reads and {@link #GENERATOR_WORKERS} chunks); a later ask
     * orders the chunk again.
     */
    void expire(long now) {
        long before = now - LEASE_TICKS;
        for (Orders q : List.of(toRead, toGenerate))
            for (Order o : q.expire(before)) drop(o);
    }

    /**
     * Generator terrain in chunk columns: {@link #GENERATOR_STEP} grid nodes at corners and side midpoints (shared with
     * neighboring chunks via node cache); a cell has the height of its largest node. Background thread.
     */
    int[] generate(ServerLevel level, long chunk) {
        return cells(ChunkPos.getX(chunk) << 4, ChunkPos.getZ(chunk) << 4, (x, z) -> point(level, x, z));
    }

    /** Cells of the chunk at {@code x0, z0}, x first, using {@code node(x, z)}: largest of a cell's four nodes. */
    static int[] cells(int x0, int z0, java.util.function.IntBinaryOperator nodeAt) {
        int n = 16 / GENERATOR_STEP + 1;
        int[] node = new int[n * n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) node[i + j * n] = nodeAt.applyAsInt(x0 + i * GENERATOR_STEP, z0 + j * GENERATOR_STEP);
        int[] y = new int[(n - 1) * (n - 1)];
        for (int i = 0; i < n - 1; i++)
            for (int j = 0; j < n - 1; j++)
                y[i + j * (n - 1)] = Math.max(Math.max(node[i + j * n], node[i + 1 + j * n]), Math.max(node[i + (j + 1) * n], node[i + 1 + (j + 1) * n]));
        return y;
    }

    /** Generator terrain node: first air at least at sea level, like {@link Terrain.Source#GENERATOR}. */
    private int point(ServerLevel level, int x, int z) {
        long key = ChunkPos.asLong(Math.floorDiv(x, GENERATOR_STEP), Math.floorDiv(z, GENERATOR_STEP));
        Integer y = points.get(key);
        if (y != null) return y;
        ChunkGenerator g = level.getChunkSource().getGenerator();
        int v = Math.max(g.getSeaLevel(), g.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState()));
        points.put(key, v);
        return v;
    }

    /**
     * Chunk leaves memory before save: always leaves a ready MOTION_BLOCKING map, even without prior flights.
     * Cancel all old requests regardless of chunk completeness or map presence; late answers cannot revive them.
     * Read only already computed maps of full chunks, without modifying departing chunk. Memory capped at {@link #MAX_HELD}.
     */
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        TerrainSurvey s = get(level);
        ChunkAccess chunk = event.getChunk();
        long now = level.getGameTime(), pos = chunk.getPos().toLong();
        s.invalidate(pos);
        if (level.dimensionType().hasCeiling() || !(chunk instanceof LevelChunk)) return;
        for (Heightmap.Types type : s.asked) {
            if (!chunk.hasPrimedHeightmap(type)) continue;
            int[] y = new int[256];
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) y[x + z * 16] = chunk.getHeight(type, x, z) + 1;
            s.remember(type, pos, new Heights(y, Terrain.Source.DISK, now));
        }
    }

    /** Fresh in-memory chunk is more accurate than all old answers or file requests. */
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(ModAttachments.TERRAIN_SURVEY))
            get(level).invalidate(event.getChunk().getPos().toLong());
    }

    void invalidate(long chunk) {
        forget(chunk);
        for (Long2ObjectOpenHashMap<Order> m : pending.values()) {
            Order o = m.get(chunk);
            if (o != null) {
                drop(o);
                toRead.remove(o);
                toGenerate.remove(o);
            }
        }
    }

    /**
     * Await all world requests on this thread (GameTest flight scenarios: answer in request tick, regardless of disk
     * timing, otherwise flight would diverge from baseline). Not called in game.
     */
    public static void settle(ServerLevel level) {
        if (!level.hasData(ModAttachments.TERRAIN_SURVEY)) return;
        TerrainSurvey s = get(level);
        while (true) {
            s.submit(level, Integer.MAX_VALUE);
            List<CompletableFuture<?>> wait = new ArrayList<>(s.reads);
            wait.addAll(s.generating);
            for (CompletableFuture<?> f : wait) f.join();
            s.reads.removeAll(wait);
            s.generating.removeAll(wait);
            Order job = s.toGenerate.poll();
            if (job == null && s.reads.isEmpty() && s.generating.isEmpty() && s.toRead.isEmpty() && s.workers.get() == 0) {
                s.publish(level.getGameTime(), c -> Terrain.inMemory(level, c) != null);
                return;
            }
            if (job != null && job.live) {
                try {
                    s.finish(job, s.generate(level, job.chunk), Terrain.Source.GENERATOR, false);
                } catch (RuntimeException e) {
                    s.finish(job, null, Terrain.Source.UNKNOWN, true);
                }
            }
        }
    }

    /**
     * Forget chunk (GameTest: unloaded chunk left its map with survey, but check queries disk file). Not called
     * in game.
     */
    public void forget(long chunk) {
        for (Known k : known.values()) k.remove(chunk);
    }

    /** Requests in flight (GameTest). */
    public int pendingCount() {
        int n = 0;
        for (Long2ObjectOpenHashMap<Order> m : pending.values()) n += m.size();
        return n;
    }
}
