package ua.zentix.base.api;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Which air of a piece of land is under a roof and between walls, as the land was found: what of its gas goes on into the other goes out through an opening. Something stands over a place that is inside, and on three of its
 * four sides at least, however far off within the box that is looked at: a room, a hall with its gate open, a cave up to its mouth; not a yard, a street, nor the air under a bridge. Where a wall stood is not inside: a hole
 * in it lies on the side of the room. Pure; worked once, one look at each block for each axis.
 */
public final class Inside {
    /** Whether air cannot be there. */
    public interface Shut {
        boolean at(int x, int y, int z);
    }

    private static final int WALLS = 3, ROOM = 4;
    private final int x0, y0, z0, w, h, d;
    private final BitSet in = new BitSet(), solid;

    /** Both corners belong to the box. */
    public Inside(Shut shut, int x0, int y0, int z0, int x1, int y1, int z1) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        w = x1 - x0 + 1;
        h = y1 - y0 + 1;
        d = z1 - z0 + 1;
        solid = new BitSet(w * h * d);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (shut.at(x + x0, y + y0, z + z0)) solid.set(i(x, y, z));
        byte[] walls = new byte[w * h * d];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                sweep(solid, walls, i(x, y, 0), 1, d);
                sweep(solid, walls, i(x, y, d - 1), -1, d);
            }
            for (int z = 0; z < d; z++) {
                sweep(solid, walls, i(0, y, z), d, w);
                sweep(solid, walls, i(w - 1, y, z), -d, w);
            }
        }
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean roof = false;
            for (int y = h - 1; y >= 0; y--) {
                int i = i(x, y, z);
                if (solid.get(i)) roof = true;
                else if (roof && walls[i] >= WALLS) in.set(i);
            }
        }
        nooks();
    }

    /** A window in the wall of a yard has a lintel and two sides as well: what is smaller than {@link #ROOM} is no room. */
    private void nooks() {
        BitSet seen = new BitSet();
        int[] steps = {1, -1, d, -d, w * d, -w * d};
        for (int from = in.nextSetBit(0); from >= 0; from = in.nextSetBit(from + 1)) {
            if (seen.get(from)) continue;
            int[] all = new int[64];
            int n = 1;
            all[0] = from;
            seen.set(from);
            for (int k = 0; k < n; k++) for (int s : steps) {
                int to = all[k] + s;
                // along z and x a step may come out in the next row: one over the edge of the box is no neighbour
                if (to < 0 || !in.get(to) || Math.abs(s) == 1 && to / d != all[k] / d || Math.abs(s) == d && to / (w * d) != all[k] / (w * d) || seen.get(to)) continue;
                seen.set(to);
                if (n == all.length) all = Arrays.copyOf(all, 2 * n);
                all[n++] = to;
            }
            if (n < ROOM) for (int k = 0; k < n; k++) in.clear(all[k]);
        }
    }

    private static void sweep(BitSet solid, byte[] walls, int from, int step, int n) {
        boolean seen = false;
        for (int k = 0, i = from; k < n; k++, i += step) {
            if (solid.get(i)) seen = true;
            else if (seen) walls[i]++;
        }
    }

    private int i(int x, int y, int z) {
        return (y * w + x) * d + z;
    }

    public boolean at(int x, int y, int z) {
        x -= x0;
        y -= y0;
        z -= z0;
        return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < d && in.get(i(x, y, z));
    }

    /**
     * Whether what goes out by this face of that place goes out of doors: 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z. Through a wall it counts by what lies behind it: a partition, a floor or a chest that goes opens one room to another and
     * is no way out, nor is rock that has no other side here.
     */
    public boolean opens(int x, int y, int z, int face) {
        if (!at(x, y, z)) return false;
        int s = (face & 1) == 0 ? 1 : -1, dx = face / 2 == 0 ? s : 0, dy = face / 2 == 1 ? s : 0, dz = face / 2 == 2 ? s : 0;
        boolean wall = false;
        for (int a = x - x0 + dx, b = y - y0 + dy, c = z - z0 + dz; ; a += dx, b += dy, c += dz) {
            if (a < 0 || b < 0 || c < 0 || a >= w || b >= h || c >= d) return !wall;
            int i = i(a, b, c);
            if (!solid.get(i)) return !in.get(i);
            wall = true;
        }
    }

    public boolean any() {
        return !in.isEmpty();
    }
}
