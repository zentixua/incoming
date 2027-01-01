package ua.zentix.matter;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.matter.blocks.GasBricks;
import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;

/**
 * The game's blocks for the engine: what {@link GasBricks} read of the client's chunks, moved to the engine's origin. A brick not
 * read yet stands on the first surface of each column until a step after its blocks arrived. Render thread.
 */
final class GameBlocks implements WorldBlocks {
    /** Time a frame gives to reading blocks, ns. */
    private static final long BUDGET = 1_000_000;
    /** Checks: every answer waits for the blocks. */
    private final boolean exact;
    private ClientLevel level;
    private GasBricks bricks;
    private int originX, originZ;
    private Vec3 eye = Vec3.ZERO;
    private final Set<GasBricks.Brick> read = new LinkedHashSet<>();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    /** Surfaces of absent chunk columns, as known at {@link #farAt}. */
    private final FarTops far = new FarTops();
    private long farAt = -1; private int datums;

    /** Surfaces under the bricks not read yet, by level and place: a cloud opens many bricks one above another, and those under the coarsest lie in thousands of chunks. */
    private final List<Long2ObjectOpenHashMap<Columns>> columns = java.util.stream.Stream.generate(Long2ObjectOpenHashMap<Columns>::new).limit(MatterGrid.LEVELS).toList();

    /** The lowest surface met so far over a brick's ground, and how many of its points were asked: a wave and a cloud ask for the same buried bricks over and over, by a hundred thousand in a step. */
    private static final class Lowest { int y = Integer.MAX_VALUE, asked; final long made = System.nanoTime(); }
    private final List<Long2ObjectOpenHashMap<Lowest>> lowest = java.util.stream.Stream.generate(Long2ObjectOpenHashMap<Lowest>::new).limit(MatterGrid.LEVELS).toList();

    GameBlocks(boolean exact) { this.exact = exact; }

    /** A frame begins; the origin moves by whole bricks of every level that is read, and only while the engine holds none. */
    @Override public void frame(ClientLevel level, int originX, int originZ, Vec3 eye) {
        if (originX != this.originX || originZ != this.originZ) { for (var l : columns) l.clear(); for (var l : lowest) l.clear(); }
        this.level = level; this.originX = originX; this.originZ = originZ; this.eye = eye; bricks = ClientGas.open(level); if (++frame % 512 == 0) java.util.Arrays.fill(held, null);       // chunks long gone
        forget();
        // the wider the cells, the longer what breaks or falls meanwhile is nothing to them
        long t = System.nanoTime(); for (int l = 0; l < MatterGrid.LEVELS; l++) { double keep = Math.clamp(MatterGrid.ACROSS[l] * .1, .1, 12) * 1e9; columns.get(l).values().removeIf(c -> t - c.made > keep); lowest.get(l).values().removeIf(c -> t - c.made > keep); }
        bricks.take(read::add);
        while (exact && bricks.pending() > 0) await();
    }

    /** Events change blocks every frame: only the chunks they name are asked again. */
    private void forget() {
        long now = ClientGas.land().changes(), t = System.nanoTime(); int r = ClientGas.land().round();
        if (farAt != now && !ClientGas.land().since(farAt, (x0, z0, x1, z1) -> { if (x0 <= x1) far.changed(x0 - r, z0 - r, x1 + r, z1 + r, t); })) far.drop();
        farAt = now; far.frame(t); if (datums != ClientGas.datums()) { datums = ClientGas.datums(); far.datum(); }
    }

    /** Reads for what the frame asked. */
    @Override public void read() { ClientGas.read(eye.x, eye.y, eye.z, BUDGET); }

    private void await() { ClientGas.read(eye.x, eye.y, eye.z, 100 * BUDGET); LockSupport.parkNanos(200_000); bricks.take(read::add); }

    /** Bricks of a level between the world's origin and the engine's. */
    private static int shift(int origin, int l) { return origin / (int) (MatterGrid.ACROSS[l] * 16); }

