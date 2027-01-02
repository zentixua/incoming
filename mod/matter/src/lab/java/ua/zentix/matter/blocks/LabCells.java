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
    /** Blocks whose lower half is solid, as rubble lies; null: none. */
    public @org.jetbrains.annotations.Nullable Full slabs;
    private int slab = -1;
    private final ShapeTable table = new ShapeTable();
    private final CellPyramid pyramid = new CellPyramid();
    private final BrickCells.Room room = new BrickCells.Room();
    private final Map<Long, GasUnit> units = new HashMap<>();
    /** Units all of air, and all of earth: by themselves, for the key of the section at -1, -1, -1 is below zero too. */
    private final Map<Integer, GasUnit> even = new HashMap<>();

    public LabCells(Full full) {
        this.full = full;
    }

    /** Ground up to these heights, read as the game reads land it holds no chunks of ({@link BlockSource#ground}): sixteen heights a chunk. */
    public static LabCells ground(java.util.function.IntBinaryOperator top) {
        LabCells c = new LabCells((x, y, z) -> y < top.applyAsInt((x & ~3) + 2, (z & ~3) + 2)); c.top = top; return c;
    }

    private java.util.function.@org.jetbrains.annotations.Nullable IntBinaryOperator top;

    /** The same ground with a quarter of real blocks in it, chunk sections from (x0, z0) up to (x1, z1). */
    public static LabCells quarter(java.util.function.IntBinaryOperator top, Full blocks, int x0, int z0, int x1, int z1) {
        LabCells c = ground(top); c.blocks = blocks; c.in = new int[] {x0, z0, x1, z1}; return c;
    }

    /** The quarter as its blocks are now: all outside it is as it was read. */
    public LabCells again() { LabCells c = new LabCells(full); c.top = top; c.blocks = blocks; c.in = in; units.forEach((k, u) -> { if (!inner.contains(k)) c.units.put(k, u); }); return c; }

    /** Those of {@link #units} that lie in the quarter. */
    private final java.util.Set<Long> inner = new java.util.HashSet<>();
    private @org.jetbrains.annotations.Nullable Full blocks; private int[] in = {};

    private GasUnit unit(int kind, int sx, int sy, int sz) {
        Full full = this.full;
        if (blocks != null && sx >= in[0] && sx < in[2] && sz >= in[1] && sz < in[3]) full = blocks;
        else if (top != null) {      // most of it is all air or all earth
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE; for (int i = 0; i < 16; i++) { int h = top.applyAsInt(sx * 16 + (i & 3) * 4 + 2, sz * 16 + (i >> 2) * 4 + 2); low = Math.min(low, h); high = Math.max(high, h); }
            boolean air = high <= sy * 16; if (air || low >= sy * 16 + 16) return even.computeIfAbsent(kind + (air ? 0 : 5), k -> { short[] ids = new short[4096]; java.util.Arrays.fill(ids, air ? ShapeTable.OPEN : ShapeTable.CLOSED); return pyramid.section(ids, table, kind); });
        }
        long key = GasBricks.key(sx, sy, sz) * 5 + kind;
        GasUnit known = units.get(key);
        if (known != null) return known;
        short[] ids = new short[4096];
        for (int i = 0; i < 4096; i++) ids[i] = full.at(sx * 16 + (i & 15), sy * 16 + (i >> 8), sz * 16 + (i >> 4 & 15)) ? ShapeTable.CLOSED : ShapeTable.OPEN;
        if (slabs != null && full == this.full) { if (slab < 0) slab = table.id(GasShape.of(new double[][] {{0, 0, 0, 1, .5, 1}})); for (int i = 0; i < 4096; i++) if (ids[i] == ShapeTable.OPEN && slabs.at(sx * 16 + (i & 15), sy * 16 + (i >> 8), sz * 16 + (i >> 4 & 15))) ids[i] = (short) slab; }
        GasUnit u = pyramid.section(ids, table, kind);
        units.put(key, u); if (full == blocks) inner.add(key);
        return u;
    }

    /** Bytes of a brick with its apron, never to be written. */
    public byte[] brick(int level, int bx, int by, int bz) {
        return BrickCells.of(level, bx, by, bz, (x, y, z) -> unit(GasLevels.unit(level), x, y, z), room);
    }
}
