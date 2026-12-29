package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The other way than {@link ComeInFlightTest}: a projectile as drawn while it passes from an entity of the client to a far flight ({@link FlightTrack}), and back.
 * The server's order: positions of the tick before, the move, the entity's end, and in the same tick the first packet ({@code FarFlights.onStopTracking}).
 */
class LeaveFlightTest {
    private static final int LEAVES = 60, TICKS = 200;

    /** {@code gone}: ticks with nothing drawn; {@code behind}: at the end, ticks behind the server (a far flight runs one ahead: the packet of a tick is its start). */
    private record Drawn(double[] steps, int gone, double behind) {}

    /** Steps in ticks of flight, one a client tick, from two before it leaves; {@code told}: the server sends in the tick it leaves; {@code back}: ticks after which it comes into view again (0: never). */
    private static Drawn fly(double speed, double gain, int period, int phase, boolean told, int back, int late) {
        UUID id = UUID.randomUUID();
        FlightTrack track = new FlightTrack(id, WeaponType.MISSILE, false);
        ArrivalQueue queue = new ArrivalQueue();
        double[] steps = new double[TICKS - LEAVES + 2], p = new double[3];
        double is = 0;
        int gone = 0;
        boolean entity = true;
        S2C.FarFlight waits = null;
        for (int n = 1; n < TICKS; n++) {
            long now = n - 1; // the client handles the packets of server tick n before it counts itself
            if (n == LEAVES) entity = false;
            Vec3 v = new Vec3(speed + gain * n, 0, 0);
            double was = is; // where the frames of the tick before ended, whatever has come since
            if (back > 0 && n == LEAVES + back) {
                entity = true;
                queue = new ArrivalQueue();
                double at = place(speed, gain, n - 1);
                track.predict(now, p);
                queue.join(sample(at), v, (p[0] - at) / v.x);
                is = p[0];
                queue.add(sample(at));
            } else if (entity) queue.add(sample(place(speed, gain, n - 1)));
            if (waits != null) track.record(now, waits);
            waits = null;
            if (!entity && ((n + phase) % period == 0 || told && n == LEAVES)) {
                var packet = new S2C.FarFlight(id, WeaponType.MISSILE.id(), false, false, period == 2, new Vec3(place(speed, gain, n), 80, 0), v, 0, 0, 0,
                        FlightPhase.CRUISE.ordinal(), n, new Vec3(1e6, 80, 0));
                if (late > 0 && n % late == 0) waits = packet;
                else track.record(now, packet);
            }
            if (entity) {
                ArrivalQueue.Sample s = queue.next(is, 80, 0, 0, 0);
                if (s != null) is = s.x();
                track.drawn(n, new Vec3(is, 80, 0), v, 0, 0, 0, FlightPhase.CRUISE.ordinal(), n, new Vec3(1e6, 80, 0));
            } else if (track.predict(n, p)) is = p[0];
            else gone++;
            if (n >= LEAVES - 2) steps[n - LEAVES + 2] = (is - was) / v.x;
        }
        return new Drawn(steps, gone, (place(speed, gain, TICKS - 1) - is) / (speed + gain * TICKS));
    }

    private static double place(double speed, double gain, double n) {
        return speed * n + gain * n * n / 2;
    }

    private static ArrivalQueue.Sample sample(double x) {
        return new ArrivalQueue.Sample(x, 80, 0, 0, 0);
    }

    private static String show(double[] steps, int from) {
        StringBuilder b = new StringBuilder();
        for (int i = from; i < from + 10; i++) b.append(String.format(Locale.ROOT, " %.2f", steps[i]));
        return b.toString();
    }

    private static void even(Drawn d, double error, String name) {
        assertEquals(0, d.gone, name + ": ticks with nothing drawn");
        for (int i = 0; i < d.steps.length; i++) assertEquals(1, d.steps[i], error, name + " at step " + i + ":" + show(d.steps, Math.clamp(i - 4, 0, d.steps.length - 10)));
    }

    /** It neither jumps ahead to where the server has it, nor goes for some ticks, and comes up to the server's place in time. */
    @Test
    void itFliesOnWithoutAJump() {
        for (double speed : new double[]{1.5, 4, 10, 17}) for (double gain : new double[]{0, 0.02}) for (int period : new int[]{2, 4}) for (int phase = 0; phase < period; phase++) {
            String name = speed + " blocks a tick, gains " + gain + ", packets every " + period + " from " + phase;
            Drawn d = fly(speed, gain, period, phase, true, 0, 0);
            System.out.println(name + ":" + show(d.steps, 0));
            // between packets a far flight goes on at the last one's speed: what it gained meanwhile comes with the next
            even(d, 0.06 + gain * period * period / 2 / speed, name);
            assertEquals(-1, d.behind, 0.2, name + ": not where a far flight is drawn");
        }
    }

    /** Back in view while it is still drawn behind its packets: the entity takes over that clock too. */
    @Test
    void itComesBackWithoutAJump() {
        for (int back : new int[]{3, 8, 20, 60}) for (int period : new int[]{2, 4}) even(fly(10, 0, period, 0, true, back, 0), 0.06, "back after " + back + ", packets every " + period);
    }

    /** Packets that come a tick late now and then are evened out while it comes up to them. */
    @Test
    void anUnevenLineShowsNoStep() {
        Drawn d = fly(10, 0, 2, 0, true, 0, 10);
        for (int i = 0; i < 40; i++) assertEquals(1, d.steps[i], 0.12, show(d.steps, Math.max(0, i - 4)));
    }

    /** Why the server tells of it at once: the next packet of a silent one may be four ticks away, and nothing is drawn meanwhile. */
    @Test
    void untoldItWasGone() {
        int gone = 0;
        for (int phase = 0; phase < 4; phase++) gone = Math.max(gone, fly(10, 0, 4, phase, false, 0, 0).gone);
        assertEquals(2, gone);
    }
}