    /** A chunk column as this frame has it: the chunk, null where none is held, and its surfaces once asked for. */
    private static final class Held { int frame, x, z; LevelChunk chunk; int[] tops; }
    /** Those asked last, by place: neighbours are asked for in rows that go from chunk to chunk, and back for the next row. */
    private final Held[] held = new Held[64 * 64];
    private int frame;

    private Held held(int cx, int cz) {
        int i = (cz & 63) << 6 | cx & 63; Held h = held[i]; if (h == null) h = held[i] = new Held();
        if (h.frame != frame || h.x != cx || h.z != cz) { h.frame = frame; h.x = cx; h.z = cz; h.chunk = level.getChunkSource().getChunkNow(cx, cz); h.tops = null; }
        return h;
    }

    private LevelChunk chunk(int cx, int cz) { return held(cx, cz).chunk; }

    private int top(int x, int z) {
        Held h = held(x >> 4, z >> 4);
        if (h.chunk != null) { if (h.tops == null) h.tops = ClientGas.tops(h.x, h.z); return ClientGas.top(h.chunk, h.tops, x, z); }
        if (h.tops == null) { long at = ChunkPos.asLong(h.x, h.z); h.tops = far.get(at); if (h.tops == null) h.tops = far.add(at); }
        boolean own = h.tops[16] == ClientGas.UNREAD; int y = ClientGas.ground(level, x, z, h.tops); if (own && h.tops[16] != ClientGas.UNREAD) { long at = ChunkPos.asLong(h.x, h.z); far.lent(at); if (h.tops[17] != ClientGas.UNREAD) far.dated(at); }
        return y;
    }

    /** The same where points lie so far apart that no other asks for their chunk's: nothing is kept. */
    private int lone(int x, int z) { LevelChunk c = chunk(x >> 4, z >> 4); return c == null ? top(x, z) : ClientGas.land().top(c, x, z) + 1; }

    /** An event stood under a roof: what is not read yet is asked block by block. One stood deep: ground under the surface may hold air. */
    private boolean roofed, deep;
    /** Where those under a roof stood, the engine's x and z; one by one they are read so only this near, m: what burst under a roof has no house a kilometre off. */
    private final List<double[]> roofs = new java.util.ArrayList<>(); private static final double INDOORS = 64;
    /** For the rehearsal: as where an event stood in a building. */
    void roofed() { roofed = true; }
    /** Ground of the last event. */
    private int stood;
    /** The lowest that any stood on since the air was clean: where bricks are there is no rock later. */
    private int floor = Integer.MAX_VALUE;
    /** So far round an event the land is looked at for that, m: one on a tower's roof stands high over it. */
    private static final int[] ROUND = {32, 96};

    /** Bricks are made for an event to come over ground of that height. */
    @Override public void expects(double ground) { if (!Double.isNaN(ground)) floor = Math.min(floor, stood = (int) Math.round(ground)); }

    /** In a world with a ceiling {@link #height} is a floor, the one by the last event, and tells nothing of a roof. */
    @Override public double @Nullable [] covered(double x, double y, double z, int walls) { return level.dimensionType().hasCeiling() ? null : WorldBlocks.super.covered(x, y, z, walls); }

    /** An event at engine ({@code x}, {@code y}, {@code z}) over ground of height {@code ground} begins. */
    @Override public void stands(double x, double y, double z, double ground) {
        frame++; expects(ground); int bx = (int) Math.floor(x) + originX, bz = (int) Math.floor(z) + originZ;
        for (int r : ROUND) for (int i = 0; i < 9; i++) floor = Math.min(floor, top(bx + (i % 3 - 1) * r, bz + (i / 3 - 1) * r));
        double[] under = covered(x, y, z, walls(x, y, z)); if (under != null) { x = under[0]; z = under[2]; }       // what came in by a hole in the roof stands under it all the same
        int over = top((int) Math.floor(x) + originX, (int) Math.floor(z) + originZ) - (int) Math.floor(y);
        if (over > 2) { roofed = true; if (roofs.size() < 256) roofs.add(new double[] {x, z}); } deep |= over > DUG / 2;
    }

