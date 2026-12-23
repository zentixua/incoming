package ua.zentix.incoming.client.fx.probe;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * Gas occupancy at block resolution around the eye ({@code docs/design/smoke-matter.md} section 5): per block, whether gas
 * can cross it along x, y and z, from its collision shape's face projections and two block tags. A toroidal 128^3 window of
 * 16^3 sections (no rereading when the eye moves, only the sections that enter), read nearest first within a frame budget;
 * an unread section is open air. The march reads the gas-open share (R8: 255 open, 0 where all three axes are held); rooms take
 * the flags ({@link Rooms}). Render thread only.
 */
public final class GasCells {
    private GasCells() {}

    /** Gas passes whatever the collision (leaves, fences, bars, carpets, scaffolding). */
    public static final TagKey<Block> GAS_PASSES = TagKey.create(Registries.BLOCK, Incoming.id("gas_passes"));
    /** Gas held on all faces whatever the collision (mods). */
    public static final TagKey<Block> GAS_HOLDS = TagKey.create(Registries.BLOCK, Incoming.id("gas_holds"));

    public static final int SIZE = 128, SECTIONS = SIZE / 16, SLOTS = SECTIONS * SECTIONS * SECTIONS;
    /** Reading budget per frame, ns; rereads for freshness per frame (a full window in ~2 s at 60 frames/s). */
    static final long BUDGET_NANOS = 1_000_000;
    static final int REFRESH = 4;

    /** Flags per block, toroidal: index ((y & 127) * 128 + (z & 127)) * 128 + (x & 127). */
    private static final byte[] FLAGS = new byte[SIZE * SIZE * SIZE];
    private static final long[] STORED = new long[SLOTS];
    /** The section each slot shows open while unread (filled once per assignment). */
    private static final long[] ASSIGNED = new long[SLOTS];
    private static final IdentityHashMap<BlockState, Byte> SHAPES = new IdentityHashMap<>();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static int texture = -1;
    private static int sx0, sy0, sz0, refreshAt, readSections;
    private static long uploadBytes;
    private static ByteBuffer upload;

    static {
        Arrays.fill(STORED, Long.MIN_VALUE);
        Arrays.fill(ASSIGNED, Long.MIN_VALUE);
    }

    /** Window section origin (block coordinates of its min corner). */
    public static int minX() { return sx0 * 16; }
    public static int minY() { return sy0 * 16; }
    public static int minZ() { return sz0 * 16; }

    public static int texture() {
        return texture;
    }

    /** Bytes uploaded since the last call (stats line). */
    public static long takeUpload() {
        long b = uploadBytes;
        uploadBytes = 0;
        return b;
    }

    /** Sections read since the last call. */
    public static int takeRead() {
        int n = readSections;
        readSections = 0;
        return n;
    }

    /** Flags of block (x, y, z) if it is inside the window, else 0 (open). */
    public static byte flags(int x, int y, int z) {
        if (x < sx0 * 16 || y < sy0 * 16 || z < sz0 * 16 || x >= sx0 * 16 + SIZE || y >= sy0 * 16 + SIZE || z >= sz0 * 16 + SIZE) return 0;
        return FLAGS[index(x, y, z)];
    }

    private static int index(int x, int y, int z) {
        return ((y & 127) * SIZE + (z & 127)) * SIZE + (x & 127);
    }

    /** Copies the window region from (x0, y0, z0), size nx x ny x nz, into {@code out} in {@link Rooms} order. */
    public static void copy(int x0, int y0, int z0, int nx, int ny, int nz, byte[] out) {
        for (int y = 0; y < ny; y++)
            for (int z = 0; z < nz; z++)
                for (int x = 0; x < nx; x++) out[(y * nz + z) * nx + x] = flags(x0 + x, y0 + y, z0 + z);
    }

    /** Frees the texture (resource reload, probe off). */
    public static void close() {
        if (texture > 0) GL11.glDeleteTextures(texture);
        texture = -1;
        Arrays.fill(STORED, Long.MIN_VALUE);
        Arrays.fill(ASSIGNED, Long.MIN_VALUE);
    }

    /** Updates the window around the eye block (ex, ey, ez): new sections first open, then read nearest first. */
    public static void update(ClientLevel level, int ex, int ey, int ez) {
        ensure();
        if (level != world.get()) {
            Arrays.fill(STORED, Long.MIN_VALUE);
            Arrays.fill(ASSIGNED, Long.MIN_VALUE);
            SHAPES.clear();
            world = new WeakReference<>(level);
        }
        sx0 = (ex >> 4) - SECTIONS / 2;
        sy0 = (ey >> 4) - SECTIONS / 2;
        sz0 = (ez >> 4) - SECTIONS / 2;
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        long[] order = new long[SLOTS];
        int pending = 0, i = 0;
        for (int sx = sx0; sx < sx0 + SECTIONS; sx++)
            for (int sy = sy0; sy < sy0 + SECTIONS; sy++)
                for (int sz = sz0; sz < sz0 + SECTIONS; sz++) {
                    int slot = slot(sx, sy, sz);
                    long key = key(sx, sy, sz);
                    boolean due = Math.floorMod(i++ - refreshAt, SLOTS) < REFRESH;
                    if (STORED[slot] != key) {
                        // a new section in this slot: open until read (never the previous section's walls here)
                        if (ASSIGNED[slot] != key) {
                            fill(sx, sy, sz, (byte) 0);
                            ASSIGNED[slot] = key;
                        }
                    } else if (!due) continue;
                    int dx = sx * 16 + 8 - ex, dy = sy * 16 + 8 - ey, dz = sz * 16 + 8 - ez;
                    order[pending++] = ((long) (dx * dx + dy * dy + dz * dz) << 20) | ((long) (sx - sx0) << 8) | ((long) (sy - sy0) << 4) | (sz - sz0);
                }
        refreshAt = (refreshAt + REFRESH) % SLOTS;
        Arrays.sort(order, 0, pending);
        long start = System.nanoTime();
        for (int k = 0; k < pending; k++) {
            if (k > 0 && System.nanoTime() - start > BUDGET_NANOS) break;
            long o = order[k];
            int sx = sx0 + (int) ((o >> 8) & 15), sy = sy0 + (int) ((o >> 4) & 15), sz = sz0 + (int) (o & 15);
            if (read(level, sx, sy, sz)) STORED[slot(sx, sy, sz)] = key(sx, sy, sz);
        }
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
    }

