package ua.zentix.incoming.scenario;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;

/**
 * Reference gas occupancy for the smoke probe's wall and crater gates (tools/smoke_probe, sandbox {@code occupancy}): which
 * block faces hold gas around a point, written independently of the probe so its own occupancy can be checked against it.
 * <p>
 * Rule (design v3, "блоки, которые держат газ"): a face holds gas when the block's collision shape covers that face whole
 * (stone, glass, a closed door's leaf on its side, a slab's bottom); glass panes hold on their four sides (a pane joined into a
 * window); leaves pass (full collision, but air flows through foliage); fences, walls' gaps, open doors, carpets, bars and
 * air pass because their shapes leave the face open. A cell holds no gas inside when its collision shape is a full cube
 * (leaves excepted). Faces between two cells hold when either side holds.
 * <p>
 * Output JSON: box origin and size, a legend, per cell a code (layers y, rows z, characters x): {@code #} solid,
 * {@code .} open with no held face, else a hexadecimal 6-bit mask of held faces (bit order down, up, north, south, west,
 * east); open cells reachable from the box boundary without crossing a held face ({@code outside}); enclosed open regions
 * with their volume and lowest y (rooms); the lowest open cell below the ground level in the box's middle column (crater
 * floor) and the open volume below ground (crater volume).
 */
final class GasOccupancyReference {
    private GasOccupancyReference() {}

    static boolean passes(BlockState s) {
        return s.is(BlockTags.LEAVES);
    }

