package ua.zentix.destruction.client.sweep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/**
 * How a block looks in the terrain a far-distance renderer draws (Voxy), where a block is a pixel or two: six flat pictures, each what is seen of the model straight from that side, and of each
 * picture the one colour it has from there. What stands in the place of such terrain must look so, not as the game draws the block near by. The law and where it was read: {@code voxy.md}.
 */
final class FarSides {
    /** Texels along a side. */
    private static final int N = 16;
    /** A side farther in than this is lit by its own cell, one farther than the second is seen though the neighbour covers it; so much of a side filled hides the neighbour's. */
    private static final double DEEP = .01, OPEN = .3, FLUSH = .1, FILLED = .9;
    /** A texel less opaque than this is not drawn. */
    private static final int LEAST = 25;

    enum Kind { SOLID, CUTOUT, SHEER }

    /** Colour of a texture at a place of its atlas, ARGB. */
    interface Texels {
        int at(float u, float v);
    }

    /** One face of a model: corners in the block, 0 to 1, and in the atlas. */
    record Quad(float[] corners, float[] uv, Texels texels, boolean tinted) {}

    /**
     * One side. {@code rgb}: its mean colour; {@code tinted}: share of it that takes the block's tint; {@code alpha}: how much of the light behind it is kept back, 0 to 1, holes counted in;
     * {@code from, to}: what of the side is filled, along the two other axes in the order x, y, z; {@code depth}: how far in it lies; {@code hides}: the neighbour's side is not seen through it;
     * {@code hidden}: it is not seen itself behind one that hides; {@code own}: lit by the light in its own cell.
     */
    record Side(int rgb, float tinted, float alpha, float[] from, float[] to, float depth, boolean hides, boolean hidden, boolean own) {
        int colour(int tint) {
            int out = 0;
            for (int s = 0; s < 24; s += 8) {
                float c = rgb >> s & 255, t = c * (tint >> s & 255) / 255;
                out |= Math.round(c + (t - c) * tinted) << s;
            }
            return out;
        }
    }

    /** By {@link Direction#get3DDataValue}; null: nothing is seen from there. */
    final @Nullable Side[] sides;
    final boolean shaded, sheer, same;
    /** Holes in its texture: read without the smaller textures; or with them, where all of it is drawn from afar, its share of holes notwithstanding. */
    final boolean sharp, mipped;
    /** Light it gives, 0 to 15; index of the tint, −1: none. */
    final int glows, tint;

    FarSides(@Nullable Side[] sides, boolean shaded, boolean sheer, boolean same, int glows, int tint) {
        this(sides, shaded, sheer, same, glows, tint, false, false);
    }

    FarSides(@Nullable Side[] sides, boolean shaded, boolean sheer, boolean same, int glows, int tint, boolean sharp, boolean mipped) {
        this.sides = sides;
        this.shaded = shaded;
        this.sheer = sheer;
        this.same = same;
        this.glows = glows;
        this.tint = tint;
        this.sharp = sharp;
        this.mipped = mipped;
    }

    static @Nullable Side[] sides(List<Quad> quads, Kind kind) {
        Side[] out = new Side[6];
        boolean all = true;
        for (int d = 0; d < 6; d++) {
            out[d] = side(quads, kind, Direction.from3DDataValue(d));
            all &= out[d] != null && out[d].hides;
        }
        // a full block is lit from before its sides even where they lie a little in
        if (all) for (int d = 0; d < 6; d++) {
            Side s = out[d];
            out[d] = new Side(s.rgb, s.tinted, s.alpha, s.from, s.to, s.depth, true, s.hidden, false);
        }
        return out;
    }

