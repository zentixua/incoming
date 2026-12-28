package ua.zentix.incoming.nuclear.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.destruction.api.Distances;
import ua.zentix.destruction.client.sweep.Cells;
import ua.zentix.destruction.client.sweep.Cut;
import ua.zentix.destruction.client.sweep.Share;
import ua.zentix.destruction.client.sweep.Sweep;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.WaveFalls;

/** How a dense city of 8 600 chunks with houses shares the card's room for pieces, by the game's own cut and rule, in seconds and without a card: {@code falls city [share of chunks with a house] [blocks from the burst]}. */
final class CityCount {
    private static final int H = 130;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState[] WALLS = {Blocks.BRICKS.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(),
            Blocks.YELLOW_TERRACOTTA.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.BROWN_TERRACOTTA.defaultBlockState()};
    private static final BlockState[] TRIM = {Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.QUARTZ_BLOCK.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState()};
    private static final Map<Long, BlockState[]> KEPT = new LinkedHashMap<>(256, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, BlockState[]> e) { return size() > 400; }
    };

    private static BlockState pane(boolean z) {
        BlockState s = Blocks.GLASS_PANE.defaultBlockState();
        return z ? s.setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true) : s.setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
    }

    private static BlockState[] chunk(int cx, int cz) {
        return KEPT.computeIfAbsent((long) cx << 32 | cz & 0xFFFFFFFFL, k -> make(cx, cz));
    }

    /** Streets every sixth chunk one way, every ninth the other; every seventh house a tower. */
    private static BlockState[] make(int cx, int cz) {
        BlockState[] b = new BlockState[256 * H];
        Arrays.fill(b, AIR);
        for (int i = 0; i < 256; i++) b[i] = Blocks.GRAY_CONCRETE.defaultBlockState();
        if (Math.floorMod(cx, 6) == 0 || Math.floorMod(cz, 9) == 0) return b;
        Random r = new Random((cx * 31L + cz) * 7919);
        int floors = 4 + r.nextInt(6) + (r.nextInt(7) == 0 ? 6 + r.nextInt(12) : 0), high = 4, top = floors * high;
        BlockState wall = WALLS[r.nextInt(WALLS.length)], trim = TRIM[r.nextInt(TRIM.length)], floor = r.nextBoolean() ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
        for (int y = 1; y <= top; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            boolean ex = x == 0 || x == 15, ez = z == 0 || z == 15;
            int h = y % high;
            BlockState s = null;
            if (h == 0) s = ex || ez ? trim : floor;
            else if (ex || ez) {
                int along = ex ? z : x;
                s = wall;
                if (!(ex && ez) && h != 1 && along % 4 >= 2) s = pane(ex);
            } else if (z == 7 && x % 5 != 2 || x == 7 && z % 6 != 2) s = Blocks.WHITE_TERRACOTTA.defaultBlockState();
            if (s != null) b[y << 8 | z << 4 | x] = s;
        }
        return b;
    }

    /** Daylight comes in by the windows and loses a level a block. */
    private static int light(BlockState[] b, int x, int y, int z) {
        for (int j = y + 1; j < H; j++) if (!b[j << 8 | z << 4 | x].isAir()) return Math.max(3, 14 - Math.min(Math.min(x, 15 - x), Math.min(z, 15 - z)));
        return 15;
    }

    private static int high(BlockState[] b) {
        int high = 0;
        for (int i = 256; i < b.length; i++) if (!b[i].isAir()) high = i >> 8;
        return high;
    }

    private static Cells cells(int cx, int cz) {
        int high = high(chunk(cx, cz));
        if (high < 3) return null;
        Cells c = new Cells(cx << 4, 65, cz << 4, 16, high, 16, 1);
        for (int j = -1; j <= high; j++) for (int k = -1; k <= 16; k++) for (int i = -1; i <= 16; i++) {
            BlockState s = chunk(cx + (i + 16 >> 4) - 1, cz + (k + 16 >> 4) - 1)[j + 1 << 8 | (k & 15) << 4 | i & 15];
            c.set(i, j, k, s, 0, light(chunk(cx + (i + 16 >> 4) - 1, cz + (k + 16 >> 4) - 1), i & 15, j + 1, k & 15));
            if (i >= 0 && k >= 0 && j >= 0 && i < 16 && k < 16 && j < high && !s.isAir()) c.take(i, j, k);
        }
        return c;
    }

    private static final int TILE_X = 24, TILE_Z = 27, RADIUS = 61, HELD = 200;
    private static final Map<Long, int[]> TAKES = new HashMap<>();

    /** Faces, pieces, slabs, boxes of a chunk cut so; the city is one tile of chunks again and again. */
    private static int[] takes(int cx, int cz, Share.Grade g, boolean far) {
        int x = Math.floorMod(cx, TILE_X), z = Math.floorMod(cz, TILE_Z);
        return TAKES.computeIfAbsent(((((x * 64L + z) * 8 + g.grain()) * 8 + g.look()) * 2 + (g.flat() ? 1 : 0)) * 2 + (far ? 1 : 0), k -> {
            Cells c = cells(x, z);
            if (c == null) return new int[0];
            for (int i = 0; i < g.look(); i++) c = c.coarser();
            c.far = far;
            c.flat = g.flat();
            Cut cut = Cut.of(c, new Vec3(1000, 64, 1000), 1 << g.grain());
            return cut == null ? new int[0] : cut.takes();
        });
    }

    private record One(int x, int z, double away, int high, boolean far) {}

    /** {@code dense}: share of the chunks with a house; {@code eye}: blocks from the burst. Seconds the first time: thousands of chunks are cut. */
    static synchronized void run(double dense, double eye) {
        List<One> near = new ArrayList<>(), far = new ArrayList<>(), all = new ArrayList<>();
        for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
            int high = high(chunk(Math.floorMod(x, TILE_X), Math.floorMod(z, TILE_Z)));
            if (x * x + z * z > RADIUS * RADIUS || high < 3 || new Random(x * 7919L + z).nextDouble() > dense) continue;
            double away = Math.max(1, Math.hypot(x * 16 + 8, z * 16 + 8 - eye));
            (away < HELD ? near : far).add(new One(x, z, away, high + 1, away >= HELD));
        }
        // as the server sends them: what falls the tallest to the eye first, held chunks and others in turn
        Comparator<One> tall = Comparator.comparingDouble(o -> -o.high / o.away);
        near.sort(tall);
        far.sort(tall);
        for (int i = 0; i < Math.max(near.size(), far.size()); i++) {
            if (i < near.size()) all.add(near.get(i));
            if (i < far.size()) all.add(far.get(i));
        }
        Share share = Sweep.room();
        double[] todo = new double[Distances.CLASSES], look = new double[Distances.CLASSES], grain = new double[Distances.CLASSES];
        int[] seen = new int[Distances.CLASSES], sharp = new int[Distances.CLASSES], none = new int[Distances.CLASSES];
        for (One o : all) todo[Distances.of(o.away)] += o.high;
        for (One o : all) {
            int c = Distances.of(o.away);
            Share.Grade screen = WaveFalls.screen(o.away, o.far), g;
            for (int down = share.down(o.away, screen, todo, WaveFalls.SCREEN); ; down++) {
                g = screen.down(down);
                int[] takes = takes(o.x, o.z, g, o.far);
                if (takes.length == 0) share.bare(g, o.high);
                if (takes.length == 0 || share.take(takes, g, down, o.away, o.high)) break;
                if (!g.last()) continue;
                none[c]++;
                break;
            }
            todo[c] -= o.high;
            seen[c]++;
            look[c] += g.look();
            grain[c] += g.grain();
            if (!g.flat()) sharp[c]++;
        }
        StringBuilder b = new StringBuilder();
        for (int c = 0; c < seen.length; c++) if (seen[c] > 0) b.append(String.format(Locale.ROOT, "%n%5.0f blocks: %d chunks, without pieces %d, sharp %d, look %.1f, grain %.1f", Distances.middle(c), seen[c], none[c], sharp[c], look[c] / seen[c], grain[c] / seen[c]));
        Incoming.LOG.info("CITY of {} chunks: faces {}, pieces {}, slabs {}, boxes {}; {}{}", all.size(), share.taken(0), share.taken(1), share.taken(2), share.taken(3), share, b);
    }
}
