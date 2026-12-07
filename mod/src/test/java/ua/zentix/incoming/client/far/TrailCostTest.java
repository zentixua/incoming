package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

/** Trail collection cost on a raid's trails ({@link TrailRaid}). */
class TrailCostTest {
    @Test
    void raidCost() throws Exception {
        // -Dtrailcost.alone=true: every view works out the trail law itself (the cost without the frame's shared law)
        FarFlightView.share = !Boolean.getBoolean("trailcost.alone");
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
            // the same frames with four camera feeds after the player's view ({@link TrailRaid#FEEDS})
            long[] feeds = new long[frames];
            for (int k = 0; k < frames; k++) {
                if (k % 3 == 0) raid.sample((long) Math.floor(t));
                raid.look(TrailRaid.EYE, new org.joml.Vector3f(0.6f, 0.15f, 0.8f));
                ns[k] = raid.frame(t);
                for (int v = 0; v < TrailRaid.FEEDS.length; v++) {
                    raid.feed(v);
                    feeds[k] += raid.frame(t);
                }
                t += 1 / 3.0;
            }
            tail = Arrays.copyOfRange(ns, frames / 2, frames);
            long[] feedTail = Arrays.copyOfRange(feeds, frames / 2, frames);
            Arrays.sort(tail);
            Arrays.sort(feedTail);
            System.out.printf(Locale.ROOT, "TRAILCOST with four feeds: player's view median %.3f ms, four feeds median %.3f ms, p90 %.3f ms%n",
                    tail[tail.length / 2] / 1e6, feedTail[feedTail.length / 2] / 1e6, feedTail[feedTail.length * 9 / 10] / 1e6);
        } finally {
            FarFlightView.share = true;
        }
    }
}
