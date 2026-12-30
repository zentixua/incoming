package ua.zentix.incoming.util;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Whether a small box moving one step meets no block: the shortcut in front of vanilla's block sweep
 * ({@code Entity.collideBoundingBox} with no entity, as {@code Particle.move} calls it) for thousands of particles and
 * debris pieces a tick. A piece in open air needs no sweep: the sweep builds shapes and lists per call (Lithium's
 * {@code ChunkAwareBlockCollisionSweeper}), which a nuclear wave's 1 200 debris pieces and ash flakes paid every tick
 * (5 % of the render thread during the passage of a 300 kt front).
 * <p>
 * Conservative: true only when every block the sweep may test (the swept box widened by one block, as vanilla's
 * {@code BlockCollisions} does for shapes taller than a block) is air, has an empty collision shape, stands clear of the
 * swept box (its cube, or the bounds of its shape) or, beside the box's own
 * blocks, keeps within its block, for the sweep passes over those too; a section that
 * holds only air answers for all its blocks at once, a column above its highest block too. So a piece beside a wall is answered too, and only one about to touch it is swept. Unloaded chunks hold nothing, as for the sweep
 * ({@code getChunkForCollisions}). With true, the sweep would return the motion unchanged; with false, ask it.
 * Never reads unloaded chunks ({@code getChunkNow}).
 */
public final class OpenBox {
    private OpenBox() {}

    /** Box (minX..maxZ) moving by (dx, dy, dz) in {@code level}: true — no block collision shape anywhere it may touch. */
    public static boolean clear(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                                double dx, double dy, double dz) {
        return free(level, minX, minY, minZ, maxX, maxY, maxZ, dx, dy, dz, null);
    }

    /** The step {@link #step} allows, and the full blocks it met. One thread's own, used again for every step. */
    public static final class Step {
        public double x, y, z;
        /** Corners of the blocks, three numbers each. */
        private final int[] blocks = new int[3 * 64];
        private int met;

        private boolean meets(int bx, int by, int bz) {
            if (met + 3 > blocks.length) return false;
            blocks[met++] = bx;
            blocks[met++] = by;
            blocks[met++] = bz;
            return true;
        }
    }

    /**
     * The step the sweep would allow, into {@code into}: up, then along the longer of the two others, then the last, each as far as the full blocks in the way let it
     * ({@code Entity.collideWithShapes}, {@code VoxelShape.collideX} for a cube). False: a block of another shape may be in the way, ask the sweep. What a wave tears off lies and
     * slides on ground and walls, mostly of full blocks, and the sweep makes a kilobyte of shapes and lists for each piece a tick.
     */
    public static boolean step(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                               double dx, double dy, double dz, Step into) {
        into.met = 0;
        if (!free(level, minX, minY, minZ, maxX, maxY, maxZ, dx, dy, dz, into)) return false;
        double x = dx, y = dy, z = dz;
        if (into.met > 0) {
            if (y != 0) {
                y = along(into, 1, y, minY, maxY, 0, minX, maxX, 2, minZ, maxZ);
                minY += y;
                maxY += y;
            }
            boolean first = Math.abs(x) < Math.abs(z);
            if (first && z != 0) {
                z = along(into, 2, z, minZ, maxZ, 0, minX, maxX, 1, minY, maxY);
                minZ += z;
                maxZ += z;
            }
            if (x != 0) {
                x = along(into, 0, x, minX, maxX, 1, minY, maxY, 2, minZ, maxZ);
                minX += x;
                maxX += x;
            }
            if (!first && z != 0) z = along(into, 2, z, minZ, maxZ, 0, minX, maxX, 1, minY, maxY);
        }
        into.x = x;
        into.y = y;
        into.z = z;
        return true;
    }

    private static final double NEAR = 1.0E-7;

