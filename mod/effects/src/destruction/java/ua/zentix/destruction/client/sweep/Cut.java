package ua.zentix.destruction.client.sweep;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/**
 * Cells a wave takes, cut into slabs that leave together and the pieces those break into, with their faces from the blocks' own models. Any thread; the result only goes to
 * the card ({@link Sweep}).
 */
public final class Cut {
    /** Numbers a slab, a piece, a face. */
    static final int SLAB = 16, PIECE = 8, FACE = 16;
    /** A slab is about this large, a piece of it this, a splinter of glass this, blocks. */
    private static final double SLAB_SIZE = 6.5, PIECE_SIZE = 2.7, GLASS_SIZE = 1.5;
    /** Of a house over the first of these heights they grow, over the second they are so much larger: a tower comes down in sections. */
    private static final double TALL_FROM = 24, TALL = 80, TALL_SLAB = 14, TALL_PIECE = 4.6;
    /** A face hidden while the slab stands; one hidden while the slab is whole; shaded by its direction; bright by itself; seen from behind too once it moves. */
    static final int IN_SLAB = 1, IN_PIECE = 2, SHADED = 4, GLOWS = 8, BOTH = 16;
    /** Only as long as its slab is whole; seen from behind too once that comes apart, in the place of such a one. */
    static final int STANDS = 32, BACK = 64;
    /** In a face's last number, over the pack's name of the block: how opaque it is, whether what lies behind is seen through it, and whether its texture is read without the smaller ones. */
    static final int OPAQUE = 255 << 16, SHEER = 1 << 24, SHARP = 1 << 25;
    /** So much of a far side filled counts as all of it. */
    private static final float WHOLE = .97f;
    /** Of a texture made smaller Sodium draws what is at least so opaque ({@code pieces.fsh} the same). */
    private static final float DRAWN = .1f;
    /** Sides joined into one overlap the next by this, blocks: edges of unlike length would let the sky through between them. */
    private static final float LAP = 1 / 128f;
    /** The loader's own, in the atlas of the blocks. */
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("neoforge", "white");
    private static final Direction[] SIDES = Direction.values();

    final int x, y, z, size, nx, nz;
    final float[] slabs, pieces, ground;
    final int[] faces;
    /** Faces with a colour of the biome, which may change while they stand. */
    final Tints tints;
    /** So many faces from the first on are all there are once every slab has come apart, that long after its blow, s. */
    final int moving;
    final double apart;
    /** Nearest and farthest from the burst. */
    final double near, far;
    final double radius;
    final Vec3 middle;

    private Cut(Cells c, float[] slabs, float[] pieces, int[] faces, int moving, double apart, Tints tints, double near, double far, Vec3 middle, double radius) {
        x = c.x;
        y = c.y;
        z = c.z;
        size = c.size;
        nx = c.nx;
        nz = c.nz;
        ground = c.ground;
        this.slabs = slabs;
        this.pieces = pieces;
        this.faces = faces;
        this.moving = moving;
        this.apart = apart;
        this.tints = tints;
        this.near = near;
        this.far = far;
        this.middle = middle;
        this.radius = radius;
    }

    public int count() {
        return faces.length / FACE;
    }

    /** Faces, pieces, slabs, boxes. */
    public int[] takes() {
        return new int[] {count(), pieces.length / PIECE, slabs.length / SLAB, 1};
    }

    /** Its room on the card ({@link Share}): asked for as it is cut, given to its {@link Sweep.Batch} or given back. */
    private boolean kept;
    /** Cut without the blocks' own pictures. */
    boolean plain;

    /** Room for it on the card; false: only for a coarser one. */
    public boolean keep(Share.Grade as, Share.Grade screen, double away, double high) {
        plain = as.flat();
        return kept = Sweep.SHARE.take(takes(), as, screen, away, high);
    }

    /** It does not go to the card after all. */
    public synchronized void drop() {
        if (given()) Sweep.SHARE.back(takes(), plain);
    }

    /** Its room is now another's to give back; false: it has none. */
    synchronized boolean given() {
        boolean had = kept;
        kept = false;
        return had;
    }

    public double near() {
        return near;
    }

    /** Which faces are coloured by the biome, and what is asked for the colour. */
    static final class Tints {
        final IntArrayList faces = new IntArrayList(), index = new IntArrayList(), flags = new IntArrayList();
        final LongArrayList at = new LongArrayList();
        final List<BlockState> states = new ArrayList<>();
        /** Of a face of one colour: the side it has it from, the biome's colour in it and its own as it was cut; null: its texture is only multiplied by the biome's. */
        final List<FarSides.@Nullable Side> sides = new ArrayList<>();
        final IntArrayList old = new IntArrayList(), was = new IntArrayList();

        private void add(int face, int flag, BlockState s, BlockPos pos, int tint) {
            faces.add(face);
            flags.add(flag);
            index.add(tint);
            at.add(pos.asLong());
            states.add(s);
            sides.add(null);
            old.add(0);
            was.add(0);
        }

        private void add(int face, int flag, BlockState s, BlockPos pos, FarSides of, FarSides.Side side, int tint, int colour) {
            add(face, flag, s, pos, of.tint);
            int last = sides.size() - 1;
            sides.set(last, side);
            old.set(last, tint);
            was.set(last, colour);
        }

        /** The colour of an entry now that the biome's is {@code now}: one of one colour changes as the block it shows does. */
        int colour(int entry, int now) {
            FarSides.Side s = sides.get(entry);
            if (s == null) return now & 0xFFFFFF;
            int before = s.colour(old.getInt(entry)), after = s.colour(now), out = 0;
            for (int c = 0; c < 24; c += 8) out |= Math.min(255, Math.round((was.getInt(entry) >> c & 255) * (float) (after >> c & 255) / Math.max(1, before >> c & 255))) << c;
            return out;
        }
    }

    /** What a pack calls a block; without one, nothing. */
    private static volatile @Nullable ToIntFunction<BlockState> ids;

