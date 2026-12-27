package ua.zentix.matter.blocks;

import java.util.HashMap;
import java.util.Map;

/** Gas cells of whole blocks by the game's own law ({@link CellPyramid}), without the game. The blocks may not change once read. */
public final class LabCells {
    /** Whether the block at a place is whole; the rest is air. */
    @FunctionalInterface
    public interface Full {
        boolean at(int x, int y, int z);
    }

    private final Full full;
    private final ShapeTable table = new ShapeTable();
    private final CellPyramid pyramid = new CellPyramid();
    private final Map<Long, GasUnit> units = new HashMap<>();

    public LabCells(Full full) {
        this.full = full;
    }

    /** Ground up to these heights, read as the game reads land it holds no chunks of ({@link BlockSource#ground}): sixteen heights a chunk. */
    public static LabCells ground(java.util.function.IntBinaryOperator top) {
        LabCells c = new LabCells((x, y, z) -> y < top.applyAsInt((x & ~3) + 2, (z & ~3) + 2)); c.top = top; return c;
    }

    private java.util.function.@org.jetbrains.annotations.Nullable IntBinaryOperator top;

    private GasUnit unit(int kind, int sx, int sy, int sz) {
        if (top != null) {      // most of it is all air or all earth
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE; for (int i = 0; i < 16; i++) { int h = top.applyAsInt(sx * 16 + (i & 3) * 4 + 2, sz * 16 + (i >> 2) * 4 + 2); low = Math.min(low, h); high = Math.max(high, h); }
            boolean air = high <= sy * 16; if (air || low >= sy * 16 + 16) return units.computeIfAbsent(-1L - kind - (air ? 0 : 5), k -> { short[] ids = new short[4096]; java.util.Arrays.fill(ids, air ? ShapeTable.OPEN : ShapeTable.CLOSED); return pyramid.section(ids, table, kind); });
        }
        long key = GasBricks.key(sx, sy, sz) * 5 + kind;
        GasUnit known = units.get(key);
        if (known != null) return known;
        short[] ids = new short[4096];
        for (int i = 0; i < 4096; i++) ids[i] = full.at(sx * 16 + (i & 15), sy * 16 + (i >> 8), sz * 16 + (i >> 4 & 15)) ? ShapeTable.CLOSED : ShapeTable.OPEN;
        GasUnit u = pyramid.section(ids, table, kind);
        units.put(key, u);
        return u;
    }

    /** Bytes of a brick with its apron, never to be written. */
    public byte[] brick(int level, int bx, int by, int bz) {
        return BrickCells.of(level, bx, by, bz, (x, y, z) -> unit(GasLevels.unit(level), x, y, z));
    }
}
