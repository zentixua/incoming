package ua.zentix.incoming.client.flight;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.sound.Acoustics;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Path of the projectile through the server packets: between packets - in a straight line, gap - again, without data - silent. */
class FlightTrackTest {
    private static final UUID ID = UUID.randomUUID();

    private static S2C.FarFlight at(double x, int phaseAge) {
        return at(x, 11.5, phaseAge);
    }

    private static S2C.FarFlight at(double x, double vx, int phaseAge) {
        return new S2C.FarFlight(ID, WeaponType.MISSILE.id(), false, false, true, new Vec3(x, 80, 0), new Vec3(vx, 0, 0), 0, 0, 0,
                FlightPhase.CRUISE.ordinal(), phaseAge, new Vec3(500, 80, 0));
    }

    /** Whose the body is: the entity's from its first point on, the far view's from the first packet after it. */
    @Test
    void oneOfTheTwoDrawsTheBody() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(100, 12, 50));
        assertFalse(t.byEntity());
        t.drawn(11, new Vec3(112, 80, 0), new Vec3(12, 0, 0), 0, 0, 0, FlightPhase.CRUISE.ordinal(), 51, new Vec3(500, 80, 0));
        assertTrue(t.byEntity());
        t.record(12, at(124, 12, 52));
        assertFalse(t.byEntity());
    }

    /** A far round the client first learns of in flight is drawn flying in the tick before that packet, too, not standing at its place. */
    @Test
    void pathBegunInFlightIsDrawnFlying() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(100, 12, 50));
        double[] p = new double[3];
        for (double time = 9; time <= 12; time += 0.25) {
            assertTrue(t.predict(time, p));
            assertEquals(100 + 12 * (time - 10), p[0], 1e-9);
        }
    }

    private static double x(FlightTrack t, double time) {
        double[] p = new double[3];
        t.at(time, p);
        return p[0];
    }

    /**
     * A missile at 10 blocks/tick, shown by the client through its playout lag ({@link ua.zentix.incoming.entity.ArrivalQueue}),
     * detonates at its target: the server sends no position for that tick, only the blast. The path ends on the blast's point on
     * the impact tick, never short of it (it stopped 2–3 ticks of flight short, 20–30 blocks: the strike missed its block on
     * screen) and never beyond it.
     */
    @Test
    void pathEndsOnTheBlastPoint() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        ua.zentix.incoming.entity.ArrivalQueue q = new ua.zentix.incoming.entity.ArrivalQueue();
        int impactTick = 40;
        double x = 0;
        for (int k = 1; k <= impactTick; k++) {
            // the server's position of tick k − 1 reaches the client at tick k; the impact tick's never comes
            if (k - 1 < impactTick) q.add(new ua.zentix.incoming.entity.ArrivalQueue.Sample(10.0 * (k - 1), 80, 0, 0, 0));
            ua.zentix.incoming.entity.ArrivalQueue.Sample s = q.next(x, 80, 0, 0, 0);
            if (s != null) x = s.x();
            t.record(k, at(x, 10, 100 + k));
        }
        double blast = 10.0 * impactTick, shown = x;
        assertTrue(blast - shown > 15, "the client shows the missile behind the server: " + shown);
        t.impact(impactTick + 1, new Vec3(blast, 80, 0));
        assertEquals(blast, x(t, t.deathTick()), 1e-6, "the path ends on the blast");
        for (double time = impactTick; time <= t.deathTick(); time += 0.25) assertTrue(x(t, time) <= blast + 1e-6, "never beyond it");
    }

    /** A blast the flight cannot reach (another projectile's point, a stale packet) does not pull the path there. */
    @Test
    void farBlastPointIsNotJoined() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 10, 100));
        t.record(11, at(10, 10, 101));
        t.impact(12, new Vec3(900, 80, 0));
        double end = x(t, t.deathTick());
        assertTrue(end >= 10 && end <= 20 + 1e-6, "no farther than its own flight: " + end);
    }

    @Test
    void ticksBetweenPacketsFollowStraightLine() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        t.record(14, at(46, 104));
        assertEquals(11.5, x(t, 11), 1e-9);
        assertEquals(34.5, x(t, 13), 1e-9);
        assertEquals(11.5, t.velocity(12.5).x, 1e-9, "smooth speed - Doppler without steps");
        assertEquals(103, t.phaseAge(13), 1e-9);
        assertEquals(10, t.start(), 1e-9);
    }

    @Test
    void velocityIsWhatServerReportedNotUnevenArrival() {
        // server tick packet 11 was late for the client tick: the position stands, then jumps two steps - the speed is even
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(11, at(0, 100));
        t.record(12, at(23, 102));
        for (double time = 10; time <= 12; time += 0.25) assertEquals(11.5, t.velocity(time).x, 1e-9);
    }

    @Test
    void velocityBetweenTicksIsInterpolated() {
        FlightTrack t = new FlightTrack(ID, WeaponType.ROCKET, false);
        t.record(10, at(0, 4, 100));
        t.record(12, at(9, 5, 102));
        assertEquals(4.5, t.velocity(11).x, 1e-9);
        assertEquals(4.75, t.velocity(11.5).x, 1e-9);
        assertEquals(5, t.velocity(20).x, 1e-9, "beyond the edge of history - the last known");
    }

    @Test
    void laterPacketOfTheSameTickWins() {
        // the network sent two packets in one tick: the last one is correct
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        t.record(12, at(25, 104));
        assertEquals(25, x(t, 12), 1e-9);
        assertEquals(12.5, x(t, 11), 1e-9);
    }

    @Test
    void longGapStartsHistoryOver() {
        // the projectile left hearing and returned: between these points it did not fly in a straight line
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(40, at(300, 130));
        assertEquals(40, t.start(), 1e-9);
        assertEquals(300, x(t, 30), 1e-9);
    }

    @Test
    void stallTheFlightExplainsIsOneLine() {
        // a stalled connection: nothing for 17 ticks, then the backlog in one tick, first its oldest packet (a server tick after the
        // last one), then the newest; the projectile flew straight on at 11.5 blocks a tick
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        t.record(29, at(46, 104));
        t.record(29, at(230, 120));
        assertEquals(10, t.start(), 1e-9, "history goes on through the stall");
        assertEquals(23 + (230 - 23) * 0.5, x(t, 20.5), 1e-9, "the stall is the straight line between its samples");
        // far from where the flight carries it (turned away out of hearing and back): history starts over
        FlightTrack s = new FlightTrack(ID, WeaponType.MISSILE, false);
        s.record(10, at(0, 100));
        s.record(12, at(23, 102));
        s.record(29, at(400, 120));
        assertEquals(29, s.start(), 1e-9);
    }

    @Test
    void silentWhenNothingIsKnownForThatMoment() {
        // by package - we wait for the next one (period and tick for uneven delivery), there is nothing further to listen to
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        assertTrue(t.covers(12 + S2C.FarFlights.PERIOD + 2));
        assertFalse(t.covers(12 + S2C.FarFlights.PERIOD + 2.5));
    }

    @Test
    void emissionTimeFollowsPacketPath() {
        // rocket 11.5 block/tick by packets per listener at the origin: |p(te)| = c·(now − te)
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        for (int k = 0; k <= 40; k += S2C.FarFlights.PERIOD) t.record(k, at(600 - 11.5 * k, k));
        double now = 40;
        double te = Acoustics.emissionTime(t, now, 0, 80, 0);
        assertEquals(Acoustics.SPEED * (now - te), Math.abs(x(t, te)), 1e-4);
    }

    @Test
    void predictionRunsAheadByLastVelocityButNotPastTheAim() {
        // the next packet is still on the way: the projectile in the distance travels further in speed, but does not fly through the target (x = 500)
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        double[] p = new double[3];
        assertTrue(t.predict(13.5, p));
        assertEquals(23 + 11.5 * 1.5, p[0], 1e-9);
        t.record(14, at(490, 104));
        assertTrue(t.predict(16, p));
        assertEquals(500, p[0], 1e-9);
        assertFalse(t.predict(14 + S2C.FarFlights.PERIOD + 3, p), "there is no data package beyond the expiration date");
    }

    @Test
    void blastEndsTheFlightWhenItHappened() {
        // the last packet about a long-range missile reached 6 tick before the explosion packet (longer waiting for the next packet): the sound
        //  lasts until the explosion itself in speed, and does not subside earlier - otherwise there is a pause of silence before the explosion
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        t.record(14, at(46, 104));
        assertFalse(t.covers(19), "without explosion package - no data");
        t.impact(20);
        assertTrue(t.covers(19.5));
        assertTrue(t.covers(20));
        assertFalse(t.covers(20.5), "after the explosion there is no engine");
        assertEquals(46 + 11.5 * 6, x(t, 20), 1e-9, "before the explosion - according to the speed of the last recording");
    }

    @Test
    void lateBlastDoesNotStretchAnOldPath() {
        // there are no packets for a long time (left hearing, the server stopped): the explosion does not carry the sound beyond the break, after which the path is restarted
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        t.impact(60);
        assertTrue(t.covers(20));
        assertFalse(t.covers(20.5));
        // end of the flight in silence (there was no explosion) - immediately after the last recording
        FlightTrack s = new FlightTrack(ID, WeaponType.MISSILE, false);
        s.record(10, at(0, 100));
        s.die(60);
        assertTrue(s.covers(11));
        assertFalse(s.covers(11.5));
    }

    @Test
    void trailIsDrawnOnlyOverServerSamples() {
        // points by packages - for trail in the distance; The client's entity draws its trail with particles
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        assertTrue(t.fromServer(11));
        assertTrue(t.fromServer(12));
        assertFalse(t.fromServer(13));
        assertFalse(t.fromServer(9));
    }

    private static S2C.FarFlight turned(float yaw, float pitch, float roll) {
        return new S2C.FarFlight(ID, WeaponType.MISSILE.id(), false, false, true, new Vec3(0, 80, 0), new Vec3(4, 0, 0), yaw, pitch, roll,
                FlightPhase.CRUISE.ordinal(), 100, new Vec3(500, 80, 0));
    }

    @Test
    void anglesTurnTheShortWayBetweenTicks() {
        // the model in the distance turns and rolls between the packages, rather than jumping; via ±180° - short way
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, turned(170, -4, 20));
        t.record(11, turned(-170, 4, -20));
        float[] a = new float[3];
        t.angles(10.5, a);
        assertEquals(180, a[0], 1e-4);
        assertEquals(0, a[1], 1e-4);
        t.angles(15, a);
        assertEquals(-170, a[0], 1e-4, "behind the last package are the last corners");
        assertEquals(-20, a[2], 1e-4);
        // missed tick between packets - mid-turn and roll
        t.record(13, turned(-150, 4, 20));
        t.angles(12, a);
        assertEquals(-160, a[0], 1e-4);
    }

    /**
     * An aircraft going over by 2° a tick, seen by packets every 2 or 4 ticks after an entity: every frame's bank goes on from the last one's by
     * no more than that. Drawn at the last packet's value till the next came, it went over in jerks of two to four ticks' roll.
     */
    @Test
    void bankGoesOverWithoutJerks() {
        for (boolean audible : new boolean[] {true, false}) {
            FlightTrack t = new FlightTrack(ID, WeaponType.BUNKER, true);
            int period = audible ? 2 : 4;
            float[] a = new float[3];
            float was = 0;
            for (int tick = 1; tick <= 60; tick++) {
                float bank = Math.min(2 * Math.max(0, tick - 5), 50);
                Vec3 at = new Vec3(12 * tick, 80, 0), v = new Vec3(12, 0, 0);
                if (tick <= 10) t.drawn(tick, at, v, 0, 0, bank, FlightPhase.EGRESS.ordinal(), tick, at);
                else if (tick % period == 0 || tick == 11) t.record(tick, new S2C.FarFlight(ID, WeaponType.BUNKER.id(), true, false, audible, at, v, 0, 0, bank,
                        FlightPhase.EGRESS.ordinal(), tick, at));
                for (double part = 0; part <= 1; part += 0.125) {
                    t.angles(tick - 1 + part, a);
                    assertTrue(Math.abs(a[2] - was) <= 2 * 0.125 * 1.5 + 1e-3, "every " + period + " ticks, at " + (tick - 1 + part) + ": from " + was + " to " + a[2]);
                    was = a[2];
                }
            }
            assertEquals(50, was, 1e-3);
        }
    }

    @Test
    void ageCountsFromTheFirstPacketOfTheHistory() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        t.record(10, at(0, 100));
        t.record(12, at(23, 102));
        assertEquals(4.5, t.age(14.5), 1e-9);
        assertEquals(0, t.age(5), 1e-9);
    }

    /** The ground of the launch site from the packages remains on the path even after the launch: the marching package does not erase it. */
    @Test
    void launchGroundKeptFromPackets() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        assertTrue(Double.isNaN(t.launchGround()), "without packages there is no land");
        t.record(10, new S2C.FarFlight(ID, WeaponType.MISSILE.id(), false, false, true, new Vec3(0, 75, 0), Vec3.ZERO, 0, -30, 0,
                FlightPhase.IGNITION.ordinal(), 3, new Vec3(500, 80, 0), 72));
        t.record(12, at(10, 2));
        assertEquals(72, t.launchGround());
    }
}