    private static ToIntFunction<BlockState> ids() {
        ToIntFunction<BlockState> f = ids;
        if (f != null) return f;
        f = s -> -1;
        try {
            Class<?> settings = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
            Object it = settings.getField("INSTANCE").get(null);
            Method get = settings.getMethod("getBlockStateIds");
            f = s -> {
                try {
                    return get.invoke(it) instanceof it.unimi.dsi.fastutil.objects.Object2IntMap<?> m ? m.getOrDefault((Object) s, -1) : -1;
                } catch (ReflectiveOperationException e) {
                    return -1;
                }
            };
        } catch (ReflectiveOperationException | LinkageError e) {
            // no Iris
        }
        return ids = f;
    }

    @SuppressWarnings("deprecation")
    private static SoundType sound(BlockState s) {
        return s.getSoundType();
    }

    private static boolean glass(BlockState s) {
        return sound(s) == SoundType.GLASS;
    }

    /** A large cell stands for a wall with its windows, whichever of its blocks it shows: a front of glass was gone at the blow. */
    private static boolean glass(Cells c, int a) {
        return c.mean == null && glass(c.states[a]);
    }

    /** Glass that breaks by itself. */
    private static boolean pane(Cells c, int a, int grain) {
        return c.size >= grain && glass(c, a);
    }

    /** A large cell of glass stands for a front with its walls: it neither looks nor weighs like a pane. */
    static float catches(Cells c, int a) {
        return c.mean != null && glass(c.states[a]) ? WALL : catches(c.states[a]);
    }

    private static final float WALL = .0006f;

    /** Area a kilogram offers the wind, m²: a wall one block thick of the material. */
    private static float catches(BlockState s) {
        if (glass(s)) return .02f;
        if (s.is(BlockTags.LEAVES) || s.is(BlockTags.WOOL)) return .008f;
        SoundType t = sound(s);
        if (t == SoundType.WOOD || t == SoundType.CHERRY_WOOD || t == SoundType.BAMBOO_WOOD) return .0016f;
        return WALL;
    }

