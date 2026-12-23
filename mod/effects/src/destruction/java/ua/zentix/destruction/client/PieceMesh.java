package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Faces of a piece, from the blocks' own models, once; every frame only turns and moves them. Faces between two blocks of the piece are
 * left out, corners are darkened as the game darkens them in a wall, so a wall that begins to fall looks as it stood.
 */
final class PieceMesh {
    /** Faces of one kind of drawing: nine numbers a corner (place from the centre, u, v, red, green, blue), a normal a face, the block it is of, whether it glows by itself. */
    record Layer(RenderType type, float[] corners, float[] normals, int[] block, boolean[] shade, boolean[] glows) {
        static final int CORNER = 8, FACE = CORNER * 4;
    }

    final List<Layer> layers = new ArrayList<>();
    /** Light at each block, packed; made anew now and then as the piece goes on. */
    final int[] light;
    int lit = -1, faces;

    private static final class Open {
        final FloatArrayList corners = new FloatArrayList(), normals = new FloatArrayList();
        final IntArrayList block = new IntArrayList();
        final List<Boolean> shade = new ArrayList<>(), glows = new ArrayList<>();
    }

    /** {@code data}: what each block's model was told of its place while it stood there: char, a frame's filling, joined pictures. */
    PieceMesh(BlockState[] states, ModelData[] data, BlockPos[] stood, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
        int n = states.length;
        light = new int[n];
        Long2IntOpenHashMap at = new Long2IntOpenHashMap(n * 2);
        at.defaultReturnValue(-1);
        for (int i = 0; i < n; i++) at.put(BlockPos.asLong(lx[i], ly[i], lz[i]), i);
        var mc = Minecraft.getInstance();
        Map<RenderType, Open> open = new LinkedHashMap<>();
        RandomSource random = RandomSource.create();
        for (int i = 0; i < n; i++) {
            BlockState s = states[i];
            if (s.getRenderShape() != RenderShape.MODEL) continue;
            var model = mc.getBlockRenderer().getBlockModel(s);
            long seed = s.getSeed(stood[i]);
            random.setSeed(seed);
            for (RenderType chunk : model.getRenderTypes(s, random, data[i])) {
                Open o = open.computeIfAbsent(RenderTypeHelper.getMovingBlockRenderType(chunk), t -> new Open());
                for (int d = 0; d < 7; d++) {
                    Direction side = d == 6 ? null : Direction.from3DDataValue(d);
                    if (side != null) {
                        int j = at.get(BlockPos.asLong(lx[i] + side.getStepX(), ly[i] + side.getStepY(), lz[i] + side.getStepZ()));
                        if (j >= 0 && (states[j].isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) || states[j].getBlock() == s.getBlock() && !s.canOcclude())) continue;
                    }
                    random.setSeed(seed);
                    for (BakedQuad q : model.getQuads(s, side, random, data[i], chunk)) face(mc, o, q, s, stood[i], i, lx[i], ly[i], lz[i], cx, cy, cz, at);
                }
            }
        }
        for (var e : open.entrySet()) {
            Open o = e.getValue();
            if (o.block.isEmpty()) continue;
            boolean[] shade = new boolean[o.shade.size()];
            boolean[] glows = new boolean[shade.length];
            for (int i = 0; i < shade.length; i++) {
                shade[i] = o.shade.get(i);
                glows[i] = o.glows.get(i);
            }
            layers.add(new Layer(e.getKey(), o.corners.toFloatArray(), o.normals.toFloatArray(), o.block.toIntArray(), shade, glows));
            faces += shade.length;
        }
    }

    private static void face(Minecraft mc, Open o, BakedQuad q, BlockState s, BlockPos stood, int block, int x, int y, int z, float cx, float cy, float cz, Long2IntOpenHashMap at) {
        int tint = q.isTinted() ? mc.getBlockColors().getColor(s, mc.level, stood, q.getTintIndex()) : -1;
        float r = (tint >> 16 & 255) / 255f, g = (tint >> 8 & 255) / 255f, b = (tint & 255) / 255f;
        int[] v = q.getVertices();
        Direction d = q.getDirection();
        for (int c = 0; c < 4; c++) {
            float px = Float.intBitsToFloat(v[c * 8]), py = Float.intBitsToFloat(v[c * 8 + 1]), pz = Float.intBitsToFloat(v[c * 8 + 2]);
            float dark = corner(at, x, y, z, d, px, py, pz);
            // red is the lowest byte of a corner's own colour
            int own = v[c * 8 + 3];
            o.corners.add(x + px - .5f - cx);
            o.corners.add(y + py - .5f - cy);
            o.corners.add(z + pz - .5f - cz);
            o.corners.add(Float.intBitsToFloat(v[c * 8 + 4]));
            o.corners.add(Float.intBitsToFloat(v[c * 8 + 5]));
            o.corners.add(r * dark * (own & 255) / 255);
            o.corners.add(g * dark * (own >> 8 & 255) / 255);
            o.corners.add(b * dark * (own >> 16 & 255) / 255);
        }
        o.normals.add(d.getStepX());
        o.normals.add(d.getStepY());
        o.normals.add(d.getStepZ());
        o.block.add(block);
        o.shade.add(q.isShade());
        o.glows.add((v[6] & 0xF0) == 0xF0);
    }

    /** Darkness of a face's corner between the blocks round it. */
    private static float corner(Long2IntOpenHashMap at, int x, int y, int z, Direction d, float px, float py, float pz) {
        int sx = px > .5f ? 1 : -1, sy = py > .5f ? 1 : -1, sz = pz > .5f ? 1 : -1;
        x += d.getStepX();
        y += d.getStepY();
        z += d.getStepZ();
        boolean a, b, c;
        switch (d.getAxis()) {
            case X -> {
                a = at.containsKey(BlockPos.asLong(x, y + sy, z));
                b = at.containsKey(BlockPos.asLong(x, y, z + sz));
                c = at.containsKey(BlockPos.asLong(x, y + sy, z + sz));
            }
            case Y -> {
                a = at.containsKey(BlockPos.asLong(x + sx, y, z));
                b = at.containsKey(BlockPos.asLong(x, y, z + sz));
                c = at.containsKey(BlockPos.asLong(x + sx, y, z + sz));
            }
            default -> {
                a = at.containsKey(BlockPos.asLong(x + sx, y, z));
                b = at.containsKey(BlockPos.asLong(x, y + sy, z));
                c = at.containsKey(BlockPos.asLong(x + sx, y + sy, z));
            }
        }
        return 1 - .2f * ((a ? 1 : 0) + (b ? 1 : 0) + (c || a && b ? 1 : 0));
    }
}
