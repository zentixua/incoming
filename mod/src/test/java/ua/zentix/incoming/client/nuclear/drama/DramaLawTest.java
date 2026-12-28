package ua.zentix.incoming.client.nuclear.drama;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Loudness of the dramatic mode's sounds: from the light, the cloud and the front, and never above one near blast however many. */
class DramaLawTest {
    private static double strikeAt(double metres, double kt) {
        return DramaLaw.strike(ThermalModel.fluenceCalPerCm2(metres, kt, false, 20_000));
    }

    @Test
    void theStrikeFollowsTheLight() {
        assertEquals(1, strikeAt(2_500, 15), 1e-9, "a threat: whole");
        double last = 2;
        for (double d = 1_000; d < 80_000; d *= 1.2) {
            double v = strikeAt(d, 15);
            assertTrue(v <= last && v >= 0);
            last = v;
        }
        assertTrue(strikeAt(8_000, 15) > 0.3 && strikeAt(8_000, 15) < 0.9);
        assertEquals(0, strikeAt(40_000, 15), "a glow on the horizon");
        assertTrue(strikeAt(20_000, 1000) > strikeAt(20_000, 15), "a greater ball is heard from farther");
        assertEquals(0, DramaLaw.strike(0), "deep underground");
        assertTrue(DramaLaw.strikeHighs(0.05) < 0.35 && DramaLaw.strikeHighs(1) == 1, "dull in a house");
        assertTrue(DramaLaw.strikeWalls(0.05) < 0.6 && DramaLaw.strikeWalls(1) == 1, "and quieter");
    }

    @Test
    void nearTheBurstTheWaveIsTheOneBlow() {
        assertEquals(0, DramaLaw.before(0.1));
        double last = 0;
        for (double w = 0; w < 8; w += 0.05) {
            double k = DramaLaw.before(w);
            assertTrue(k >= last - 1e-9 && k - last < 0.25);
            last = k;
        }
        assertEquals(1, DramaLaw.before(12));
        assertEquals(1, DramaLaw.before(Double.NaN));
    }

    @Test
    void tenStrikesStayUnderOne() {
        for (double apart : new double[]{0, 0.3, 1, 2.1, 3, 5}) {
            DramaLaw.Strikes s = new DramaLaw.Strikes();
            double[] at = new double[10], v = new double[10];
            double now = 0;
            int heard = 0;
            for (int i = 0; i < 10; i++) {
                at[i] = now;
                v[i] = s.admit(1);
                if (v[i] > 0) heard++;
                double end = now + apart;
                while (now < end - 1e-9) {
                    s.tick();
                    now += 0.05;
                }
            }
            for (double t = 0; t < now + 7; t += 0.1) {
                double sum = 0;
                for (int i = 0; i < 10; i++) sum += Math.pow(v[i] * DramaLaw.fall(t - at[i]), 2);
                assertTrue(sum <= 1.02, apart + " s apart: power " + sum + " at " + t);
            }
            if (apart == 0) assertEquals(1, heard);
            if (apart >= 3) assertEquals(10, heard, "each flash apart has its strike");
        }
    }

    @Test
    void theRoarFollowsTheCloudAndEnds() {
        for (double kt : new double[]{1, 15, 100, 1000}) {
            double end = DramaLaw.over(kt, false), last = 2;
            assertTrue(end >= 60 && end <= 180, "one to three minutes");
            for (double t = 10; t < end + 5; t += 1) {
                double b = DramaLaw.burns(t, 300, kt, false);
                assertTrue(b >= 0 && b <= last + 1e-9, "dies away, " + kt + " kt at " + t);
                assertTrue(t <= 10 || last - b < 0.05, "never as if cut");
                last = b;
            }
            assertEquals(0, last);
        }
        MushroomModel.Shape s = MushroomModel.shape(30, 15, 300, false);
        double near = DramaLaw.looms(s.capR(), s.top(), 2_500), far = DramaLaw.looms(s.capR(), s.top(), 12_000);
        assertEquals(1, near, 0.05);
        assertTrue(far < 0.5 && far > 0.02);
        assertEquals(0, DramaLaw.looms(s.capR(), s.top(), 90_000));
    }

    @Test
    void manyCloudsUnderOneCeiling() {
        for (double t = 0; t < 120; t += 0.5) for (long seed : new long[]{0, 77, -1}) {
            double db = DramaLaw.unrest(t, seed);
            assertTrue(db > -4 && db < 5);
            assertTrue(DramaLaw.roar(10, db) <= 1);
        }
        assertEquals(0, DramaLaw.roar(0, 3));
    }

    /** Up in about half a second, highs most; highs lost as the wave closes over; a second climb; then nothing. */
    @Test
    void theAirRushesPast() {
        double turn = DramaLaw.turn(1);
        assertEquals(0, DramaLaw.rush(-2, turn).volume());
        assertTrue(20 * Math.log10(DramaLaw.rush(-0.2, turn).volume() / DramaLaw.rush(-0.8, turn).volume()) > 6);
        assertEquals(1, DramaLaw.rush(0, turn).volume(), 0.01);
        assertTrue(DramaLaw.rush(0.5, turn).highs() < 0.2);
        assertTrue(DramaLaw.rush(turn + 2, turn).volume() > 0.55 && DramaLaw.rush(turn + 2, turn).highs() > 0.9);
        assertEquals(0, DramaLaw.rush(turn + 3.3, turn).volume());
        double last = 0;
        for (double t = -2; t < turn + 4; t += 0.05) {
            double v = DramaLaw.rush(t, turn).volume();
            assertTrue(Math.abs(v - last) < 0.2, "jump at " + t);
            last = v;
        }
        assertEquals(0, DramaLaw.wind(0.5), "a breath");
        assertEquals(1, DramaLaw.wind(23));
    }
}
