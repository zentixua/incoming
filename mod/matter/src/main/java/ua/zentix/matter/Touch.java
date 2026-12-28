package ua.zentix.matter;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL43C;
import ua.zentix.matter.source.Shape;

import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.List;

/** Which sources reach which eighths of the bricks, so that no cell asks about a source that is not there ({@code touch.glsl}). */
final class Touch {
    private final int slots; private final int buffer = GL15C.glGenBuffers();
    private final int[] eighth, brick; private int[] source = new int[4096], next = new int[4096]; private int used, groups, pairs;
    /** Bytes the buffer has. */
    private long size;

    Touch(int slots) { this.slots = slots; eighth = new int[slots * 8]; brick = new int[slots]; grow(1 << 16); }

    private void grow(long bytes) { size = Math.max(bytes, 2 * size); MatterGl.buffer(buffer, GL43C.GL_SHADER_STORAGE_BUFFER, size, GL15C.GL_DYNAMIC_DRAW); }

    void close() { MatterGl.freeBuffers(buffer); }

    int buffer() { return buffer; }
    /** Eighths a source reaches: groups to dispatch. */
    int groups() { return groups; }
    /** Bytes for what each of these eighths sees of each of its sources. */
    long sight() { return pairs * 64L; }
    /** Where the lists by brick begin. */
    int byBrick() { return groups * 4; }

    private float[] clear = new float[64];
    /** Whether cells that no finer ones cover are reached, and how high something stands in the bricks reached, of the level at hand. */
    private boolean bare; private float stands;

    /**
     * Height, engine metres, over which source {@code i} of the last {@link #sort} has nothing but open air in the bricks it reaches: what looks at it from above
     * need not look for walls there. Only levels some of whose cells it fills count: a coarse cell over a slope is not open where the fine ones in it are.
     */
    float clear(int i) { return clear[i]; }

    private int chain(int head, int of) {
        if (used == source.length) { source = Arrays.copyOf(source, used * 2); next = Arrays.copyOf(next, used * 2); }
        source[used] = of; next[used] = head; return used++;
    }

    /** Sorts the first {@code n} sources of a step into the bricks there are. {@code born}: widths of the cells they are made for, m. */
    void sort(MatterGrid grid, List<Release> now, float[] born, int n, MatterStream stream) {
        Arrays.fill(eighth, -1); Arrays.fill(brick, -1); used = 0;
        if (clear.length < n) clear = new float[2 * n];
        for (int i = n - 1; i >= 0; i--) {
            clear[i] = Float.NEGATIVE_INFINITY;
            for (int l = 0; l < grid.deep; l++) {
                if (grid.levels.get(l).isEmpty()) continue;
                bare = false; stands = Float.NEGATIVE_INFINITY; reach(grid, now.get(i), born[i], i, l); if (bare) clear[i] = Math.max(clear[i], stands);
            }
        }
        groups = 0; int lists = 0; for (int g : eighth) if (g >= 0) groups++;
        for (int g : eighth) for (int k = g; k >= 0; k = next[k]) lists++; for (int g : brick) for (int k = g; k >= 0; k = next[k]) lists++;
        int bytes = 4 * (groups * 4 + 2 * slots + lists); IntBuffer b = stream.room(bytes).asIntBuffer(); int at = groups * 4 + 2 * slots, e = 0;
        for (int g = 0; g < eighth.length; g++) {
            if (eighth[g] < 0) continue;
            int from = at; for (int k = eighth[g]; k >= 0; k = next[k]) b.put(at++, source[k]);
            b.put(e, g).put(e + 1, from).put(e + 2, at - from).put(e + 3, from - groups * 4 - 2 * slots); e += 4;
        }
        pairs = at - groups * 4 - 2 * slots;
        for (int s = 0; s < slots; s++) { int from = at; for (int k = brick[s]; k >= 0; k = next[k]) b.put(at++, source[k]); b.put(byBrick() + 2 * s, from).put(byBrick() + 2 * s + 1, at - from); }
        if (bytes > size) grow(bytes);
        stream.to(buffer, 0, 0, bytes);
    }