    private static @Nullable Side side(List<Quad> quads, Kind kind, Direction d) {
        int axis = d.getAxis().ordinal(), a = axis == 0 ? 1 : 0, b = axis == 2 ? 1 : 2;
        int[] colour = new int[N * N];
        boolean[] seen = new boolean[N * N], tinted = new boolean[N * N];
        float[] depth = new float[N * N];
        Arrays.fill(depth, Float.MAX_VALUE);
        for (Quad q : quads) {
            if (faces(q.corners, axis, a, b) * d.getAxisDirection().getStep() <= 1e-4) continue;
            for (int i = 0; i < N * N; i++) {
                float[] at = through(q, a, b, axis, (i % N + .5f) / N, (i / N + .5f) / N);
                if (at == null) continue;
                float in = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - at[0] : at[0];
                if (in < -1e-4 || in > 1 || in > depth[i] + 1e-6) continue;
                int c = q.texels.at(at[1], at[2]);
                if (kind != Kind.SOLID && c >>> 24 == 0) continue;
                depth[i] = in;
                colour[i] = c;
                tinted[i] = q.tinted;
                seen[i] = true;
            }
        }
        int filled = 0, drawn = 0, dyed = 0, inked = 0;
        int[] box = {N, -1, N, -1};
        double deep = kind == Kind.SOLID ? 0 : Double.MAX_VALUE, through = 0;
        for (int i = 0; i < N * N; i++) {
            if (!seen[i] || kind != Kind.SOLID && colour[i] >>> 24 <= 1) continue;
            filled++;
            deep = kind == Kind.SOLID ? deep + depth[i] : Math.min(deep, depth[i]);
            box[0] = Math.min(box[0], i % N);
            box[1] = Math.max(box[1], i % N);
            box[2] = Math.min(box[2], i / N);
            box[3] = Math.max(box[3], i / N);
            if (colour[i] >>> 24 > (kind == Kind.SHEER ? 0 : LEAST)) drawn++;
            if (colour[i] >>> 24 != 0 && (colour[i] & 0xFFFFFF) != 0) {
                inked++;
                if (tinted[i]) dyed++;
            }
        }
        if (filled == 0) return null;
        if (kind == Kind.SOLID) deep /= filled;
        for (int c : colour) through += c >>> 24;
        int area = (box[1] - box[0] + 1) * (box[3] - box[2] + 1);
        float alpha = kind == Kind.SHEER ? (float) (through / (N * N) / 255 * drawn / area) : kind == Kind.SOLID && filled >= FILLED * area ? 1 : (float) drawn / area;
        boolean hides = kind != Kind.SHEER && deep < FLUSH && filled > FILLED * N * N;
        return new Side(mean(colour), inked == 0 ? 0 : (float) dyed / inked, alpha, new float[] {box[0] / (float) N, box[2] / (float) N}, new float[] {(box[1] + 1) / (float) N, (box[3] + 1) / (float) N},
                (float) deep, hides, deep < OPEN, deep > DEEP || kind == Kind.SHEER);
    }

    /** Twice the area seen along the axis, positive from its far end. */
    private static double faces(float[] c, int axis, int a, int b) {
        double sum = 0;
        for (int n = 0; n < 4; n++) {
            int m = (n + 1) % 4;
            sum += c[n * 3 + a] * c[m * 3 + b] - c[m * 3 + a] * c[n * 3 + b];
        }
        // x by z points down, the two other pairs along their axis
        return axis == 1 ? -sum : sum;
    }

    /** Where a line along the axis meets the face: how far along, and the place in the atlas; null: past it. */
    private static float @Nullable [] through(Quad q, int a, int b, int axis, float x, float y) {
        float[] c = q.corners;
        for (int t = 0; t < 2; t++) {
            int k = t + 1, l = t + 2;
            float ax = c[a], ay = c[b], bx = c[k * 3 + a] - ax, by = c[k * 3 + b] - ay, cx = c[l * 3 + a] - ax, cy = c[l * 3 + b] - ay, area = bx * cy - by * cx;
            if (Math.abs(area) < 1e-6) continue;
            float u = ((x - ax) * cy - (y - ay) * cx) / area, v = (bx * (y - ay) - by * (x - ax)) / area, w = 1 - u - v;
            if (u < 0 || v < 0 || w < 0) continue;
            return new float[] {w * c[axis] + u * c[k * 3 + axis] + v * c[l * 3 + axis], w * q.uv[0] + u * q.uv[k * 2] + v * q.uv[l * 2], w * q.uv[1] + u * q.uv[k * 2 + 1] + v * q.uv[l * 2 + 1]};
        }
        return null;
    }

    /** The mean in light, not in numbers; a hole has the colour of the nearest texel that is none. */
    private static int mean(int[] colour) {
        double[] sum = new double[3];
        for (int i = 0; i < N * N; i++) {
            int c = colour[i], least = Integer.MAX_VALUE;
            if (c >>> 24 == 0) for (int j = 0; j < N * N; j++) {
                int far = Math.abs(i % N - j % N) + Math.abs(i / N - j / N);
                if (colour[j] >>> 24 == 0 || far >= least) continue;
                least = far;
                c = colour[j];
            }
            for (int k = 0; k < 3; k++) sum[k] += light(c >> 8 * k & 255);
        }
        int out = 0;
        for (int k = 0; k < 3; k++) out |= (int) Math.round(number(sum[k] / (N * N))) << 8 * k;
        return out;
    }

