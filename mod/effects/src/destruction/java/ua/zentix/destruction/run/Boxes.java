package ua.zentix.destruction.run;

/** Few boxes that cover a set of cells: shapes for the physics. */
public final class Boxes {
    public int size;
    /** Least corner and extent of each, six numbers. */
    public int[] at = new int[6 * 32];
    private boolean[] left = new boolean[512];
    private int w, h, d;

    /** Clears a grid of the given size to be filled with {@link #put}. */
    public void open(int w, int h, int d) {
        this.w = w;
        this.h = h;
        this.d = d;
        int n = w * h * d;
        if (left.length < n) left = new boolean[n];
        java.util.Arrays.fill(left, 0, n, false);
        size = 0;
    }

    public void put(int x, int y, int z) {
        left[x + w * (z + d * y)] = true;
    }

    public void cover() {
        cover(Integer.MAX_VALUE);
    }

    /** With more than {@code most} boxes it ends half done: who asks for so few has no use for them. */
    public void cover(int most) {
        for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w && size <= most; x++) {
            if (!left[x + w * (z + d * y)]) continue;
            int a = 1, b = 1, c = 1;
            while (x + a < w && left[x + a + w * (z + d * y)]) a++;
            while (z + c < d && all(x, y, z + c, a, 1, 1)) c++;
            while (y + b < h && all(x, y + b, z, a, 1, c)) b++;
            for (int j = 0; j < b; j++) for (int k = 0; k < c; k++) for (int i = 0; i < a; i++) left[x + i + w * (z + k + d * (y + j))] = false;
            if (size * 6 == at.length) at = java.util.Arrays.copyOf(at, at.length * 2);
            int o = 6 * size++;
            at[o] = x;
            at[o + 1] = y;
            at[o + 2] = z;
            at[o + 3] = a;
            at[o + 4] = b;
            at[o + 5] = c;
        }
    }

    private boolean all(int x, int y, int z, int a, int b, int c) {
        for (int j = 0; j < b; j++) for (int k = 0; k < c; k++) for (int i = 0; i < a; i++) if (!left[x + i + w * (z + k + d * (y + j))]) return false;
        return true;
    }
}
