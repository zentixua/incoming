package ua.zentix.incoming.entity;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The projectile locations at the client by tick ({@link ArrivalQueue}): the projectile flies along the 2 block per server tick, and the tick server
 *  packets arrive at the client tick unevenly - none, two, one. The client’s projectile goes smoothly, along 2 block per tick.
 */
class ArrivalQueueTest {
    private static ArrivalQueue.Sample at(double x) {
        return new ArrivalQueue.Sample(x, 64, 0, 0, 0);
    }

    /** client tick: how many packets arrived in each; the answer is the location of the projectile after each tick. */
    private static List<Double> play(int... packets) {
        ArrivalQueue q = new ArrivalQueue();
        List<Double> out = new ArrayList<>();
        double x = 0, sent = 0;
        for (int n : packets) {
            for (int i = 0; i < n; i++) q.add(at(sent += 2));
            ArrivalQueue.Sample s = q.next(x, 64, 0, 0, 0);
            if (s != null) x = s.x();
            out.add(x);
        }
        return out;
    }

    /** Steps between consecutive positions, from the first move on. */
    private static List<Double> steps(List<Double> x) {
        List<Double> out = new ArrayList<>();
        for (int k = 1; k < x.size(); k++) out.add(x.get(k) - x.get(k - 1));
        return out;
    }

    private static void even(List<Double> x, double tolerance) {
        for (double step : steps(x)) assertEquals(2.0, step, 2.0 * tolerance, "steps " + steps(x));
    }

    @Test
    void evenPacketsPassEvenly() {
        List<Double> x = play(1, 1, 1, 1, 1, 1);
        even(x, 0.11);
        assertEquals(12.0, x.getLast(), 2.0, "a tick behind the server at most");
    }

    /** The body must be at the target as the blast comes: the server detonates in the tick after the last position it sends. */
    @Test
    void lastDiveReachesTheTargetWithTheBlast() {
        ArrivalQueue q = new ArrivalQueue(); double x = 0, sent = 0;
        for (int t = 0; t < 140; t++) {
            if (t % 7 != 3) q.add(at(sent += 2));
            if (t % 7 == 4) q.add(at(sent += 2));
            q.diving(t >= 60);
            double was = x; x = q.next(x, 64, 0, 0, 0).x();
            if (t > 60) assertTrue(x - was > 1.7 && x - was < 2.5, t + ": " + (x - was));
        }
        assertEquals(sent + 2, x, .6);
    }

    @Test
    void missedTickGoesOnByLastStep() {
        even(play(1, 1, 0, 2, 1, 1, 1), 0.11);
    }

    @Test
    void burstGoesOnEvenly() {
        even(play(1, 2, 1, 1, 0, 1, 1), 0.11);
    }

    /**
     * A stall (a full TCP window, a server pause): no position for 0.5–0.8 s, then all of them at once. The projectile flies on
     * through it by its step and goes on from the server's positions: even steps, so the trail laid from them is even
     * (standing through it laid the still ticks' matter in one bead).
     */
    @Test
    void stallGoesOnByTheFlight() {
        int[] packets = new int[40];
        java.util.Arrays.fill(packets, 1);
        for (int k = 10; k < 24; k++) packets[k] = 0;
        packets[24] = 15;
        List<Double> x = play(packets);
        even(x, 0.11);
        assertEquals(2.0 * 40, x.getLast(), 2.0 * 2, "back near the server");
    }