    /** The air is clean: what stood is forgotten. */
    @Override public void clean() { roofed = deep = false; floor = Integer.MAX_VALUE; roofs.clear(); ways.clear(); java.util.Arrays.fill(held, null); }

    /** The first surface; in a world with a ceiling the floor nearest to the event's height. */
    private int ground(int x, int z) {
        LevelChunk c = level.dimensionType().hasCeiling() ? chunk(x >> 4, z >> 4) : null;
        if (c == null) return level.dimensionType().hasCeiling() ? stood : top(x, z);
        int y = stood; boolean filled = filled(c, x, y, z);
        for (int i = 0; i < DUG; i++) {
            boolean next = filled(c, x, filled ? y + 1 : y - 1, z);
            if (filled && !next) return y + 1;
            if (!filled && next) return y;
            y += filled ? 1 : -1; filled = next;
        }
        return stood;
    }

    private boolean filled(LevelChunk c, int x, int y, int z) { BlockState b = c.getBlockState(at.set(x, y, z)); return ClientGas.solid(b) || b.getFluidState().isSource(); }

    @Override
    public float height(float x, float z) {
        return ground((int) Math.floor(x) + originX, (int) Math.floor(z) + originZ);
    }

    @Override
    public boolean known(float x, float z) { int bx = (int) Math.floor(x) + originX, bz = (int) Math.floor(z) + originZ; return chunk(bx >> 4, bz >> 4) != null || ClientGas.land().farKnown(bx, bz); }

    @Override
    public Dust kind(float x, float z) {
        int bx = (int) Math.floor(x) + originX, bz = (int) Math.floor(z) + originZ; LevelChunk c = chunk(bx >> 4, bz >> 4);
        return c == null ? ClientGas.land().farKind(bx, bz) : ClientGas.kind(c.getBlockState(at.set(bx, ground(bx, bz) - 1, bz)));
    }

    @Override
    public boolean near(float x, float z) { return chunk((int) Math.floor(x) + originX >> 4, (int) Math.floor(z) + originZ >> 4) != null; }

    @Override
    public boolean full(int x, int y, int z) {
        LevelChunk c = chunk(x + originX >> 4, z + originZ >> 4);
        // over the first block in the column that stops anything there is no full one; most of what is asked lies there
        return c != null && y <= c.getHeight(Heightmap.Types.MOTION_BLOCKING, x + originX & 15, z + originZ & 15) && ClientGas.solid(c.getBlockState(at.set(x + originX, y, z + originZ)));
    }

    /** Two places to a block and to four, whether the air between them was open, and when that is asked again. A raid's fires ask for the same ways at every step. */
    private record Way(int ax, int ay, int az, int bx, int by, int bz) {}
    private record Seen(boolean open, long until) {}
    private final java.util.Map<Way, Seen> ways = new java.util.HashMap<>();

    @Override
    public boolean open(double ax, double ay, double az, double bx, double by, double bz) {
        if (exact) return WorldBlocks.super.open(ax, ay, az, bx, by, bz);
        Way w = new Way((int) Math.floor(ax), (int) Math.floor(ay), (int) Math.floor(az), (int) Math.floor(bx / 4), (int) Math.floor(by / 4), (int) Math.floor(bz / 4));
        long t = System.nanoTime(); Seen s = ways.get(w); if (s != null && t < s.until) return s.open;
        if (ways.size() > 4096) ways.clear();
        boolean open = WorldBlocks.super.open(ax, ay, az, bx, by, bz);
        ways.put(w, new Seen(open, t + 250_000_000 + Math.floorMod(w.hashCode() * 31L, 250_000_000L))); return open;       // not all in one step again
    }

    /** Ground an event may open, m. */
    private static final int DUG = 24;

    /**
     * No brick up to {@code high} is needed where the ground stands at {@code top}. One depth for all levels: a coarse brick left out earlier than
     * its finer ones would leave those without a parent, and an event at the surface without any fine cell.
     */
    static boolean under(int high, float top) { return top - DUG >= high; }

