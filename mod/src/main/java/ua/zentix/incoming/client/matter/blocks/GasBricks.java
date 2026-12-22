package ua.zentix.incoming.client.matter.blocks;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Bricks of gas cells on request ({@link BrickCells}: 16³ cells of 2^level blocks, 4 bytes a cell). Ask for a brick, call
 * {@link #update} every frame, read its bytes when they are there; a changed block rebuilds the asked bricks around it.
 * <p>
 * The game thread only copies block palettes, nearest brick first within the frame's budget; everything else runs on one
 * worker in the order sent, so a brick is assembled only after the sections it was sent with. What the worker holds is
 * exactly what {@link #sent} lists: a changed section leaves the list, is copied again and replaces the old one, and the
 * old bytes serve until the new ones arrive. The worker's queue is kept short ({@link #BACKLOG}): a broken wall never waits
 * behind a town being read for the first time.
 * <p>
 * An absent chunk is solid up to the ground the client knows there and is read again when it arrives; sections read from
 * blocks keep them when their chunk leaves ({@link #grounded} tells the two apart). All methods on the game thread.
 */
public final class GasBricks {
    /** Cell sizes 1, 2, 4, 8, 16, 32 blocks. */
    public static final int LEVELS = CellPyramid.LEVELS;
    /** Block sections and assemblies queued on the worker at most, in mixed sections (~20 ms: a changed brick passes within a tick). */
    static final int BACKLOG = 192;
    /** A brick's assembly counts in {@link #BACKLOG} as this many sections. */
    private static final int ASSEMBLY = 4;

    /** An asked brick. Position in bricks of its level: it covers blocks [x · side, (x + 1) · side), side = 16 · 2^level. */
    public static final class Brick {
        private final int level, x, y, z;
        /** Columns of the first pass already sent, and sections to send again since. */
        private int cursor;
        private final LongArrayList again = new LongArrayList();
        private boolean assembling, stale = true;
        @Nullable
        private byte[] cells;
        private int version;

        private Brick(int level, int x, int y, int z) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int level() { return level; }
        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }

        /** Cell bytes, x fastest, then y, then z; null until first read. Never written after, may be shared: do not write. */
        @Nullable
        public byte[] cells() { return cells; }

        /** Grows with every new {@link #cells}; 0 before the first. */
        public int version() { return version; }
    }

    private record Built(Brick brick, @Nullable byte[] cells) {}

    private record Sent(int level, long key, SectionBlocks blocks, boolean mixed) {}

    private record Leaving(Brick brick, int[] cursor) {}

    private final BlockSource source;
    /** World sections [min, max). */
    private final int min, max;
    private final Executor worker;
    private final LongSupplier clock;
    private final List<Long2ObjectOpenHashMap<Brick>> bricks = new ArrayList<>();
    /** Sections sent to the worker as they are now, per level 0 to 4 (level 5 joins sections of level 4). */
    private final List<Columns> sent = new ArrayList<>();
    /** Sections changed since they were sent and not sent again: the worker still holds the old ones. */
    private final LongOpenHashSet[] outdated = new LongOpenHashSet[LEVELS - 1];
    private final LongOpenHashSet changedSections = new LongOpenHashSet(), changedColumns = new LongOpenHashSet();
    /** Columns read by their ground, with the heights used. */
    private final Long2ObjectOpenHashMap<int[]> grounds = new Long2ObjectOpenHashMap<>();
    /** Sections, sent or outdated, that the worker holds as ground, not as blocks. */
    private final List<Columns> grounded = new ArrayList<>();
    /** Columns of {@link #grounds} whose ground is to be looked at again, a few a frame. */
    private final LongLinkedOpenHashSet groundsToCheck = new LongLinkedOpenHashSet();
    private final ArrayDeque<Leaving> leaving = new ArrayDeque<>();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    private final AtomicInteger backlog = new AtomicInteger();
    private final Cells cells;
    /** Sections read and not yet handed over. */
    private final List<Sent> outbox = new ArrayList<>();
    private long[] order = new long[64];
    private Brick[] waiting = new Brick[64];
    private int asked;

    /** A set of sections by chunk column: one lookup serves a whole column. */
    private final class Columns {
        private final Long2ObjectOpenHashMap<long[]> columns = new Long2ObjectOpenHashMap<>();

        /** The column's bits, one a section from the world's bottom; created when absent. */
        long[] column(int x, int z) {
            return columns.computeIfAbsent(key(x, 0, z), k -> new long[(max - min + 63) / 64]);
        }

        boolean has(long section) {
            long[] c = columns.get(key(x(section), 0, z(section)));
            int i = y(section) - min;
            return c != null && i >= 0 && i < max - min && (c[i >> 6] >> i & 1) != 0;
        }

        boolean remove(long section) {
            if (!has(section)) return false;
            int i = y(section) - min;
            long at = key(x(section), 0, z(section));
            long[] c = columns.get(at);
            c[i >> 6] &= ~(1L << i);
            for (long word : c) if (word != 0) return true;
            columns.remove(at);
            return true;
        }
    }

    /** Marks section {@code y} in a column of {@link Columns}; false when it was there. */
    private boolean mark(long[] column, int y) {
        int i = y - min;
        if ((column[i >> 6] >> i & 1) != 0) return false;
        column[i >> 6] |= 1L << i;
        return true;
    }

    /** What the worker holds: touched only by its tasks. */
    private final class Cells {
        /** Units by chunk column, from the world's bottom; null is open air. */
        private final List<Long2ObjectOpenHashMap<GasUnit[]>> sections = new ArrayList<>();
        /** Joined 32³ cells, dropped with any of their sections. */
        private final Long2ObjectOpenHashMap<GasUnit> joined = new Long2ObjectOpenHashMap<>();
        private final CellPyramid pyramid = new CellPyramid();
        private ShapeTable shapes = new ShapeTable();
        private final short[] blocks = new short[4096];

        private Cells() {
            for (int l = 0; l < LEVELS - 1; l++) sections.add(new Long2ObjectOpenHashMap<>());
        }

        void put(int level, long key, SectionBlocks from) {
            GasUnit u;
            if (from == SectionBlocks.OPEN) u = GasUnit.open(level);
            else if (from == SectionBlocks.CLOSED) u = GasUnit.closed(level);
            else {
                long t = System.nanoTime();
                try {
                    from.shapes(shapes, blocks);
                    u = pyramid.section(blocks, shapes, level);
                } catch (RuntimeException | Error e) {
                    // the section stays open air, the rest goes on
                    Incoming.LOG.warn("Gas cells of section {} {} {} failed", x(key), y(key), z(key), e);
                    u = GasUnit.open(level);
                }
                stats.section(level, System.nanoTime() - t);
            }
            store(level, key, u == GasUnit.open(level) ? null : u);
        }

        /** Replaces a section's unit; null, open air, is what an absent one reads as. */
        void store(int level, long key, @Nullable GasUnit u) {
            if (level == 4) unjoin(key);
            var held = sections.get(level);
            long at = key(x(key), 0, z(key));
            GasUnit[] column = held.get(at);
            if (column == null) {
                if (u == null) return;
                held.put(at, column = new GasUnit[max - min]);
            }
            stats.held(u, column[y(key) - min]);
            column[y(key) - min] = u;
            if (u != null) return;
            for (GasUnit left : column) if (left != null) return;
            held.remove(at);
        }

        private void unjoin(long key) {
            stats.held(null, joined.remove(key(x(key) >> 1, y(key) >> 1, z(key) >> 1)));
        }

        private GasUnit section(int level, int x, int y, int z) {
            if (y < min) return GasUnit.closed(level);
            if (y >= max) return GasUnit.open(level);
            GasUnit[] column = sections.get(level).get(key(x, 0, z));
            return column == null || column[y - min] == null ? GasUnit.open(level) : column[y - min];
        }

        private GasUnit joined(int x, int y, int z) {
            if (y * 2 + 1 < min) return GasUnit.closed(5);
            if (y * 2 >= max) return GasUnit.open(5);
            long key = key(x, y, z);
            GasUnit u = joined.get(key);
            if (u != null) return u;
            GasUnit[] eight = new GasUnit[8];
            for (int i = 0; i < 8; i++) eight[i] = section(4, x * 2 + (i & 1), y * 2 + (i >> 1 & 1), z * 2 + (i >> 2));
            u = CellPyramid.join(eight);
            // open air is not kept: nothing of it is held that would drop it later
            if (u == GasUnit.open(5)) return u;
            stats.held(u, joined.put(key, u));
            return u;
        }

        byte[] brick(Brick b) {
            int n = BrickCells.units(b.level), x0 = b.x * n, y0 = b.y * n, z0 = b.z * n;
            return BrickCells.of(b.level, b.level == 5 ? (x, y, z) -> joined(x0 + x, y0 + y, z0 + z)
                    : (x, y, z) -> section(b.level, x0 + x, y0 + y, z0 + z));
        }
    }

    private final Stats stats = new Stats();

    /** Counters for the readout; written on both threads, read as a snapshot. */
    public static final class Stats {
        private final long[] sections = new long[LEVELS], sectionNanos = new long[LEVELS], assembled = new long[LEVELS],
                assembleNanos = new long[LEVELS];
        private long copied, sentUniform, updateNanos, worstUpdateNanos, unitBytes;

        private synchronized void section(int level, long nanos) {
            sections[level]++;
            sectionNanos[level] += nanos;
        }

        private synchronized void assembled(int level, long nanos) {
            assembled[level]++;
            assembleNanos[level] += nanos;
        }

        private synchronized void held(@Nullable GasUnit now, @Nullable GasUnit before) {
            if (now != null) unitBytes += now.bytes();
            if (before != null) unitBytes -= before.bytes();
        }

        private synchronized void update(long nanos) {
            updateNanos += nanos;
            worstUpdateNanos = Math.max(worstUpdateNanos, nanos);
        }

        /** One line per level: mixed sections computed and bricks assembled, with their mean cost on the worker (h=32 joins sections of h=16). */
        public synchronized String describe() {
            StringBuilder s = new StringBuilder(String.format(java.util.Locale.ROOT,
                    "sections copied %d, uniform %d; game thread %.1f ms in all, worst update %.2f ms; section cells %.1f MB",
                    copied, sentUniform, updateNanos / 1e6, worstUpdateNanos / 1e6, unitBytes / 1048576.0));
            for (int l = 0; l < LEVELS; l++) {
                if (assembled[l] == 0 && sections[l] == 0) continue;
                s.append(String.format(java.util.Locale.ROOT, "; h=%d: %d bricks %.3f ms each, %d sections %.3f ms each", 1 << l, assembled[l],
                        assembleNanos[l] / 1e6 / Math.max(1, assembled[l]), sections[l], sectionNanos[l] / 1e6 / Math.max(1, sections[l])));
            }
            return s.toString();
        }

        /** Starts counting anew (what is held stays counted). */
        public synchronized void reset() {
            for (long[] a : new long[][]{sections, sectionNanos, assembled, assembleNanos}) Arrays.fill(a, 0);
            copied = sentUniform = updateNanos = worstUpdateNanos = 0;
        }
    }

    /** {@code worker} runs tasks one at a time in order. */
    GasBricks(BlockSource source, Executor worker, LongSupplier clock) {
        this.source = source;
        min = source.minSection();
        max = source.maxSection();
        this.worker = worker;
        this.clock = clock;
        for (int l = 0; l < LEVELS; l++) bricks.add(new Long2ObjectOpenHashMap<>());
        for (int l = 0; l < LEVELS - 1; l++) {
            sent.add(new Columns());
            grounded.add(new Columns());
            outdated[l] = new LongOpenHashSet();
        }
        cells = new Cells();
    }

    public Stats stats() {
        return stats;
    }

    /** Asks for a brick (again: the same one). Position as in {@link Brick}. */
    public Brick ask(int level, int x, int y, int z) {
        if (level < 0 || level >= LEVELS) throw new IllegalArgumentException("level " + level);
        Brick b = bricks.get(level).get(key(x, y, z));
        if (b != null) return b;
        b = new Brick(level, x, y, z);
        bricks.get(level).put(key(x, y, z), b);
        asked++;
        return b;
    }

    /** The asked brick, or null. */
    @Nullable
    public Brick get(int level, int x, int y, int z) {
        return bricks.get(level).get(key(x, y, z));
    }

    /** The asked bricks of a level, a copy. */
    public List<Brick> all(int level) {
        return List.copyOf(bricks.get(level).values());
    }

    /** No longer asked: it is not rebuilt and what only it needed is freed. */
    public void release(int level, int x, int y, int z) {
        Brick b = bricks.get(level).remove(key(x, y, z));
        if (b == null) return;
        asked--;
        leaving.add(new Leaving(b, new int[1]));
    }

    /** Bricks asked, and those whose bytes are missing or behind the world. */
    public int asked() {
        return asked;
    }

    public int pending() {
        int n = 0;
        for (var level : bricks) for (Brick b : level.values()) if (b.stale || b.assembling) n++;
        return n;
    }

    /** A block of the client's world changed (after the change). */
    void blockChanged(int x, int y, int z) {
        long section = key(x >> 4, y >> 4, z >> 4);
        // what was not sent is read as it is then; released bricks still hold theirs until freed
        for (Columns s : sent)
            if (s.has(section)) {
                changedSections.add(section);
                return;
            }
    }

    /** A chunk arrived, or arrived again. */
    void chunkArrived(int chunkX, int chunkZ) {
        long column = key(chunkX, 0, chunkZ);
        if (held(column)) changedColumns.add(column);
    }

    /** The known ground of absent chunks may have changed in blocks [x0, x1] × [z0, z1]. */
    void groundChanged(int x0, int z0, int x1, int z1) {
        if (grounds.isEmpty() || x0 > x1 || z0 > z1) return;
        int cx0 = x0 >> 4, cx1 = x1 >> 4, cz0 = z0 >> 4, cz1 = z1 >> 4;
        // most entries are single chunks
        if ((double) (cx1 - (long) cx0 + 1) * (cz1 - (long) cz0 + 1) < grounds.size()) {
            for (int x = cx0; x <= cx1; x++)
                for (int z = cz0; z <= cz1; z++) if (grounds.containsKey(key(x, 0, z))) groundsToCheck.add(key(x, 0, z));
            return;
        }
        for (long key : grounds.keySet()) {
            int x = x(key), z = z(key);
            if (x >= cx0 && x <= cx1 && z >= cz0 && z <= cz1) groundsToCheck.add(key);
        }
    }

    /** Looks at the ground of columns that may have changed until {@code end} (one column at least). */
    private void checkGrounds(long end) {
        while (!groundsToCheck.isEmpty()) {
            long column = groundsToCheck.removeFirstLong();
            int[] was = grounds.get(column);
            if (was != null) {
                int[] now = source.ground(x(column), z(column));
                if (!Arrays.equals(was, now)) {
                    grounds.put(column, now);
                    outdate(column, true);
                }
            }
            if (clock.getAsLong() >= end) return;
        }
    }

    /** Everything is read again (block tags changed); old bytes serve meanwhile. */
    void reread() {
        for (Columns s : sent) s.columns.clear();
        for (Columns g : grounded) g.columns.clear();
        for (LongOpenHashSet o : outdated) o.clear();
        grounds.clear();
        groundsToCheck.clear();
        changedSections.clear();
        changedColumns.clear();
        leaving.clear();
        worker.execute(() -> {
            for (var held : cells.sections) {
                for (GasUnit[] column : held.values()) for (GasUnit u : column) stats.held(null, u);
                held.clear();
            }
            for (GasUnit u : cells.joined.values()) stats.held(null, u);
            cells.joined.clear();
            cells.shapes = new ShapeTable();
        });
        for (var level : bricks)
            for (Brick b : level.values()) {
                b.cursor = 0;
                b.again.clear();
                b.stale = true;
            }
    }

    /**
     * One frame: takes what the worker finished ({@code changed} gets every brick with new bytes), then reads for the bricks
     * that wait, changed ones first, then by distance from the eye, until {@code budgetNanos} are spent (one column at least).
     * Changed distant ground takes up to a quarter of the budget first. Noting changes and ordering the waiting bricks count in
     * the budget but are never put off.
     */
    public void update(double eyeX, double eyeY, double eyeZ, long budgetNanos, Consumer<Brick> changed) {
        long start = clock.getAsLong(), end = start + budgetNanos;
        for (Built b; (b = built.poll()) != null; ) {
            Brick brick = b.brick;
            brick.assembling = false;
            if (bricks.get(brick.level).get(key(brick.x, brick.y, brick.z)) != brick) continue;
            // failed: the old bytes stay, or open air as everything unknown
            byte[] cells = b.cells != null ? b.cells : brick.cells != null ? brick.cells : BrickCells.OPEN;
            if (brick.cells != null && Arrays.equals(brick.cells, cells)) continue;
            brick.cells = cells;
            brick.version++;
            changed.accept(brick);
        }
        changes();
        checkGrounds(start + budgetNanos / 4);
        int n = order(eyeX, eyeY, eyeZ);
        for (int i = 0; i < n && backlog.get() < BACKLOG; i++) {
            if (!read(waiting[(int) (order[i] & 0xFFFFF)], end)) break;
        }
        flush();
        while (!leaving.isEmpty() && clock.getAsLong() < end) if (leave(leaving.peek())) leaving.poll();
        Arrays.fill(waiting, 0, n, null);
        stats.update(clock.getAsLong() - start);
    }

    private void changes() {
        for (long c : changedColumns) outdate(c, false);
        changedColumns.clear();
        for (long s : changedSections)
            // not sent: whoever needs it reads it as it is now
            for (int l = 0; l < LEVELS - 1; l++) if (sent.get(l).remove(s)) outdated(l, s);
        changedSections.clear();
    }

    /** The sent sections of a chunk column, or only those that stand on its ground, are to be read again. */
    private void outdate(long column, boolean onlyGround) {
        for (int l = 0; l < LEVELS - 1; l++) {
            long[] held = sent.get(l).columns.get(column), ground = onlyGround ? grounded.get(l).columns.get(column) : null;
            if (held == null || onlyGround && ground == null) continue;
            long left = 0;
            for (int w = 0; w < held.length; w++) {
                long bits = onlyGround ? held[w] & ground[w] : held[w];
                left |= held[w] &= ~bits;
                for (; bits != 0; bits &= bits - 1) outdated(l, key(x(column), min + w * 64 + Long.numberOfTrailingZeros(bits), z(column)));
            }
            if (left == 0) sent.get(l).columns.remove(column);
        }
    }

    private void outdated(int level, long section) {
        outdated[level].add(section);
        dependents(level, section, b -> again(b, section));
        if (level == 4) dependents(5, section, b -> again(b, section));
    }

    private static boolean again(Brick b, long section) {
        b.again.add(section);
        b.stale = true;
        return false;
    }

    @FunctionalInterface
    private interface Visit {
        /** True ends the walk. */
        boolean brick(Brick b);
    }

    /** Asked bricks of {@code level} built from a section: its own, and those above it on an axis whose lower border it is. */
    private boolean dependents(int level, long section, Visit visit) {
        Long2ObjectOpenHashMap<Brick> asked = bricks.get(level);
        if (asked.isEmpty()) return false;
        int side = 1 << level, last = side - margin(level);
        int sx = x(section), sy = y(section), sz = z(section), bx = sx >> level, by = sy >> level, bz = sz >> level;
        Brick b = asked.get(key(bx, by, bz));
        if (b != null && visit.brick(b)) return true;
        if ((sx & side - 1) >= last && (b = asked.get(key(bx + 1, by, bz))) != null && visit.brick(b)) return true;
        if ((sy & side - 1) >= last && (b = asked.get(key(bx, by + 1, bz))) != null && visit.brick(b)) return true;
        return (sz & side - 1) >= last && (b = asked.get(key(bx, by, bz + 1))) != null && visit.brick(b);
    }

    /** Sections of the lower neighbours a brick needs: one unit. */
    private static int margin(int level) {
        return level == 5 ? 2 : 1;
    }

    /** Fills {@link #order} with the waiting bricks: changed ones first, then by distance from the eye to the brick's box. */
    private int order(double ex, double ey, double ez) {
        int n = 0;
        for (var level : bricks)
            for (Brick b : level.values()) {
                if (!b.stale || b.assembling) continue;
                if (n == waiting.length) {
                    waiting = Arrays.copyOf(waiting, n * 2);
                    order = Arrays.copyOf(order, n * 2);
                }
                double side = 16 << b.level;
                double dx = out(ex, b.x * side, side), dy = out(ey, b.y * side, side), dz = out(ez, b.z * side, side);
                long far = (long) Math.min(1L << 40, dx * dx + dy * dy + dz * dz);
                waiting[n] = b;
                order[n] = (b.version > 0 ? 0 : 1L << 62) | far << 20 | n;
                n++;
            }
        Arrays.sort(order, 0, n);
        return n;
    }

    private static double out(double eye, double low, double side) {
        return eye < low ? low - eye : eye > low + side ? eye - low - side : 0;
    }

    /** Sends what the brick still misses, then its assembly; false when the budget or the worker's queue ended first. */
    private boolean read(Brick b, long end) {
        int side = (1 << b.level) + margin(b.level), units = Math.min(b.level, 4);
        while (b.cursor < side * side) {
            if (backlog.get() >= BACKLOG) return false;
            first(b, b.cursor++, units);
            if (b.cursor < side * side && clock.getAsLong() >= end) return false;
        }
        while (!b.again.isEmpty()) {
            if (backlog.get() >= BACKLOG) return false;
            long key = b.again.removeLong(b.again.size() - 1);
            if (mark(sent.get(units).column(x(key), z(key)), y(key))) {
                send(units, key, new Read(x(key), z(key)));
                if (!b.again.isEmpty() && clock.getAsLong() >= end) return false;
            }
        }
        flush();
        b.stale = false;
        b.assembling = true;
        backlog.addAndGet(ASSEMBLY);
        worker.execute(() -> {
            long t = System.nanoTime();
            byte[] out = null;
            try {
                out = cells.brick(b);
            } catch (RuntimeException | Error e) {
                Incoming.LOG.error("Gas brick {} {} {} of level {} failed", b.x, b.y, b.z, b.level, e);
            }
            backlog.addAndGet(-ASSEMBLY);
            built.add(new Built(b, out));
            stats.assembled(b.level, System.nanoTime() - t);
        });
        return clock.getAsLong() < end;
    }

    /** One chunk column being read: the chunk is looked up once, and only if some section of it is needed. */
    private final class Read {
        private final int x, z;
        private boolean looked;
        @Nullable
        private BlockSource.Column chunk;
        @Nullable
        private int[] ground;

        private Read(int x, int z) {
            this.x = x;
            this.z = z;
        }

        /** The chunk is absent. */
        boolean absent() {
            look();
            return chunk == null;
        }

        private void look() {
            if (looked) return;
            looked = true;
            chunk = source.column(x, z);
            long key = key(x, 0, z);
            if (chunk != null) {
                grounds.remove(key);
                return;
            }
            // one set of heights for all the column's sections, until groundChanged replaces it
            ground = grounds.get(key);
            if (ground == null) grounds.put(key, ground = source.ground(x, z));
        }

        SectionBlocks section(int y) {
            look();
            return chunk != null ? chunk.section(y) : SectionBlocks.ground(y << 4, ground);
        }
    }

    /** Sections of a brick's columns, its lower neighbours included, inside the world. */
    private final class Span {
        final int x, z, from, to;

        Span(Brick b, int index) {
            int margin = margin(b.level), side = (1 << b.level) + margin, dx = index % side - margin, dz = index / side - margin, y0 = b.y << b.level;
            x = (b.x << b.level) + dx;
            z = (b.z << b.level) + dz;
            from = Math.max(min, dx < 0 || dz < 0 ? y0 : y0 - margin);
            // the edge column below on both axes borders no cell
            to = dx < 0 && dz < 0 ? from : Math.min(max, y0 + (1 << b.level));
        }
    }

    /** Sends what the worker lacks of the brick's column {@code index}. */
    private void first(Brick b, int index, int units) {
        Span span = new Span(b, index);
        if (span.from >= span.to) return;
        Read column = new Read(span.x, span.z);
        long[] marks = sent.get(units).column(span.x, span.z);
        for (int y = span.from; y < span.to; y++) if (mark(marks, y)) send(units, key(span.x, y, span.z), column);
    }

    private void send(int level, long key, Read column) {
        boolean held = outdated[level].remove(key), absent = column.absent();
        if (absent) {
            // changed, but its chunk left before it was read again: the blocks it had say more than the ground
            if (held && !grounded.get(level).has(key)) return;
            mark(grounded.get(level).column(column.x, column.z), y(key));
        } else if (held) grounded.get(level).remove(key);
        SectionBlocks blocks = column.section(y(key));
        // the worker reads an absent section as open air
        if (!held && blocks == SectionBlocks.OPEN) {
            stats.sentUniform++;
            return;
        }
        boolean uniform = blocks == SectionBlocks.OPEN || blocks == SectionBlocks.CLOSED;
        if (uniform) stats.sentUniform++;
        else {
            stats.copied++;
            backlog.incrementAndGet();
        }
        outbox.add(new Sent(level, key, blocks, !uniform));
    }

    /** Hands the collected sections to the worker as one task. */
    private void flush() {
        if (outbox.isEmpty()) return;
        List<Sent> batch = List.copyOf(outbox);
        outbox.clear();
        worker.execute(() -> {
            for (Sent s : batch) {
                cells.put(s.level, s.key, s.blocks);
                if (s.mixed) backlog.decrementAndGet();
            }
        });
    }

    /** Frees one column of a released brick where no asked brick needs it; true when the brick is done. */
    private boolean leave(Leaving l) {
        Brick b = l.brick;
        int units = Math.min(b.level, 4), side = (1 << b.level) + margin(b.level);
        if (l.cursor[0] >= side * side) return true;
        Span span = new Span(b, l.cursor[0]++);
        LongArrayList free = new LongArrayList();
        for (int y = span.from; y < span.to; y++) {
            long key = key(span.x, y, span.z);
            if (!sent.get(units).has(key) && !outdated[units].contains(key)) continue;
            if (dependents(units, key, a -> true) || units == 4 && dependents(5, key, a -> true)) continue;
            sent.get(units).remove(key);
            outdated[units].remove(key);
            grounded.get(units).remove(key);
            free.add(key);
        }
        if (!free.isEmpty()) worker.execute(() -> {
            for (long key : free) cells.store(units, key, null);
        });
        long at = key(span.x, 0, span.z);
        if (grounds.containsKey(at) && !held(at)) grounds.remove(at);
        return false;
    }

    /** Whether some section of a chunk column is sent. */
    private boolean held(long column) {
        for (Columns s : sent) if (s.columns.containsKey(column)) return true;
        return false;
    }

    static long key(int x, int y, int z) {
        return (long) (x & 0x3FFFFF) << 42 | (long) (z & 0x3FFFFF) << 20 | y & 0xFFFFF;
    }

    static int x(long key) {
        return (int) (key >> 42);
    }

    static int y(long key) {
        return (int) (key << 44 >> 44);
    }

    static int z(long key) {
        return (int) (key << 22 >> 42);
    }
}
