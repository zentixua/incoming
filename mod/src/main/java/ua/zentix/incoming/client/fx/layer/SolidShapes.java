package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import ua.zentix.incoming.Incoming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What each block state holds back of a beam of light, as one byte of {@link Solids}: 0 nothing (air, plants, glass, water), {@link #SOLID} a full opaque
 * block, {@link #LEAF} leaves, 1…{@value #MOST} a part block by the boxes of its own shape (slab, stairs, door, fence, snow, path): a row of a small table on the
 * card, {@value #BOXES} boxes at most. Numbers are given as shapes are met; the game has far fewer boxes than states.
 */
public final class SolidShapes {
    static final int SOLID = 255, LEAF = 127, MOST = 126, BOXES = 4;
    /** Share of the beam that passes where a shape is drawn with holes its box does not have (fence, bars, ladder, chain). */
    private static final float SPARSE = .5f;
    /** Asked where a packet is read too ({@code client/FlashBurn}). */
    private static final ConcurrentHashMap<BlockState, Integer> KNOWN = new ConcurrentHashMap<>();
    private static final List<float[]> ROWS = new CopyOnWriteArrayList<>();
    private static int texture = -1, uploaded;
    private static boolean full;

    private SolidShapes() {}

    /** Any thread. */
    public static int code(BlockState s) {
        Integer at = KNOWN.get(s);
        if (at != null) return at;
        synchronized (KNOWN) {
            return KNOWN.computeIfAbsent(s, SolidShapes::ask);
        }
    }

    private static int ask(BlockState s) {
        if (s.isAir()) return 0;
        Block b = s.getBlock();
        if (b instanceof LeavesBlock || s.is(BlockTags.LEAVES)) return LEAF;
        if (s.getRenderShape() == RenderShape.INVISIBLE || b instanceof LiquidBlock || b instanceof HalfTransparentBlock || b instanceof StainedGlassPaneBlock || b == Blocks.GLASS_PANE || s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES)) return 0;
        try {
            if (s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return SOLID;
            boolean snow = b instanceof SnowLayerBlock;
            if (!snow && s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) return 0;
            boolean sparse = b instanceof FenceBlock || b instanceof FenceGateBlock || b instanceof IronBarsBlock || b instanceof LadderBlock || b instanceof ChainBlock;
            return shape(row(s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), sparse ? SPARSE : 0));
        } catch (RuntimeException ex) {
            // a block of another mod whose shape needs its place in the world: it casts nothing
            return 0;
        }
    }

    /** Boxes, the largest first: low corner and the share that passes, high corner and how many boxes there are. */
    static float[] row(VoxelShape shape, float pass) {
        List<AABB> boxes = new ArrayList<>(shape.toAabbs());
        boxes.removeIf(b -> b.getXsize() * b.getYsize() * b.getZsize() < 1e-4);
        boxes.sort(java.util.Comparator.comparingDouble(b -> -b.getXsize() * b.getYsize() * b.getZsize()));
        float[] row = new float[8 * BOXES];
        int n = Math.min(boxes.size(), BOXES);
        for (int i = 0; i < n; i++) {
            AABB b = boxes.get(i);
            for (Direction.Axis a : Direction.Axis.values()) {
                row[8 * i + a.ordinal()] = (float) Math.clamp(b.min(a), 0, 1);
                row[8 * i + 4 + a.ordinal()] = (float) Math.clamp(b.max(a), 0, 1);
            }
            row[8 * i + 3] = pass;
            row[8 * i + 7] = n;
        }
        return row;
    }

    private static int shape(float[] row) {
        if (row[7] == 0) return 0;
        for (int i = 0; i < ROWS.size(); i++) if (Arrays.equals(ROWS.get(i), row)) return i + 1;
        if (ROWS.size() == MOST) {
            if (!full) Incoming.LOG.info("Nuclear light: more than {} shapes of part blocks here, the rest cast no shadow of the ball", MOST);
            full = true;
            return 0;
        }
        ROWS.add(row);
        return ROWS.size();
    }

    /** Height of what holds back light in this state's own block, 0…1 (1: a full block, leaves). */
    static float top(BlockState s) {
        int c = code(s);
        if (c == SOLID || c == LEAF) return 1;
        if (c == 0) return 0;
        float top = 0;
        float[] row = ROWS.get(c - 1);
        for (int i = 0; i < row[7]; i++) top = Math.max(top, row[8 * i + 5]);
        return top;
    }

    /** The table: a row a shape by its number, two texels a box. */
    static int texture() {
        if (texture < 0) {
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            uploaded = -1;
        }
        int rows = ROWS.size();
        if (uploaded != rows) {
            float[] all = new float[4 * 2 * BOXES * (MOST + 2)];
            for (int i = 0; i < rows; i++) System.arraycopy(ROWS.get(i), 0, all, (i + 1) * 8 * BOXES, 8 * BOXES);
            GlStateManager._bindTexture(texture);
            BallGround.packed();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, 2 * BOXES, MOST + 2, 0, GL11.GL_RGBA, GL11.GL_FLOAT, all);
            uploaded = rows;
        }
        return texture;
    }
}
