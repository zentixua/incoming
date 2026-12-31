import java.util.*;

/**
 * Air cut into nodes joined by links: a node is the joined air inside one cube (so a wall thinner than the cube still parts two nodes), a link is the open faces
 * between two nodes. The same class is the fine grid (cube 1), the coarse grid (4, 8, 16), the fine-near-openings grid and the graph of rooms.
 */
final class Mesh {
    static final int SKY = -1;
    int nodes, links;
    float[] vol, cx, cy, cz;
    /** Side of the node's cube, m; how open the node is across each axis, m². */
    float[] side;
    float[][] cross = new float[3][];
    /** Low end, high end (SKY: still air of the world), axis, m², m of air that moves in it, and pressure lost in it in units of rho u²/2 beyond what the mixing after it takes. */
    int[] a, b;
    byte[] axis;
    float[] area, len, loss;
    /** Height of the middle of the link's faces. */
    float[] cyl;
    /** Node of each block of the box looked at (below 0: none), and the box. */
    int[] node;
    int x0, y0, z0, nx, ny, nz;
    /** The links of a node: from first[i] to first[i+1] in of. */
    int[] first, of;
    boolean[] hole;
    long buildNs;
    /** What a small hole loses: 1/.8², the middle of the .72 to 1 that fit tests of vented rooms (Oswald 2018); a sharp edge alone loses 1/.61². */
    static final double HOLE = 1.56;
    /** For a comparison: cubes alone, as if no place were narrow. */
    static boolean plain;
    /** Pieces are slices one block thick: for a room in which something lighter or heavier than its air is loose. */
    static boolean slices;
    /** The block the cubes are counted from, or null: the box's own corner (as #1672 has it). */
    static int[] middle;
    /** A way is narrow up to this width (a wider one is as wide as a cube) and short up to this length, blocks. Room of the blast library parts its spaces by the same rule, up to 3. */
    static final int NARROW = 7, SHORT = 4;

    /** Which cube a block belongs to: how wide, a power of two. */
    interface Cut {
        int at(int x, int y, int z);
    }

    static Cut even(int s) {
        return (x, y, z) -> s;
    }

    /** Fine within {@code near} blocks of a place no wider than 3 that opens out on both sides or is a passage, else {@code wide}; decided by cubes of {@code wide}. */
    static Cut openings(World w, int x0, int y0, int z0, int x1, int y1, int z1, int wide, int near) {
        Set<Long> fine = new HashSet<>();
        for (int x = x0; x < x1; x++) for (int y = y0; y < y1; y++) for (int z = z0; z < z1; z++) {
            if (w.solid(x, y, z) || Math.min(run(w, x, y, z, 1, 0, 0), run(w, x, y, z, 0, 0, 1)) > 3 && run(w, x, y, z, 0, 1, 0) > 3) continue;
            for (int i = -near; i <= near; i += near) for (int j = -near; j <= near; j += near) for (int k = -near; k <= near; k += near)
                fine.add(key(Math.floorDiv(x + i, wide), Math.floorDiv(y + j, wide), Math.floorDiv(z + k, wide)));
        }
        return (x, y, z) -> fine.contains(key(Math.floorDiv(x, wide), Math.floorDiv(y, wide), Math.floorDiv(z, wide))) ? 1 : wide;
    }

    /** How far back along an axis the cube of a narrow place is looked up. */
    private static int by(int aside, int axis) {
        return (aside & 3) == axis + 1 ? aside >> 2 : 0;
    }

