package ua.zentix.incoming.guidance;

import ua.zentix.incoming.util.GridWalk;
import ua.zentix.incoming.util.Relief;

/**
 * Corridor over a ground path: terrain height to clear in every block column touched by a strip
 * of given half-width along the path polyline. No column is missed, even thin ones (post, mast, lamp): traverse
 * parallel lines spaced less than a block apart ({@link #LANE}), each through all columns it
 * intersects ({@link GridWalk}); a column touched by the strip but by no line would have to fit wholly between
 * adjacent lines, but is wider than that gap. Pure code without a Minecraft world.
 */
public final class Corridor {
    /** Traversal-line spacing, blocks: smaller than column width. */
    static final double LANE = 0.9;

    private Corridor() {}

    /**
     * Projectile climb before a column ahead: first {@code reaction} blocks of travel without climb (only establishing
     * it), then {@code gradient} (never negative) blocks of height per block traveled.
     */
    public record Climb(double reaction, double gradient) {
        /** No climb: column counts in full regardless of distance. */
        public static final Climb NONE = new Climb(0, 0);

        /** Height projectile can gain over {@code along} blocks of travel. */
        public double gain(double along) {
            return gradient * Math.max(0, along - reaction);
        }
    }

    /**
     * Altitude projectile needs now to clear all corridor terrain while climbing by {@code climb}:
     * maximum across columns of “terrain − climb before column”. With {@link Climb#NONE}, just maximum
     * terrain height beneath corridor. Distance to column: projection of its center onto polyline (at least 0).
     *
     * @param track     ground path: x0, z0, x1, z1, … (one point — square around it)
     * @param halfWidth corridor half-width, blocks
     */
    public static double highest(double[] track, double halfWidth, Climb climb, Relief relief) {
        return need(track, halfWidth, climb, relief).altitude();
    }

    /**
     * {@link #highest} with and without the climb in one walk over the corridor, and the column that sets the altitude
     * needed now.
     *
     * @return {highest terrain, altitude needed now with {@code climb}, that column's centre x, z and terrain height}
     */
    public static double[] both(double[] track, double halfWidth, Climb climb, Relief relief) {
        return new Walk(climb, relief, true).along(track, halfWidth).max;
    }

    /** Altitude needed now ({@link #highest}), and the terrain height of the column that sets it. */
    public record Need(double altitude, double top) {}

    /** {@link #highest} with the column that sets it. */
    public static Need need(double[] track, double halfWidth, Climb climb, Relief relief) {
        double[] max = new Walk(climb, relief, false).along(track, halfWidth).max;
        return new Need(max[1], max[4]);
    }

    /**
     * One walk over a corridor. A chunk none of whose columns can change the answer, by its highest one
     * ({@link Relief#top}) less the climb to its nearest, is passed without a look at them: over level ground nearly all are.
     */
    private static final class Walk implements GridWalk.Squares {
        /** A column's centre is at most half its diagonal from where the line comes into it: so much less the climb to it may be. */
        private static final double HALF_DIAGONAL = 0.75;

        private final Climb climb;
        private final Relief relief;
        /** The highest terrain is asked for too, not only the altitude needed. */
        private final boolean ridge;
        /** {@link #both}. */
        private final double[] max = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, 0, 0, Double.NEGATIVE_INFINITY};
        /** The segment walked: its start, direction, length, travel before it; a point has no travel. */
        private double sx, sz, ux, uz, len, base;
        private boolean point;

        Walk(Climb climb, Relief relief, boolean ridge) {
            this.climb = climb;
            this.relief = relief;
            this.ridge = ridge;
        }

        Walk along(double[] track, double halfWidth) {
            int lanes = Math.max(1, (int) Math.ceil(2 * halfWidth / LANE));
            for (int i = 0; i == 0 || i + 3 < track.length; i += 2) {
                double ax = track[i], az = track[i + 1];
                double bx = i + 3 < track.length ? track[i + 2] : ax, bz = i + 3 < track.length ? track[i + 3] : az;
                double dx = bx - ax, dz = bz - az;
                len = Math.hypot(dx, dz);
                point = len < 1e-9;
                if (point) {
                    // Point: segment across the corridor itself.
                    az -= halfWidth;
                    bz += halfWidth;
                    dx = 0;
                    dz = 1;
                    len = 1;
                }
                ux = dx / len;
                uz = dz / len;
                sx = ax;
                sz = az;
                double nx = -uz, nz = ux;
                if (!passed(Math.min(ax, bx) - halfWidth, Math.min(az, bz) - halfWidth, Math.max(ax, bx) + halfWidth, Math.max(az, bz) + halfWidth)) for (int k = 0; k <= lanes; k++) {
                    double off = -halfWidth + 2 * halfWidth * k / lanes;
                    GridWalk.walkSquares(ax + nx * off, az + nz * off, bx + nx * off, bz + nz * off, 4, this);
                }
                if (!point) base += len;
            }
            return this;
        }

        /**
         * Nothing within this box round the segment can change the answer, by chunks asked for already: the lines along it are spared. A turn is made of segments
         * shorter than a chunk, each of them in one or two the segment before was in.
         */
        private boolean passed(double x0, double z0, double x1, double z1) {
            int cx0 = (int) Math.floor(x0) >> 4, cz0 = (int) Math.floor(z0) >> 4, cx1 = (int) Math.floor(x1) >> 4, cz1 = (int) Math.floor(z1) >> 4;
            if (cx1 - cx0 > 1 || cz1 - cz0 > 1) return false;
            for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) if (matters(relief.topAsked(cx, cz), 0)) return false;
            return true;
        }

        /** Columns no higher than {@code top}, from {@code t} of the segment on, may change the answer. */
        private boolean matters(double top, double t) {
            return ridge && top > max[0] || top > max[1] && top - climb.gain(point ? 0 : base + t * len - HALF_DIAGONAL) > max[1];
        }

        @Override
        public boolean enter(int chunkX, int chunkZ, double t) {
            // asked first: a chunk nobody knows yet is ordered by this
            return matters(relief.top(chunkX, chunkZ), t);
        }

        @Override
        public void visit(int x, int z) {
            double h = relief.at(x, z);
            if (h > max[0]) max[0] = h;
            // the climb only takes from it: most columns are out at once
            if (h <= max[1]) return;
            double along = point ? 0 : Math.max(0, base + (x + 0.5 - sx) * ux + (z + 0.5 - sz) * uz);
            double needed = h - climb.gain(along);
            if (needed > max[1]) {
                max[1] = needed;
                max[2] = x + 0.5;
                max[3] = z + 0.5;
                max[4] = h;
            }
        }
    }
}