    /**
     * The same for bricks kilometres wide, whose columns are not looked at: it is rock where it ends deep under both the lowest {@code floor} an event stood on and {@code lowland}, the height of the world's
     * horizon. A great cloud had a layer of such, a tenth of all its bricks. A finer brick up to {@code high} is rock with the wide one it lies in,
     * whatever its columns say: far land is known only roughly, and one that wanted a parent there had none, so no blast beside it got a cell finer than 16 m.
     */
    static boolean buried(int high, int bottom, int floor, int lowland) { int wide = (int) (MatterGrid.UP[GasBricks.LEVELS] * 16), all = Math.ceilDiv(high, wide) * wide; return high <= bottom || under(all, Math.min(floor, lowland)); }

    /** Cells so wide are not read block by block: the surface says enough of them. */
    private static boolean broad(int l) { return l >= GasBricks.LEVELS; }

    /** All of the brick and its apron lies over the highest block there can be: no need to look at thousands of columns. */
    private boolean over(int l, int by) { return (by * 16 - 1) * MatterGrid.UP[l] >= level.getMaxBuildHeight() + 1; }

    /** The game's horizon; a flat world has none: its ground is the same everywhere. */
    private int lowland() { double h = level.getLevelData().getHorizonHeight(level); return h <= level.getMinBuildHeight() ? Integer.MAX_VALUE : (int) h; }

    @Override
    public boolean solid(int l, int bx, int by, int bz) {
        if (broad(l) || !deep) { boolean rock = buried((int) ((by + 1) * MatterGrid.UP[l] * 16), level.getMinBuildHeight(), deep ? Integer.MIN_VALUE + DUG : floor, lowland()); if (rock || broad(l)) return rock; }
        int s = (int) (MatterGrid.ACROSS[l] * 16), high = (int) ((by + 1) * MatterGrid.UP[l] * 16), step = Math.max(1, s / 8), x0 = bx * s + originX, z0 = bz * s + originZ;
        if (high <= level.getMinBuildHeight()) return true;
        int n = (s + step - 1) / step; Lowest c = lowest.get(l).computeIfAbsent(ChunkPos.asLong(bx, bz), k -> new Lowest());
        while (under(high, c.y)) {
            if (c.asked == n * n) return !deep || closed(x0 >> 4, z0 >> 4, Math.max(1, s >> 4), high - (int) (MatterGrid.UP[l] * 16), high);
            int x = x0 + c.asked / n * step, z = z0 + c.asked++ % n * step; c.y = Math.min(c.y, step < 8 ? top(x, z) : lone(x, z));
        }
        return false;
    }

    /** No air in the chunks there between the two heights, or none known. */
    private boolean closed(int cx, int cz, int n, int low, int high) {
        int from = Math.max(SectionPos.blockToSectionCoord(low), level.getMinSection()), to = Math.min(SectionPos.blockToSectionCoord(high - 1), level.getMaxSection() - 1);
        for (int x = cx; x < cx + n; x++) for (int z = cz; z < cz + n; z++) {
            LevelChunk c = chunk(x, z); if (c == null) continue;
            for (int y = from; y <= to; y++) if (c.getSection(c.getSectionIndexFromSectionY(y)).maybeHas(b -> !ClientGas.solid(b))) return false;
        }
        return true;
    }

    @Override
    public boolean fill(int l, int bx, int by, int bz, ByteBuffer out) {
        if (broad(l)) {
            if (over(l, by)) for (int i = 0; i < 18 * 18 * 18; i++) out.putInt(4 * i, -1);
            else { Columns c = under(l, bx, bz); c.go(() -> false); estimate(l, bx, by, bz, c, null, out); }
            return true;
        }
        GasBricks.Brick b = bricks.ask(l, bx + shift(originX, l), by, bz + shift(originZ, l));
        while (exact && b.cells() == null) await();
        MatterCalls.mark("ask");
        if (b.cells() != null) { out.put(0, b.cells()); return true; }
        Columns c = under(l, bx, bz); c.go(() -> false); MatterCalls.mark("columns");
        estimate(l, bx, by, bz, c, indoors(l, bx, bz) ? this::open : null, out);
        return false;
    }

