package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightPlay;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        ArrivalQueue queue = new ArrivalQueue();
        Vec3 step = new Vec3(speed, 0, 0), aim = new Vec3(1e6, 80, 0);
        double is = 0;
        boolean entity = false;
        double[] steps = new double[TICKS - COMES + 2];
        try (FlightPlay play = new FlightPlay()) {
            for (int n = 1; n < TICKS; n++) {
                // client tick n handles the packets of server tick n before it counts itself; what the frames of the tick before ended at
                double was = is;
                if (n > COMES) queue.add(sample(speed * (n - 1)));
                else if (n == COMES) {
                    entity = true;
                    Vec3 at = new Vec3(speed * (intoTheWorld ? n : n - 1), 80, 0);
                    is = joins ? queue.comeInFlight(at, 0, 0, step, FlightPlay.drawn(id, n - 1)).x : at.x;
                    if (!intoTheWorld) queue.add(sample(at.x));
                }
                if (!entity && n % period == 0) play.hear(n, n % 4 == 0, FlightPlay.packet(id, period, new Vec3(speed * n, 80, 0), step, FlightPhase.CRUISE, n, aim));
                play.tick(n);
                if (entity) {
                    ArrivalQueue.Sample s = queue.next(is, 80, 0, 0, 0);
                    if (s != null) is = s.x() + queue.cameOff().x;
                    play.entity(id, new Vec3(is, 80, 0), step, FlightPhase.CRUISE, n, aim, queue);
                }
                play.far();
                Vec3 drawn = FlightPlay.drawn(id, n);
                if (drawn != null) is = drawn.x;
                if (n >= COMES - 2) steps[n - COMES + 2] = (is - was) / speed;
            }
        }
        return steps;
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
