package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

/** Trail collection cost on a raid's trails ({@link TrailRaid}). */
class TrailCostTest {
    @Test
    void raidCost() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            long horizon = TrailRaid.LAUNCH + 900;
            raid.sample(horizon);
            System.out.printf(Locale.ROOT, "TRAILCOST live points %d%n", raid.live());
            int frames = Integer.getInteger("trailcost.frames", 600);
            long[] ns = new long[frames];
            double t = horizon;
            for (int k = 0; k < frames; k++) {
                // 60 frames a second: a tick each third frame, the points laid then
                if (k % 3 == 0) raid.sample((long) Math.floor(t));
                ns[k] = raid.frame(t);
                t += 1 / 3.0;
            }
            long[] tail = Arrays.copyOfRange(ns, frames / 2, frames);
            Arrays.sort(tail);
            System.out.printf(Locale.ROOT, "TRAILCOST collectTrails median %.3f ms, p90 %.3f ms over %d frames, points %d%n",
                    tail[tail.length / 2] / 1e6, tail[tail.length * 9 / 10] / 1e6, tail.length, raid.live());
        }
    }
}