    static double light(double number) {
        double c = number / 255;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    static double number(double light) {
        return 255 * (light <= .0031308 ? light * 12.92 : 1.055 * Math.pow(light, 1 / 2.4) - .055);
    }

    private record Known(BakedModel model, FarSides sides) {}

    private static final Map<BlockState, Known> KNOWN = new ConcurrentHashMap<>();

    /** Any thread. */
    static FarSides of(BlockState s) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        Known k = KNOWN.get(s);
        // other resources have other models
        if (k != null && k.model == model) return k.sides;
        FarSides f;
        try {
            f = of(s, model);
        } catch (RuntimeException e) {
            // a model of another mod that cannot be asked like this: one kind of block less, not the whole house
            Base.LOG.warn("Far look of {} is not known", s, e);
            f = new FarSides(new Side[6], false, false, false, 0, -1);
        }
        KNOWN.put(s, new Known(model, f));
        return f;
    }

    @SuppressWarnings("deprecation")
    private static FarSides of(BlockState s, BakedModel model) {
        RandomSource random = RandomSource.create(42);
        var types = model.getRenderTypes(s, random, ModelData.EMPTY);
        boolean sheer = types.contains(RenderType.translucent());
        Kind kind = s.getBlock() instanceof LeavesBlock ? Kind.SOLID : sheer ? Kind.SHEER
                : types.contains(RenderType.cutoutMipped()) || types.contains(RenderType.cutout()) || types.contains(RenderType.tripwire()) ? Kind.CUTOUT : Kind.SOLID;
        List<Quad> quads = new ArrayList<>();
        boolean shaded = false, same = true;
        int tint = -1;
        if (s.getRenderShape() == RenderShape.MODEL) for (int d = 0; d < 7; d++) {
            random.setSeed(42);
            for (BakedQuad q : model.getQuads(s, d == 6 ? null : Direction.from3DDataValue(d), random, ModelData.EMPTY, null)) {
                quads.add(quad(q));
                shaded |= q.isShade();
                if (tint < 0) tint = q.getTintIndex();
            }
        }
        for (Direction d : Direction.values()) same &= s.skipRendering(s, d);
        return new FarSides(sides(quads, kind), shaded, kind == Kind.SHEER, same, s.emissiveRendering(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 15 : s.getLightEmission(), tint,
                kind == Kind.CUTOUT && !types.contains(RenderType.cutoutMipped()), kind == Kind.CUTOUT && types.contains(RenderType.cutoutMipped()) && Minecraft.getInstance().options.mipmapLevels().get() > 0);
    }

    private static Quad quad(BakedQuad q) {
        int[] v = q.getVertices();
        float[] corners = new float[12], uv = new float[8];
        for (int n = 0; n < 4; n++) {
            for (int k = 0; k < 3; k++) corners[n * 3 + k] = Float.intBitsToFloat(v[n * 8 + k]);
            for (int k = 0; k < 2; k++) uv[n * 2 + k] = Float.intBitsToFloat(v[n * 8 + 4 + k]);
        }
        TextureAtlasSprite t = q.getSprite();
        int w = t.contents().width(), h = t.contents().height();
        return new Quad(corners, uv, (x, y) -> {
            int px = Math.clamp((int) ((x - t.getU0()) / (t.getU1() - t.getU0()) * w), 0, w - 1), py = Math.clamp((int) ((y - t.getV0()) / (t.getV1() - t.getV0()) * h), 0, h - 1);
            int c = t.getPixelRGBA(0, px, py);
            return c & 0xFF00FF00 | c >> 16 & 255 | (c & 255) << 16;
        }, q.isTinted());
    }

    /** A full block of one colour whatever the biome. */
    boolean plain() {
        for (Side s : sides) if (s == null) return false;
        return tint < 0;
    }

    /** Whether the side {@code d} of this block is seen against its neighbour. */
    boolean seen(int d, BlockState self, BlockState beside, FarSides neighbour) {
        Side s = sides[d];
        if (s == null || same && self.getBlock() == beside.getBlock()) return false;
        Side o = neighbour.sides[d ^ 1];
        return !(s.hidden && o != null && o.hides);
    }
}
