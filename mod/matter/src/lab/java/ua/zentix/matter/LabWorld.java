package ua.zentix.matter;

import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;

/** A box of whole blocks on flat ground for the lab: the engine's coordinates are block coordinates. After {@link #changed} the engine reads the blocks anew. */
final class LabWorld implements WorldBlocks {
    final int x0, z0, nx, ny, nz, floor;
    final byte[] block;

    /** Blocks from (x0, floor, z0); below the box and outside it the ground is solid under y = 0. */
    LabWorld(int x0, int z0, int nx, int nz, int floor, int top) {
        this.x0 = x0; this.z0 = z0; this.nx = nx; this.nz = nz; this.floor = floor; ny = top - floor;
        block = new byte[nx * ny * nz];
        for (int y = floor; y < 0; y++) box(x0, y, z0, x0 + nx, y + 1, z0 + nz, 1);
    }

    void box(int ax, int ay, int az, int bx, int by, int bz, int kind) {
        for (int y = ay; y < by; y++) for (int z = az; z < bz; z++) for (int x = ax; x < bx; x++)
            if (x >= x0 && x < x0 + nx && y >= floor && y < floor + ny && z >= z0 && z < z0 + nz) block[x - x0 + nx * (z - z0 + nz * (y - floor))] = (byte) kind;
    }

    /** Instead of the box: ground as high as this says, its cells made from it as the game makes them from the height map ({@link GameBlocks}). */
    java.util.function.@org.jetbrains.annotations.Nullable IntBinaryOperator hills;

    /** Reads the hills as the game reads land beyond its chunks. */
    ua.zentix.matter.blocks.@org.jetbrains.annotations.Nullable LabCells far;

    @Override
    public boolean full(int x, int y, int z) {
        if (hills != null) return y < hills.applyAsInt(x, z);
        if (x < x0 || x >= x0 + nx || y < floor || y >= floor + ny || z < z0 || z >= z0 + nz) return y < 0;
        return block[x - x0 + nx * (z - z0 + nz * (y - floor))] != 0;
    }