    /** If the block is in a short way, a door, a window, a mouth, past both ends of which the air is at least twice as wide: along which axis it goes, how far back its low end is, and whether it is the last of it. */
    private static void neck(World w, int x, int y, int z, int i, int[] aside, boolean[] last, boolean[] beyond) {
        // counted from a block: the narrowest way, of equal ones the shortest; two alike along different axes: none, or the answer would know x from z
        int best = Integer.MAX_VALUE, of = -1, low = 0;
        for (int d = 0; d < 3; d++) for (int e = 0; e < 3; e++) {
            if (e == d) continue;
            int wide = wide(w, x, y, z, e);
            if (wide > NARROW) continue;
            int dx = d == 0 ? 1 : 0, dy = d == 1 ? 1 : 0, dz = d == 2 ? 1 : 0, lo = 0, hi = 0, l = 0, h = 0;
            while (lo < SHORT && (l = wide(w, x - (lo + 1) * dx, y - (lo + 1) * dy, z - (lo + 1) * dz, e)) > 0 && l < 2 * wide) lo++;
            if (l < 2 * wide) continue;
            while (hi < SHORT && (h = wide(w, x + (hi + 1) * dx, y + (hi + 1) * dy, z + (hi + 1) * dz, e)) > 0 && h < 2 * wide) hi++;
            if (h < 2 * wide || lo + hi + 1 > SHORT) continue;
            int at = d == 0 ? x : d == 1 ? y : z;
            if (middle == null) {
                aside[i] = lo + 1 << 2 | d + 1;
                last[i] = hi == 0;
                return;
            }
            // to the end nearer the block the cubes are counted from, so that it is the same way seen from every side; right over it: to the cube it is in
            int far = Math.abs(2 * (at - middle[d]) + hi - lo);
            boolean up = 2 * (at - middle[d]) + hi - lo > 0;
            int rank = wide * 16 + lo + hi;
            if (rank > best || rank == best && of == d && lo == low) continue;
            boolean both = rank == best;
            low = lo;
            best = rank;
            of = d;
            aside[i] = 0;
            last[i] = beyond[i] = false;
            if (far == 0 || both) continue;
            aside[i] = (up ? lo + 1 : -(hi + 1)) << 2 | d + 1;
            last[i] = up ? hi == 0 : lo == 0;
            beyond[i] = !up;
        }
    }

    /** How wide the air is at a block across the axis, no farther than it matters; 0: it is rock. */
    private static int wide(World w, int x, int y, int z, int e) {
        if (w.solid(x, y, z)) return 0;
        int n = 1;
        for (int s = -1; s <= 1; s += 2) for (int k = 1; k <= 2 * NARROW && n < 2 * NARROW && !w.solid(x + (e == 0 ? s * k : 0), y + (e == 1 ? s * k : 0), z + (e == 2 ? s * k : 0)); k++) n++;
        return n;
    }

    /** How wide the air is there along an axis, looked at for 4 blocks. */
    static int run(World w, int x, int y, int z, int dx, int dy, int dz) {
        int n = 1;
        for (int s = -1; s <= 1; s += 2) for (int k = 1; k <= 4 && !w.solid(x + s * k * dx, y + s * k * dy, z + s * k * dz); k++) n++;
        return n;
    }

