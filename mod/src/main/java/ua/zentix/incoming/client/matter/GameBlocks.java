package ua.zentix.incoming.client.matter;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.material.MapColor;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.matter.blocks.BlockGas;
import ua.zentix.incoming.client.matter.blocks.ClientGas;
import ua.zentix.incoming.client.matter.blocks.GasBricks;
import ua.zentix.incoming.client.matter.source.Dust;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;

/**
 * The game's blocks for the engine: what {@link GasBricks} read of the client's chunks, moved to the engine's origin. A brick not
 * read yet stands on the first surface of each column until a step after its blocks arrived. Render thread.
 */
final class GameBlocks implements MatterBlocks {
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
    private LevelChunk chunk;
    private int chunkX = Integer.MIN_VALUE, chunkZ;
    /** Surfaces of absent chunk columns, 4 × 4 each, as known at {@link #farAt}: a wave asks for thousands at once. */
    private final Long2ObjectOpenHashMap<int[]> far = new Long2ObjectOpenHashMap<>();
    private long farAt = -1;

    GameBlocks(boolean exact) { this.exact = exact; }

    /** A frame begins; the origin moves by whole bricks of every level, and only while the engine holds none. */
    void frame(ClientLevel level, int originX, int originZ, Vec3 eye) {
        this.level = level; this.originX = originX; this.originZ = originZ; this.eye = eye; bricks = ClientGas.open(level); chunkX = Integer.MIN_VALUE;
        if (farAt != GroundChanges.head()) { far.clear(); farAt = GroundChanges.head(); }
        bricks.take(read::add);
        while (exact && bricks.pending() > 0) await();
    }

    /** Reads for what the frame asked. */
    void read() { ClientGas.read(eye.x, eye.y, eye.z, BUDGET); }

    private void await() { ClientGas.read(eye.x, eye.y, eye.z, 100 * BUDGET); LockSupport.parkNanos(200_000); bricks.take(read::add); }

    /** Bricks of a level between the world's origin and the engine's. */
    private static int shift(int origin, int l) { return origin / (int) (MatterGrid.ACROSS[l] * 16); }

    private LevelChunk chunk(int cx, int cz) {
        if (cx != chunkX || cz != chunkZ) { chunk = level.getChunkSource().getChunkNow(cx, cz); chunkX = cx; chunkZ = cz; }
        return chunk;
    }

    private int top(int x, int z) {
        LevelChunk c = chunk(x >> 4, z >> 4);
        if (c != null) return Terrain.dustTop(c, x, z) + 1;
        long at = ChunkPos.asLong(x >> 4, z >> 4); int[] g = far.get(at);
        if (g == null) far.put(at, g = ClientGas.ground(level, x >> 4, z >> 4));
        return g[(z & 15) >> 2 << 2 | (x & 15) >> 2];
    }

    /** An event stood under a roof: what is not read yet is asked block by block. One stood deep: ground under the surface may hold air. */
    private boolean roofed, deep;
    /** Ground of the last event. */
    private int stood;

    /** An event at engine ({@code x}, {@code y}, {@code z}) over ground of height {@code ground} begins. */
    void stands(double x, double y, double z, double ground) {
        chunkX = Integer.MIN_VALUE; stood = (int) Math.round(ground);
        int over = top((int) Math.floor(x) + originX, (int) Math.floor(z) + originZ) - (int) Math.floor(y);
        roofed |= over > 2; deep |= over > DUG / 2;
    }

    /** The air is clean: what stood is forgotten. */
    void clean() { roofed = deep = false; }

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

    private boolean filled(LevelChunk c, int x, int y, int z) { BlockState b = c.getBlockState(at.set(x, y, z)); return BlockGas.solid(b) || b.getFluidState().isSource(); }

    @Override
    public float height(float x, float z) {
        return ground((int) Math.floor(x) + originX, (int) Math.floor(z) + originZ);
    }

    @Override
    public Dust kind(float x, float z) {
        int bx = (int) Math.floor(x) + originX, bz = (int) Math.floor(z) + originZ; LevelChunk c = chunk(bx >> 4, bz >> 4);
        return (c == null ? kind(TerrainTiles.color(bx, bz)) : kind(c.getBlockState(at.set(bx, ground(bx, bz) - 1, bz)))).dust;
    }