    private static int slot(int sx, int sy, int sz) {
        return ((sy & 7) * SECTIONS + (sz & 7)) * SECTIONS + (sx & 7);
    }

    private static long key(int sx, int sy, int sz) {
        return ((long) (sx & 0x3FFFFF) << 42) | ((long) (sy & 0xFFFFF) << 22) | (sz & 0x3FFFFF);
    }

    /** Reads one section's flags and uploads it; false while its chunk is not loaded (stays open, read again later). */
    private static boolean read(ClientLevel level, int sx, int sy, int sz) {
        readSections++;
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, false);
        if (chunk == null) return false;
        int index = chunk.getSectionIndexFromSectionY(sy);
        if (index < 0 || index >= chunk.getSectionsCount()) {
            fill(sx, sy, sz, (byte) 0);
            return true;
        }
        LevelChunkSection section = chunk.getSection(index);
        if (section.hasOnlyAir()) {
            fill(sx, sy, sz, (byte) 0);
            return true;
        }
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++)
                    FLAGS[index(sx * 16 + x, sy * 16 + y, sz * 16 + z)] = flagsOf(section.getBlockState(x, y, z));
        send(sx, sy, sz);
        return true;
    }

    private static void fill(int sx, int sy, int sz, byte v) {
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++) {
                int at = index(sx * 16, sy * 16 + y, sz * 16 + z);
                Arrays.fill(FLAGS, at, at + 16, v);
            }
        send(sx, sy, sz);
    }

    private static void send(int sx, int sy, int sz) {
        ByteBuffer b = upload;
        b.clear();
        // GL order: x fastest, then y (rows), then z (images), as the march samples (x, y, z); a block holds no matter
        // only when it holds gas along all three axes (design section 5)
        for (int z = 0; z < 16; z++)
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) b.put(FLAGS[index(sx * 16 + x, sy * 16 + y, sz * 16 + z)] == Rooms.SOLID ? 0 : (byte) 255);
        b.flip();
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, (sx & 7) * 16, (sy & 7) * 16, (sz & 7) * 16, 16, 16, 16, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b);
        uploadBytes += 4096;
    }

    /** Gas flags of a block state (cached): {@link Rooms#BLOCK_X}... */
    public static byte flagsOf(BlockState state) {
        Byte f = SHAPES.get(state);
        if (f != null) return f;
        byte v;
        if (state.isAir() || state.is(GAS_PASSES)) v = 0;
        else if (state.is(GAS_HOLDS)) v = Rooms.SOLID;
        else v = flagsOf(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        SHAPES.put(state, v);
        return v;
    }

    /** An axis is held when the shape's projection along it covers the whole face (sampled 4 x 4). */
    static byte flagsOf(VoxelShape shape) {
        if (shape.isEmpty()) return 0;
        List<AABB> boxes = shape.toAabbs();
        int v = 0;
        for (int axis = 0; axis < 3; axis++) {
            boolean all = true;
            for (int i = 0; i < 4 && all; i++)
                for (int j = 0; j < 4 && all; j++) {
                    double a = (i + 0.5) / 4, b = (j + 0.5) / 4;
                    boolean hit = false;
                    for (AABB box : boxes) {
                        boolean in = switch (axis) {
                            case 0 -> box.minY <= a && a <= box.maxY && box.minZ <= b && b <= box.maxZ;
                            case 1 -> box.minX <= a && a <= box.maxX && box.minZ <= b && b <= box.maxZ;
                            default -> box.minX <= a && a <= box.maxX && box.minY <= b && b <= box.maxY;
                        };
                        if (in) {
                            hit = true;
                            break;
                        }
                    }
                    all = hit;
                }
            if (all) v |= 1 << axis;
        }
        return (byte) v;
    }

    private static void ensure() {
        if (texture > 0) return;
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        ByteBuffer open = MemoryUtil.memAlloc(SIZE * SIZE * SIZE);
        for (int k = 0; k < SIZE * SIZE * SIZE; k++) open.put((byte) 255);
        open.flip();
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, SIZE, SIZE, SIZE, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, open);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        MemoryUtil.memFree(open);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        if (upload == null) upload = MemoryUtil.memAlloc(4096);
        Arrays.fill(FLAGS, (byte) 0);
        Arrays.fill(STORED, Long.MIN_VALUE);
        Arrays.fill(ASSIGNED, Long.MIN_VALUE);
    }
}