    /** A connection over the internet: packets late by 60–200 ms with a long tail and a stall now and then; even steps. */
    @Test
    void internetTimingKeepsEvenSteps() {
        java.util.Random r = new java.util.Random(7);
        int ticks = 1200;
        int[] packets = new int[ticks];
        double server = 0, line = 0;
        for (int n = 0; n < ticks - 40; n++) {
            server += 50 + 15 * r.nextGaussian();
            double delay = 60 + 40 * -Math.log(1 - r.nextDouble());
            if (r.nextDouble() < 1 / 240.0) delay += 500 + 300 * r.nextDouble();
            line = Math.max(line, server + delay);
            int at = (int) Math.ceil(line / 50);
            if (at < ticks) packets[at]++;
        }
        List<Double> x = play(packets);
        double worst = 0;
        int at = 0;
        for (int k = 20; k < ticks - 60; k++) {
            double off = Math.abs(steps(x).get(k) / 2 - 1);
            if (off > worst) {
                worst = off;
                at = k;
            }
        }
        StringBuilder around = new StringBuilder();
        for (int k = Math.max(0, at - 25); k < Math.min(ticks, at + 5); k++) around.append(packets[k]).append(':').append(String.format(java.util.Locale.ROOT, "%.2f ", steps(x).get(k)));
        assertTrue(worst < 0.5, "steps within half a step of the flight's, worst " + worst + " at " + at + ": " + around);
        // a step stood still or doubled is what a bead is made of
        long uneven = steps(x).subList(20, ticks - 60).stream().filter(s -> Math.abs(s / 2 - 1) > 0.2).count();
        assertTrue(uneven < (ticks - 80) / 50, uneven + " steps off by over a fifth");
    }

    /** It turned while the line stood: where it was drawn meanwhile was wrong, and is made up little by little, not at once. */
    @Test
    void aTurnInAStallIsNoJump() {
        ArrivalQueue q = new ArrivalQueue();
        double x = 0, z = 0;
        for (int t = 1, sent = 0; t < 90; t++) {
            // along x till tick 40, then along z; nothing comes from 38 to 50
            if (t < 38 || t > 50) while (sent < t) {
                sent++;
                q.add(new ArrivalQueue.Sample(2 * Math.min(sent, 40), 64, 2 * Math.max(0, sent - 40), 0, 0));
            }
            ArrivalQueue.Sample s = q.next(x, 64, z, 0, 0);
            double step = Math.hypot(s.x() - x, s.z() - z);
            if (t > 5) assertTrue(step < 2 * 3.5, "a step of " + step / 2 + " at " + t);
            x = s.x();
            z = s.z();
        }
        assertEquals(80, x, 0.01);
        assertEquals(2 * (89 - 40 - 2), z, 2.5);
    }

    /** A round that stood on its launcher, sent once in 60 ticks, is no slow server when it leaves, whenever that is. */
    @Test
    void aRoundThatStoodIsNoSlowServer() {
        for (int leaves = 121; leaves < 180; leaves += 3) {
            ArrivalQueue q = new ArrivalQueue();
            double x = 0;
            int sent = 0;
            for (int t = 0; t < leaves + 60; t++) {
                if (t >= leaves) q.add(at(2 * ++sent));
                else if (t % 60 == 0) q.add(at(0));
                ArrivalQueue.Sample s = q.next(x, 64, 0, 0, 0);
                x = s.x();
                if (t > leaves + 10) assertEquals(2 * sent, x, 2 * 5, "left at " + leaves + ", " + (t - leaves) + " ticks after");
            }
        }
    }

    @Test
    void longStallStandsAfterPrediction() {
        // the server's positions stop for good: the projectile flies on for at most MAX_PREDICT ticks, then stands
        int[] packets = new int[90];
        packets[0] = packets[1] = packets[2] = 1;
        List<Double> x = play(packets);
        assertEquals(x.get(3 + ArrivalQueue.MAX_PREDICT + 2), x.getLast());
        assertTrue(x.getLast() <= 2.0 * (3 + ArrivalQueue.MAX_PREDICT) + 1e-9);
    }

