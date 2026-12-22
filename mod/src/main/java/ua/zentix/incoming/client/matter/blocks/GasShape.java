package ua.zentix.incoming.client.matter.blocks;

/**
 * What one block's shape leaves to gas (without Minecraft, covered by unit tests). Per direction 16 lines (4 × 4 over the
 * block's face) run from the face to the block's centre plane; a set bit is a line free along its whole half. The block keeps
 * one connected body of air, its largest: a line counts only if it runs in that body, so gas that crosses two faces of a block
 * always has a path between them (a pane or a door never leaks around its own middle).
 *
 * @param minusX free lines of the half next to the −x face; bit 4·row + column with (row, column) = (y, z) for the x faces,
 *               (z, x) for the y faces, (y, x) for the z faces
 * @param air    share of the block that is air, of {@link #VOLUME}
 * @param body   share held by the kept body, of {@link #VOLUME}
 */
record GasShape(short minusX, short plusX, short minusY, short plusY, short minusZ, short plusZ, int air, int body) {
    /** Voxels per block side, as vanilla draws shapes (1/16 block), and per block. */
    static final int SIDE = 16, VOLUME = SIDE * SIDE * SIDE;
    private static final short ALL = (short) 0xFFFF;
    static final GasShape OPEN = new GasShape(ALL, ALL, ALL, ALL, ALL, ALL, VOLUME, VOLUME);
    static final GasShape CLOSED = new GasShape((short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, 0, 0);
    /** Voxel rows the lines run through: symmetric, so a mirrored shape gives mirrored lines; a door or trapdoor (3/16) meets the first. */
    private static final int[] LINES = {1, 5, 10, 14};
    /** Overlap below this is a shared face, not a solid voxel (box coordinates are sums of 1/16). */
    private static final double TOUCH = 1e-6;

    /**
     * Shape of the solid boxes {@code {x0, y0, z0, x1, y1, z1}} in block coordinates (0..1, parts beyond the block are its
     * neighbours' matter and are cut). A voxel any box reaches into is solid, so a plate thinner than a voxel still holds.
     */
    static GasShape of(double[][] boxes) {
        boolean[] solid = new boolean[VOLUME];
        for (double[] b : boxes) {
            int x0 = first(b[0]), y0 = first(b[1]), z0 = first(b[2]), x1 = past(b[3]), y1 = past(b[4]), z1 = past(b[5]);
            for (int y = y0; y < y1; y++)
                for (int z = z0; z < z1; z++)
                    for (int x = x0; x < x1; x++) solid[voxel(x, y, z)] = true;
        }
        int air = 0;
        for (boolean s : solid) if (!s) air++;
        if (air == VOLUME) return OPEN;
        if (air == 0) return CLOSED;
        int[] size = new int[1];
        boolean[] body = largest(solid, size);
        return new GasShape(lines(body, 0, 0), lines(body, 0, SIDE / 2), lines(body, 1, 0), lines(body, 1, SIDE / 2),
                lines(body, 2, 0), lines(body, 2, SIDE / 2), air, size[0]);
    }

    private static int first(double v) {
        return Math.max(0, (int) Math.floor(v * SIDE + TOUCH));
    }

    private static int past(double v) {
        return Math.min(SIDE, (int) Math.ceil(v * SIDE - TOUCH));
    }

    private static int voxel(int x, int y, int z) {
        return (y * SIDE + z) * SIDE + x;
    }

    /** Lines of the half block starting at voxel {@code from} along {@code axis} that lie wholly in the body. */
    private static short lines(boolean[] body, int axis, int from) {
        int bits = 0;
        for (int row = 0; row < 4; row++)
            for (int col = 0; col < 4; col++) {
                int a = LINES[row], b = LINES[col];
                boolean free = true;
                for (int k = from; k < from + SIDE / 2 && free; k++)
                    free = body[axis == 0 ? voxel(k, a, b) : axis == 1 ? voxel(b, k, a) : voxel(b, a, k)];
                if (free) bits |= 1 << (row * 4 + col);
            }
        return (short) bits;
    }

    /** The largest face-connected body of air (the first found of equal ones); its size in {@code size[0]}. */
    private static boolean[] largest(boolean[] solid, int[] size) {
        int[] body = new int[VOLUME], queue = new int[VOLUME];
        int best = 0, bodies = 0;
        for (int start = 0; start < VOLUME; start++) {
            if (solid[start] || body[start] != 0) continue;
            int id = ++bodies, head = 0, tail = 0;
            body[start] = id;
            queue[tail++] = start;
            while (head < tail) {
                int v = queue[head++], x = v % SIDE, z = v / SIDE % SIDE, y = v / (SIDE * SIDE);
                if (x > 0) tail = visit(v - 1, id, solid, body, queue, tail);
                if (x < SIDE - 1) tail = visit(v + 1, id, solid, body, queue, tail);
                if (z > 0) tail = visit(v - SIDE, id, solid, body, queue, tail);
                if (z < SIDE - 1) tail = visit(v + SIDE, id, solid, body, queue, tail);
                if (y > 0) tail = visit(v - SIDE * SIDE, id, solid, body, queue, tail);
                if (y < SIDE - 1) tail = visit(v + SIDE * SIDE, id, solid, body, queue, tail);
            }
            if (tail > size[0]) {
                size[0] = tail;
                best = id;
            }
        }
        boolean[] kept = new boolean[VOLUME];
        for (int v = 0; v < VOLUME; v++) kept[v] = body[v] == best;
        return kept;
    }

    private static int visit(int v, int id, boolean[] solid, int[] body, int[] queue, int tail) {
        if (solid[v] || body[v] != 0) return tail;
        body[v] = id;
        queue[tail] = v;
        return tail + 1;
    }
}
