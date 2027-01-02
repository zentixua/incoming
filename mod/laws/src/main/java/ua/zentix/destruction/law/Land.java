package ua.zentix.destruction.law;

/** Blocks with axes of their own: the world, or a craft. */
final class Land {
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    final String name;
    final Cells cells;
    /** The box looked at, in own blocks. */
    final int x0, y0, z0, nx, ny, nz;
    /** What of the box is the land's: all of the world's; of a craft's its blocks, and the open ones that have its blocks on both sides along two of the three axes. */
    final boolean[] holds;
    final boolean[] gone;
    final boolean craft;
    Stance pose;
    /** For the solid: what is a building here; null: nothing of it can be lost. */
    Stand stand;
    static final int SIDES = Integer.getInteger("sides", 2);

    Land(String name, Cells cells, int[] box, Stance pose, boolean craft) {
        this.name = name; this.cells = cells; this.pose = pose; this.craft = craft;
        x0 = box[0]; y0 = box[1]; z0 = box[2]; nx = box[3] - x0 + 1; ny = box[4] - y0 + 1; nz = box[5] - z0 + 1;
        gone = new boolean[nx * ny * nz];
        holds = new boolean[nx * ny * nz];
        int[] go = {1, nx, nx * ny}, n = {nx, ny, nz};
        boolean[][] both = new boolean[3][holds.length];
        if (craft) for (int k = 0; k < 3; k++) for (int c = 0; c < holds.length; c++) if (c / go[k] % n[k] == 0) {
            int first = -1, last = -1;
            for (int i = 0; i < n[k]; i++) if (is(c + i * go[k])) { if (first < 0) first = i; last = i; }
            for (int i = first + 1; first >= 0 && i < last; i++) both[k][c + i * go[k]] = true;
        }
        for (int c = 0; c < holds.length; c++) holds[c] = !craft || is(c) || (both[0][c] ? 1 : 0) + (both[1][c] ? 1 : 0) + (both[2][c] ? 1 : 0) >= SIDES;
    }

    private boolean is(int c) { return cells.at(x0 + c % nx, y0 + c / nx % ny, z0 + c / nx / ny).solid(); }
    int cell(int x, int y, int z) { x -= x0; y -= y0; z -= z0; return x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz ? -1 : x + nx * (y + ny * z); }
    int x(int c) { return x0 + c % nx; }
    int y(int c) { return y0 + c / nx % ny; }
    int z(int c) { return z0 + c / nx / ny; }
    Stuff now(int x, int y, int z) { int c = cell(x, y, z); return c >= 0 && gone[c] ? Stuff.AIR : cells.at(x, y, z); }
    private byte[] wall;
    /** To the air: what covers less than half of its face shuts nothing in. */
    boolean wall(int c) {
        if (wall == null) { wall = new byte[holds.length]; for (int i = 0; i < wall.length; i++) { Stuff s = cells.at(x(i), y(i), z(i)); wall[i] = (byte) (s.solid() && s.cover() >= .5 ? 1 : 0); } }
        return wall[c] == 1 && !gone[c];
    }
    int size() { int n = 0; for (boolean h : holds) if (h) n++; return n; }
}
