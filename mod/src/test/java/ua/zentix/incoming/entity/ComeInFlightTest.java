package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A projectile as drawn while it passes from a far flight to an entity of the client ({@link ArrivalQueue#join}), over the game's own order. A server
 * tick first sends the positions of the tick before, then moves everything, then (every {@code period}) sends the far flights. Coming into the
 * world it is sent at the end of its step, and once more unmoved in the next tick; coming into a player's view it is sent, twice, at the start.
 */
class ComeInFlightTest {
    private static final int COMES = 40, TICKS = 160;

    /** Steps in ticks of flight, one a client tick, from two before the projectile comes on. */
    private static double[] steps(double speed, int period, boolean intoTheWorld, boolean joins) {
        UUID id = UUID.randomUUID();
        FlightTrack track = new FlightTrack(id, WeaponType.MISSILE, false);
        ArrivalQueue queue = new ArrivalQueue();
        Vec3 step = new Vec3(speed, 0, 0);
        double is = 0, was;
        boolean entity = false;
        double[] steps = new double[TICKS - COMES + 2], p = new double[3];
        for (int n = 1; n < TICKS; n++) {
            // client tick n handles the packets of server tick n before it counts itself
            long now = n - 1;
            boolean comes = n == COMES;
            if (n > COMES) queue.add(sample(speed * (n - 1)));
            else if (comes) {
                entity = true;
                double at = speed * (intoTheWorld ? n : n - 1);
                assertTrue(track.predict(now, p));
                if (joins) {
                    queue.join(sample(at), step, (p[0] - at) / speed);
                    is = at + (p[0] - at);
                } else is = at;
                if (!intoTheWorld) queue.add(sample(at));
            }
            if (!entity && n % period == 0) track.record(now, new S2C.FarFlight(id, WeaponType.MISSILE.id(), false, false, period == 2, new Vec3(speed * n, 80, 0), step, 0, 0, 0,
                    FlightPhase.CRUISE.ordinal(), n, new Vec3(1e6, 80, 0)));
            if (n < COMES - 2) continue;
            if (entity) {
                // what the frames of the tick before ended at
                was = n == COMES ? predicted(track, now) : is;
                ArrivalQueue.Sample s = queue.next(is, 80, 0, 0, 0);
                if (s != null) is = s.x();
            } else {
                was = predicted(track, now);
                is = predicted(track, now + 1);
            }
            steps[n - COMES + 2] = (is - was) / speed;
        }
        return steps;
    }

    private static double predicted(FlightTrack track, double t) {
        double[] p = new double[3];
        assertTrue(track.predict(t, p));
        return p[0];
    }

    private static ArrivalQueue.Sample sample(double x) {
        return new ArrivalQueue.Sample(x, 80, 0, 0, 0);
    }

    private static String show(double[] steps) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) b.append(String.format(Locale.ROOT, " %.2f", steps[i]));
        return b.toString();
    }

    /** It neither stands nor jumps: every step is a tick of flight, within what the clock pulls by. */
    @Test
    void itFliesOnWithoutAStop() {
        for (double speed : new double[]{1.5, 4, 10, 17}) for (int period : new int[]{2, 4}) for (boolean world : new boolean[]{true, false}) {
            double[] steps = steps(speed, period, world, true);
            String name = speed + " blocks a tick, packets every " + period + (world ? ", into the world:" : ", into view:") + show(steps);
            System.out.println(name + "; before:" + show(steps(speed, period, world, false)));
            for (double s : steps) assertEquals(1, s, 0.06, name);
        }
    }

    /** The playout lag comes back by itself, and a place that is not the one it came at counts as the next one (a replay). */
    @Test
    void itComesToItsOwnClock() {
        ArrivalQueue q = new ArrivalQueue();
        q.join(sample(0), new Vec3(10, 0, 0), 1);
        for (int n = 1; n < 200; n++) {
            q.next(0, 0, 0, 0, 0);
            q.add(sample(10 * n));
            assertEquals(n, q.newest());
        }
        assertEquals(ArrivalQueue.LAG, q.newest() - q.shown(), 0.6);
    }
}
