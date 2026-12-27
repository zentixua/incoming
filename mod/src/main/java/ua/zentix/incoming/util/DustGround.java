package ua.zentix.incoming.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.DustTop;

import java.util.function.BiFunction;

/**
 * The surface a conventional blast's dust lies on around it: by direction ({@link #SECTORS}) and radius ({@link #BANDS}), the
 * column's dust top ({@link DustTop#top}: under a canopy the first solid below it) and its class. The client's blast clouds
 * read it from their chunks ({@code FarBlasts.ground}); the server measures the same columns at the blast
 * ({@code S2C.Blast.around}) for clients without those chunks (beyond their view, a replay): a hit on a tower's roof there
 * spread its dust at the roof's height, over the void, as on flat ground.
 */
public final class DustGround {
    private DustGround() {}

    /** A top of turf, earth, moss, mud or clay: dust is there, but the cover holds it. */
    public static boolean sod(BlockState s) {
        Block block = s.getBlock();
        return BuiltInRegistries.BLOCK.wrapAsHolder(block).is(BlockTags.DIRT) || block == Blocks.MOSS_CARPET
                || block == Blocks.MUD || block == Blocks.CLAY;
    }

    /** Bare loose ground: earth, sand, gravel and snow. */
    public static boolean loose(BlockState s) {
        Block block = s.getBlock();
        return block == Blocks.DIRT || block == Blocks.COARSE_DIRT || block == Blocks.ROOTED_DIRT || block == Blocks.FARMLAND
                || block == Blocks.DIRT_PATH || BuiltInRegistries.BLOCK.wrapAsHolder(block).is(BlockTags.SAND)
                || block == Blocks.GRAVEL || block == Blocks.SNOW || block == Blocks.SNOW_BLOCK || block == Blocks.POWDER_SNOW
                || block == Blocks.SUSPICIOUS_SAND || block == Blocks.SUSPICIOUS_GRAVEL;
    }

    /** Directions from the blast point: k at angle 2π(k + ½)/SECTORS from x toward z. */
    public static final int SECTORS = 8;
    /** Radii the surface is read at, m. */
    public static final double[] BANDS = {3, 6, 12, 24, 48};
    /** Surface classes: water (no dust), bare loose soil, soil under sod or leaves, hard (only settled dust). */
    public static final int WATER = 0, LOOSE = 1, COVERED = 2, HARD = 3;
    /** A column not read (its chunk not ready). */
    public static final short UNKNOWN = Short.MIN_VALUE;

    /** Block column of direction k at band b around pos. */
    public static int x(Vec3 pos, int k, int b) {
        return (int) Math.floor(pos.x + BANDS[b] * Math.cos(angle(k)));
    }

    public static int z(Vec3 pos, int k, int b) {
        return (int) Math.floor(pos.z + BANDS[b] * Math.sin(angle(k)));
    }

    static double angle(int k) {
        return 2 * Math.PI * (k + 0.5) / SECTORS;
    }

    /** Class of the top block of a column. */
    public static int kind(BlockState top) {
        if (!top.getFluidState().isEmpty()) return WATER;
        if (loose(top)) return LOOSE;
        if (sod(top)) return COVERED;
        return HARD;
    }

    /** Dust top (first air above it) and class of a column in a chunk in hand, packed ({@link #surface}, {@link #kind(short)}). */
    public static short read(LevelChunk chunk, int x, int z) {
        int y = DustTop.top(chunk, x, z);
        return pack(y + 1, kind(chunk.getBlockState(new BlockPos(x, y, z))));
    }

    /** Every direction and band around pos ({@code [k * BANDS.length + b]}), chunks from {@code chunks} (null: not ready). */
    public static short[] sample(Vec3 pos, BiFunction<Integer, Integer, LevelChunk> chunks) {
        short[] cells = new short[SECTORS * BANDS.length];
        for (int k = 0; k < SECTORS; k++)
            for (int b = 0; b < BANDS.length; b++) {
                int x = x(pos, k, b), z = z(pos, k, b);
                LevelChunk chunk = chunks.apply(x >> 4, z >> 4);
                cells[k * BANDS.length + b] = chunk == null ? UNKNOWN : read(chunk, x, z);
            }
        return cells;
    }

    public static short pack(int surface, int kind) {
        return (short) (surface << 2 | kind);
    }

    public static boolean known(short cell) {
        return cell != UNKNOWN;
    }

    /** Height of the first air above the column's dust top. */
    public static int surface(short cell) {
        return cell >> 2;
    }

    public static int kind(short cell) {
        return cell & 3;
    }

    /**
     * Surface height at (dx, dz) from the blast point by the nearest read column: its direction, the band nearest in log radius
     * (inside 3 m the first, past 48 m the last); NaN where that column was not read.
     */
    public static double nearest(short[] cells, double dx, double dz) {
        double a = Math.atan2(dz, dx);
        int k = Math.floorMod((int) Math.floor(a / (2 * Math.PI) * SECTORS), SECTORS);
        double r = Math.hypot(dx, dz);
        int b = 0;
        for (int i = 1; i < BANDS.length; i++)
            if (r > Math.sqrt(BANDS[i - 1] * BANDS[i])) b = i;
        short cell = cells[k * BANDS.length + b];
        return known(cell) ? surface(cell) : Double.NaN;
    }
}
