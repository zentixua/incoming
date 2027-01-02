package ua.zentix.incoming.util;

/**
 * Square-grid cells intersected by an XZ-plane segment (Amanatides–Woo, 2D): skips no intersected cell, even when the
 * segment clips a corner. Pure code without Minecraft world: cell is a block column (size 1) or chunk column (16).
 */
public final class GridWalk {
    private GridWalk() {}

    /** Cell (x, z): whether to continue traversal. */
    @FunctionalInterface
    public interface Visitor {
        boolean visit(int x, int z);
    }

    /** Cell (x, z) and segment fractions {@code t0..t1} inside it: whether to continue traversal. */
    @FunctionalInterface
    public interface SpanVisitor {
        boolean visit(int x, int z, double t0, double t1);
    }

    /**
     * Visits cells of size {@code cell} from segment start to end.
     *
     * @return segment fraction (0..1) entering the cell where {@code visitor} stopped; 1 — all visited
     */
    public static double walk(double fromX, double fromZ, double toX, double toZ, double cell, Visitor visitor) {
        return walk(fromX, fromZ, toX, toZ, cell, (SpanVisitor) (x, z, t0, t1) -> visitor.visit(x, z));
    }

    /**
     * As {@link #walk(double, double, double, double, double, Visitor)}, but each cell receives its segment interval:
     * entry to exit (last cell exits at 1).
     */
    public static double walk(double fromX, double fromZ, double toX, double toZ, double cell, SpanVisitor visitor) {
        double dx = toX - fromX, dz = toZ - fromZ;
        int cx = cell(fromX, cell), cz = cell(fromZ, cell);
        int endX = cell(toX, cell), endZ = cell(toZ, cell);
        int stepX = dx > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        // path fraction to next cell boundary in x and z, and its increment per cell
        double tMaxX = dx == 0 ? Double.POSITIVE_INFINITY : ((stepX > 0 ? cx + 1 : cx) * cell - fromX) / dx;
        double tMaxZ = dz == 0 ? Double.POSITIVE_INFINITY : ((stepZ > 0 ? cz + 1 : cz) * cell - fromZ) / dz;
        double tDeltaX = dx == 0 ? Double.POSITIVE_INFINITY : cell / Math.abs(dx);
        double tDeltaZ = dz == 0 ? Double.POSITIVE_INFINITY : cell / Math.abs(dz);
        double t = 0;
        while (true) {
            boolean last = cx == endX && cz == endZ;
            if (!visitor.visit(cx, cz, t, last ? 1 : Math.min(1, Math.min(tMaxX, tMaxZ)))) return t;
            if (last) return 1;
            if (tMaxX < tMaxZ) {
                t = tMaxX;
                tMaxX += tDeltaX;
                cx += stepX;
            } else {
                t = tMaxZ;
                tMaxZ += tDeltaZ;
                cz += stepZ;
            }
            if (t >= 1) return 1;
        }
    }

    /** The cells of a walk, told of by squares: what is known of a whole square spares a look at each of its cells. */
    public interface Squares {
        /** The walk comes into square (x, z) at the segment's fraction {@code t}: whether its cells are to be visited. */
        boolean enter(int x, int z, double t);

        void visit(int x, int z);
    }

    /**
     * The block columns of {@link #walk} by squares of 2^{@code bits} blocks: those of a square that is not wanted are passed in one step, whatever
     * their number (the coarse level of a maximum mipmap over a height field: Tevs, Ihrke and Seidel, I3D 2008). The crossings of block borders are
     * counted from the border itself, not summed up, so a step over a square ends where the steps through it would; a corner hit exactly may be rounded to
     * the other side than {@link #walk} does.
     */
    public static void walkSquares(double fromX, double fromZ, double toX, double toZ, int bits, Squares visitor) {
        double dx = toX - fromX, dz = toZ - fromZ;
        int cx = cell(fromX, 1), cz = cell(fromZ, 1), endX = cell(toX, 1), endZ = cell(toZ, 1);
        int stepX = dx > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1, farX = dx > 0 ? 1 : 0, farZ = dz > 0 ? 1 : 0;
        double perX = 1 / dx, perZ = 1 / dz, t = 0;
        while (true) {
            int sx = cx >> bits, sz = cz >> bits;
            boolean last = sx == endX >> bits && sz == endZ >> bits;
            if (visitor.enter(sx, sz, t)) {
                double tx = crossing(cx + farX, fromX, dx, perX), tz = crossing(cz + farZ, fromZ, dz, perZ);
                do {
                    visitor.visit(cx, cz);
                    if (cx == endX && cz == endZ) return;
                    if (tx < tz) {
                        t = tx;
                        cx += stepX;
                        tx = crossing(cx + farX, fromX, dx, perX);
                    } else {
                        t = tz;
                        cz += stepZ;
                        tz = crossing(cz + farZ, fromZ, dz, perZ);
                    }
                    if (t >= 1) return;
                } while (cx >> bits == sx && cz >> bits == sz);
                continue;
            }
            if (last) return;
            // the borders of the square ahead; of the other axis as many cells as are crossed by then, a tie too, as in a walk cell by cell
            int outX = sx + farX << bits, outZ = sz + farZ << bits;
            double tx = crossing(outX, fromX, dx, perX), tz = crossing(outZ, fromZ, dz, perZ);
            if (tx < tz) {
                t = tx;
                cx = dx > 0 ? outX : outX - 1;
                while (crossing(cz + farZ, fromZ, dz, perZ) <= t) cz += stepZ;
            } else {
                t = tz;
                cz = dz > 0 ? outZ : outZ - 1;
                while (crossing(cx + farX, fromX, dx, perX) < t) cx += stepX;
            }
            if (t >= 1) return;
        }
    }

    /** Segment fraction at which it crosses block border {@code at}; never, if it runs along it. */
    private static double crossing(int at, double from, double d, double per) {
        return d == 0 ? Double.POSITIVE_INFINITY : (at - from) * per;
    }

    private static int cell(double v, double cell) {
        return (int) Math.floor(v / cell);
    }
}