    @Override
    public boolean full(int x, int y, int z) {
        LevelChunk c = chunk(x + originX >> 4, z + originZ >> 4);
        return c != null && BlockGas.solid(c.getBlockState(at.set(x + originX, y, z + originZ)));
    }

    /** Ground by the map's colour, far beyond the chunks; unknown: turf, which gives little. */
    static Ground kind(int color) {
        if (color == MapColor.WATER.id) return Ground.WATER;
        if (color == MapColor.SAND.id || color == MapColor.COLOR_ORANGE.id) return Ground.SAND;
        if (color == MapColor.SNOW.id) return Ground.SNOW;
        if (color == MapColor.DIRT.id || color == MapColor.CLAY.id) return Ground.SOIL;
        if (color < 0 || color == MapColor.NONE.id || color == MapColor.GRASS.id || color == MapColor.PLANT.id || color == MapColor.PODZOL.id || color == MapColor.COLOR_GREEN.id) return Ground.TURF;
        return color == MapColor.STONE.id || color == MapColor.DEEPSLATE.id || color == MapColor.ICE.id ? Ground.STONE : Ground.TOWN;
    }

    static Ground kind(BlockState b) {
        if (!b.getFluidState().isEmpty()) return b.getFluidState().is(FluidTags.WATER) ? Ground.WATER : Ground.STONE;
        if (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.PODZOL) || b.is(Blocks.MYCELIUM) || b.is(BlockTags.LEAVES)) return Ground.TURF;
        Ground g = kind(GroundMaterial.of(b));
        return g != Ground.STONE || b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.ICE) || b.is(Blocks.BEDROCK) ? g : Ground.TOWN;
    }

    static Ground kind(@Nullable GroundMaterial m) {
        return switch (m) {
            case DIRT, GRAVEL -> Ground.SOIL;
            case SAND -> Ground.SAND;
            case SNOW -> Ground.SNOW;
            case WOOD -> Ground.WOOD;
            case BRICK, TERRACOTTA -> Ground.BRICK;
            case WATER -> Ground.WATER;
            case null, default -> Ground.STONE;
        };
    }

    /** Ground a crater may open, m. */
    private static final int DUG = 24;

    /**
     * No brick up to {@code high} is needed where the ground stands at {@code top}. One depth for all levels: a coarse brick left out earlier than
     * its finer ones would leave those without a parent, and the blast at the surface without any fine cell.
     */
    static boolean under(int high, float top) { return top - DUG >= high; }

    @Override
    public boolean solid(int l, int bx, int by, int bz) {
        int s = (int) (MatterGrid.ACROSS[l] * 16), high = (int) ((by + 1) * MatterGrid.UP[l] * 16), step = Math.max(1, s / 8), x0 = bx * s + originX, z0 = bz * s + originZ;
        chunkX = Integer.MIN_VALUE;
        if (high <= level.getMinBuildHeight()) return true;
        for (int x = 0; x < s; x += step) for (int z = 0; z < s; z += step) if (!under(high, top(x0 + x, z0 + z))) return false;
        return !deep || closed(x0 >> 4, z0 >> 4, Math.max(1, s >> 4), high - (int) (MatterGrid.UP[l] * 16), high);
    }

    /** No air in the chunks there between the two heights, or none known. */
    private boolean closed(int cx, int cz, int n, int low, int high) {
        int from = Math.max(SectionPos.blockToSectionCoord(low), level.getMinSection()), to = Math.min(SectionPos.blockToSectionCoord(high - 1), level.getMaxSection() - 1);
        for (int x = cx; x < cx + n; x++) for (int z = cz; z < cz + n; z++) {
            LevelChunk c = chunk(x, z); if (c == null) continue;
            for (int y = from; y <= to; y++) if (c.getSection(c.getSectionIndexFromSectionY(y)).maybeHas(b -> !BlockGas.solid(b))) return false;
        }
        return true;
    }

    @Override
    public boolean fill(int l, int bx, int by, int bz, ByteBuffer out) {
        GasBricks.Brick b = bricks.ask(l, bx + shift(originX, l), by, bz + shift(originZ, l));
        while (exact && b.cells() == null) await();
        if (b.cells() != null) { out.put(0, b.cells()); return true; }
        chunkX = Integer.MIN_VALUE;
        estimate(l, bx, by, bz, (x, z) -> top(x + originX, z + originZ), roofed ? this::open : null, out);
        return false;
    }

    @Override
    public void reread(Place to) {
        if (read.isEmpty()) return;
        List<GasBricks.Brick> now = List.copyOf(read); read.clear();
        for (GasBricks.Brick b : now) to.brick(b.level(), b.x() - shift(originX, b.level()), b.y(), b.z() - shift(originZ, b.level()));
    }

    @Override
    public void release(int l, int bx, int by, int bz) { bricks.release(l, bx + shift(originX, l), by, bz + shift(originZ, l)); }

    /** The block there is known and lets gas through. */
    private boolean open(int x, int y, int z) {
        LevelChunk c = chunk(x + originX >> 4, z + originZ >> 4);
        return c != null && !BlockGas.solid(c.getBlockState(at.set(x + originX, y, z + originZ)));
    }

    interface Open { boolean at(int x, int y, int z); }

    /**
     * Columns solid up to their first surface {@code top}, sampled up to 4 × 4 a cell; with {@code open}, cells under it are open where the
     * block in their middle is: a burst in a house gives its matter at once, before the blocks are read.
     */
    static void estimate(int l, int bx, int by, int bz, java.util.function.IntBinaryOperator top, @Nullable Open open, ByteBuffer out) {
        float s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l]; int k = (int) Math.clamp(s, 1, 4), n = 19 * k; int[] h = new int[n * n];
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) h[z * n + x] = top.applyAsInt((int) Math.floor((bx * 16 - 2 + (x + .5f) / k) * s), (int) Math.floor((bz * 16 - 2 + (z + .5f) / k) * s));
        boolean[] in = new boolean[open == null ? 0 : 19 * 19 * 19];
        for (int i = 0; i < in.length; i++) in[i] = open.at((int) Math.floor((bx * 16 - 1.5f + i % 19) * s), (int) Math.floor((by * 16 - 1.5f + i / 19 % 19) * t), (int) Math.floor((bz * 16 - 1.5f + i / 361) * s));
        for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++) {
            // the surface under a cell and beside it: over all of it the cell is open, under all of it shut
            int least = Integer.MAX_VALUE, most = Integer.MIN_VALUE;
            for (int j = -1; j < k; j++) for (int i = -1; i < k; i++) { int v = h[((z + 1) * k + j) * n + (x + 1) * k + i]; least = Math.min(least, v); most = Math.max(most, v); }
            for (int y = 0; y < 18; y++) {
                float low = (by * 16 + y - 1) * t, ox = 0, oy = 0, oz = 0, w = 0;
                if (most <= low - Math.min(t, 1) * .5f) { out.putInt(((z * 18 + y) * 18 + x) * 4, -1); continue; }
                if (least < low + t) {
                    for (int j = 0; j < k; j++) for (int i = 0; i < k; i++) {
                        int q = ((z + 1) * k + j) * n + (x + 1) * k + i; float f = Math.clamp((low + t - h[q]) / t, 0, 1);
                        w += f; if (h[q] <= low - Math.min(t, 1) * .5f) oy++;
                        if (i == 0) ox += Math.min(f, Math.clamp((low + t - h[q - 1]) / t, 0, 1));
                        if (j == 0) oz += Math.min(f, Math.clamp((low + t - h[q - n]) / t, 0, 1));
                    }
                    ox /= k; oy /= k * k; oz /= k; w /= k * k;
                }
                int c = ((z + 1) * 19 + y + 1) * 19 + x + 1;
                if (in.length > 0 && in[c]) { w = 1; if (in[c - 1]) ox = 1; if (in[c - 19]) oy = 1; if (in[c - 361]) oz = 1; }
                put(out, ((z * 18 + y) * 18 + x) * 4, ox, oy, oz, w);
            }
        }
    }

    private static void put(ByteBuffer o, int i, float x, float y, float z, float w) {
        o.put(i, (byte) Math.round(x * 255)); o.put(i + 1, (byte) Math.round(y * 255)); o.put(i + 2, (byte) Math.round(z * 255)); o.put(i + 3, MatterBlocks.air(w));
    }
}