    /** The bricks of a level whose cells or nodes a source can reach: its shape, never narrower than a cell, and the cells round it. */
    private void reach(MatterGrid grid, Release r, float born, int i, int l) {
        float h = MatterGrid.ACROSS[l], v = MatterGrid.UP[l], w = (float) r.shape().radius(); Shape.Kind kind = r.shape().kind(); boolean lay = kind == Shape.Kind.DISC || kind == Shape.Kind.RING, column = kind == Shape.Kind.COLUMN;
        float side = Math.max(kind == Shape.Kind.BALL ? w * 1.35f : w, h), high = (float) r.shape().height(), up = lay ? w * .5f + high : kind == Shape.Kind.BALL && high > 0 ? Math.max(high * 1.35f, v) : side;
        float ax = column ? (float) r.shape().ax() : 0, ay = column ? (float) r.shape().ay() : 0, az = column ? (float) r.shape().az() : 0;
        float x0 = r.x() + Math.min(ax, 0) - side, y0 = r.y() + Math.min(ay, 0) - up, z0 = r.z() + Math.min(az, 0) - side, x1 = r.x() + Math.max(ax, 0) + side, y1 = r.y() + Math.max(ay, 0) + up, z1 = r.z() + Math.max(az, 0) + side;
        int ex0 = floor((x0 - h) / (8 * h)), ey0 = floor((y0 - v) / (8 * v)), ez0 = floor((z0 - h) / (8 * h)), ex1 = floor((x1 + h) / (8 * h)), ey1 = floor((y1 + v) / (8 * v)), ez1 = floor((z1 + h) / (8 * h));
        int bx0 = floor((x0 - 3 * h) / (16 * h)), by0 = floor((y0 - 3 * v) / (16 * v)), bz0 = floor((z0 - 3 * h) / (16 * h)), bx1 = floor((x1 + 3 * h) / (16 * h)), by1 = floor((y1 + 3 * v) / (16 * v)), bz1 = floor((z1 + 3 * h) / (16 * h));
        if ((long) (bx1 - bx0 + 1) * (by1 - by0 + 1) * (bz1 - bz0 + 1) > grid.levels.get(l).size()) {
            for (Brick b : grid.levels.get(l)) if (b.x >= bx0 && b.x <= bx1 && b.y >= by0 && b.y <= by1 && b.z >= bz0 && b.z <= bz1) take(b, r, born, i, ex0, ey0, ez0, ex1, ey1, ez1);
        } else for (int x = bx0; x <= bx1; x++) for (int y = by0; y <= by1; y++) for (int z = bz0; z <= bz1; z++) { Brick b = grid.get(l, x, y, z); if (b != null) take(b, r, born, i, ex0, ey0, ez0, ex1, ey1, ez1); }
    }

    private void take(Brick b, Release r, float born, int i, int x0, int y0, int z0, int x1, int y1, int z1) {
        brick[b.slot] = chain(brick[b.slot], i); stands = Math.max(stands, b.body ? (b.y * 16 + 17) * MatterGrid.UP[b.level] : b.clear); int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
        for (int o = 0; o < 8; o++) {
            int x = 2 * b.x + (o & 1), y = 2 * b.y + (o >> 1 & 1), z = 2 * b.z + (o >> 2);
            if (x < x0 || x > x1 || y < y0 || y > y1 || z < z0 || z > z1) continue;
            bare |= b.child[up == 1 ? o & 5 : o] == null;       // the hole of a ring too: what stands there hides one side of it from the other
            if (reaches(r, born, b.level, x, y, z)) eighth[b.slot * 8 + o] = chain(eighth[b.slot * 8 + o], i);
        }
    }

    /**
     * Whether some cell of an eighth has a weight in a source by the bounds of {@code form()} in {@code source.glsl}. The box round a wave's ring is mostly the hole in it and its corners: each cell there asked for nothing about every ring
     * of the step, and its eighth was carried as if it held matter.
     */
    static boolean reaches(Release r, float born, int l, int x, int y, int z) {
        float h = MatterGrid.ACROSS[l], v = MatterGrid.UP[l], w = (float) r.shape().radius(), wide = Math.max(w, h), high = (float) r.shape().height(); Shape.Kind kind = r.shape().kind();
        boolean ball = kind == Shape.Kind.BALL, column = kind == Shape.Kind.COLUMN; if (column && (r.shape().ax() != 0 || r.shape().az() != 0)) return true;
        float x0 = (8 * x + .5f) * h - r.x(), x1 = x0 + 7 * h, z0 = (8 * z + .5f) * h - r.z(), z1 = z0 + 7 * h, y0 = (8 * y + .5f) * v - r.y(), y1 = y0 + 7 * v, up = column ? (float) r.shape().ay() : 0;
        float near = (float) Math.hypot(past(x0, x1, 0, 0), past(z0, z1, 0, 0)), over = past(y0, y1, Math.min(up, 0), Math.max(up, 0)), most = ball ? 1.35f : 1, slack = .51f * h;
        // a coarser cell than the source is made for has to touch it
        if (h > 1.5f * born && (Math.hypot(past(x0 - .5f * h, x1 + .5f * h, 0, 0), past(z0 - .5f * h, z1 + .5f * h, 0, 0)) > Math.max(w * most, born) + .01f * h
                || over - .5f * v > Math.max((column || kind == Shape.Kind.JET || high <= 0 ? w : high) * most, born) + .01f * v)) return false;
        if (kind == Shape.Kind.DISC || kind == Shape.Kind.RING) {
            if (near > wide + slack) return false;
            return kind == Shape.Kind.DISC || Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1))) > Math.min((float) r.shape().inner(), w - h) - slack;
        }
        return Math.hypot(near, over * wide / Math.max(ball && high > 0 ? high : w, v)) <= Math.max(w * most, h) + slack;
    }

    /** How far the piece from {@code a} to {@code b} is from that from {@code lo} to {@code hi}. */
    private static float past(float a, float b, float lo, float hi) { return Math.max(Math.max(a - hi, lo - b), 0); }

    private static int floor(float v) { return (int) Math.floor(v); }
}
