package ua.zentix.incoming.nuclear.fright;

import org.junit.jupiter.api.Test;

import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Weights;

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

    /** Not in chorus, and within what the player waits for: starts spread over 0.1–0.55 s, arms up 1.2–3 s, three in ten stare. */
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
        assertEquals(Fright.STARERS, stare / (double) n, 0.03, "share of those who stare");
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

    /** 15 kt: at 3 km (12.6 s) one who leaves after 3 s reaches a bell 20 blocks away in time for its strokes; at 1 km (2.8 s) nobody rings. */
    @Test
    void theBellIsRungOnlyIfThereIsTime() {
        assertTrue(Tocsin.enough((12.6 - 3) * 20, 20, 0.38));
        assertTrue(!Tocsin.enough((2.8 - 1.5) * 20, 1, 0.38));
        assertTrue(!Tocsin.enough((7.7 - 3) * 20, 20, 0.38));
        // the cries first, then the bell alone; before a near wave it begins sooner, with time for its strokes
        assertEquals(Tocsin.QUIET, Tocsin.first(12.6 * 20));
        assertTrue(Tocsin.first(7.7 * 20) + Tocsin.STROKE * (Tocsin.LEAST - 1) < 7.7 * 20);
    }

    /** One who stares lowers its arms more slowly, and another may pull it along only after it has looked a while. */
    @Test
    void whoStaresIsPulledAlongOnlyAfterAWhile() {
        Random r = new Random(3);
        for (int i = 0; i < 500; i++) {
            Fright f = Fright.of(body(r), i);
            assertTrue(f.yields() <= f.run());
            if (f.stare() > 0) assertTrue(f.sink() > Fright.SINK && f.yields() >= f.end() + Fright.STARE_MIN - 1e-9);
        }
    }

    /** The arms are up when the wave is there for one who sees it come, at once after it for one indoors, and sink without a jump. */
    @Test
    void theWaveIsMetWithArmsUp() {
        Random r = new Random(4);
        for (int i = 0; i < 200; i++) {
            Fright f = Fright.of(body(r), i);
            assertEquals(1, f.brace(0, true), 1e-9);
            assertEquals(0, f.brace(0, false), 0);
            assertEquals(1, f.brace(0.3, false), 1e-9);
            double was = 0;
            for (double t = -1; t < 6; t += 0.005) {
                double now = f.brace(t, true);
                assertTrue(now >= 0 && now <= 1 && Math.abs(now - was) <= 0.005 * 2 / Fright.RAISE + 1e-9, "a jump at " + t);
                was = now;
            }
            assertEquals(0, was, 0);
        }
    }

    /**
     * The village and the player's own scene agree, 15 kt at 3 km in the cinematic style: the first cries come to stopped ears, the bell begins once the ball is
     * revealed and the ears are free, and its last stroke is given before the wave ends both.
     */
    @Test
    void theVillageAndThePlayersSceneAgree() {
        double wave = 12.6, roll = ua.zentix.incoming.nuclear.model.MushroomModel.rollUpSeconds(15, false), bell = Tocsin.first(wave * 20) / 20.0;
        SceneClock.Devices cinema = new SceneClock.Devices(Length.LONG, Length.LONG, true, true);
        java.util.function.DoubleFunction<Weights> at = t -> SceneClock.at(java.util.List.of(new SceneClock.Flash(t, wave, roll, 1)), cinema);
        assertTrue(at.apply(2.5).cutOff() > 0.9, "ears are open at the first cries");
        assertTrue(at.apply(bell).cutOff() < 0.05 && at.apply(bell).reveal() < bell, "the bell begins before the reveal at " + at.apply(bell).reveal());
        assertTrue(at.apply(bell).hush() == 0 && bell + Tocsin.STROKE / 20.0 * (Tocsin.LEAST - 1) < wave, "no time for the bell");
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
}
