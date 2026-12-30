package ua.zentix.incoming.client.flight;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.ArrivalQueue;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Far flights beside each other and at their ends ({@link FarPath}); one whole flight on an uneven line: {@code UnevenLineTest}. */
class FarPathTest {
    private static final Vec3 V = new Vec3(12, 0, 0), AWAY = new Vec3(1e6, 200, 0);

    private static Vec3 place(double n) {
        return new Vec3(12 * n, 200, 0);
    }

    private static S2C.FarFlight packet(UUID id, int period, Vec3 at, FlightPhase phase, int age) {
        return FlightPlay.packet(id, period, at, V, phase, age, AWAY);
    }

    /**
     * An aircraft leaves view, and up to three seconds later lets go of a bomb: that is drawn on the clock of the aircraft, below it, not some ticks of flight ahead of it.
     */
    @Test
    void whatIsReleasedOutOfSightIsDrawnUnderItsCarrier() {
        for (int after : new int[]{1, 5, 20, 60}) try (FlightPlay play = new FlightPlay()) {
            UUID plane = new UUID(1, after), bomb = new UUID(2, after);
            ArrivalQueue queue = new ArrivalQueue();
            for (int n = 1; n < 160; n++) {
                if (n <= 60) queue.add(new ArrivalQueue.Sample(12 * (n - 1), 200, 0, 0, 0));
                if (n >= 60 && (n % 2 == 0 || n == 60)) {
                    S2C.FarFlight p = packet(plane, 2, place(n), FlightPhase.EGRESS, n);
                    if (n < 60 + after) play.hear(n, n % 4 == 0, p);
                    else play.hear(n, n % 4 == 0, packet(bomb, 2, place(n).add(0, -10, 0), FlightPhase.TERMINAL, n - 60 - after), p);
                }
                play.tick(n);
                if (n < 60) {
                    ArrivalQueue.Sample s = queue.next(0, 0, 0, 0, 0);
                    play.entity(plane, new Vec3(s.x(), s.y(), s.z()), V, FlightPhase.EGRESS, n, AWAY, queue);
                }
                play.far();
                Vec3 a = FlightPlay.drawn(plane, n), b = FlightPlay.drawn(bomb, n);
                // it falls as on a last dive and gives up its lag from then on, by a twentieth of the speed at most
                if (b != null) assertEquals(0, (b.x - a.x) / 12, 0.2 + 0.1 * (n - 60 - after), "released " + after + " ticks after, at " + n + ": ticks of flight ahead of its carrier");
            }
            assertNotNull(FlightPlay.drawn(bomb, 159));
        }
    }