    private static double hash(long a, long b, long c, int salt) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L ^ salt * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) >>> 11) * 0x1p-53;
    }

    /** The seed of a jittered lattice nearest to a place: pieces with uneven edges, the same wherever the box begins. */
    private static long seed(double px, double py, double pz, double size, int salt) {
        long bx = Mth.lfloor(px / size), by = Mth.lfloor(py / size), bz = Mth.lfloor(pz / size), best = 0;
        double least = Double.MAX_VALUE;
        for (long i = bx - 1; i <= bx + 1; i++) for (long j = by - 1; j <= by + 1; j++) for (long k = bz - 1; k <= bz + 1; k++) {
            double dx = (i + .12 + .76 * hash(i, j, k, salt)) * size - px, dy = (j + .12 + .76 * hash(i, j, k, salt + 1)) * size - py, dz = (k + .12 + .76 * hash(i, j, k, salt + 2)) * size - pz;
            double d = dx * dx + dy * dy + dz * dz;
            if (d < least) {
                least = d;
                best = i * 73856093L ^ j * 19349663L * 31 ^ k * 83492791L * 961;
            }
        }
        return best;
    }

    /** A smooth field from −1 to 1. */
    private static double field(double px, double py, double pz, double size, int salt) {
        double fx = px / size, fy = py / size, fz = pz / size;
        long x = Mth.lfloor(fx), y = Mth.lfloor(fy), z = Mth.lfloor(fz);
        double u = Mth.smoothstep(fx - x), v = Mth.smoothstep(fy - y), w = Mth.smoothstep(fz - z), sum = 0;
        for (int c = 0; c < 8; c++)
            sum += ((c & 1) != 0 ? u : 1 - u) * ((c & 2) != 0 ? v : 1 - v) * ((c & 4) != 0 ? w : 1 - w) * hash(x + (c & 1), y + (c >> 1 & 1), z + (c >> 2), salt);
        return 2 * sum - 1;
    }

    /** One group of cells of the same key, and if they are to be {@code touching}, that touch, after another; {@code keys} by cell. */
    private static int groups(Cells c, int[] cells, long[] keys, int[] out, boolean touching) {
        Arrays.fill(out, -1);
        if (!touching) {
            Long2IntOpenHashMap known = new Long2IntOpenHashMap();
            for (int a : cells) out[a] = known.computeIfAbsent(keys[a], k -> known.size());
            return known.size();
        }
        int n = 0, sx = 1, sz = c.nx + 2, sy = sz * (c.nz + 2);
        int[] steps = {sx, -sx, sy, -sy, sz, -sz};
        IntArrayList open = new IntArrayList();
        for (int a : cells) {
            if (out[a] >= 0) continue;
            out[a] = n;
            open.add(a);
            while (!open.isEmpty()) {
                int b = open.popInt();
                for (int s : steps) {
                    int d = b + s;
                    if (c.gone.get(d) && out[d] < 0 && keys[d] == keys[b]) {
                        out[d] = n;
                        open.add(d);
                    }
                }
            }
            n++;
        }
        return n;
    }

    /** {@code null}: nothing of it is seen to go. */
    public static @Nullable Cut of(Cells c, Vec3 burst) {
        return of(c, burst, c.size);
    }

    /** {@code grain}: the smallest thing cut, blocks; finer cells only tell how it looks. */
    public static @Nullable Cut of(Cells c, Vec3 burst, int grain) {
        c.gone.clear(c.states.length, Math.max(c.states.length, c.gone.length()));
        int[] cells = c.gone.stream().filter(a -> c.states[a].getRenderShape() == RenderShape.MODEL).toArray();
        if (cells.length == 0) return null;
        c.gone.clear();
        for (int a : cells) c.gone.set(a);
        int sz = c.nx + 2, sy = sz * (c.nz + 2), s = c.size, g = Math.max(s, grain);
        float[] tall = tall(cells, sz, sy, s);
        long[] keys = new long[c.states.length];
        int[] slab = new int[keys.length], piece = new int[keys.length];
        for (int a : cells) {
            double px = c.x + (a % sz - .5) * s, py = c.y + (a / sy - .5) * s, pz = c.z + (a % sy / sz - .5) * s;
            // a window smaller than the smallest thing cut goes with its wall
            keys[a] = pane(c, a, g) ? seed(px, py, pz, Math.max(GLASS_SIZE, s * 1.01), 40) | 1 : seed(px, py, pz, Math.max(Mth.lerp(tall[a % sy], SLAB_SIZE, TALL_SLAB), g * 2.4), 10) & ~1L;
        }
        // read finer than it is cut a house is thin walls, and what of them lies in one piece's place would be three or four that no eye tells apart
        boolean touching = s >= g;
        int slabCount = groups(c, cells, keys, slab, touching);
        for (int a : cells) {
            double px = c.x + (a % sz - .5) * s, py = c.y + (a / sy - .5) * s, pz = c.z + (a % sy / sz - .5) * s;
            if (!pane(c, a, g)) keys[a] = keys[a] * 31 + seed(px, py, pz, Math.max(Mth.lerp(tall[a % sy], PIECE_SIZE, TALL_PIECE), g * 1.3), 70);
        }
        int pieceCount = groups(c, cells, keys, piece, touching);
        // boxes, middles and what they are of
        float[] slabs = new float[slabCount * SLAB], pieces = new float[pieceCount * PIECE];
        double[] sb = box(cells, slab, slabCount, sz, sy), pb = box(cells, piece, pieceCount, sz, sy);
        double[] catches = new double[slabCount], open = new double[slabCount], lit = new double[pieceCount * 3];
        int[] kinds = new int[slabCount];
        double near = Double.MAX_VALUE, far = 0;
        for (int a : cells) {
            catches[slab[a]] += catches(c, a);
            slabs[slab[a] * SLAB + 15] = tall[a % sy];
            open[slab[a]] += open(c, a, sz, sy, burst);
            if (pane(c, a, g)) kinds[slab[a]] = 1;
            for (int d : new int[] {1, -1, sz, -sz, sy, -sy}) {
                if (solid(c.states[a + d])) continue;
                int p = piece[a] * 3;
                lit[p] += c.light[a + d] & 15;
                lit[p + 1] += c.light[a + d] >> 4 & 15;
                lit[p + 2]++;
            }
        }
        for (int i = 0; i < slabCount; i++) {
            int o = i * SLAB, b = i * 10;
            double n = sb[b + 9], px = c.x + (sb[b + 6] / n - .5) * s, py = c.y + (sb[b + 7] / n - .5) * s, pz = c.z + (sb[b + 8] / n - .5) * s;
            double hx = (sb[b + 3] - sb[b] + 1) * s / 2, hy = (sb[b + 4] - sb[b + 1] + 1) * s / 2, hz = (sb[b + 5] - sb[b + 2] + 1) * s / 2;
            double away = burst.distanceTo(new Vec3(px, py, pz));
            near = Math.min(near, away);
            far = Math.max(far, away);
            slabs[o] = (float) (px - c.x);
            slabs[o + 1] = (float) (py - c.y);
            slabs[o + 2] = (float) (pz - c.z);
            slabs[o + 3] = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
            slabs[o + 4] = (float) away;
            slabs[o + 5] = (float) (catches[i] / n);
            slabs[o + 6] = (float) (open[i] / n);
            slabs[o + 7] = c.base - c.y;
            slabs[o + 8] = (float) hash(Mth.lfloor(px * 8), Mth.lfloor(py * 8), Mth.lfloor(pz * 8), 3);
            slabs[o + 9] = kinds[i];
            slabs[o + 10] = (float) hy;
            slabs[o + 11] = (float) hash(Mth.lfloor(px * 8), Mth.lfloor(py * 8), Mth.lfloor(pz * 8), 4);
            for (int k = 0; k < 3; k++) slabs[o + 12 + k] = (float) Mth.clamp(1.7 * field(px, py, pz, 13, 20 + k), -1, 1);
        }
        for (int i = 0; i < pieceCount; i++) {
            int o = i * PIECE, b = i * 10;
            double n = pb[b + 9];
            pieces[o] = (float) ((pb[b + 6] / n - .5) * s);
            pieces[o + 1] = (float) ((pb[b + 7] / n - .5) * s);
            pieces[o + 2] = (float) ((pb[b + 8] / n - .5) * s);
            double hx = (pb[b + 3] - pb[b] + 1) * s / 2, hy = (pb[b + 4] - pb[b + 1] + 1) * s / 2, hz = (pb[b + 5] - pb[b + 2] + 1) * s / 2;
            pieces[o + 3] = (float) Math.min(hx, Math.min(hy, hz));
            pieces[o + 5] = (float) hash(i, Mth.lfloor(slabs[8] * 1e6), c.x ^ c.z, 5);
            pieces[o + 6] = (float) hy;
            pieces[o + 7] = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        }
        for (int a : cells) pieces[piece[a] * PIECE + 4] = slab[a];
        // after the point: how much farther than its half diagonal it reaches from its middle, which is no box's middle but that of its cells
        for (int i = 0; i < pieceCount; i++) {
            int o = i * PIECE, b = i * 10;
            double reach = 0;
            for (int k = 0; k < 3; k++) {
                double at = pb[b + 6 + k] / pb[b + 9], most = (Math.max(pb[b + 3 + k] - at, at - pb[b + k]) + .5) * s;
                reach += most * most;
            }
            pieces[o + 4] += (float) Mth.clamp(Math.sqrt(reach) / pieces[o + 7] - 1, 0, .99);
        }
        Tints tints = new Tints();
        int[] faces;
        if (!c.flat) faces = faces(c, cells, slab, piece, lit, sz, sy, g, tints);
        else if (c.far || c.mean != null) faces = sides(c, cells, slab, piece, lit, sz, sy, g, tints);
        else {
            // the flash may give what is tinted another colour, and holes are the game's to draw
            Predicate<BlockState> plain = b -> solid(b) && FarSides.of(b).plain();
            int[] flat = sides(c, Arrays.stream(cells).filter(a -> plain.test(c.states[a])).toArray(), slab, piece, lit, sz, sy, g, tints);
            int[] own = faces(c, Arrays.stream(cells).filter(a -> !plain.test(c.states[a])).toArray(), slab, piece, lit, sz, sy, g, tints);
            faces = Arrays.copyOf(own, own.length + flat.length);
            System.arraycopy(flat, 0, faces, own.length, flat.length);
        }
        if (faces.length == 0) return null;
        // what shows no face, as the inside of a house in coarse cells, is nothing to the card
        int[] kept = kept(faces, 14, FACE, pieceCount);
        pieces = only(pieces, PIECE, kept);
        for (int o = 0; o < faces.length; o += FACE) faces[o + 14] = kept[faces[o + 14]] - 1;
        int[] of = new int[pieces.length / PIECE];
        for (int i = 0; i < of.length; i++) of[i] = (int) pieces[i * PIECE + 4];
        kept = kept(of, 0, 1, slabCount);
        slabs = only(slabs, SLAB, kept);
        for (int i = 0; i < of.length; i++) pieces[i * PIECE + 4] += kept[of[i]] - 1 - of[i];
        double hx = c.nx * s / 2., hy = c.ny * s / 2., hz = c.nz * s / 2.;
        int moving = order(faces, tints);
        double tower = 0;
        for (int o = 15; o < slabs.length; o += SLAB) tower = Math.max(tower, slabs[o]);
        // piece.csh: the last to crack
        return new Cut(c, slabs, pieces, faces, moving, 1.8 + 4.5 * tower, tints, near, far, new Vec3(c.x + hx, c.y + hy, c.z + hz), Math.sqrt(hx * hx + hy * hy + hz * hz));
    }

    /** What is gone once the pieces fly goes to the end; how many faces come before it. */
    private static int order(int[] faces, Tints tints) {
        int n = faces.length / FACE, stay = 0;
        int[] to = new int[n];
        for (int i = 0; i < n; i++) if ((faces[i * FACE + 10] >>> 24 & STANDS) == 0) to[i] = stay++;
        for (int i = 0, k = stay; i < n; i++) if ((faces[i * FACE + 10] >>> 24 & STANDS) != 0) to[i] = k++;
        int[] was = faces.clone();
        for (int i = 0; i < n; i++) System.arraycopy(was, i * FACE, faces, to[i] * FACE, FACE);
        for (int i = 0; i < tints.faces.size(); i++) tints.faces.set(i, to[tints.faces.getInt(i)]);
        return stay;
    }

    /** Which of {@code n} things are named, every {@code step} numbers from {@code at} on: their new numbers from 1 on, 0 of the others. */
    private static int[] kept(int[] names, int at, int step, int n) {
        int[] kept = new int[n];
        for (int o = at; o < names.length; o += step) kept[names[o]] = 1;
        for (int i = 0, all = 0; i < n; i++) if (kept[i] != 0) kept[i] = ++all;
        return kept;
    }

    private static float[] only(float[] of, int each, int[] kept) {
        float[] out = new float[Arrays.stream(kept).max().orElse(0) * each];
        for (int i = 0; i < kept.length; i++) if (kept[i] != 0) System.arraycopy(of, i * each, out, (kept[i] - 1) * each, each);
        return out;
    }

    /** By column, 0 to 1: how much of a tower stands there. By what goes in the column, so that neither a low house beside a tower nor trees on a cliff count as one; columns that touch are one tower. */
    private static float[] tall(int[] cells, int sz, int sy, int s) {
        int[] low = new int[sy], high = new int[sy];
        Arrays.fill(low, Integer.MAX_VALUE);
        for (int a : cells) {
            low[a % sy] = Math.min(low[a % sy], a / sy);
            high[a % sy] = Math.max(high[a % sy], a / sy + 1);
        }
        float[] tall = new float[sy];
        boolean[] seen = new boolean[sy];
        IntArrayList all = new IntArrayList();
        for (int from = 0; from < sy; from++) {
            all.clear();
            if (!seen[from] && (high[from] - low[from]) * s > TALL_FROM && high[from] > 0) all.add(from);
            int most = 0;
            for (int i = 0; i < all.size(); i++) {
                int b = all.getInt(i);
                if (seen[b]) continue;
                seen[b] = true;
                most = Math.max(most, (high[b] - low[b]) * s);
                // the rim of the cells is empty: no neighbour lies outside
                for (int d : new int[] {b + 1, b - 1, b + sz, b - sz}) if (!seen[d] && high[d] > 0 && (high[d] - low[d]) * s > TALL_FROM) all.add(d);
            }
            float t = (float) Mth.smoothstep(Mth.clamp((most - TALL_FROM) / (TALL - TALL_FROM), 0, 1));
            for (int i = 0; i < all.size(); i++) tall[all.getInt(i)] = t;
        }
        return tall;
    }

    /** Lowest, highest, sums and number of the cells of each group. */
    private static double[] box(int[] cells, int[] group, int n, int sz, int sy) {
        double[] b = new double[n * 10];
        for (int i = 0; i < n; i++) for (int k = 0; k < 3; k++) {
            b[i * 10 + k] = 1e9;
            b[i * 10 + 3 + k] = -1e9;
        }
        for (int a : cells) {
            int o = group[a] * 10;
            int[] p = {a % sz, a / sy, a % sy / sz};
            for (int k = 0; k < 3; k++) {
                b[o + k] = Math.min(b[o + k], p[k]);
                b[o + 3 + k] = Math.max(b[o + 3 + k], p[k]);
                b[o + 6 + k] += p[k];
            }
            b[o + 9]++;
        }
        return b;
    }

    /** How openly a cell faces the burst: 1 at the wall that takes the blow, less behind what stands before it. */
    private static double open(Cells c, int a, int sz, int sy, Vec3 burst) {
        double x = a % sz + .5, y = a / sy + .5, z = a % sy / sz + .5;
        Vec3 to = new Vec3(burst.x - (c.x + (x - 1) * c.size), burst.y - (c.y + (y - 1) * c.size), burst.z - (c.z + (z - 1) * c.size)).normalize();
        int before = 0, last = a;
        for (double t = .7; t * c.size < 14; t += .7) {
            int i = Mth.floor(x + to.x * t), j = Mth.floor(y + to.y * t), k = Mth.floor(z + to.z * t);
            if (i < 0 || j < 0 || k < 0 || i > c.nx + 1 || j > c.ny + 1 || k > c.nz + 1) break;
            int b = (j * (c.nz + 2) + k) * sz + i;
            if (b == last) continue;
            last = b;
            if (solid(c.states[b])) before++;
        }
        return 1 / (1 + .9 * before);
    }

    private static boolean solid(BlockState s) {
        return s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static int[] faces(Cells c, int[] cells, int[] slab, int[] piece, double[] lit, int sz, int sy, int grain, Tints tints) {
        IntArrayList out = new IntArrayList(cells.length * 3 * FACE);
        var mc = Minecraft.getInstance();
        RandomSource random = RandomSource.create();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] steps = new int[6];
        for (Direction d : SIDES) steps[d.get3DDataValue()] = d.getStepX() + d.getStepZ() * sz + d.getStepY() * sy;
        for (int a : cells) {
            BlockState s = c.states[a];
            int i = a % sz - 1, j = a / sy - 1, k = a % sy / sz - 1;
            pos.set(c.x + i * c.size, c.y + j * c.size, c.z + k * c.size);
            var model = mc.getBlockRenderer().getBlockModel(s);
            long seed = s.getSeed(pos);
            int id = ids().applyAsInt(s) & 0xFFFF | OPAQUE | (FarSides.of(s).sheer ? SHEER : 0) | (FarSides.of(s).sharp ? SHARP : 0);
            for (int d = 0; d < 7; d++) {
                Direction side = d == 6 ? null : Direction.from3DDataValue(d);
                int hidden = 0;
                if (side != null) {
                    int b = a + steps[d];
                    BlockState o = c.states[b];
                    boolean same = o.getBlock() == s.getBlock() && !s.canOcclude();
                    if (solid(o) || same) {
                        if (c.gone.get(b) && piece[b] == piece[a]) continue;
                        hidden = c.gone.get(b) && slab[b] == slab[a] ? IN_PIECE : IN_SLAB;
                        // of a cell a few pixels large only the sides of the house are drawn, not where it broke: a third of the faces
                        if (same || grain > 1) continue;
                    }
                    if (grain > 1 && solid(c.states[a - steps[d]])) hidden |= BOTH;
                }
                if (c.size < grain && glass(s)) hidden |= STANDS;
                random.setSeed(seed);
                List<BakedQuad> quads = Quads.joined(model.getQuads(s, side, random, ModelData.EMPTY, null));
                for (BakedQuad q : quads) if (grain == 1 || !Quads.thin(q)) face(c, out, mc, q, s, pos, a, i, j, k, hidden, piece[a], lit, id, sz, sy, tints);
            }
        }
        return out.toIntArray();
    }

    private static void face(Cells c, IntArrayList out, Minecraft mc, BakedQuad q, BlockState s, BlockPos pos, int a, int i, int j, int k, int hidden, int piece, double[] lit, int id, int sz, int sy, Tints tints) {
        int tint = !q.isTinted() ? -1 : c.far ? tint(c, a, pos, q.getTintIndex()) : mc.getBlockColors().getColor(s, mc.level, pos, q.getTintIndex());
        int[] v = q.getVertices();
        Direction d = q.getDirection();
        int o = out.size();
        for (int n = 0; n < FACE; n++) out.add(0);
        int[] f = out.elements();
        int dark = 0, glows = c.far ? FarSides.of(s).glows : 0;
        for (int n = 0; n < 4; n++) {
            float px = Float.intBitsToFloat(v[n * 8]), py = Float.intBitsToFloat(v[n * 8 + 1]), pz = Float.intBitsToFloat(v[n * 8 + 2]);
            short16(f, o, n * 3, ((i + px) * c.size + 8) * 256);
            short16(f, o, n * 3 + 1, ((j + py) * c.size + 8) * 128);
            short16(f, o, n * 3 + 2, ((k + pz) * c.size + 8) * 256);
            short16(f, o + 6, n * 2, Float.intBitsToFloat(v[n * 8 + 4]) * 65535);
            short16(f, o + 6, n * 2 + 1, Float.intBitsToFloat(v[n * 8 + 5]) * 65535);
            int block, sky;
            float shade = 1;
            if ((hidden & (IN_SLAB | IN_PIECE)) != 0) {
                double of = Math.max(1, lit[piece * 3 + 2]);
                block = (int) (lit[piece * 3] / of * 16);
                sky = (int) (lit[piece * 3 + 1] / of * 16);
            } else {
                // as the game does it: the four cells round a corner before the face
                int ax = d.getAxis() == Direction.Axis.X ? 0 : px > .5f ? 1 : -1, ay = d.getAxis() == Direction.Axis.Y ? 0 : py > .5f ? 1 : -1, az = d.getAxis() == Direction.Axis.Z ? 0 : pz > .5f ? 1 : -1;
                int front = clamp(c, i + d.getStepX(), j + d.getStepY(), k + d.getStepZ());
                if (solid(c.states[front])) front = a;
                int u = d.getAxis() == Direction.Axis.X ? ay * sy : ax, w = d.getAxis() == Direction.Axis.Z ? ay * sy : az * sz;
                if (c.size > 1) {
                    block = (c.light[front] & 15) * 16;
                    sky = (c.light[front] >> 4 & 15) * 16;
                } else {
                    boolean su = solid(safe(c, front + u)), sw = solid(safe(c, front + w)), sd = su && sw || solid(safe(c, front + u + w));
                    shade = 1 - .2f * ((su ? 1 : 0) + (sw ? 1 : 0) + (sd ? 1 : 0));
                    int all = 0;
                    block = sky = 0;
                    for (int m = 0; m < 4; m++) {
                        if (m == 1 && su || m == 2 && sw || m == 3 && sd) continue;
                        int b = front + (m & 1) * u + (m >> 1) * w;
                        if (b < 0 || b >= c.light.length) continue;
                        block += c.light[b] & 15;
                        sky += c.light[b] >> 4 & 15;
                        all++;
                    }
                    block = block * 16 / Math.max(1, all);
                    sky = sky * 16 / Math.max(1, all);
                }
                if (c.far) {
                    block = Math.max(c.light[front] & 15, glows) * 16;
                    sky = (c.light[front] >> 4 & 15) * 16;
                }
            }
            if (c.far) {
                block += 8;
                sky += 8;
            }
            dark |= Math.round(shade * 255) << n * 8;
            f[o + 12 + n / 2] |= (Math.min(255, block) | Math.min(255, sky) << 8) << (n & 1) * 16;
        }
        f[o + 10] = tint & 0xFFFFFF | (hidden | (q.isShade() ? SHADED : 0) | ((v[6] & 0xF0) == 0xF0 ? GLOWS : 0)) << 24;
        if (q.isTinted() && !c.far) tints.add(o / FACE, f[o + 10] >>> 24, s, pos, q.getTintIndex());
        f[o + 11] = dark;
        f[o + 14] = piece;
        f[o + 15] = id;
    }

    /** As a far-distance renderer asks for it: of the cell's own biome, not mixed with those beside it. */
    private static int tint(Cells c, int a, BlockPos pos, int index) {
        BlockState s = c.states[a];
        Biome biome = c.biome(a);
        var mc = Minecraft.getInstance();
        return mc.getBlockColors().getColor(s, biome == null ? mc.level : new OneBiome(biome, s, mc.level.getLightEngine()), pos, index);
    }

    /** What of a room is seen through its window, of the light on the wall outside. */
    private static final double ROOM = .25;

    static int[][] means(Cells fine, Cells coarse) {
        FarSides[] of = new FarSides[fine.states.length];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] tints = new int[of.length];
        for (int a = 0; a < of.length; a++) {
            if (fine.states[a].isAir()) continue;
            of[a] = FarSides.of(fine.states[a]);
            int sz = fine.nx + 2, sy = sz * (fine.nz + 2);
            if (of[a].tint >= 0 && fine.gone.get(a)) tints[a] = tint(fine, a, pos.set(fine.x + (a % sz - 1) * fine.size, fine.y + (a / sy - 1) * fine.size, fine.z + (a % sy / sz - 1) * fine.size), of[a].tint);
        }
        return means(fine, coarse, of, tints);
    }

    /** By side and cell of {@code coarse} the mean, in light, of what is seen of the eight finer ones in it from there: of each two one behind the other the first that is there. */
    static int[][] means(Cells fine, Cells coarse, FarSides[] of, int[] tints) {
        int[][] out = new int[6][coarse.states.length];
        for (int d = 0; d < 6; d++) {
            Direction side = Direction.from3DDataValue(d);
            int axis = side.getAxis().ordinal(), first = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            int[] at = new int[3];
            for (int j = 0; j < coarse.ny; j++) for (int k = 0; k < coarse.nz; k++) for (int i = 0; i < coarse.nx; i++) {
                double[] sum = new double[3];
                double seen = 0, open = 0;
                for (int m = 0; m < 4; m++) for (int deep = 0; deep < 2; deep++) {
                    at[axis] = deep == 0 ? first : 1 - first;
                    at[axis == 0 ? 1 : 0] = m & 1;
                    at[axis == 2 ? 1 : 2] = m >> 1;
                    int x = i * 2 + at[0], y = j * 2 + at[1], z = k * 2 + at[2];
                    if (x >= fine.nx || y >= fine.ny || z >= fine.nz) continue;
                    int a = fine.at(x, y, z);
                    FarSides.Side s = of[a] == null || !fine.gone.get(a) ? null : of[a].sides[d];
                    if (s == null || s.alpha() <= 0) continue;
                    int colour = fine.mean != null && fine.mean[d][a] != 0 ? fine.mean[d][a] : s.colour(tints[a]);
                    double alpha = fine.mean != null ? 1 : Math.min(1, drawn(fine, of[a], s));
                    for (int c = 0; c < 3; c++) sum[c] += alpha * FarSides.light(colour >> 8 * c & 255);
                    seen += alpha;
                    open += 1 - alpha;
                    break;
                }
                if (seen == 0) continue;
                int colour = 0xFF000000;
                for (int c = 0; c < 3; c++) colour |= (int) Math.round(FarSides.number(sum[c] / seen * (seen + ROOM * open) / (seen + open))) << 8 * c;
                out[d][coarse.at(i, j, k)] = colour;
            }
        }
        return out;
    }

    /** All that two sides must have alike to be one. */
    private record Look(int colour, int id, int light, int dark, int piece, FarSides.Side side) {}

    /** In a {@link Look}: found only when all sides of it are known. */
    private static final int DIM = -2;
    private static final int MEAN = 0x010203;

    /** Mean colours of larger cells ({@link Cells#mean}), of a piece's one side alike; and light and dark corners of sides out of the open sky, as in a room: from cell to cell another number, and no two sides could be one. Where a block is a few pixels, those of a piece that look one way have their mean. */
    private static final class Dim {
        private int n, block, sky;
        private double dark;

        private final double[] colour = new double[3];
        private int coloured;

        void add(int light, int corners, int mean) {
            n++;
            if (mean != 0) coloured++;
            for (int c = 0; c < 3 && mean != 0; c++) colour[c] += FarSides.light(mean >> 8 * c & 255);
            block += light & 255;
            sky += light >> 8 & 255;
            for (int i = 0; i < 4; i++) dark += (corners >>> 8 * i & 255) / 4.;
        }

        Look mean(Look of) {
            int d = (int) Math.round(dark / n);
            int rgb = of.colour & 0xFFFFFF;
            if (coloured > 0) {
                rgb = 0;
                for (int c = 0; c < 3; c++) rgb |= (int) Math.round(FarSides.number(colour[c] / coloured)) << 8 * c;
            }
            return new Look(rgb | of.colour & 0xFF000000, of.id, Math.round((float) block / n) | Math.round((float) sky / n) << 8, d * 0x1010101, of.piece, of.side);
        }
    }

    /** The sides of blocks too small on the screen for a pattern. */
    private static int[] sides(Cells c, int[] cells, int[] slab, int[] piece, double[] lit, int sz, int sy, int grain, Tints changing) {
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        int uv = Mth.clamp(Math.round((white.getU0() + white.getU1()) / 2 * 65535), 0, 65535) | Mth.clamp(Math.round((white.getV0() + white.getV1()) / 2 * 65535), 0, 65535) << 16;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] tints = new int[c.states.length];
        for (int a : cells) {
            int tint = FarSides.of(c.states[a]).tint;
            tints[a] = tint < 0 ? -1 : tint(c, a, pos.set(c.x + (a % sz - 1) * c.size, c.y + (a / sy - 1) * c.size, c.z + (a % sy / sz - 1) * c.size), tint);
        }
        return sides(c, cells, slab, piece, lit, grain, tints, FarSides::of, ids(), uv, changing);
    }

    /** The sides as {@link FarSides} tells them, alike ones beside each other joined up. {@code uv}: a white place of the atlas. */
    static int[] sides(Cells c, int[] cells, int[] slab, int[] piece, double[] lit, int grain, int[] tints, Function<BlockState, FarSides> by, ToIntFunction<BlockState> ids, int uv) {
        return sides(c, cells, slab, piece, lit, grain, tints, by, ids, uv, new Tints());
    }

    static int[] sides(Cells c, int[] cells, int[] slab, int[] piece, double[] lit, int grain, int[] tints, Function<BlockState, FarSides> by, ToIntFunction<BlockState> ids, int uv, Tints changing) {
        IntArrayList out = new IntArrayList(cells.length * FACE);
        int sz = c.nx + 2, sy = sz * (c.nz + 2);
        int[] steps = {1, sy, sz};
        FarSides[] of = new FarSides[c.states.length];
        for (int a : cells) of[a] = by.apply(c.states[a]);
        int[] look = new int[of.length];
        List<Look> looks = new ArrayList<>();
        List<Dim> dims = new ArrayList<>();
        Object2IntOpenHashMap<Look> known = new Object2IntOpenHashMap<>();
        for (int d = 0; d < 6; d++) {
            Direction side = Direction.from3DDataValue(d);
            int axis = side.getAxis().ordinal(), u = steps[axis == 0 ? 1 : 0], w = steps[axis == 2 ? 1 : 2], step = steps[axis] * side.getAxisDirection().getStep();
            looks.clear();
            dims.clear();
            known.clear();
            for (int a : cells) {
                look[a] = 0;
                FarSides f = of[a];
                FarSides.Side s = f.sides[d];
                if (s == null || s.alpha() <= 0) continue;
                int b = a + step, flags = f.shaded ? SHADED : 0, light, dark = -1;
                boolean dim = false;
                FarSides o = of[b] != null ? of[b] : (of[b] = by.apply(c.states[b]));
                if (!seen(c, f, d, a, b, o)) {
                    if (c.gone.get(b) && piece[b] == piece[a] || grain > 1 || f.same && c.states[a].getBlock() == c.states[b].getBlock()) continue;
                    flags |= c.gone.get(b) && slab[b] == slab[a] ? IN_PIECE : IN_SLAB;
                    double n = Math.max(1, lit[piece[a] * 3 + 2]);
                    light = (int) Math.max(lit[piece[a] * 3] / n * 16, f.glows * 16) | (int) (lit[piece[a] * 3 + 1] / n * 16) << 8;
                } else {
                    if (grain > 1) {
                        int back = a - step;
                        FarSides p = of[back] != null ? of[back] : (of[back] = by.apply(c.states[back]));
                        // the game darkens corners at any distance
                        if (!c.far) dark = corners(c, b, u, w);
                        if (f.sides[d ^ 1] != null && !seen(c, f, d ^ 1, a, back, p)) flags |= BOTH;
                        else if (f.sides[d ^ 1] != null && (c.mean != null || !s.own() && !f.sides[d ^ 1].own())) {
                            // a wall seen from both sides: of the two the one in the light is left, and stands for the other too
                            int here = c.light[b] >> 4 & 15, there = c.light[back] >> 4 & 15;
                            flags |= here > there || here == there && (d & 1) != 0 ? BACK : STANDS;
                        }
                        // glass is gone by then, and what was seen round it is a pixel wide
                        if (glass(c, a)) flags = flags & ~BACK | STANDS;
                        else if (glass(c, b) && (flags & BACK) == 0) flags |= STANDS;
                    } else dark = corners(c, b, u, w);
                    int l = c.light[s.own() ? a : b];
                    light = Math.max(l & 15, f.glows) << 4 | (l >> 4 & 15) << 12;
                    dim = grain > 1 && (l >> 4 & 15) < 15;
                    // of glass this small the side towards the darker, a room, is seen by nobody: from outside its other side hides it, and through the house it is a sixteenth of what one sees
                    if (grain > 1 && c.mean == null && (f.sheer || s.alpha() < WHOLE) && (c.light[b] >> 4 & 15) < (c.light[a - step] >> 4 & 15)) continue;
                }
                int mean = c.mean == null ? 0 : c.mean[d][a];
                float alpha = mean != 0 ? 1 : drawn(c, f, s);
                boolean sheer = mean == 0 && (f.sheer || alpha < WHOLE);
                if (mean != 0) dim = true;
                Look as = new Look((mean != 0 ? MEAN : s.colour(tints[a])) & 0xFFFFFF | flags << 24, ids.applyAsInt(c.states[a]) & 0xFFFF | (sheer ? Math.round(alpha * 255) << 16 | SHEER : OPAQUE), dim ? DIM : light + (c.far ? 0x808 : 0), dim ? DIM : dark, piece[a], s);
                int id = known.getInt(as);
                if (id == 0) {
                    looks.add(as);
                    dims.add(dim ? new Dim() : null);
                    known.put(as, id = looks.size());
                }
                if (dim) dims.get(id - 1).add(light + (c.far ? 0x808 : 0), dark, mean);
                look[a] = id;
            }
            for (int i = 0; i < looks.size(); i++) if (dims.get(i) != null) looks.set(i, dims.get(i).mean(looks.get(i)));
            for (int a : cells) {
                int id = look[a], m = 1, n = 1;
                if (id == 0) continue;
                Look as = looks.get(id - 1);
                float[] from = as.side.from(), to = as.side.to();
                boolean plain = as.dark == -1 || dims.get(id - 1) != null;
                if (plain && from[0] == 0 && to[0] == 1) while (look[a + m * u] == id) m++;
                grow:
                while (plain && from[1] == 0 && to[1] == 1) {
                    for (int i = 0; i < m; i++) if (look[a + n * w + i * u] != id) break grow;
                    n++;
                }
                for (int i = 0; i < m; i++) for (int j = 0; j < n; j++) look[a + i * u + j * w] = 0;
                // what Voxy draws learns its colours with the ruins only
                if (!c.far && of[a].tint >= 0 && as.side.tinted() > 0) changing.add(out.size() / FACE, as.colour >>> 24, c.states[a],
                        new BlockPos(c.x + (a % sz - 1) * c.size, c.y + (a / sy - 1) * c.size, c.z + (a % sy / sz - 1) * c.size), of[a], as.side, tints[a], as.colour & 0xFFFFFF);
                rect(c, out, as, axis, side.getAxisDirection() == Direction.AxisDirection.POSITIVE, new int[] {a % sz - 1, a / sy - 1, a % sy / sz - 1}, m, n, uv);
            }
        }
        return out.toIntArray();
    }

    /** How opaque a side is: the world's own renderer draws all of a pane from afar, holes and all; Voxy lets through what the holes let through. */
    private static float drawn(Cells c, FarSides f, FarSides.Side s) {
        return !c.far && f.mipped && s.alpha() >= DRAWN ? 1 : s.alpha();
    }

    /** Behind leaves the game draws a wall, a far renderer does not. */
    private static boolean seen(Cells c, FarSides f, int d, int a, int b, FarSides beside) {
        return c.far ? f.seen(d, c.states[a], c.states[b], beside) : f.sides[d] != null && !(f.sides[d].hidden() && solid(c.states[b]));
    }

    /** How dark each corner of a side is by the blocks round it, in the order of {@link #rect}: low low, high low, high high, low high. */
    private static int corners(Cells c, int front, int u, int w) {
        int dark = 0;
        for (int n = 0; n < 4; n++) {
            int i = n == 1 || n == 2 ? u : -u, j = n >= 2 ? w : -w;
            boolean su = solid(safe(c, front + i)), sw = solid(safe(c, front + j));
            dark |= Math.round(255 * (1 - .2f * ((su ? 1 : 0) + (sw ? 1 : 0) + (su && sw || solid(safe(c, front + i + j)) ? 1 : 0)))) << 8 * n;
        }
        return dark;
    }

    /** {@code m} by {@code n} sides from the cell {@code at}, along the two axes that are not {@code axis}, as one face. */
    private static void rect(Cells c, IntArrayList out, Look as, int axis, boolean up, int[] at, int m, int n, int uv) {
        int o = out.size(), a = axis == 0 ? 1 : 0, b = axis == 2 ? 1 : 2;
        for (int i = 0; i < FACE; i++) out.add(0);
        int[] f = out.elements();
        FarSides.Side s = as.side;
        // the first axis by the second points along the third, but for y
        boolean turned = up == (axis == 1);
        float[] p = new float[3];
        int dark = 0;
        for (int i = 0; i < 4; i++) {
            int k = turned ? 3 - i : i;
            p[axis] = (at[axis] + (up ? 1 - s.depth() : s.depth())) * c.size;
            p[a] = k == 1 || k == 2 ? (at[a] + m - 1 + s.to()[0]) * c.size + LAP : (at[a] + s.from()[0]) * c.size - LAP;
            p[b] = k >= 2 ? (at[b] + n - 1 + s.to()[1]) * c.size + LAP : (at[b] + s.from()[1]) * c.size - LAP;
            short16(f, o, i * 3, (p[0] + 8) * 256);
            short16(f, o, i * 3 + 1, (p[1] + 8) * 128);
            short16(f, o, i * 3 + 2, (p[2] + 8) * 256);
            f[o + 6 + i] = uv;
            f[o + 12 + i / 2] |= as.light << (i & 1) * 16;
            dark |= (as.dark >> 8 * k & 255) << 8 * i;
        }
        f[o + 10] = as.colour;
        f[o + 11] = dark;
        f[o + 14] = as.piece;
        f[o + 15] = as.id;
    }

    private static BlockState safe(Cells c, int a) {
        return a < 0 || a >= c.states.length ? c.states[0] : c.states[a];
    }

    private static int clamp(Cells c, int i, int j, int k) {
        return c.at(Mth.clamp(i, -1, c.nx), Mth.clamp(j, -1, c.ny), Mth.clamp(k, -1, c.nz));
    }

    private static void short16(int[] f, int o, int n, float v) {
        f[o + n / 2] |= Mth.clamp(Math.round(v), 0, 65535) << (n & 1) * 16;
    }
}