    /** Bit per face that holds gas. */
    static int held(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || passes(s)) return 0;
        VoxelShape shape = s.getCollisionShape(level, p);
        int mask = 0;
        for (Direction d : Direction.values()) {
            boolean full = Block.isFaceFull(shape, d);
            if (!full && s.is(Tags.Blocks.GLASS_PANES) && d.getAxis().isHorizontal()) full = true;
            if (full) mask |= 1 << d.get3DDataValue();
        }
        return mask;
    }

    static boolean solid(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.isAir() && !passes(s) && Block.isShapeFullBlock(s.getCollisionShape(level, p));
    }

    /**
     * Writes the reference for the box centred on {@code c} (half sizes {@code rx}, {@code ry} below/above, {@code rz}); {@code
     * ground} is the original ground level (top block y) for the crater numbers. Reads loaded chunks only (the sandbox's own
     * site, which the camera keeps loaded): an unloaded cell is reported, not read.
     */
    static String dump(ServerLevel level, BlockPos c, int rx, int down, int up, int rz, int ground, Path out) throws IOException {
        int nx = 2 * rx + 1, ny = down + up + 1, nz = 2 * rz + 1;
        int x0 = c.getX() - rx, y0 = c.getY() - down, z0 = c.getZ() - rz;
        int[] mask = new int[nx * ny * nz];
        boolean[] full = new boolean[mask.length];
        int unloaded = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Map<String, Integer> blocks = new TreeMap<>();
        for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            p.set(x0 + x, y0 + y, z0 + z);
            if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) {
                unloaded++;
                full[i(x, y, z, nx, nz)] = true;
                continue;
            }
            int k = i(x, y, z, nx, nz);
            full[k] = solid(level, p);
            mask[k] = held(level, p);
            BlockState s = level.getBlockState(p);
            if (!s.isAir()) blocks.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(), 1, Integer::sum);
        }
        // flood fill of open cells from the box boundary, crossing a face only when neither side holds it
        int[] region = new int[mask.length];
        java.util.Arrays.fill(region, -1);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            boolean edge = x == 0 || y == ny - 1 || z == 0 || x == nx - 1 || z == nz - 1;
            int k = i(x, y, z, nx, nz);
            if (edge && !full[k] && region[k] < 0) {
                region[k] = 0;
                q.add(k);
            }
        }
        fill(q, region, mask, full, nx, ny, nz, 0);
        StringBuilder rooms = new StringBuilder();
        int next = 1, outside = 0;
        for (int k = 0; k < mask.length; k++) if (region[k] == 0) outside++;
        for (int k = 0; k < mask.length; k++) {
            if (full[k] || region[k] >= 0) continue;
            region[k] = next;
            q.add(k);
            int[] stat = fill(q, region, mask, full, nx, ny, nz, next);
            if (rooms.length() > 0) rooms.append(", ");
            rooms.append(String.format(Locale.ROOT, "{\"id\": %d, \"cells\": %d, \"lowest_y\": %d, \"highest_y\": %d}", next, stat[0], y0 + stat[1], y0 + stat[2]));
            next++;
        }
        int floor = Integer.MAX_VALUE, below = 0;
        for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            int k = i(x, y, z, nx, nz);
            if (full[k] || y0 + y > ground) continue;
            below++;
            if (x == rx && z == rz) floor = Math.min(floor, y0 + y);
        }
        StringBuilder o = new StringBuilder("{\n");
        o.append(String.format(Locale.ROOT, "  \"origin\": [%d, %d, %d],%n  \"size\": [%d, %d, %d],%n  \"ground_y\": %d,%n", x0, y0, z0, nx, ny, nz, ground));
        o.append("  \"rule\": \"face holds gas: collision shape covers it whole; glass panes hold their sides; leaves pass; solid: full-cube collision (not leaves)\",\n");
        o.append("  \"legend\": \"# solid, . open, else hex mask of held faces: 1 down, 2 up, 4 north, 8 south, 16 west, 32 east\",\n");
        o.append(String.format(Locale.ROOT, "  \"unloaded\": %d,%n  \"outside_cells\": %d,%n  \"rooms\": [%s],%n", unloaded, outside, rooms));
        o.append(String.format(Locale.ROOT, "  \"crater_floor_y\": %s,%n  \"open_below_ground\": %d,%n", floor == Integer.MAX_VALUE ? "null" : Integer.toString(floor), below));
        o.append("  \"blocks\": {");
        boolean first = true;
        for (var e : blocks.entrySet()) {
            o.append(first ? "" : ", ").append('"').append(e.getKey()).append("\": ").append(e.getValue());
            first = false;
        }
        o.append("},\n  \"layers\": [\n");
        for (int y = 0; y < ny; y++) {
            o.append("    [");
            for (int z = 0; z < nz; z++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < nx; x++) {
                    int k = i(x, y, z, nx, nz);
                    row.append(full[k] ? "#" : mask[k] == 0 ? "." : Integer.toHexString(mask[k]).length() == 1 ? Integer.toHexString(mask[k]) : "[" + Integer.toHexString(mask[k]) + "]");
                }
                o.append(z == 0 ? "" : ", ").append('"').append(row).append('"');
            }
            o.append(y == ny - 1 ? "]\n" : "],\n");
        }
        o.append("  ]\n}\n");
        Files.createDirectories(out.getParent());
        Files.writeString(out, o.toString());
        return String.format(Locale.ROOT, "outside %d cells, %d enclosed regions, crater floor %s, open below ground %d, unloaded %d",
                outside, next - 1, floor == Integer.MAX_VALUE ? "-" : Integer.toString(floor), below, unloaded);
    }

    private static int i(int x, int y, int z, int nx, int nz) {
        return (y * nz + z) * nx + x;
    }

    /** Flood fill from the queued cells; returns {cells, lowest y, highest y} of the region. */
    private static int[] fill(ArrayDeque<Integer> q, int[] region, int[] mask, boolean[] full, int nx, int ny, int nz, int id) {
        int[] stat = {0, Integer.MAX_VALUE, Integer.MIN_VALUE};
        Direction[] dirs = Direction.values();
        while (!q.isEmpty()) {
            int k = q.poll();
            int x = k % nx, z = (k / nx) % nz, y = k / (nx * nz);
            stat[0]++;
            stat[1] = Math.min(stat[1], y);
            stat[2] = Math.max(stat[2], y);
            for (Direction d : dirs) {
                int xx = x + d.getStepX(), yy = y + d.getStepY(), zz = z + d.getStepZ();
                if (xx < 0 || yy < 0 || zz < 0 || xx >= nx || yy >= ny || zz >= nz) continue;
                int kk = i(xx, yy, zz, nx, nz);
                if (full[kk] || region[kk] >= 0) continue;
                if ((mask[k] & (1 << d.get3DDataValue())) != 0) continue;
                if ((mask[kk] & (1 << d.getOpposite().get3DDataValue())) != 0) continue;
                region[kk] = id;
                q.add(kk);
            }
        }
        return stat;
    }
}
