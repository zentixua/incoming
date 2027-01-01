package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.booleans.BooleanArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.run.Shown;

/**
 * Faces of a piece, from the blocks' own models, once; every frame only turns and moves them. Faces between two blocks of the piece are
 * left out, corners are darkened as the game darkens them in a wall, so a wall that begins to fall looks as it stood.
 */
final class PieceMesh {
    /** Faces of one kind of drawing: nine numbers a corner (place from the centre, u, v, red, green, blue), a normal a face, the block it is of, whether it glows by itself. */
    record Layer(RenderType type, float[] corners, float[] normals, int[] block, boolean[] shade, boolean[] glows, int @Nullable [] some) {
        static final int CORNER = 8, FACE = CORNER * 4;

        /** How many faces are drawn: all, or {@link #some}. */
        int faces() {
            return some == null ? block.length : some.length;
        }

        int face(int i) {
            return some == null ? i : some[i];
        }
    }

    final List<Layer> layers = new ArrayList<>();
    /** Light at each block, packed; made anew now and then as the piece goes on. */
    int[] light;
    int lit = -1;
    /** Of a {@link #rough} one, whose corners are the whole piece's: its centre there, and the number here of each of its blocks. */
    final float ox, oy, oz;
    final int @Nullable [] own;
    /** Made in no time of the piece it broke off: where the break went through there is no face yet. */
    final boolean rough;
    /** It is drawn though its wall stands yet: a tower's pieces come to be drawn by and by. */
    boolean early;
    /** Whose it is, for a piece that may break. */
    Shown.@Nullable Part part;

    private static final class Open {
        final FloatArrayList corners = new FloatArrayList(), normals = new FloatArrayList();
        final IntArrayList block = new IntArrayList();
        final BooleanArrayList shade = new BooleanArrayList(), glows = new BooleanArrayList();
    }

    /** {@code data}: what each block's model was told of its place while it stood there: char, a frame's filling, joined pictures. */
    PieceMesh(BlockState[] states, ModelData[] data, BlockPos[] stood, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
        int n = states.length;
        light = new int[n];
        ox = oy = oz = 0;
        own = null;
        rough = false;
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
            layers.add(new Layer(e.getKey(), o.corners.toFloatArray(), o.normals.toFloatArray(), o.block.toIntArray(), o.shade.toBooleanArray(), o.glows.toBooleanArray(), null));
        }
    }

    /** Of faces that are made already. */
    PieceMesh(Shown.Part part, List<Layer> layers) {
        this.layers.addAll(layers);
        this.part = part;
        light = new int[part.block.length];
        ox = oy = oz = 0;
        own = null;
        rough = false;
    }

    private PieceMesh(PieceMesh of, Shown.Part was, Shown.Part part, List<Layer> layers, int[] own) {
        this.layers.addAll(layers);
        this.own = own;
        light = new int[part.block.length];
        rough = true;
        this.part = part;
        ox = of.ox + was.cx - part.cx;
        oy = of.oy + was.cy - part.cy;
        oz = of.oz + was.cz - part.cz;
    }

    /** What is left of a piece's faces to each of those it broke into, with its light: they are at the same places this moment, so none is seen to change. */
    static PieceMesh[] broken(PieceMesh of, List<Shown.Part> into) {
        Shown.Part was = of.part;
        int n = was.block.length, least = Integer.MAX_VALUE, most = 0;
        for (int b : was.block) {
            least = Math.min(least, b);
            most = Math.max(most, b);
        }
        int[] number = new int[most - least + 1], to = new int[n], at = new int[n];
        Arrays.fill(to, -1);
        for (int k = 0; k < n; k++) number[was.block[k] - least] = k;
        for (int i = 0; i < into.size(); i++) {
            int[] block = into.get(i).block;
            for (int k = 0; k < block.length; k++) {
                to[number[block[k] - least]] = i;
                at[number[block[k] - least]] = k;
            }
        }
        List<List<Layer>> layers = new ArrayList<>();
        for (int i = 0; i < into.size(); i++) layers.add(new ArrayList<>());
        IntArrayList[] faces = new IntArrayList[into.size()];
        for (Layer l : of.layers) {
            for (int i = 0; i < faces.length; i++) faces[i] = new IntArrayList();
            for (int i = 0; i < l.faces(); i++) {
                int f = l.face(i), k = l.block[f], part = to[of.own == null ? k : of.own[k]];
                if (part >= 0) faces[part].add(f);
            }
            for (int i = 0; i < faces.length; i++) if (!faces[i].isEmpty()) layers.get(i).add(new Layer(l.type, l.corners, l.normals, l.block, l.shade, l.glows, faces[i].toIntArray()));
        }
        int[] own = of.own == null ? at : new int[of.own.length];
        if (of.own != null) for (int k = 0; k < own.length; k++) own[k] = of.own[k] < n && of.own[k] >= 0 ? at[of.own[k]] : 0;
        PieceMesh[] out = new PieceMesh[into.size()];
        for (int i = 0; i < out.length; i++) out[i] = new PieceMesh(of, was, into.get(i), layers.get(i), own);
        for (int k = 0; k < n; k++) if (to[k] >= 0) out[to[k]].light[at[k]] = of.light[k];
        for (PieceMesh m : out) {
            m.lit = of.lit;
            m.early = of.early;
        }
        return out;
    }

    /** It is the same piece: its light is known. */
    PieceMesh after(@Nullable PieceMesh rough, Shown.Part part) {
        this.part = part;
        early = rough != null && rough.early;
        if (rough == null || rough.lit < 0) return this;
        System.arraycopy(rough.light, 0, light, 0, light.length);
        lit = rough.lit;
        return this;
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