    static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    /** Air of the box; past it is sky if {@code sky}, else a wall (unloaded land taken for rock). */
    static Mesh of(World w, int x0, int y0, int z0, int x1, int y1, int z1, Cut cut, boolean sky) {
        long t = System.nanoTime();
        int nx = x1 - x0, ny = y1 - y0, nz = z1 - z0;
        int[] node = new int[nx * ny * nz];
        Arrays.fill(node, -2);
        for (int i = 0, z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++, i++) if (!w.solid(x, y, z)) node[i] = -3;
        Mesh m = new Mesh();
        // a short narrow way belongs to the piece at its low end and its far face is always a link, or a door inside a cube would join what it parts
        int[] aside = new int[node.length];
        boolean[] last = new boolean[node.length], beyond = new boolean[node.length];
        if (!plain) for (int i = 0, z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++, i++) if (cut.at(x, y, z) > 1 && !w.solid(x, y, z)) neck(w, x, y, z, i, aside, last, beyond);
        int[] todo = new int[4096];
        int n = 0;
        float[] vol = new float[256], cx = new float[256], cy = new float[256], cz = new float[256], side = new float[256];
        int[] step = {1, nx, nx * ny};
        for (int i = 0, z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++, i++) {
            if (node[i] != -3) continue;
            int s = cut.at(x, y, z), qx = Math.floorDiv(x - by(aside[i], 0), s), qy = Math.floorDiv(y - by(aside[i], 1), slices ? 1 : s), qz = Math.floorDiv(z - by(aside[i], 2), s);
            if (n == vol.length) {
                vol = Arrays.copyOf(vol, 2 * n);
                cx = Arrays.copyOf(cx, 2 * n);
                cy = Arrays.copyOf(cy, 2 * n);
                cz = Arrays.copyOf(cz, 2 * n);
                side = Arrays.copyOf(side, 2 * n);
            }
            int size = 0;
            todo[size++] = i;
            node[i] = n;
            double sx = 0, sy = 0, sz = 0, v = 0;
            while (size > 0) {
                int c = todo[--size], px = x0 + c % nx, py = y0 + c / nx % ny, pz = z0 + c / (nx * ny);
                sx += px + .5;
                sy += py + .5;
                sz += pz + .5;
                v++;
                for (int d = 0; d < 6; d++) {
                    int e = (d & 1) * 2 - 1, ux = px + (d < 2 ? e : 0), uy = py + (d >> 1 == 1 ? e : 0), uz = pz + (d >> 1 == 2 ? e : 0);
                    if (ux < x0 || uy < y0 || uz < z0 || ux >= x1 || uy >= y1 || uz >= z1) continue;
                    int o = c + e * step[d >> 1];
                    int shut = e > 0 ? c : o, over = e > 0 ? o : c;
                    // the far face of a narrow way: above the last block of one that belongs below, under the first of one that belongs above
                    if (last[shut] && !beyond[shut] && by(aside[shut], d >> 1) > 0 || last[over] && beyond[over] && by(aside[over], d >> 1) < 0) continue;
                    if (Math.floorDiv(ux - by(aside[o], 0), s) != qx || Math.floorDiv(uy - by(aside[o], 1), slices ? 1 : s) != qy || Math.floorDiv(uz - by(aside[o], 2), s) != qz) continue;
                    if (node[o] != -3) continue;
                    node[o] = n;
                    todo[size++] = o;
                }
            }
            vol[n] = (float) v;
            cx[n] = (float) (sx / v);
            cy[n] = (float) (sy / v);
            cz[n] = (float) (sz / v);
            side[n++] = s;
        }
        m.nodes = n;
        m.vol = Arrays.copyOf(vol, n);
        m.cx = Arrays.copyOf(cx, n);
        m.cy = Arrays.copyOf(cy, n);
        m.cz = Arrays.copyOf(cz, n);
        m.side = Arrays.copyOf(side, n);
        m.box(node, x0, y0, z0, nx, ny, nz);
        m.join(node, nx, ny, nz, sky, false);
        m.buildNs = System.nanoTime() - t;
        return m;
    }

    /** One node for each named space; {@code room} answers which, or -1 for the sky. */
    interface Space {
        int at(int x, int y, int z);
    }

    static Mesh rooms(World w, int x0, int y0, int z0, int x1, int y1, int z1, int many, Space room) {
        long t = System.nanoTime();
        int nx = x1 - x0, ny = y1 - y0, nz = z1 - z0;
        int[] node = new int[nx * ny * nz];
        Mesh m = new Mesh();
        m.nodes = many;
        m.vol = new float[many];
        m.cx = new float[many];
        m.cy = new float[many];
        m.cz = new float[many];
        m.side = new float[many];
        for (int i = 0, z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++, i++) {
            int r = w.solid(x, y, z) ? -2 : room.at(x, y, z);
            node[i] = r == -1 ? -4 : r;
            if (r < 0) continue;
            m.vol[r]++;
            m.cx[r] += x + .5f;
            m.cy[r] += y + .5f;
            m.cz[r] += z + .5f;
        }
        for (int r = 0; r < many; r++) {
            m.cx[r] /= m.vol[r];
            m.cy[r] /= m.vol[r];
            m.cz[r] /= m.vol[r];
            m.side[r] = (float) Math.cbrt(m.vol[r]);
        }
        m.box(node, x0, y0, z0, nx, ny, nz);
        m.join(node, nx, ny, nz, false, true);
        m.buildNs = System.nanoTime() - t;
        return m;
    }

    private void box(int[] node, int x0, int y0, int z0, int nx, int ny, int nz) {
        this.node = node;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
    }

    /** The node a block's air belongs to, or -1. */
    int at(int x, int y, int z) {
        x -= x0;
        y -= y0;
        z -= z0;
        return x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz ? -1 : Math.max(-1, node[x + nx * (y + ny * z)]);
    }