    /** Light on the blocks as the game keeps it ({@code OpenAir}): sky, lamps, nothing above; a level is lost with each block of a room. */
    ByteBuffer light() {
        byte[] l = new byte[nx * ny * nz]; int layer = nx * nz;
        for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) for (int y = ny - 1; y >= 0 && block[x + nx * z + layer * y] == 0; y--) l[x + nx * z + layer * y] = 16;
        for (int n = 15; n > 0; n--) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            int i = x + nx * z + layer * y; if (block[i] != 0 || l[i] != 0) continue;
            if (x > 0 && l[i - 1] > n || x < nx - 1 && l[i + 1] > n || z > 0 && l[i - nx] > n || z < nz - 1 && l[i + nx] > n || y > 0 && l[i - layer] > n || y < ny - 1 && l[i + layer] > n) l[i] = (byte) n;
        }
        ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(l.length * 4);
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) { int v = Math.min(l[x + nx * z + layer * y], 15) * 17; b.put((byte) v).put((byte) 0).put((byte) v).put((byte) 0); }
        return b.flip();
    }

    /** What the ground is, and what stands on it. */
    Dust walls = Dust.GREY;
    Dust ground = Dust.EARTH;

    @Override
    public float height(float x, float z) { if (hills != null) return hills.applyAsInt((int) Math.floor(x), (int) Math.floor(z)); int y = floor + ny; while (y > floor && !full((int) Math.floor(x), y - 1, (int) Math.floor(z))) y--; return y; }

    @Override
    public Dust kind(float x, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = (int) height(x, z) - 1;
        return hills != null || bx < x0 || bx >= x0 + nx || bz < z0 || bz >= z0 + nz || block[bx - x0 + nx * (bz - z0 + nz * (y - floor))] == 1 ? ground : walls;
    }

    @Override
    public boolean solid(int level, int bx, int by, int bz) {
        if (game) return level >= MatterGrid.SHALLOW ? (by + 1) * MatterGrid.UP[level] * 16 <= BOTTOM : deep(level, bx, bz, (int) ((by + 1) * MatterGrid.UP[level] * 16));
        return (by + 1) * MatterGrid.UP[level] * 16 <= floor;
    }

    /** Leaves out the ground the game leaves out ({@link GameBlocks#solid}), and not that under the box: another set of bricks is another flow. */
    boolean game;
    /** Lowest block of the world. */
    private static final int BOTTOM = -64;

    private boolean deep(int l, int bx, int bz, int high) {
        if (high <= BOTTOM) return true;
        int s = (int) (MatterGrid.ACROSS[l] * 16), step = Math.max(1, s / 8), n = (s + step - 1) / step;
        for (int i = 0; i < n * n; i++) if (!GameBlocks.under(high, height(bx * s + i / n * step, bz * s + i % n * step))) return false;
        return true;
    }

    /** Chunks held round the eye, as the player's render distance has it: what lies beyond is asked of only roughly. */
    int view = 12;
    private double eyeX, eyeZ;

    /** The land does not change for the frame. */
    @Override public void frame(net.minecraft.client.multiplayer.ClientLevel level, int originX, int originZ, net.minecraft.world.phys.Vec3 eye) { eyeX = eye.x - originX; eyeZ = eye.z - originZ; }

    @Override public boolean near(float x, float z) { return !game || Math.max(Math.abs(x - eyeX), Math.abs(z - eyeZ)) < view * 16; }

    private ua.zentix.matter.blocks.LabCells cells = new ua.zentix.matter.blocks.LabCells(this::full);
    private final java.util.Set<java.util.List<Integer>> asked = new java.util.LinkedHashSet<>();
    /** Steps until the blocks changed last are read; below 0: they are. */
    private int waits = -1;

    /** Blocks were set; the engine meets them {@code steps} steps later, as the game's do some frames after. */
    void changed(int steps) { waits = steps; }

    @Override
    public void reread(Place to, java.util.function.BooleanSupplier enough) {
        step++; if (late > 0) for (var b : java.util.List.copyOf(since.keySet())) if (since.get(b) + late == step) to.brick(b.get(0), b.get(1), b.get(2), b.get(3));
        if (back) { back = false; for (var b : guessed) to.brick(b.get(0), b.get(1), b.get(2), b.get(3)); guessed.clear(); }
        if (waits < 0 || waits-- > 0) return;
        var was = cells; cells = new ua.zentix.matter.blocks.LabCells(this::full);
        for (var b : java.util.List.copyOf(asked)) if (!java.util.Arrays.equals(was.brick(b.get(0), b.get(1), b.get(2), b.get(3)), cells.brick(b.get(0), b.get(1), b.get(2), b.get(3)))) to.brick(b.get(0), b.get(1), b.get(2), b.get(3));
    }

    @Override
    public boolean current(int level, int bx, int by, int bz) { return waits < 0; }

    @Override
    public void release(int level, int bx, int by, int bz) { asked.remove(java.util.List.of(level, bx, by, bz)); guessed.remove(java.util.List.of(level, bx, by, bz)); since.remove(java.util.List.of(level, bx, by, bz)); }

    /** Steps for which a brick asked for is only guessed from the surfaces, as the game's are until they are read. */
    int late;
    private int step; private final java.util.Map<java.util.List<Integer>, Integer> since = new java.util.HashMap<>();

    /** The chunks are gone, as those the player has left: a brick asked for now is solid up to {@code ground}, and those read before keep what they know. */
    void leave(int ground) { left = ground; }

    /** They came back: what was guessed meanwhile is read. */
    void arrive() { left = null; back = true; }

    private @org.jetbrains.annotations.Nullable Integer left; private boolean back; private final java.util.Set<java.util.List<Integer>> guessed = new java.util.LinkedHashSet<>();

    @Override
    public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) {
        if (hills != null && level < MatterGrid.SHALLOW && far != null) { out.put(0, far.brick(level, bx, by, bz)); return true; }
        if (hills != null) { GameBlocks.estimate(level, bx, by, bz, hills, null, out); return true; }
        if (level >= MatterGrid.SHALLOW) { GameBlocks.estimate(level, bx, by, bz, (x, z) -> (int) height(x + .5f, z + .5f), null, out); return true; }        // as the game: by the surface
        var b = java.util.List.of(level, bx, by, bz); boolean known = asked.contains(b) && !guessed.contains(b); asked.add(b);
        if (left != null && !known) { guessed.add(b); int g = left; GameBlocks.estimate(level, bx, by, bz, (x, z) -> g, null, out); return false; }
        if (late > 0 && since.computeIfAbsent(b, k -> step) + late > step) { GameBlocks.estimate(level, bx, by, bz, (x, z) -> (int) height(x + .5f, z + .5f), null, out); return false; }
        out.put(0, cells.brick(level, bx, by, bz)); return true;
    }
}
