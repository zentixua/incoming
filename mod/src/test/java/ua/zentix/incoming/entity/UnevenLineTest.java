package ua.zentix.incoming.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightPlay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A whole flight as drawn on an uneven line: it is an entity of the client, leaves its view, flies far, comes back, leaves again and ends out of sight. What the server
 * sends in a tick comes together and in order, 0 to 3 ticks late, one in fifty 6 ticks more. The server's order in a tick: the entity's position of the tick before,
 * the move, the entity's end or beginning, and last the far flights.
 */
class UnevenLineTest {
    private static final int LEAVES = 60, COMES = 260, LEAVES_AGAIN = 340, ENDS = 480, DIVES = 420;

    private record Message(double at, Runnable run) {}

    /** {@code step}, {@code least}: greatest and least way of a tick in ticks of flight; {@code stand}: most ticks running without a move; {@code gone}: ticks with nothing drawn; {@code shortOf}: of its end, as that is shown, in ticks of flight; {@code waits}: that is shown so many ticks after it came. */
    private record Drawn(double step, double least, int stand, int gone, double shortOf, long waits) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "steps %.2f to %.2f, stands %d, gone %d, short of its end by %.2f ticks, that shown %d ticks after it came", least, step, stand, gone, shortOf, waits);
        }
    }

    private final Random random = new Random();
    private ArrivalQueue queue;
    private Vec3 is;

    private static Vec3 place(double speed, double turn, double n) {
        return turn == 0 ? new Vec3(speed * n, 80, 0) : new Vec3(speed / turn * Math.sin(turn * n), 80, speed / turn * (1 - Math.cos(turn * n)));
    }

    private Drawn fly(double speed, double turn, int period, double jitter, boolean dives, long seed) {
        UUID id = new UUID(7, seed);
        random.setSeed(seed);
        queue = new ArrivalQueue();
        is = place(speed, turn, 0);
        boolean[] entity = {true};
        long[] now = {0}, shown = {-1}, told = {-1};
        Vec3 end = place(speed, turn, ENDS);
        List<Vec3> places = new ArrayList<>();
        try (FlightPlay play = new FlightPlay()) {
            List<Message> line = new ArrayList<>();
            double last = 0;
            for (int n = 1; n <= ENDS; n++) {
                last = Math.max(last, n + jitter * random.nextDouble() + (jitter > 0 && random.nextDouble() < 0.02 ? 6 : 0));
                boolean near = n < LEAVES || n >= COMES && n < LEAVES_AGAIN;
                Vec3 was = place(speed, turn, n - 1), at = place(speed, turn, n), v = at.subtract(was);
                if (n == COMES) line.add(new Message(last, () -> {
                    entity[0] = true;
                    queue = new ArrivalQueue();
                    is = queue.comeInFlight(was, 0, 0, v, FlightPlay.drawn(id, now[0] - 1));
                }));
                if (near || n == LEAVES || n == LEAVES_AGAIN) line.add(new Message(last, () -> queue.add(new ArrivalQueue.Sample(was.x, was.y, was.z, 0, 0))));
                if (n == LEAVES || n == LEAVES_AGAIN) line.add(new Message(last, () -> entity[0] = false));
                int tick = n;
                FlightPhase phase = dives && n >= DIVES ? FlightPhase.TERMINAL : FlightPhase.CRUISE;
                if (n == ENDS) line.add(new Message(last, () -> {
                    told[0] = now[0];
                    Runnable show = () -> shown[0] = now[0];
                    if (dives) play.landed(id, end, show);
                    else play.intercepted(id, end, show);
                }));
                else if (!near && (n % period == 0 || n == LEAVES || n == LEAVES_AGAIN)) line.add(new Message(last, () -> play.hear(tick, tick % 4 == 0,
                        FlightPlay.packet(id, period, at, v, phase, tick, dives ? end : new Vec3(1e6, 80, 0)))));
            }
            int next = 0;
            for (int c = 1; c < ENDS + 60; c++) {
                now[0] = c;
                while (next < line.size() && line.get(next).at <= c) line.get(next++).run.run();
                play.tick(c);
                if (entity[0]) {
                    ArrivalQueue.Sample s = queue.next(0, 0, 0, 0, 0);
                    if (s != null) is = new Vec3(s.x(), s.y(), s.z()).add(queue.cameOff());
                    play.entity(id, is, place(speed, turn, c).subtract(place(speed, turn, c - 1)), FlightPhase.CRUISE, c, end, queue);
                }
                play.far();
                if (shown[0] >= 0) break;
                places.add(FlightPlay.drawn(id, c));
            }
        }
        assertTrue(shown[0] >= 0, "its end was never shown");
        // a word that comes later than the clock waits for finds it past the place: that is no fault of the clock's
        double most = 0, least = 9, shortOf = places.getLast() == null ? Double.NaN : Math.max(0, end.subtract(places.getLast()).dot(end.subtract(place(speed, turn, ENDS - 1))) / speed / speed);
        int stand = 0, stood = 0, gone = 0;
        for (int i = 20; i < places.size(); i++) {
            if (places.get(i) == null || places.get(i - 1) == null) {
                gone++;
                continue;
            }
            double step = places.get(i).distanceTo(places.get(i - 1)) / speed;
            most = Math.max(most, step);
            // in its last tick it goes only as far as its end; there it may stand till the word of its blast comes
            if (dives && places.get(i).distanceTo(end) < speed) continue;
            if (i == places.size() - 1) break;
            least = Math.min(least, step);
            stood = step < 0.2 ? stood + 1 : 0;
            stand = Math.max(stand, stood);
        }
        return new Drawn(most, least, stand, gone, shortOf, shown[0] - told[0]);
    }

    /** No stand, no jump, no gap, whatever the line does; and its end is shown where it is drawn. */
    @Test
    void aFlightOnAnUnevenLineIsDrawnEvenly() {
        StringBuilder report = new StringBuilder();
        double most = 0, least = 9, shortOf = 0;
        int stand = 0, gone = 0;
        long waits = 0;
        List<String> wrong = new ArrayList<>();
        for (double speed : new double[]{2, 8, 14}) for (double turn : new double[]{0, 0.01}) for (int period : new int[]{2, 4}) for (boolean dives : new boolean[]{true, false}) {
            for (long seed = 1; seed <= 20; seed++) {
                Drawn d = fly(speed, turn, period, 3, dives, seed);
                String name = String.format(Locale.ROOT, "%.0f blocks a tick, turns %.2f, packets every %d, %s, line %d: %s%n", speed, turn, period, dives ? "dives" : "is shot down", seed, d);
                if (seed == 1) report.append(name);
                most = Math.max(most, d.step);
                least = Math.min(least, d.least);
                stand = Math.max(stand, d.stand);
                gone = Math.max(gone, d.gone);
                shortOf = Math.max(shortOf, d.shortOf);
                waits = Math.max(waits, d.waits);
                if (d.step > 1.25 || d.least < 0.8 || d.stand > 0 || d.gone > 0 || d.shortOf > 0.1 || d.waits > 8) wrong.add(name);
            }
        }
        System.out.print(report.append("the worst of all: ").append(new Drawn(most, least, stand, gone, shortOf, waits)).append('\n'));
        assertTrue(wrong.isEmpty(), wrong.size() + " flights: " + String.join("", wrong));
    }

    /** What an uneven line holds back is not taken for the server's rate: the clock keeps its lag whether it counted from before a late packet or from after it. */
    @Test
    void aLatePacketIsNoFasterServer() {
        for (int late : new int[]{1, 30, 60}) {
            ArrivalQueue q = new ArrivalQueue();
            int sent = 0;
            double shown = 0;
            for (int t = 1; t <= 180; t++) {
                // the line stood for nine ticks as the count began, or stands later
                if (t < late || t > late + 9) while (sent < t) q.add(new ArrivalQueue.Sample(10 * ++sent, 80, 0, 0, 0));
                ArrivalQueue.Sample s = q.next(0, 0, 0, 0, 0);
                if (s != null) shown = s.x() / 10;
                if (t > 120) assertEquals(t - 1, shown, 0.8, "late at " + late + ", tick " + t);
            }
        }
    }

    /** On an even line the clock only makes up its lag, by a twentieth of the speed. */
    @Test
    void anEvenLineIsNoWorse() {
        for (int period : new int[]{2, 4}) for (boolean dives : new boolean[]{true, false}) {
            Drawn d = fly(10, 0, period, 0, dives, 1);
            System.out.println("even line, every " + period + ": " + d);
            assertEquals(1, d.step, 0.12, d.toString());
            assertEquals(1, d.least, 0.12, d.toString());
            assertEquals(0, d.shortOf, 1e-6, d.toString());
            assertEquals(0, d.gone, d.toString());
        }
    }
}
