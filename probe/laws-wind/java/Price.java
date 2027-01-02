package ua.zentix.destruction.law;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/** What wind and a shake over a town of 250 houses cost: ./run.sh Price. Three workers. Every house is one of twelve kinds, and each is worked for itself, as if nobody knew that they are alike. */
final class Price {
    static double run(int tasks, java.util.function.IntConsumer one) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3);
        long z = System.nanoTime();
        List<Future<?>> f = new ArrayList<>();
        for (int i = 0; i < tasks; i++) { int k = i; f.add(pool.submit(() -> one.accept(k))); }
        for (Future<?> q : f) q.get();
        pool.shutdown();
        return (System.nanoTime() - z) / 1e9;
    }
    public static void main(String[] a) throws Exception {
        List<Winds.House> kinds = Winds.more();
        List<List<int[]>> at = kinds.stream().map(h -> Winds.at(h.town())).toList();
        int n = 250, all = IntStream.range(0, n).map(i -> at.get(i % 12).size()).sum();
        for (int warm = 0; warm < 2; warm++) {
            Stand[] s = new Stand[n];
            double made = run(n, i -> s[i] = Blown.stand(kinds.get(i % 12).town(), at.get(i % 12)));
            double ask = run(n, i -> s[i].wind(Winds.q(30), 1, 0, 3));
            int lost = Arrays.stream(s).mapToInt(Stand::lost).sum();
            Stand[] r = new Stand[n];
            run(n, i -> r[i] = Blown.stand(kinds.get(i % 12).town(), at.get(i % 12)));
            double[][] bears = new double[16][n];
            double know = run(n, i -> bears[0][i] = Winds.v(r[i].bears(Winds.q(100), 1, 0, 3)));
            for (int k = 1; k < 16; k++) bears[k] = bears[0];
            // a day of wind, a look a tick: whoever bears more than it blows is not asked
            long z = System.nanoTime();
            int over = 0, ticks = 1_728_000;
            for (int t = 0; t < ticks / 100; t++) { double v = 15 + 10 * Math.sin(t * .001); double[] b = bears[t >> 6 & 15]; for (int i = 0; i < n; i++) if (v > b[i]) over++; }
            double tick = (System.nanoTime() - z) / 1e6 / (ticks / 100);
            double storm = run(n, i -> r[i].wind(Winds.q(60), 1, 0, 3));
            int gone = Arrays.stream(r).mapToInt(Stand::lost).sum();
            Stand[] q = new Stand[n];
            run(n, i -> q[i] = Blown.stand(kinds.get(i % 12).town(), at.get(i % 12)));
            double still = run(n, i -> q[i].shake(.1, 0));
            int none = Arrays.stream(q).mapToInt(Stand::lost).sum();
            double shake = run(n, i -> q[i].shake(.8, 0));
            int shaken = Arrays.stream(q).mapToInt(Stand::lost).sum();
            if (warm == 0) continue;
            System.out.printf(Locale.ROOT, "%d houses, %d blocks, three workers%n  the houses read and their strength as found %.2f s%n  asked once in a wind of 30 m/s %.2f s, %d blocks lost%n  what each bears from one side %.2f s (sixteen sides %.1f s)%n  then a tick in which nobody is over that %.5f ms (%d over)%n  a storm of 60 m/s that comes at once %.2f s, %d blocks lost%n  a shake of 0.1 g %.2f s, %d lost; of 0.8 g %.2f s, %d lost%n",
                    n, all, made, ask, lost, know, 16 * know, tick, over, storm, gone, still, none, shake, shaken);
        }
    }
}
