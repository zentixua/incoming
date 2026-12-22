package ua.zentix.incoming.client.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.nio.ByteBuffer;

/** Blocks for the core's proof: whole blocks only, read on the render thread; the provider of its own replaces it. */
final class GameBlocks implements MatterBlocks {
    ClientLevel level;
    int originX, originZ;
    /** Ground where no chunk is loaded: that of the last strike. */
    int ground;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    private LevelChunk chunk;
    private int chunkX = Integer.MIN_VALUE, chunkZ;

    private LevelChunk chunk(int cx, int cz) {
        if (cx != chunkX || cz != chunkZ) { chunk = level.getChunkSource().getChunkNow(cx, cz); chunkX = cx; chunkZ = cz; }
        return chunk;
    }

    private int top(int x, int z) {
        LevelChunk c = chunk(x >> 4, z >> 4);
        return c == null ? ground : c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
    }

    private boolean full(int x, int y, int z) {
        LevelChunk c = chunk(x >> 4, z >> 4);
        if (c == null) return y < ground;
        if (y >= level.getMaxBuildHeight()) return false;
        if (y < level.getMinBuildHeight()) return true;
        LevelChunkSection s = c.getSection(c.getSectionIndex(y));
        if (s.hasOnlyAir()) return false;
        BlockState b = s.getBlockState(x & 15, y & 15, z & 15);
        if (b.isAir()) return false;
        return !b.getFluidState().isEmpty() || b.isCollisionShapeFullBlock(level, at.set(x, y, z));
    }

    @Override
    public float height(float x, float z) { return top((int) Math.floor(x) + originX, (int) Math.floor(z) + originZ); }

    @Override
    public Ground kind(float x, float z) {
        int bx = (int) Math.floor(x) + originX, bz = (int) Math.floor(z) + originZ; LevelChunk c = chunk(bx >> 4, bz >> 4);
        return c == null ? Ground.STONE : kind(c.getBlockState(at.set(bx, top(bx, bz) - 1, bz)));
    }

    static Ground kind(BlockState b) {
        if (!b.getFluidState().isEmpty()) return Ground.WATER;
        if (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.PODZOL) || b.is(Blocks.MYCELIUM) || b.is(BlockTags.LEAVES)) return Ground.TURF;
        return kind(GroundMaterial.of(b));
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

    @Override
    public boolean solid(int l, int bx, int by, int bz) {
        int s = (int) (MatterGrid.ACROSS[l] * 16), high = (int) ((by + 1) * MatterGrid.UP[l] * 16), step = Math.max(1, s / 8), x0 = bx * s + originX, z0 = bz * s + originZ;
        chunkX = Integer.MIN_VALUE;
        if (high <= level.getMinBuildHeight()) return true;
        for (int x = 0; x < s; x += step) for (int z = 0; z < s; z += step) if (top(x0 + x, z0 + z) + (l < 3 ? -24 : 0) < high) return false;
        return true;
    }

    @Override
    public void fill(int l, int bx, int by, int bz, ByteBuffer out) {
        float s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l];
        int n = Math.max(1, (int) s), m = Math.max(1, (int) t); chunkX = Integer.MIN_VALUE;
        for (int z = -1; z <= 16; z++) for (int x = -1; x <= 16; x++) {
            int wx = (int) Math.floor((bx * 16 + x) * s) + originX, wz = (int) Math.floor((bz * 16 + z) * s) + originZ, high = Integer.MIN_VALUE, low = Integer.MAX_VALUE;
            int skip = Math.max(1, n / 4);
            for (int i = -n; i < n + skip; i += skip) for (int j = -n; j < n + skip; j += skip) { int h = top(wx + i, wz + j); high = Math.max(high, h); low = Math.min(low, h); }
            for (int y = -1; y <= 16; y++) {
                int wy = (int) Math.floor((by * 16 + y) * t), k = ((z + 1) * 324 + (y + 1) * 18 + x + 1) * 4;
                if (wy - m >= high) { out.putInt(k, -1); continue; }
                if (l > 2) { // ground height is enough for the proof
                    float f = Math.clamp((wy + m - (high + low) * .5f) / m, 0, 1), g = Math.clamp((wy - (high + low) * .5f) / m + .5f, 0, 1);
                    put(out, k, f > .01f ? f : 0, g > .5f ? 1 : 0, f > .01f ? f : 0, f); continue;
                }
                if (l == 0) {
                    int px = (int) Math.floor((bx * 16 + x - 1) * s) + originX, py = (int) Math.floor((by * 16 + y - 1) * t), pz = (int) Math.floor((bz * 16 + z - 1) * s) + originZ;
                    boolean air = !full(wx, wy, wz);
                    put(out, k, air && !full(px, wy, wz) ? 1 : 0, air && !full(wx, py, wz) ? 1 : 0, air && !full(wx, wy, pz) ? 1 : 0, air ? 1 : 0); continue;
                }
                float ox = 0, oy = 0, oz = 0, w = 0; int h = Math.max(1, n / 2);
                for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                    boolean a = true, b = true, c = true;
                    for (int q = -h; q < h; q++) { a = a && !full(wx + q, wy + i, wz + j); b = b && !full(wx + i, wy + q, wz + j); c = c && !full(wx + i, wy + j, wz + q); }
                    if (n == 1) { boolean o = !full(wx, wy, wz); a = o && !full(wx - 1, wy, wz); b = o && !full(wx, wy - 1, wz); c = o && !full(wx, wy, wz - 1); }
                    if (a) ox++; if (b) oy++; if (c) oz++;
                    for (int q = 0; q < n; q++) if (!full(wx + i, wy + j, wz + q)) w++;
                }
                put(out, k, ox / (n * n), oy / (n * n), oz / (n * n), w / (n * n * n));
            }
        }
    }

    private static void put(ByteBuffer o, int i, float x, float y, float z, float w) {
        o.put(i, (byte) Math.round(x * 255)); o.put(i + 1, (byte) Math.round(y * 255)); o.put(i + 2, (byte) Math.round(z * 255)); o.put(i + 3, (byte) Math.round(w * 255));
    }
}
