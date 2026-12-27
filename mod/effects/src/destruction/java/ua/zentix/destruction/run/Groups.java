package ua.zentix.destruction.run;

import java.util.Arrays;
import java.util.SplittableRandom;

/** Splits blocks of a lattice into groups: round random middles, then by what still touches. */
final class Groups {
    int count;
    private final int[] x, y, z, pick, of;
    private final int n;
    private int[] first, order;

    Groups(int[] x, int[] y, int[] z, int[] pick, int n) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.pick = pick;
        this.n = n;
        of = new int[n];
        count = 1;
    }

    /** Each block goes to the nearest of {@code k} middles taken from the blocks themselves. */
    void shatter(int k, SplittableRandom rnd) {
        if (k <= 1) return;
        k = Math.min(k, n);
        int[] m = new int[k];
        for (int i = 0; i < k; i++) m[i] = pick[rnd.nextInt(n)];
        for (int i = 0; i < n; i++) {
            int a = pick[i], best = Integer.MAX_VALUE;
            for (int j = 0; j < k; j++) {
                int dx = x[a] - x[m[j]], dy = y[a] - y[m[j]], dz = z[a] - z[m[j]], d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    of[i] = j;
                }
            }
        }
    }

    /** Cuts groups into what hangs together by faces. */
    void connect() {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < n; i++) {
            int a = pick[i];
            x0 = Math.min(x0, x[a]);
            y0 = Math.min(y0, y[a]);
            z0 = Math.min(z0, z[a]);
            x1 = Math.max(x1, x[a]);
            y1 = Math.max(y1, y[a]);
            z1 = Math.max(z1, z[a]);
        }
        // one cell of border all round
        int w = x1 - x0 + 3, d = z1 - z0 + 3, h = y1 - y0 + 3, wd = w * d;
        int[] grid = new int[wd * h], cell = new int[n], q = new int[n], next = new int[n], sides = {1, -1, w, -w, wd, -wd};
        for (int i = 0; i < n; i++) {
            int a = pick[i];
            cell[i] = x[a] - x0 + 1 + w * (z[a] - z0 + 1) + wd * (y[a] - y0 + 1);
            grid[cell[i]] = i + 1;
        }
        Arrays.fill(next, -1);
        count = 0;
        for (int i = 0; i < n; i++) if (next[i] < 0) {
            int t = 0;
            q[t++] = i;
            next[i] = count;
            for (int k = 0; k < t; k++) for (int s : sides) {
                int j = grid[cell[q[k]] + s] - 1;
                if (j < 0 || next[j] >= 0 || of[j] != of[i]) continue;
                next[j] = count;
                q[t++] = j;
            }
            count++;
        }
        first = new int[count + 1];
        for (int g : next) first[g + 1]++;
        for (int g = 0; g < count; g++) first[g + 1] += first[g];
        int[] at = Arrays.copyOf(first, count);
        order = new int[n];
        for (int i = 0; i < n; i++) order[at[next[i]]++] = pick[i];
    }

    /** Blocks of a group, as numbers into the lattice arrays. */
    int[] of(int g) {
        return Arrays.copyOfRange(order, first[g], first[g + 1]);
    }
}
