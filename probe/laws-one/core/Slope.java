import java.util.*;

/**
 * What lies loose goes to the lower place beside it while it is steeper than its substance lies: 0 for a liquid, some .7 for sand or ash; a film of so many kg/m2 clings. One rule over data, in equal turns for all places at once.
 * A drum of fuel in a room with a door and three steps down; the same as sand; the same turned and mirrored. A block is laid where a whole one of a substance that is a block has come together.
 */
final class Slope {
    static final int N = 24;
    /** A tick. It flows as fast as its own height drives it, and never past level. */
    static final double DT = .05;
    static double[] lie(double[] floor, int at, double kg, double density, double slope, double clings, int turns) {
        double[] m = new double[N * N];
        m[at] = kg;
        for (int t = 0; t < turns; t++) {
            double[] d = new double[N * N];
            for (int i = 0; i < N * N; i++) {
                if (m[i] <= clings) continue;
                double[] want = new double[4];
                double all = 0;
                int k = 0;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = i % N + o[0], z = i / N + o[1], j = x + z * N;
                    if (x >= 0 && z >= 0 && x < N && z < N && floor[j] < 90) { double more = floor[i] + m[i] / density - floor[j] - m[j] / density - slope; if (more > 0) all += want[k] = Math.min(more / 5, .5 * Math.sqrt(2 * 9.81 * more) * Math.min(more, m[i] / density) * DT) * density; }
                    k++;
                }
                double by = all > m[i] - clings ? (m[i] - clings) / all : 1;
                k = 0;
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { if (want[k] > 0) { d[i + o[0] + o[1] * N] += want[k] * by; d[i] -= want[k] * by; } k++; }
            }
            for (int i = 0; i < N * N; i++) m[i] += d[i];
        }
        return m;
    }
    public static void main(String[] a) {
        double[] floor = new double[N * N];
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) floor[x + z * N] = x == 12 && z != 6 || x == 0 || z == 0 || x == N - 1 || z == N - 1 ? 99 : x < 13 ? 3 : Math.max(0, 15.0 - x);
        double[][] what = {{200, 800, 0, .8}, {8000, 1600, .7, 0}, {8000, 1000, .7, 0}};
        String[] name = {"200 kg of fuel", "8 t of sand", "8 t of ash"};
        for (int w = 0; w < 3; w++) {
            double[] m = lie(floor, 9 + 6 * N, what[w][0], what[w][1], what[w][2], what[w][3], 4000), n = lie(floor, 9 + 6 * N, what[w][0], what[w][1], what[w][2], what[w][3], 8000);
            double sum = 0, past = 0, top = 0, low = 0; int wet = 0;
            for (int i = 0; i < N * N; i++) { sum += m[i]; if (i % N > 12) past += m[i]; if (floor[i] == 0) low += m[i]; if (m[i] > 1e-6) wet++; top = Math.max(top, m[i] / what[w][1]); }
            int door = 1; while (door < 4000) { double[] q = lie(floor, 9 + 6 * N, what[w][0], what[w][1], what[w][2], what[w][3], door); double b = 0; for (int i = 0; i < N * N; i++) if (i % N > 12) b += q[i]; if (b > .1) break; door++; }
            double off = 0; for (int i = 0; i < N * N; i++) off = Math.max(off, Math.abs(m[i] - n[i]));
            double[] tf = new double[N * N]; for (int i = 0; i < N * N; i++) tf[i / N + i % N * N] = floor[i];
            double[] t = lie(tf, 6 + 9 * N, what[w][0], what[w][1], what[w][2], what[w][3], 4000); double turned = 0; for (int i = 0; i < N * N; i++) turned = Math.max(turned, Math.abs(t[i / N + i % N * N] - m[i]));
            System.out.printf(Locale.ROOT, "%s poured in a room: lies on %d m2, %.3f m deep at most; %.0f kg have gone out by the door, %.0f of them are at the foot of the steps; kg in all %.6f; after 200 s, by twice the time it changes by %.3f kg, turned round %.1e kg; first out of the door after %s%n", name[w], wet, top, past, low, sum, off, turned, door < 4000 ? String.format(Locale.ROOT, "%.1f s", door * DT) : "never");
        }
    }
}
