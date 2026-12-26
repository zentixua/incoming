package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Which columns of the loaded chunks round the player are topped by water, block by block: for {@link WaterDecal}, where a shader pack's shifted
 * frame moves a height by more than parts water from land. One texture of {@link #SIDE}² chunks whose place is the chunk's own modulo the side, so
 * a step of the player rewrites only the chunks that came in; red: water, green: known. Read a few chunks a frame, only while a ring lies on water.
 */
final class NearWater {
    /** Chunks a side: more than the longest render distance's 32 each way are never loaded; a power of two. */
    static final int SIDE = 64;
    private static final int BLOCKS = SIDE * 16;
    /** Reading takes no longer a frame, ns: the whole of the longest render distance within a second or two. */
    private static final long NANOS = 300_000;
    /** Chunks a frame once all are read: water that came or went is seen within seconds. */
    private static final int AGAIN = 4;
    private static final long NONE = ChunkPos.INVALID_CHUNK_POS;

    private static final long[] AT = new long[SIDE * SIDE];
    private static final ByteBuffer TILE = BufferUtils.createByteBuffer(16 * 16 * 2);
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static int texture = -1, next, cx, cz;
    /** Tiles looked at since the map was emptied, up to all of them. */
    private static int seen;

    private NearWater() {}

    /** Tile {@code i} belongs to this chunk coordinate while the player's is {@code centre}: from {@code centre − SIDE/2} on. */
    static int chunk(int i, int centre) {
        int from = centre - SIDE / 2;
        return from + Math.floorMod(i - from, SIDE);
    }

    static int texture() {
        return Math.max(texture, 0);
    }

    /** Corner of the player's chunk, blocks: the map reaches {@link #BLOCKS}/2 from it each way. */
    static int middleX() {
        return cx * 16;
    }

    static int middleZ() {
        return cz * 16;
    }

    /** A world coordinate's place in the map, blocks. */
    static float place(double at) {
        return (float) (at - Math.floor(at / BLOCKS) * BLOCKS);
    }

    /** A frame with rings: the player at {@code x}, {@code z}. */
    static void read(@Nullable ClientLevel level, double x, double z) {
        if (level == null) return;
        cx = (int) Math.floor(x / 16);
        cz = (int) Math.floor(z / 16);
        boolean empty = texture < 0;
        if (empty) {
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        } else {
            GlStateManager._bindTexture(texture);
        }
        WaterDecal.unpacked();
        if (world.get() != level) {
            world = new WeakReference<>(level);
            empty = true;
        }
        int gone = 0;
        for (int i = 0; i < AT.length && !empty; i++) if (AT[i] != NONE && AT[i] != key(i)) gone++;
        // a leap: all anew
        if (gone > 2 * SIDE) empty = true;
        if (empty) {
            Arrays.fill(AT, NONE);
            next = seen = 0;
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG8, BLOCKS, BLOCKS, 0, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE, BufferUtils.createByteBuffer(BLOCKS * BLOCKS * 2));
        } else if (gone > 0) {
            for (int k = 0; k < TILE.capacity(); k++) TILE.put(k, (byte) 0);
            for (int i = 0; i < AT.length; i++) {
                if (AT[i] == NONE || AT[i] == key(i)) continue;
                AT[i] = NONE;
                lay(i);
            }
            seen = 0;
        }
        long end = System.nanoTime() + NANOS;
        int again = 0;
        for (int n = 0; n < AT.length && System.nanoTime() < end; n++) {
            int i = next;
            next = (next + 1) % AT.length;
            boolean over = seen >= AT.length;
            if (!over) seen++;
            LevelChunk c = level.getChunkSource().getChunk(chunk(i % SIDE, cx), chunk(i / SIDE, cz), false);
            if (c == null || c.isEmpty()) continue;
            if (over && again++ >= AGAIN) break;
            column(c);
            AT[i] = key(i);
            lay(i);
        }
    }

    private static long key(int i) {
        return ChunkPos.asLong(chunk(i % SIDE, cx), chunk(i / SIDE, cz));
    }

    private static void column(LevelChunk c) {
        for (int k = 0; k < 256; k++) {
            int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING, k & 15, k >> 4);
            boolean wet = top >= c.getMinBuildHeight() && c.getFluidState(POS.set(k & 15, top, k >> 4)).is(FluidTags.WATER);
            TILE.put(2 * k, (byte) (wet ? 255 : 0));
            TILE.put(2 * k + 1, (byte) 255);
        }
    }

    private static void lay(int i) {
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 16 * (i % SIDE), 16 * (i / SIDE), 16, 16, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE, TILE);
    }
}
