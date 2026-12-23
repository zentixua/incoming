package ua.zentix.destruction.run;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import ua.zentix.destruction.law.Buildings;

/** Several nine-storey blocks at once on two threads: how far behind the clock they fall. args: library copies */
final class Bench {
    public static void main(String[] a) throws Exception {
        Collapse.load(Path.of(a[0]));
        for (int warm = 0; warm < 2; warm++) go(1, warm > 0);
        for (int i = 1; i < a.length; i++) go(Integer.parseInt(a[i]), true);
        System.exit(0);
    }

    static void go(int copies, boolean show) throws Exception {
        var threads = Executors.newFixedThreadPool(2);
        List<Collapse> all = new ArrayList<>();
        var town = Buildings.flats();
        for (int i = 0; i < copies; i++) {
            Collapse c = new Collapse(town, 0, 0, 0, 48, 3000 / copies, i);
            c.open();
            for (int x = 0; x < 12; x++) for (int y = 0; y < 8; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 1, -4, false);
            all.add(c);
        }
        int ticks = 0, late = 0, most = 0, gone = 0;
        double sum = 0, worst = 0;
        for (; ticks < 1200; ticks++) {
            List<Future<?>> jobs = new ArrayList<>();
            long t = System.nanoTime();
            for (Collapse c : all) if (ticks == 0 || c.active()) {
                boolean first = ticks == 0;
                jobs.add(threads.submit(() -> {
                    if (first) c.close();
                    for (int s = 0; s < 3; s++) c.step();
                }));
            }
            if (jobs.isEmpty()) break;
            for (Future<?> j : jobs) j.get();
            double ms = (System.nanoTime() - t) / 1e6;
            sum += ms;
            worst = Math.max(worst, ms);
            if (ms > 50) late++;
            int n = 0;
            for (Collapse c : all) {
                n += c.pieces.size();
                c.taken();
            }
            most = Math.max(most, n);
        }
        long f = 0, p = 0, q = 0;
        for (Collapse c : all) {
            f += c.nsFrame;
            p += c.nsPhysics;
            q += c.nsPieces;
            gone += c.count;
            c.free();
        }
        threads.shutdown();
        if (show) System.out.printf("%2d blocks: %d ticks, %.1f ms a tick on average, worst %.0f, over 50 ms: %d; %d pieces at most, %d blocks moved; ms in all: frame %d, physics %d, pieces %d%n", copies, ticks,
                sum / ticks, worst, late, most, gone, f / 1000000, p / 1000000, q / 1000000);
    }
}
