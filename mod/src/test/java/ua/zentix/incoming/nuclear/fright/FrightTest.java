package ua.zentix.incoming.nuclear.fright;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a mob meets a nuclear flash: the times of {@link Fright}. */
class FrightTest {
    private static UUID body(Random r) {
        return new UUID(r.nextLong(), r.nextLong());
    }

    /** Not in chorus, and within what the player waits for: starts spread over 0.1–0.55 s, arms up 1.2–3 s, about one in five stares. */
    @Test
    void aVillageCoversItsEyesOneByOne() {
        Random r = new Random(1);
        int n = 4000, stare = 0;
        double lo = 9, hi = 0;
        int[] tenth = new int[10];
        for (int i = 0; i < n; i++) {
            Fright f = Fright.of(body(r), 7);
            assertTrue(f.start() >= Fright.FIRST && f.start() <= Fright.LAST, "start " + f.start());
            assertTrue(f.hold() >= 1.2 && f.hold() <= 3, "hold " + f.hold());
            assertTrue(f.run() > f.start() + f.hold(), "runs with the arms still up");
            lo = Math.min(lo, f.start());
            hi = Math.max(hi, f.start());
            tenth[(int) Math.min(9, (f.start() - Fright.FIRST) / (Fright.LAST - Fright.FIRST) * 10)]++;
            if (f.stare() > 0) stare++;
        }
        assertTrue(lo < 0.12 && hi > 0.53, lo + "…" + hi);
        for (int k : tenth) assertEquals(n / 10.0, k, n * 0.03, "starts are spread evenly");
        assertEquals(0.2, stare / (double) n, 0.03, "share of those who stare");
    }

    /** Server and client count the same from the mob and the detonation alone; another detonation is another reaction. */
    @Test
    void theSameMobReactsTheSameEverywhere() {
        UUID body = new UUID(0x1234, 0x5678);
        assertEquals(Fright.of(body, 3), Fright.of(body, 3));
        assertNotEquals(Fright.of(body, 3), Fright.of(body, 4));
    }

    /** The arms go up at the start, stay, and sink without a jump; nothing before and nothing after. */
    @Test
    void armsRiseAndSinkWithoutAJump() {
        Random r = new Random(2);
        for (int i = 0; i < 200; i++) {
            Fright f = Fright.of(body(r), i);
            assertEquals(0, f.raised(f.start()), 0);
            assertEquals(0, f.raised(f.end()), 1e-9);
            assertEquals(1, f.raised(f.start() + Fright.RAISE + 0.01), 1e-9);
            double was = 0;
            // the steepest: up in 0.2 s, at the start three times the mean rate
            for (double t = 0; t < 10; t += 0.005) {
                double now = f.raised(t);
                assertTrue(now >= 0 && now <= 1 && Math.abs(now - was) <= 0.005 * 3 / Fright.RAISE + 1e-9, "a jump at " + t);
                was = now;
            }
        }
    }

    /** A mob the server came to late begins then, with the whole of the movement, not in the middle. */
    @Test
    void aLateMobBeginsLate() {
        Fright f = Fright.of(new UUID(5, 6), 1), late = f.from(1.5);
        assertEquals(0, late.raised(1.5), 0);
        assertTrue(late.raised(1.55) > 0);
        assertEquals(f.hold(), late.hold());
        assertEquals(f, f.from(0));
    }

    /** One in the shade of a house does not stand about while the others already run. */
    @Test
    void theUnblindedRunFirst() {
        Random r = new Random(3);
        for (int i = 0; i < 500; i++) {
            double run = Fright.of(body(r), i).unblinded().run();
            assertTrue(run > 0.5 && run < 2.1, "runs at " + run);
        }
    }
}