    private void join(int[] node, int nx, int ny, int nz, boolean sky, boolean apart) {
        // open faces between two nodes, by axis; between rooms each hole is a link of its own, else two doors would be one
        Map<Long, Integer>[] seen = new Map[]{new HashMap<Long, Integer>(), new HashMap<Long, Integer>(), new HashMap<Long, Integer>()};
        Map<Long, Integer> holes = new HashMap<>();
        int cap = 1024;
        a = new int[cap];
        b = new int[cap];
        axis = new byte[cap];
        area = new float[cap];
        rows = new HashMap<>();
        row = 0;
        int[] n = {nx, ny, nz}, step = {1, nx, nx * ny};
        for (int d = 0; d < 3; d++) for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            row = y;
            int at = d == 0 ? x : d == 1 ? y : z, i = x + nx * (y + ny * z), p = node[i];
            boolean edge = at == n[d] - 1;
            if (sky && at == 0 && p >= 0) face(seen[d], SKY, p, d);
            int q = edge ? sky ? SKY : -2 : node[i + step[d]];
            if (p == q || p == -2 || q == -2 || p < 0 && q < 0) continue;
            if (!apart) {
                face(seen[d], p < 0 ? SKY : p, q < 0 ? SKY : q, d);
                continue;
            }
            // one link for each hole: faces that lie side by side, the nearer ones of which have been seen
            int s1 = d == 0 ? nx : 1, s2 = d == 2 ? nx : nx * ny;
            int l = -1;
            for (int s = 0; s < 2; s++) {
                int o = i - (s == 0 ? s1 : s2);
                if (o < 0 || (l = holes.getOrDefault(3L * o + d, -1)) >= 0) break;
            }
            if (l < 0) {
                seen[d].clear();
                l = links;
            } else area[l]--;
            if (l < links) {
                area[l] += 2;
                rows.merge((long) l << 12 | y, 1, Integer::sum);
            } else face(seen[d], p < 0 ? SKY : p, q < 0 ? SKY : q, d);
            holes.put(3L * i + d, l);
        }
        a = Arrays.copyOf(a, links);
        b = Arrays.copyOf(b, links);
        axis = Arrays.copyOf(axis, links);
        area = Arrays.copyOf(area, links);
        len = new float[links];
        loss = new float[links];
        hole = new boolean[links];
        for (int d = 0; d < 3; d++) {
            cross[d] = new float[nodes];
            for (int i = 0; i < nodes; i++) cross[d][i] = side[i] <= 1 ? 1 : (float) Math.max(1, Math.pow(vol[i], 2 / 3.));
        }
        if (slices) for (int i = 0; i < nodes; i++) { cross[1][i] = vol[i]; cross[0][i] = cross[2][i] = (float) Math.max(1, Math.sqrt(vol[i])); }
        // cut by a wall a cube is narrower than its side: across an axis it is as wide as its widest link there, at the least
        for (int l = 0; l < links; l++) for (int e : new int[]{a[l], b[l]}) if (e >= 0) cross[axis[l]][e] = Math.max(cross[axis[l]][e], area[l]);
        for (int l = 0; l < links; l++) {
            int p = a[l], q = b[l];
            double s1 = p < 0 ? 0 : area[l] / cross[axis[l]][p], s2 = q < 0 ? 0 : area[l] / cross[axis[l]][q], s = Math.min(1, Math.max(s1, s2));
            double far = p < 0 || q < 0 ? .5 * (p < 0 ? side[q] : side[p]) + .5 : .5 * (side[p] + side[q]);
            if (slices && axis[l] == 1) far = 1;
            // air that a small hole sets going reaches about its own width to either side
            len[l] = (float) Math.min(far, Math.max(1, s < .7 ? 1 + .85 * Math.sqrt(area[l]) : far));
            // Idelchik's form: the most for a small hole in a wall and 0 where nothing narrows; what the mixing after it takes, 2(1-s), is in the flow already
            double k = HOLE * Math.pow((1 + .707 * Math.sqrt(1 - s) - s) / 1.707, 2);
            loss[l] = side(p, q) <= 1 ? 0 : (float) (k - 2 * (1 - s));
            hole[l] = side(p, q) > 1 && s < .7;
        }
        cyl = new float[links];
        for (int l = 0; l < links; l++) {
            int p = a[l], q = b[l];
            // across a floor the face lies between the two; beside each other they meet at the middle of what is open
            cyl[l] = axis[l] != 1 || p < 0 || q < 0 ? p < 0 ? cy[q] : cy[p] : axis[l] == 1 && side[p] != side[q] ? (cy[p] + cy[q]) / 2 : (cy[p] + cy[q]) / 2;
        }
        split();
        first = new int[nodes + 1];
        for (int l = 0; l < links; l++) {
            if (a[l] >= 0) first[a[l] + 1]++;
            if (b[l] >= 0) first[b[l] + 1]++;
        }
        for (int i = 0; i < nodes; i++) first[i + 1] += first[i];
        of = new int[first[nodes]];
        int[] put = Arrays.copyOf(first, nodes);
        for (int l = 0; l < links; l++) {
            if (a[l] >= 0) of[put[a[l]]++] = l;
            if (b[l] >= 0) of[put[b[l]]++] = l;
        }
    }

    /** Taller than a block a hole lets warm air out above and cold in below: each row of its blocks is a link of its own, with what the whole hole loses. */
    private void split() {
        List<int[]> more = new ArrayList<>();
        int was = links;
        int[] many = new int[was];
        for (var r : new TreeMap<>(rows).entrySet()) {
            int l = (int) (r.getKey() >> 12), y = (int) (r.getKey() & 4095);
            float mid = y0 + y + .5f;
            if (!hole[l]) {
                // full faces: the middle of them all
                cyl[l] = many[l] == 0 ? mid * r.getValue() / area[l] : cyl[l] + mid * r.getValue() / area[l];
                many[l]++;
            } else more.add(new int[]{l, y, r.getValue()});
        }
        rows = null;
        if (more.isEmpty()) return;
        int n = was + more.size();
        a = Arrays.copyOf(a, n);
        b = Arrays.copyOf(b, n);
        axis = Arrays.copyOf(axis, n);
        area = Arrays.copyOf(area, n);
        len = Arrays.copyOf(len, n);
        loss = Arrays.copyOf(loss, n);
        hole = Arrays.copyOf(hole, n);
        cyl = Arrays.copyOf(cyl, n);
        for (int[] r : more) {
            int l = r[0], t = many[l]++ == 0 ? l : links++;
            a[t] = a[l];
            b[t] = b[l];
            axis[t] = axis[l];
            len[t] = len[l];
            loss[t] = loss[l];
            hole[t] = true;
            area[t] = r[2];
            cyl[t] = y0 + r[1] + .5f;
        }
        a = Arrays.copyOf(a, links);
        b = Arrays.copyOf(b, links);
        axis = Arrays.copyOf(axis, links);
        area = Arrays.copyOf(area, links);
        len = Arrays.copyOf(len, links);
        loss = Arrays.copyOf(loss, links);
        hole = Arrays.copyOf(hole, links);
        cyl = Arrays.copyOf(cyl, links);
    }

    private Map<Long, Integer> rows;
    private int row;

    private float side(int p, int q) {
        return Math.max(p < 0 ? 0 : side[p], q < 0 ? 0 : side[q]);
    }

    private void face(Map<Long, Integer> seen, int p, int q, int d) {
        long k = (long) p << 32 | q & 0xFFFFFFFFL;
        Integer l = seen.get(k);
        if (l == null) {
            if (links == a.length) {
                a = Arrays.copyOf(a, 2 * links);
                b = Arrays.copyOf(b, 2 * links);
                axis = Arrays.copyOf(axis, 2 * links);
                area = Arrays.copyOf(area, 2 * links);
            }
            seen.put(k, l = links++);
            a[l] = p;
            b[l] = q;
            axis[l] = (byte) d;
        }
        area[l]++;
        if (d != 1 && side(p, q) > 1) rows.merge((long) l << 12 | row, 1, Integer::sum);
    }

    /** Bytes of the mesh and of a state on it. */
    long bytes() {
        return nodes * (6L * 4 + 3 * 4 + 4) + links * (4L + 4 + 1 + 4 + 4 + 4 + 8 + 4);
    }
}