    @Override
    public boolean ready(int l, int bx, int by, int bz, java.util.function.BooleanSupplier enough) {
        if (broad(l)) { if (exact || over(l, by)) return true; return under(l, bx, bz).go(enough); }
        if (exact || bricks.ask(l, bx + shift(originX, l), by, bz + shift(originZ, l)).cells() != null) return true;
        boolean all = under(l, bx, bz).go(enough); MatterCalls.mark("columns"); return all;
    }

    /**
     * Asks for the surfaces of the widest cells round the engine's ({@code x}, {@code z}), where a great burst is to come, until {@code enough} says so: their bricks are of its first
     * step, each lies in thousands of chunks, and what is known holds for seconds ({@link #frame}). Then for every surface round it that finer bricks and the wave ask for in the first seconds, over a
     * hundred thousand: those hold until the ground changes.
     */
    @Override public void await(double x, double z, java.util.function.BooleanSupplier enough) {
        for (int l = MatterGrid.LEVELS - 1; broad(l); l--) {
            float s = MatterGrid.ACROSS[l] * 16; int bx = (int) Math.floor(x / s), bz = (int) Math.floor(z / s);
            for (int i = 0; i < 9; i++) if (enough.getAsBoolean() || !under(l, bx + i % 3 - 1, bz + i / 3 - 1).go(enough)) return;
        }
        int px = (int) Math.floor(x) + originX >> 4, pz = (int) Math.floor(z) + originZ >> 4; if (round.size() > 8) round.clear();
        Spiral[] to = round.computeIfAbsent(ChunkPos.asLong(px, pz), k -> java.util.stream.IntStream.rangeClosed(0, GasBricks.LEVELS - WIDE).mapToObj(i -> new Spiral(i == 0 ? ROUND_BURST : ROUND_WIDE)).toArray(Spiral[]::new));
        for (int l = GasBricks.LEVELS - 1, i = 1; l >= WIDE; l--, i++) {
            int level = l; float s = MatterGrid.ACROSS[l] * 16;
            if (enough.getAsBoolean() || !to[i].go((int) Math.floor(x / s), (int) Math.floor(z / s), far.drops(), enough, (bx, bz) -> Columns.each(level, bx, bz, (gx, gz) -> lone(gx + originX, gz + originZ)))) return;
        }
        if (!enough.getAsBoolean()) to[0].go(px, pz, far.drops(), enough, (cx, cz) -> {
            // one height to 4 x 4 blocks where no chunk is held ({@link ClientGas#ground})
            int step = chunk(cx, cz) == null ? 4 : 1; for (int i = step / 2; i < 16; i += step) for (int j = step / 2; j < 16; j += step) top((cx << 4) + i, (cz << 4) + j);
        });
    }

    /** So far round a great burst to come the land is asked ahead, chunks: its wave comes there in two seconds or so (est.). */
    private static final int ROUND_BURST = 64;
    /** Bricks of cells of 16 m and more, not read block by block at first, lie so many to each side of it in its first seconds: those of 64 m cells ask for the land 4 km off (counted). */
    private static final int WIDE = 5, ROUND_WIDE = 4;
    /** By the chunk it comes to: several may be on their way. */
    private final Long2ObjectOpenHashMap<Spiral[]> round = new Long2ObjectOpenHashMap<>();

    private boolean indoors(int l, int bx, int bz) {
        if (!roofed || roofs.isEmpty() || roofs.size() == 256) return roofed;
        double h = MatterGrid.ACROSS[l] * 8, x = (2 * bx + 1) * h, z = (2 * bz + 1) * h; for (double[] r : roofs) if (Math.abs(r[0] - x) < h + INDOORS && Math.abs(r[1] - z) < h + INDOORS) return true;
        return false;
    }

    private Columns under(int l, int bx, int bz) {
        return columns.get(l).computeIfAbsent(ChunkPos.asLong(bx, bz), k -> new Columns(l, bx, bz, MatterGrid.ACROSS[l] < 32 ? (x, z) -> top(x + originX, z + originZ) : (x, z) -> lone(x + originX, z + originZ)));
    }

