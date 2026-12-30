package ua.zentix.matter;

import java.util.function.BooleanSupplier;

/** Chunks round a place, the nearest first, a few at a time: what is asked of the land while an event is on its way. */
final class Spiral {
    interface Chunk { void at(int x, int z); }

    private final int most;
    private int x, z, ring, step, round = -1;

    /** @param most chunks to each side */
    Spiral(int most) { this.most = most; }

    /** Goes on until {@code enough} says so, one chunk at least; from the beginning for another place or {@code round}. True: all are done. */
    boolean go(int x, int z, int round, BooleanSupplier enough, Chunk to) {
        if (x != this.x || z != this.z || round != this.round) { this.x = x; this.z = z; this.round = round; ring = step = 0; }
        while (ring <= most) {
            int side = 2 * ring, o = side == 0 ? 0 : step % side;
            switch (side == 0 ? 0 : step / side) {
                case 0 -> to.at(x - ring + o, z - ring);
                case 1 -> to.at(x + ring, z - ring + o);
                case 2 -> to.at(x + ring - o, z + ring);
                default -> to.at(x - ring, z + ring - o);
            }
            if (++step >= Math.max(1, 4 * side)) { ring++; step = 0; }
            if (enough.getAsBoolean()) break;
        }
        return ring > most;
    }
}
