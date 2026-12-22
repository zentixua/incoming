package ua.zentix.incoming.client.matter.blocks;

/**
 * Cell sizes of the matter engine and where its bricks lie among chunk sections. Lengths in half blocks: the finest cell is one.
 * A brick is 16³ cells with an apron of one; the apron's own low faces look one cell further.
 */
final class GasLevels {
    /** Cells of 0.5, 1, 2, 4, 8 blocks, then flat ones: 16 × 8, 32 × 8, 64 × 16. */
    static final int LEVELS = 8;
    private static final int[] ACROSS = {1, 2, 4, 8, 16, 32, 64, 128}, UP = {1, 2, 4, 8, 16, 16, 16, 32};
    /** Kinds of {@link GasUnit}: cells of 1, 2, 4, 8 blocks and 16 × 8. */
    static final int UNITS = 5;

    private GasLevels() {}

    /** The units a level is made from: the finest splits blocks, the two coarsest join units of 16 × 8. */
    static int unit(int level) {
        return Math.clamp(level - 1, 0, UNITS - 1);
    }

    /** Blocks of a unit's cell across and up. */
    static int across(int unit) {
        return 1 << unit;
    }

    static int up(int unit) {
        return Math.min(8, 1 << unit);
    }

    /** Half blocks of a level's cell. */
    static int cell(int level, boolean up) {
        return (up ? UP : ACROSS)[level];
    }

    /** First and last chunk section a brick reads along an axis. */
    static int first(int level, boolean up, int brick) {
        return Math.floorDiv((brick * 16 - 2) * cell(level, up), 32);
    }

    static int last(int level, boolean up, int brick) {
        return Math.floorDiv((brick * 16 + 17) * cell(level, up) - 1, 32);
    }

    /** First and last brick that reads a chunk section along an axis. */
    static int firstBrick(int level, boolean up, int section) {
        int c = cell(level, up);
        return Math.ceilDiv(32 * section + 1 - 17 * c, 16 * c);
    }

    static int lastBrick(int level, boolean up, int section) {
        int c = cell(level, up);
        return Math.floorDiv(32 * section + 31 + 2 * c, 16 * c);
    }
}