    @Override
    public void reread(Place to, java.util.function.BooleanSupplier enough) {
        if (read.isEmpty()) return;
        List<GasBricks.Brick> now = List.copyOf(read); read.clear(); int n = 0;
        for (; n < now.size() && (n == 0 || !enough.getAsBoolean()); n++) { GasBricks.Brick b = now.get(n); to.brick(b.level(), b.x() - shift(originX, b.level()), b.y(), b.z() - shift(originZ, b.level())); }
        read.addAll(now.subList(n, now.size()));
    }

    @Override
    public boolean current(int l, int bx, int by, int bz) {
        if (broad(l)) return true;
        GasBricks.Brick b = bricks.get(l, bx + shift(originX, l), by, bz + shift(originZ, l));
        return b == null || !bricks.behind(b) && !read.contains(b);
    }

    @Override
    public boolean heard(int l, int bx, int by, int bz) {
        if (broad(l)) return true;
        GasBricks.Brick b = bricks.get(l, bx + shift(originX, l), by, bz + shift(originZ, l)); return b == null || b.cells() == null || !bricks.behind(b) && !read.contains(b);
    }

    @Override
    public void release(int l, int bx, int by, int bz) { if (!broad(l)) bricks.release(l, bx + shift(originX, l), by, bz + shift(originZ, l)); }

    /** The block there is known and lets gas through. */
    private boolean open(int x, int y, int z) {
        LevelChunk c = chunk(x + originX >> 4, z + originZ >> 4);
        return c != null && (y > c.getHeight(Heightmap.Types.MOTION_BLOCKING, x + originX & 15, z + originZ & 15) || !ClientGas.solid(c.getBlockState(at.set(x + originX, y, z + originZ))));
    }

    interface Open { boolean at(int x, int y, int z); }

    /** First surfaces under a brick's cells and one beside them, sampled up to 4 × 4 a cell and at least 8 m apart where cells are wide ({@link #samples}), with the least and most over each cell and over all. */
    static final class Columns {
        final int k, n; int highest; final long made = System.nanoTime(); private final int l, bx, bz; private final java.util.function.IntBinaryOperator top; private int cell; final int[] h, least = new int[18 * 18], most = new int[18 * 18];

        Columns(int l, int bx, int bz, java.util.function.IntBinaryOperator top) {
            this.l = l; this.bx = bx; this.bz = bz; this.top = top; k = samples(l); n = 19 * k; h = new int[n * n];
        }

        /**
         * Samples across a cell. Two for cells whose blocks will be read: only a guess until then, and four were asked for every brick of a great burst, hundreds at once.
         * Four for the wider: this is their ground for good, and two made the wind between houses gain speed (lab {@code draught}, 7.8 m/s for 6.6).
         */
        static int samples(int l) { return broad(l) ? 4 : (int) Math.clamp(MatterGrid.ACROSS[l], 1, 2); }

        private static int at(int b, int i, int k, float s) { return (int) Math.floor((b * 16 - 2 + (i + .5f) / k) * s); }

        interface Point { void at(int x, int z); }

        /** The places whose surfaces such a brick asks for. */
        static void each(int l, int bx, int bz, Point to) {
            int k = samples(l), n = 19 * k; float s = MatterGrid.ACROSS[l];
            for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) to.at(at(bx, x, k, s), at(bz, z, k, s));
        }