    /** How far a box goes along {@code axis} before the first block that lies across its way; the other two axes with the box's reach on them. */
    private static double along(Step s, int axis, double d, double min, double max, int b, double minB, double maxB, int c, double minC, double maxC) {
        for (int i = 0; i < s.met; i += 3) {
            if (Math.abs(d) < NEAR) return 0;
            int at = s.blocks[i + axis], atB = s.blocks[i + b], atC = s.blocks[i + c];
            if (minB + NEAR >= atB + 1 || maxB - NEAR < atB || minC + NEAR >= atC + 1 || maxC - NEAR < atC) continue;
            if (d > 0 && max - NEAR < at) d = Math.min(d, at - max);
            else if (d < 0 && min + NEAR >= at + 1) d = Math.max(d, at + 1 - min);
        }
        return d;
    }

    /** {@link #clear}; with {@code into} full blocks in the way are noted there and are no hindrance. */
    private static boolean free(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                                double dx, double dy, double dz, @org.jetbrains.annotations.Nullable Step into) {
        int x0 = Mth.floor(Math.min(minX, minX + dx) - 1.0E-7) - 1, x1 = Mth.floor(Math.max(maxX, maxX + dx) + 1.0E-7) + 1;
        int y0 = Mth.floor(Math.min(minY, minY + dy) - 1.0E-7) - 1, y1 = Mth.floor(Math.max(maxY, maxY + dy) + 1.0E-7) + 1;
        int z0 = Mth.floor(Math.min(minZ, minZ + dz) - 1.0E-7) - 1, z1 = Mth.floor(Math.max(maxZ, maxZ + dz) + 1.0E-7) + 1;
        // a step this long is not a particle's: leave it to the sweep
        if (x1 - x0 > 32 || y1 - y0 > 32 || z1 - z0 > 32) return false;
        int low = y0, high = y1;
        y0 = Math.max(y0, level.getMinBuildHeight());
        y1 = Math.min(y1, level.getMaxBuildHeight() - 1);
        double sx0 = Math.min(minX, minX + dx), sx1 = Math.max(maxX, maxX + dx), sy0 = Math.min(minY, minY + dy), sy1 = Math.max(maxY, maxY + dy),
                sz0 = Math.min(minZ, minZ + dz), sz1 = Math.max(maxZ, maxZ + dz);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                int ax = Math.max(x0, cx << 4), bx = Math.min(x1, (cx << 4) + 15), az = Math.max(z0, cz << 4), bz = Math.min(z1, (cz << 4) + 15);
                // over a street nothing stands above its paving: a column is asked up to its own highest block
                Heightmap tops = chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE) ? chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE) : null;
                for (int x = ax; x <= bx; x++) {
                    for (int z = az; z <= bz; z++) {
                        int top = tops == null ? y1 : Math.min(y1, tops.getHighestTaken(x & 15, z & 15));
                        for (int y = y0; y <= top; y++) {
                            LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                            if (section.hasOnlyAir()) {
                                y |= 15;
                                continue;
                            }
                            BlockState s = section.getBlockState(x & 15, y & 15, z & 15);
                            if (s.isAir()) continue;
                            // the blocks round it are swept for what stands out of its own block, as a fence does
                            boolean beside = x == x0 || x == x1 || z == z0 || z == z1 || y == low || y == high;
                            if (beside && !s.hasLargeCollisionShape() && !s.is(Blocks.MOVING_PISTON)) continue;
                            VoxelShape shape = s.getCollisionShape(level, pos.set(x, y, z));
                            if (shape == Shapes.block()) {
                                if (sx0 < x + 1 && sx1 > x && sy0 < y + 1 && sy1 > y && sz0 < z + 1 && sz1 > z
                                        && (beside || into == null || !into.meets(x, y, z))) return false;
                            } else if (!shape.isEmpty() && shape.bounds().intersects(sx0 - x, sy0 - y, sz0 - z, sx1 - x, sy1 - y, sz1 - z)) return false;
                        }
                    }
                }
            }
        }
        return true;
    }
}
