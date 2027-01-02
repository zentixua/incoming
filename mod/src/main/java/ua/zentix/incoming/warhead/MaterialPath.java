package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Geometric path inside a block shape, before applying its represented material thickness. */
public final class MaterialPath {
    private MaterialPath() {}

    /**
     * Path axis length from {@code at}, length {@code len} along {@code dir}, inside block {@code b}'s {@code
     * shape}, m.
     */
    public static double inside(VoxelShape shape, BlockPos b, Vec3 at, Vec3 dir, double len) {
        if (shape.isEmpty()) return 0;
        double sum = 0;
        for (AABB box : shape.toAabbs()) {
            AABB w = box.move(b);
            // Axis segment inside the box: intersection of intervals on three axes.
            double lo = 0, hi = len;
            double[] p = {at.x, at.y, at.z}, d = {dir.x, dir.y, dir.z}, mn = {w.minX, w.minY, w.minZ}, mx = {w.maxX, w.maxY, w.maxZ};
            for (int k = 0; k < 3 && lo < hi; k++) {
                if (Math.abs(d[k]) < 1e-12) {
                    if (p[k] < mn[k] || p[k] > mx[k]) hi = lo;
                    continue;
                }
                double a = (mn[k] - p[k]) / d[k], c = (mx[k] - p[k]) / d[k];
                lo = Math.max(lo, Math.min(a, c));
                hi = Math.min(hi, Math.max(a, c));
            }
            if (hi > lo) sum += hi - lo;
        }
        return Math.min(len, sum);
    }

    /** How far from {@code at} along the unit way {@code dir} block {@code b} ends, m. */
    public static double exit(BlockPos b, Vec3 at, Vec3 dir) {
        return Math.min(exit(at.x, dir.x, b.getX()), Math.min(exit(at.y, dir.y, b.getY()), exit(at.z, dir.z, b.getZ())));
    }

    /** The side of the block by which that way leaves it; null: no way. */
    static @Nullable Direction leaves(BlockPos b, Vec3 at, Vec3 dir) {
        double x = exit(at.x, dir.x, b.getX()), y = exit(at.y, dir.y, b.getY()), z = exit(at.z, dir.z, b.getZ()), least = Math.min(x, Math.min(y, z));
        if (least == Double.POSITIVE_INFINITY) return null;
        return least == x ? dir.x > 0 ? Direction.EAST : Direction.WEST : least == y ? dir.y > 0 ? Direction.UP : Direction.DOWN : dir.z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static double exit(double p, double d, int low) {
        return Math.abs(d) < 1e-9 ? Double.POSITIVE_INFINITY : ((d > 0 ? low + 1 : low) - p) / d;
    }
}