        /** Asks for the surfaces eight by eight until {@code enough} says so; whether all are known. */
        boolean go(java.util.function.BooleanSupplier enough) {
            if (cell == n * n) return true;
            float s = MatterGrid.ACROSS[l];
            for (int from = cell; cell < n * n; cell++) {
                if (cell > from && cell % 8 == 0 && enough.getAsBoolean()) return false;       // the first look at far ground takes long
                h[cell] = top.applyAsInt(at(bx, cell % n, k, s), at(bz, cell / n, k, s));
            }
            int high = Integer.MIN_VALUE;
            for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++) {
                int a = Integer.MAX_VALUE, b = Integer.MIN_VALUE;
                for (int j = -1; j < k; j++) for (int i = -1; i < k; i++) { int v = h[((z + 1) * k + j) * n + (x + 1) * k + i]; a = Math.min(a, v); b = Math.max(b, v); }
                least[z * 18 + x] = a; most[z * 18 + x] = b; high = Math.max(high, b);
            }
            highest = high; return true;
        }
    }

    static void estimate(int l, int bx, int by, int bz, java.util.function.IntBinaryOperator top, @Nullable Open open, ByteBuffer out) { Columns c = new Columns(l, bx, bz, top); c.go(() -> false); estimate(l, bx, by, bz, c, open, out); }

    /**
     * Columns solid up to their first surface; with {@code open}, cells under it are open where the
     * block in their middle is: a burst in a house gives its matter at once, before the blocks are read.
     */
    static void estimate(int l, int bx, int by, int bz, Columns under, @Nullable Open open, ByteBuffer out) {
        float s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l]; int k = under.k, n = under.n; int[] h = under.h;
        // most bricks of a cloud are all air
        if (under.highest <= (by * 16 - 1) * t - Math.min(t, 1) * .5f) { for (int i = 0; i < 18 * 18 * 18; i++) out.putInt(4 * i, -1); return; }
        boolean[] in = new boolean[open == null ? 0 : 19 * 19 * 19];
        // column by column: neighbours in height lie in one chunk
        if (open != null) for (int z = 0; z < 19; z++) for (int x = 0; x < 19; x++) {
            int ox = (int) Math.floor((bx * 16 - 1.5f + x) * s), oz = (int) Math.floor((bz * 16 - 1.5f + z) * s);
            for (int y = 0; y < 19; y++) in[(z * 19 + y) * 19 + x] = open.at(ox, (int) Math.floor((by * 16 - 1.5f + y) * t), oz);
        }
        // outside a house most cells are wholly ground or wholly air
        int shut = out.order() == java.nio.ByteOrder.BIG_ENDIAN ? MatterBlocks.air(0) & 255 : (MatterBlocks.air(0) & 255) << 24;
        for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++) {
            // the surface under a cell and beside it: over all of it the cell is open, under all of it shut
            int least = under.least[z * 18 + x], most = under.most[z * 18 + x];
            for (int y = 0; y < 18; y++) {
                float low = (by * 16 + y - 1) * t, ox = 0, oy = 0, oz = 0, w = 0; int to = ((z * 18 + y) * 18 + x) * 4, c = ((z + 1) * 19 + y + 1) * 19 + x + 1; boolean way = in.length > 0 && in[c];
                if (most <= low - Math.min(t, 1) * .5f) { out.putInt(to, -1); continue; }
                if (least >= low + t && !way) { out.putInt(to, shut); continue; }
                if (least < low + t && least == most) { w = ox = oz = share(low + t - least, t); }        // and not under the line above, so no face below it is open
                else if (least < low + t) {
                    for (int j = 0; j < k; j++) for (int i = 0; i < k; i++) {
                        int q = ((z + 1) * k + j) * n + (x + 1) * k + i; float f = share(low + t - h[q], t);
                        w += f; if (h[q] <= low - Math.min(t, 1) * .5f) oy++;
                        if (i == 0) ox += Math.min(f, share(low + t - h[q - 1], t));
                        if (j == 0) oz += Math.min(f, share(low + t - h[q - n], t));
                    }
                    ox /= k; oy /= k * k; oz /= k; w /= k * k;
                }
                if (way) { w = 1; if (in[c - 1]) ox = 1; if (in[c - 19]) oy = 1; if (in[c - 361]) oz = 1; }
                put(out, to, ox, oy, oz, w);
            }
        }
    }

    /** The part of a cell {@code t} m high that {@code air} m reach from its top. */
    private static float share(float air, float t) { return air <= 0 ? 0 : air >= t ? 1 : air / t; }

    private static void put(ByteBuffer o, int i, float x, float y, float z, float w) {
        o.put(i, (byte) (int) (x * 255 + .5f)); o.put(i + 1, (byte) (int) (y * 255 + .5f)); o.put(i + 2, (byte) (int) (z * 255 + .5f)); o.put(i + 3, MatterBlocks.air(w));
    }
}
