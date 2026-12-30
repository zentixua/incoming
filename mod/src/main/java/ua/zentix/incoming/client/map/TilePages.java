package ua.zentix.incoming.client.map;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.renderer.GameRenderer;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Pictures of the map's tiles on the card, many in one texture as in the game's own atlases: a view of a thousand tiles goes out in a few draw calls, not in a thousand. A picture is known by its
 * slot. Render thread.
 */
final class TilePages {
    static final int TILE = TerrainTiles.SIZE;
    /** Tiles along a page's side: 1024 pixels, 4 MB. */
    private static final int SIDE = 16, SLOTS = SIDE * SIDE;
    /** A two-hundredth of a tile's pixel: a pixel of the screen right on a tile's edge must not take its colour from the neighbour in the page. */
    private static final float INSET = 0.005f / (SIDE * TILE);
    /** No picture. */
    static final int NONE = -1;

    /** Texture of each page. */
    private final IntArrayList pages = new IntArrayList();
    private final IntArrayList free = new IntArrayList();
    /** Quads of the level being drawn: slot; x0, y0, x1, y1. */
    private final IntArrayList slots = new IntArrayList();
    private final FloatArrayList edges = new FloatArrayList();
    /** Where a tile is painted before it goes to the card. */
    @Nullable
    private NativeImage canvas;

    /** Puts {@code pixels} into {@code slot}, or into a new one for {@link #NONE}; the slot. */
    int put(int slot, int[] pixels) {
        if (slot == NONE) {
            if (free.isEmpty()) {
                int page = TextureUtil.generateTextureId();
                TextureUtil.prepareImage(page, SIDE * TILE, SIDE * TILE);
                for (int i = SLOTS - 1; i >= 0; i--) free.push(pages.size() * SLOTS + i);
                pages.add(page);
            }
            slot = free.popInt();
        }
        if (canvas == null) canvas = new NativeImage(TILE, TILE, false);
        for (int i = 0, z = 0; z < TILE; z++) for (int x = 0; x < TILE; x++) canvas.setPixelRGBA(x, z, pixels[i++]);
        GlStateManager._bindTexture(pages.getInt(slot / SLOTS));
        canvas.upload(0, slot % SIDE * TILE, slot % SLOTS / SIDE * TILE, false);
        return slot;
    }

    void free(int slot) {
        if (slot != NONE) free.push(slot);
    }

    boolean isEmpty() {
        return pages.isEmpty();
    }

    /** Every page off the card. */
    void clear() {
        pages.forEach(TextureUtil::releaseTextureId);
        pages.clear();
        free.clear();
    }

    /** The picture in this rectangle, at the next {@link #flush}. */
    void add(int slot, float x0, float y0, float x1, float y1) {
        slots.add(slot);
        edges.add(x0);
        edges.add(y0);
        edges.add(x1);
        edges.add(y1);
    }

    /** Draws what was added, which must not overlap: it goes out page by page. */
    void flush(Matrix4f pose) {
        for (int page = 0; page < pages.size(); page++) {
            BufferBuilder b = null;
            for (int i = 0; i < slots.size(); i++) {
                int slot = slots.getInt(i);
                if (slot / SLOTS != page) continue;
                if (b == null) b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                float u = slot % SIDE / (float) SIDE + INSET, v = slot % SLOTS / SIDE / (float) SIDE + INSET, end = 1f / SIDE - 2 * INSET;
                float x0 = edges.getFloat(4 * i), y0 = edges.getFloat(4 * i + 1), x1 = edges.getFloat(4 * i + 2), y1 = edges.getFloat(4 * i + 3);
                b.addVertex(pose, x0, y0, 0).setUv(u, v);
                b.addVertex(pose, x0, y1, 0).setUv(u, v + end);
                b.addVertex(pose, x1, y1, 0).setUv(u + end, v + end);
                b.addVertex(pose, x1, y0, 0).setUv(u + end, v);
            }
            if (b == null) continue;
            RenderSystem.setShaderTexture(0, pages.getInt(page));
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        slots.clear();
        edges.clear();
    }
}
