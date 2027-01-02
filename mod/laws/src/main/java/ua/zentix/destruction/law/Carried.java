package ua.zentix.destruction.law;

import java.util.Arrays;

/**
 * A great piece of a building that is caught on some of its blocks: what of it those cannot carry. Each block's weight goes from face to face to where it is caught, through no joint more than it bears: pressed, hung or shorn, by the same {@link Stuff.Hold} as what
 * stands. Whether that can be done for all is a flow in a net (Dinic 1970); where it cannot, there is one smallest part that is joined too weakly for its weight, and it breaks off. Whether the piece tips is the motion's to say. Any thread.
 */
public final class Carried {
    private Carried() {}
    private static final int[][] D = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final double LITTLE = 1e-6;

    /**
     * @param x     its blocks, in its own axes, {@code y} against what presses them
     * @param on    what it is caught on: that holds whatever comes, for what is crushed there is another question
     * @param times how many times its weight comes on them: less than 1 as it tips, more as it is stopped
     * @return what breaks off; null: nothing
     */
    public static boolean[] breaks(Stuff[] is, int[] x, int[] y, int[] z, boolean[] on, double times) {
        int n = x.length, x0 = Arrays.stream(x).min().orElse(0) - 1, y0 = Arrays.stream(y).min().orElse(0) - 1, z0 = Arrays.stream(z).min().orElse(0) - 1;
        int w = Arrays.stream(x).max().orElse(0) - x0 + 2, d = Arrays.stream(z).max().orElse(0) - z0 + 2, h = Arrays.stream(y).max().orElse(0) - y0 + 2;
        int[] grid = new int[w * d * h];
        for (int i = 0; i < n; i++) grid[x[i] - x0 + w * (z[i] - z0 + d * (y[i] - y0))] = i + 1;
        int[] to = new int[6 * n], far = new int[n], q = new int[n], next = new int[n], path = new int[n + 1];
        double[] left = new double[6 * n], more = new double[n];
        for (int i = 0; i < n; i++) {
            more[i] = on[i] ? 0 : is[i].hold().weight() * times;
            for (int o = 0; o < 6; o++) {
                int j = to[6 * i + o] = grid[x[i] + D[o][0] - x0 + w * (z[i] + D[o][2] - z0 + d * (y[i] + D[o][1] - y0))] - 1;
                if (j < 0) continue;
                Stuff.Hold a = is[i].hold(), b = is[j].hold();
                left[6 * i + o] = o == 0 ? Math.min(a.pull(), b.pull()) : o == 1 ? Math.min(a.crush(), b.crush()) : Math.min(a.shear(), b.shear());
            }
        }
        while (true) {
            int t = 0;
            Arrays.fill(far, -1);
            for (int i = 0; i < n; i++) if (on[i]) { far[i] = 0; q[t++] = i; }
            for (int k = 0; k < t; k++) for (int o = 0; o < 6; o++) {
                int j = to[6 * q[k] + o];
                if (j >= 0 && far[j] < 0 && left[6 * j + (o ^ 1)] > LITTLE) { far[j] = far[q[k]] + 1; q[t++] = j; }
            }
            Arrays.fill(next, 0);
            boolean any = false;
            for (int s = 0; s < n; s++) while (more[s] > LITTLE && far[s] > 0) {
                int deep = 0, i = s;
                while (!on[i]) {
                    boolean goes = false;
                    for (; next[i] < 6 && !goes; ) {
                        int e = 6 * i + next[i], j = to[e];
                        if (j >= 0 && far[j] == far[i] - 1 && left[e] > LITTLE) { path[deep++] = e; i = j; goes = true; } else next[i]++;
                    }
                    if (goes) continue;
                    far[i] = -1;
                    if (deep == 0) break;
                    i = path[--deep] / 6;
                    next[i]++;
                }
                if (far[s] < 0) break;
                double g = more[s];
                for (int k = 0; k < deep; k++) g = Math.min(g, left[path[k]]);
                more[s] -= g;
                any = true;
                for (int k = 0; k < deep; k++) { left[path[k]] -= g; left[6 * to[path[k]] + (path[k] % 6 ^ 1)] += g; }
            }
            if (!any) break;
        }
        boolean[] off = new boolean[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (more[i] > LITTLE) { off[i] = true; q[t++] = i; }
        if (t == 0) return null;
        for (int k = 0; k < t; k++) for (int o = 0; o < 6; o++) { int e = 6 * q[k] + o, j = to[e]; if (j >= 0 && !off[j] && left[e] > LITTLE) { off[j] = true; q[t++] = j; } }
        return off;
    }
}
