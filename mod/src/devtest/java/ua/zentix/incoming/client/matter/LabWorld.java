package ua.zentix.incoming.client.matter;

import ua.zentix.incoming.client.matter.source.Ground;

import java.nio.ByteBuffer;

/** A box of whole blocks on flat ground for the lab: the engine's coordinates are block coordinates. */
final class LabWorld implements MatterBlocks {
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

    boolean full(int x, int y, int z) {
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

    Ground ground = Ground.TURF;

    @Override
    public float height(float x, float z) { int y = floor + ny; while (y > floor && !full((int) Math.floor(x), y - 1, (int) Math.floor(z))) y--; return y; }

    @Override
    public Ground kind(float x, float z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = (int) height(x, z) - 1;
        return bx < x0 || bx >= x0 + nx || bz < z0 || bz >= z0 + nz || block[bx - x0 + nx * (bz - z0 + nz * (y - floor))] == 1 ? ground : Ground.BRICK;
    }

    @Override
    public boolean solid(int level, int bx, int by, int bz) { return (by + 1) * MatterGrid.UP[level] * 16 <= floor; }

    @Override
    public void fill(int level, int bx, int by, int bz, ByteBuffer out) {
        float s = MatterGrid.ACROSS[level], t = MatterGrid.UP[level];
        int n = Math.max(1, (int) s), m = Math.max(1, (int) t);
        for (int z = -1; z <= 16; z++) for (int y = -1; y <= 16; y++) for (int x = -1; x <= 16; x++) {
            int wx = (int) Math.floor((bx * 16 + x) * s), wy = (int) Math.floor((by * 16 + y) * t), wz = (int) Math.floor((bz * 16 + z) * s);
            int at = ((z + 1) * 324 + (y + 1) * 18 + x + 1) * 4;
            boolean plain = wy > 40 || wx + 2 * n < x0 || wx - n > x0 + nx || wz + 2 * n < z0 || wz - n > z0 + nz;
            if (plain && wy - m >= 0) { out.putInt(at, -1); continue; }
            if (level == 0) {
                int px = (int) Math.floor((bx * 16 + x - 1) * s), py = (int) Math.floor((by * 16 + y - 1) * t), pz = (int) Math.floor((bz * 16 + z - 1) * s);
                boolean air = !full(wx, wy, wz);
                put(out, at, air && !full(px, wy, wz) ? 1 : 0, air && !full(wx, py, wz) ? 1 : 0, air && !full(wx, wy, pz) ? 1 : 0, air ? 1 : 0); continue;
            }
            // share of block lines between the two cell centres that stay open
            float ox = 0, oy = 0, oz = 0, w = 0; int hn = Math.max(1, n / 2), hm = Math.max(1, m / 2);
            for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) { boolean o = true; for (int k = -hn; k < hn && o; k++) o = !full(wx + k, wy + j, wz + i); if (n == 1) o = !full(wx, wy + j, wz + i) && !full(wx - 1, wy + j, wz + i); if (o) ox++; }
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) { boolean o = true; for (int k = -hm; k < hm && o; k++) o = !full(wx + i, wy + k, wz + j); if (o) oy++; }
            for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) { boolean o = true; for (int k = -hn; k < hn && o; k++) o = !full(wx + i, wy + j, wz + k); if (o) oz++; }
            for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) for (int k = 0; k < n; k++) if (!full(wx + i, wy + j, wz + k)) w++;
            put(out, at, ox / (n * m), oy / (n * n), oz / (n * m), w / (n * n * m));
        }
    }

    private static void put(ByteBuffer o, int i, float x, float y, float z, float w) {
        o.put(i, (byte) Math.round(x * 255)); o.put(i + 1, (byte) Math.round(y * 255)); o.put(i + 2, (byte) Math.round(z * 255)); o.put(i + 3, (byte) Math.round(w * 255));
    }
}