    /**
     * A round standing on its launcher: the server sends a still entity's position every 60 ticks, then one a tick once it moves.
     * It leaves its tube from where it stood, in even steps, never ahead of the server by more than {@link ArrivalQueue#MAX_DEBT}
     * (counting the standing spell as stalls flew it out tens of blocks ahead and then skipped back).
     */
    @Test
    void standingRoundLeavesItsTubeEvenly() {
        ArrivalQueue q = new ArrivalQueue();
        double x = 0, sent = 0;
        List<Double> flight = new ArrayList<>();
        for (int t = 0; t < 400; t++) {
            boolean moving = t >= 300;
            if (moving) q.add(at(sent += 2));
            else if (t % 60 == 0) q.add(at(sent));
            ArrivalQueue.Sample s = q.next(x, 64, 0, 0, 0);
            if (s != null) x = s.x();
            assertTrue(x <= sent + 2 * ArrivalQueue.MAX_DEBT + 1e-9, "tick " + t + ": " + x + " against the server's " + sent);
            if (!moving) assertEquals(0.0, x, "tick " + t + ": stands");
            else flight.add(x);
        }
        even(flight.subList(3, flight.size()), 0.11);
    }

    /**
     * A server hitch that skips its ticks (no burst follows): the clock flew on through the quiet, so it is ahead when positions
     * resume; it holds there, never backward, until they reach it, then goes on at the server's pace.
     */
    @Test
    void hitchWithoutBurstNeverRunsBackOrFarAhead() {
        int[] packets = new int[120];
        java.util.Arrays.fill(packets, 1);
        for (int k = 40; k < 70; k++) packets[k] = 0;
        List<Double> x = play(packets);
        for (double step : steps(x)) assertTrue(step >= 0, "never backward: " + steps(x));
        double server = 2.0 * (120 - 30);
        assertTrue(x.getLast() <= server + 2 * ArrivalQueue.MAX_DEBT, "back with the server: " + x.getLast() + " against " + server);
        even(x.subList(70 + ArrivalQueue.MAX_PREDICT + 5, x.size()), 0.11);
    }

    @Test
    void jumpResetsQueue() {
        ArrivalQueue q = new ArrivalQueue();
        q.add(at(2));
        assertEquals(2.0, q.next(0, 64, 0, 0, 0).x());
        assertEquals(2.0, q.next(2, 64, 0, 0, 0).x());  // one position: no step to fly on by
        q.add(at(500));
        ArrivalQueue.Sample s = q.next(4, 64, 0, 0, 0);
        assertEquals(500.0, s.x());
        assertEquals(500.0, q.latest().x());
    }

    @Test
    void slowServerKeepsToItsPath() {
        // server 15 tick per second (packets less than the client tick: the debt is not cleared), the projectile circles with a radius of 60 along the
        // 2,1 block per server tick: the forecast with the last step from its place would go tangentially for hundreds of blocks
        ArrivalQueue q = new ArrivalQueue();
        double x = 0, z = 0, clock = 0;
        int sent = 0;
        for (int t = 1; t <= 400; t++) {
            clock += 15 / 20.0;
            while (sent < (int) clock) {
                double a = ++sent * 2.1 / 60;
                q.add(new ArrivalQueue.Sample(60 * Math.sin(a), 64, 60 * (1 - Math.cos(a)), 0, 0));
            }
            ArrivalQueue.Sample s = q.next(x, 64, z, 0, 0);
            if (s != null) {
                x = s.x();
                z = s.z();
            }
            double a = sent * 2.1 / 60;
            double off = Math.hypot(x - 60 * Math.sin(a), z - 60 * (1 - Math.cos(a)));
            assertTrue(off <= ArrivalQueue.MAX_DEBT * 2.1 + 0.2, "tick " + t + ": " + off + " block from the server");
        }
    }

    @Test
    void missedTickWithoutCatchUpGoesOnEvenly() {
        // a server tick skipped for good: the projectile goes on evenly, a tick further behind the server
        even(play(1, 1, 0, 1, 1, 1, 1, 1), 0.11);
    }

    @Test
    void afterJumpNoForecastByJump() {
        ArrivalQueue q = new ArrivalQueue();
        q.add(at(2));
        q.next(0, 64, 0, 0, 0);
        q.add(at(500));
        assertEquals(500.0, q.next(2, 64, 0, 0, 0).x());
        // one place after the jump: forecast does not repeat the jump
        assertEquals(500.0, q.next(500, 64, 0, 0, 0).x());
    }

    @Test
    void nothingYetStands() {
        assertNull(new ArrivalQueue().next(0, 64, 0, 0, 0));
    }
}
