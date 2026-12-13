package ua.zentix.incoming.client.fx.probe;

import java.util.ArrayList;
import java.util.List;

/**
 * Rooms at block resolution ({@code docs/design/smoke-matter.md} section 6): a block is outdoors while no block above it
 * in its column (inside the window) holds gas vertically; the other air blocks form rooms, face-connected through faces
 * gas can cross. A room's openings are its faces shared with outdoor air. A component touching the window's sides or
 * bottom, or larger than {@link #MAX}, counts as outdoors (unknown is open). Minecraft-free: flags come from
 * {@code GasCells}.
 */
public final class Rooms {
    /** Flags per block: gas cannot cross along x, y, z; all three: the block holds no matter. */
    public static final int BLOCK_X = 1, BLOCK_Y = 2, BLOCK_Z = 4, SOLID = 7;
    /** Largest room, blocks. */
    public static final int MAX = 8192;

    /** One room: its blocks, opening faces and the openings' centroid (cell coordinates + 0.5). */
    public record Room(int id, int volume, int openings, double ox, double oy, double oz) {}

    public final int nx, ny, nz;
    /** Room id per block, 0 outdoors or solid; index (y * nz + z) * nx + x. */
    public final short[] id;
    public final List<Room> rooms = new ArrayList<>();

    private Rooms(int nx, int ny, int nz) {
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        id = new short[nx * ny * nz];
    }

    public int index(int x, int y, int z) {
        return (y * nz + z) * nx + x;
    }

    /** Rooms of a window of {@code flags} ({@link #BLOCK_X}..., index as {@link #index}); at most {@code maxRooms} kept (largest openings first never matter: first found). */
    public static Rooms find(byte[] flags, int nx, int ny, int nz, int maxRooms) {
        Rooms r = new Rooms(nx, ny, nz);
        boolean[] outdoor = new boolean[flags.length];
        for (int z = 0; z < nz; z++)
            for (int x = 0; x < nx; x++) {
                boolean open = true;
                for (int y = ny - 1; y >= 0; y--) {
                    int i = r.index(x, y, z);
                    if ((flags[i] & BLOCK_Y) != 0) open = false;
                    outdoor[i] = open && (flags[i] & SOLID) != SOLID;
                }
            }
        int[] queue = new int[flags.length];
        int[] seen = new int[flags.length];
        int mark = 0;
        for (int start = 0; start < flags.length; start++) {
            if (outdoor[start] || (flags[start] & SOLID) == SOLID || seen[start] != 0) continue;
            mark++;
            int head = 0, tail = 0;
            queue[tail++] = start;
            seen[start] = mark;
            boolean edge = false;
            int openings = 0;
            double ox = 0, oy = 0, oz = 0;
            while (head < tail) {
                int i = queue[head++];
                int x = i % nx, z = (i / nx) % nz, y = i / (nx * nz);
                if (x == 0 || x == nx - 1 || z == 0 || z == nz - 1 || y == 0) edge = true;
                for (int f = 0; f < 6; f++) {
                    int ax = f >> 1, d = (f & 1) == 0 ? -1 : 1;
                    int qx = x + (ax == 0 ? d : 0), qy = y + (ax == 1 ? d : 0), qz = z + (ax == 2 ? d : 0);
                    if (qx < 0 || qy < 0 || qz < 0 || qx >= nx || qy >= ny || qz >= nz) continue;
                    int j = r.index(qx, qy, qz), bit = 1 << ax;
                    if ((flags[i] & bit) != 0 || (flags[j] & bit) != 0) continue;
                    if (outdoor[j]) {
                        openings++;
                        ox += (x + qx) * 0.5 + 0.5;
                        oy += (y + qy) * 0.5 + 0.5;
                        oz += (z + qz) * 0.5 + 0.5;
                        continue;
                    }
                    if (seen[j] == mark) continue;
                    seen[j] = mark;
                    queue[tail++] = j;
                }
            }
            if (edge || tail > MAX || r.rooms.size() >= Math.min(maxRooms, Short.MAX_VALUE - 1)) continue;
            int rid = r.rooms.size() + 1;
            for (int q = 0; q < tail; q++) r.id[queue[q]] = (short) rid;
            r.rooms.add(openings > 0 ? new Room(rid, tail, openings, ox / openings, oy / openings, oz / openings)
                    : new Room(rid, tail, 0, Double.NaN, Double.NaN, Double.NaN));
        }
        return r;
    }
}