    /** Shot down out of sight, some moments after the client lost it: it flies on to where it was hit, evenly, and the burst is shown as it is there. */
    @Test
    void whatIsShotDownFliesOnToTheHit() {
        for (int after : new int[]{0, 1, 3, 8, 40, 100}) try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(3, after);
            ArrivalQueue queue = new ArrivalQueue();
            boolean[] burst = {false};
            double was = Double.NaN;
            int end = 60 + after + 1;
            Vec3 hit = place(end).add(0, 3, 0);
            for (int n = 1; n < end + 20; n++) {
                if (n <= 60) queue.add(new ArrivalQueue.Sample(12 * (n - 1), 200, 0, 0, 0));
                if (n >= 60 && n < end && (n % 4 == 0)) play.hear(n, true, packet(id, 4, place(n), FlightPhase.CRUISE, n));
                if (n == end) play.intercepted(id, hit, () -> burst[0] = true);
                play.tick(n);
                if (burst[0]) break;
                if (n < 60) {
                    ArrivalQueue.Sample s = queue.next(0, 0, 0, 0, 0);
                    play.entity(id, new Vec3(s.x(), s.y(), s.z()), V, FlightPhase.CRUISE, n, AWAY, queue);
                }
                play.far();
                Vec3 at = FlightPlay.drawn(id, n);
                assertNotNull(at, "drawn at " + n);
                if (n > 10) assertTrue((at.x - was) / 12 < 1.1, "a step of " + (at.x - was) / 12 + " ticks at " + n);
                was = at.x;
            }
            assertTrue(burst[0], "the burst is shown");
            assertEquals(12 * end, was, 1e-6, "lost " + after + " ticks before: where it was drawn last as the burst is shown");
        }
    }

    /** A flight the server sends no more of (out of reach, taken back) is gone from where it was last heard of, not flying on; one that is only late is waited for. */
    @Test
    void whatIsSentNoMoreIsGone() {
        try (FlightPlay play = new FlightPlay()) {
            UUID gone = new UUID(4, 1), stays = new UUID(4, 2);
            double last = 0;
            for (int n = 1; n < 60; n++) {
                if (n % 4 == 0 && n <= 40) play.hear(n, true, packet(gone, 4, place(n), FlightPhase.CRUISE, n), packet(stays, 4, place(n), FlightPhase.CRUISE, n));
                else if (n == 44) play.hear(n, true, packet(stays, 4, place(n), FlightPhase.CRUISE, n));
                play.tick(n);
                play.far();
                Vec3 at = FlightPlay.drawn(gone, n);
                if (at != null) last = Math.max(last, at.x);
            }
            assertTrue(last >= 12 * 40 - 1e-6 && last <= 12 * 42.5, "last seen at tick " + last / 12);
            assertNull(FlightPlay.drawn(gone, 59));
            assertNotNull(FlightPlay.drawn(stays, 59), "a stall of the line is no end");
        }
    }

    /** One that circles its target is not held at it between packets. */
    @Test
    void aCircleIsNoEnd() {
        try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(5, 1);
            Vec3 was = null;
            double turn = 1.5 / 40;
            for (int n = 1; n < 200; n++) {
                // the line stands for 9 ticks of every 60
                if (n % 4 == 0 && n % 60 > 8) play.hear(n, true, FlightPlay.packet(id, 4, new Vec3(40 * Math.sin(turn * n), 90, 40 * Math.cos(turn * n)),
                        new Vec3(1.5 * Math.cos(turn * n), 0, -1.5 * Math.sin(turn * n)), FlightPhase.LOITER, n, new Vec3(0, 64, 0)));
                play.tick(n);
                play.far();
                Vec3 at = FlightPlay.drawn(id, n);
                if (at == null) continue;
                if (was != null) {
                    double step = at.distanceTo(was) / 1.5;
                    assertTrue(step > 0.75 && step < 1.3, "a step of " + step + " at " + n);
                }
                was = at;
            }
        }
    }

    /** One that stood on its launcher and is told of late has not jumped away from it: it leaves later, and makes that up. */
    @Test
    void aLaunchToldLateIsNoJump() {
        try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(7, 1);
            double was = 0;
            for (int n = 1; n < 120; n++) {
                // it leaves at tick 41, and the line stands from 38 to 47
                for (int k = n == 48 ? 38 : n; k <= n; k++) if (k % 2 == 0 && (n < 38 || n > 47)) {
                    int flies = Math.max(0, k - 40);
                    play.hear(k, k % 4 == 0, FlightPlay.packet(id, 2, place(flies), flies > 0 ? V : Vec3.ZERO, flies > 0 ? FlightPhase.BOOST : FlightPhase.IGNITION, flies > 0 ? flies : k, AWAY));
                }
                play.tick(n);
                play.far();
                Vec3 at = FlightPlay.drawn(id, n);
                if (at == null) continue;
                assertTrue(at.x - was >= -1e-6 && (at.x - was) / 12 < 1.5, "a step of " + (at.x - was) / 12 + " at " + n);
                was = at.x;
            }
            assertEquals(12 * (119 - 40), was, 12 * 4, "it has made it up");
        }
    }

    /** On a slow server a flight goes at that server's pace, behind it, not on ahead by the client's; and it does not stand and jump. */
    @Test
    void aSlowServerIsNotRunAheadOf() {
        for (int tps : new int[]{5, 7, 10, 12, 15}) for (int period : new int[]{2, 4}) try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(8, tps);
            int sent = 0;
            double was = 0, rate = tps / 20.0, most = -99;
            for (int c = 1; c < 600; c++) {
                double server = c * rate;
                for (; sent + 1 <= server; ) if (++sent % period == 0) play.hear(sent, sent % 4 == 0, packet(id, period, place(sent), FlightPhase.CRUISE, sent));
                play.tick(c);
                play.far();
                Vec3 at = FlightPlay.drawn(id, c);
                if (at == null) continue;
                double shown = at.x / 12;
                String name = tps + " a second, packets every " + period + ", tick " + c + ": shown " + shown + ", server " + server + ", step " + (shown - was);
                most = Math.max(most, shown - server);
                assertTrue(shown - server < 13, name);
                if (c > (tps < 10 ? 450 : 250)) {
                    assertTrue(shown < server + 1.5 && shown > server - 6, name);
                    assertEquals(rate, shown - was, 0.35 * rate, name);
                }
                was = shown;
            }
            System.out.println("slow " + tps + "/" + period + ": most ahead " + most);
        }
    }

    /** A server that makes up for a pause just as a flight begins, or later, is no faster server: the flight does not run out past the last packet and stand, over and over. */
    @Test
    void aServerCatchingUpIsNoFasterServer() {
        for (int at : new int[]{3, 20, 70}) for (int period : new int[]{2, 4}) try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(9, at);
            int sent = 0;
            double was = 0;
            for (int c = 1; c < 260; c++) {
                for (int to = c + (c >= at ? 14 : 0); sent < to; ) if (++sent % period == 0) play.hear(sent, sent % 4 == 0, packet(id, period, place(sent), FlightPhase.CRUISE, sent));
                play.tick(c);
                play.far();
                Vec3 p = FlightPlay.drawn(id, c);
                if (p == null) continue;
                double step = p.x / 12 - was;
                if (was > 0) assertTrue(step > 0.9 && step < 1.8, "caught up at " + at + ", packets every " + period + ", tick " + c + ": a step of " + step);
                was = p.x / 12;
            }
        }
    }

    /** The end the server tells of is the last of it: a late packet does not bring it back. */
    @Test
    void nothingComesAfterTheEnd() {
        try (FlightPlay play = new FlightPlay()) {
            UUID id = new UUID(6, 1);
            boolean[] shown = {false};
            for (int n = 1; n < 40; n++) {
                if (n % 2 == 0 && n < 21) play.hear(n, n % 4 == 0, packet(id, 2, place(n), FlightPhase.CRUISE, n));
                if (n == 21) play.landed(id, place(21), () -> shown[0] = true);
                play.tick(n);
                play.far();
            }
            assertTrue(shown[0]);
            FlightTrack t = FlightTracks.get(id);
            assertTrue(t.isDead() && t.confirmedEnd());
            double[] p = new double[3];
            t.at(t.deathTick(), p);
            assertEquals(12 * 21, p[0], 1e-6);
            assertFalse(t.covers(39));
        }
    }
}
