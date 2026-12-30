package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RunawayTest {
    @Test
    void aBlastIsNone() {
        Runaway r = new Runaway();
        for (int i = 0; i < 200; i++) assertNull(r.of(i * .05, false, 1090, 1094, i < 3 ? 390 : 170, 20, 0), "step " + i);
        assertEquals(0, r.times);
    }

    @Test
    void madeMatterIsToldAtOnceAndNotEveryStep() {
        Runaway r = new Runaway();
        String line = r.of(1, false, 1377, 1094, 20, .2, 0);
        assertNotNull(line);
        assertTrue(line.contains("RUNAWAY") && line.contains("matter is made") && !line.contains("fast"), line);
        assertNull(r.of(1.05, false, 1400, 1094, 20, .2, 0));
        assertNotNull(r.of(11.1, false, 1400, 1094, 20, .2, 0));
    }

    /** The numbers of a player's log: 77 bricks, 34 27 12 4 by level from cells of 8 m on, hold a twentieth of that when every cell is as full as a half float goes. No flow made it; the words of the account were written over. */
    @Test
    void moreThanTheAirCanHoldIsATornAccount() {
        double room = MatterEngine.full(7); int[] bricks = {34, 27, 12, 4}; for (int i = 0; i < 4; i++) room += bricks[i] * MatterEngine.full(4 + i);
        String line = new Runaway().of(75.36, false, 2814278033295271., 26113, room, 8, 0, 0);
        assertTrue(line.contains("RUNAWAY") && line.contains("the account of matter is torn") && !line.contains("is made"), line);
        line = new Runaway().of(75.36, false, 30000, 26113, room, 8, 0, 0);
        assertTrue(line.contains("matter is made") && !line.contains("torn"), line);
        assertNull(new Runaway().of(75.36, false, 26000, 26113, 100, 8, 0, 0), "what lies on the ground is no fault, however few bricks are left");
    }

    /** Soot given 2400 m² a second, a thirtieth of it lost; from 30 s on 195, then up to 2375 m² a second are made: long before a tenth over what was given. */
    @Test
    void aSlowGainIsTold() {
        Runaway r = new Runaway(); double given = 180000, held = .97 * given, at = -1;
        for (int i = 0; i < 1000 && at < 0; i++) {
            double t = i * .05; given += 120; held += 116 + (t < 30 ? 0 : (195 + (t - 30) * 240) * .05);
            if (r.of(t, false, held, given, 20, .7, 0) != null) at = t;
        }
        assertTrue(at > 34 && at < 46, "told at " + at + " s, held " + held / given);
        assertTrue(held < given, "before all that is missing was made up for");
    }

    @Test
    void lossesAndANewStartAreNone() {
        Runaway r = new Runaway(); double given = 0, held = 0;
        for (int i = 0; i < 600; i++) { given += i % 100 < 5 ? 500 : 20; held += i % 100 < 5 ? 480 : 20; if (i % 200 == 199) held *= .8; assertNull(r.of(i * .05, false, held, given, 20, .7, 0), "step " + i); }
        r.anew();
        assertNull(r.of(30, false, 90000, 90000, 20, .7, 0), "a greater cloud after clean air");
        assertNull(r.of(31, false, 50000, 90000, 20, .7, 0));
        assertNull(r.of(2, false, 90000, 90000, 20, .7, 0), "time goes back");
        assertNull(r.of(3, false, 50000, 90000, 20, .7, 0));
        assertNotNull(r.of(4, false, 60000, 90000, 20, .7, 0), "and what comes back is told");
    }

    @Test
    void airThatStaysFastIsTold() {
        Runaway r = new Runaway();
        double at = -1;
        for (int i = 0; i < 20 && at < 0; i++) if (r.of(i * .05, false, 0, 0, 467, 3.97, 0) != null) at = i * .05;
        assertEquals(Runaway.LONG, at, .06);
    }

    /** The axis of a great cloud is faster than sound by its own law, that of 25 kt ten seconds after the burst hardly (322 m/s and its lobes); a ball in its first tenths widens faster than both. */
    @Test
    void aGreatCloudIsAsFastAsItsLaw() {
        assertEquals(322 * 1.1, MatterEngine.asks(new float[] {21, 104, -9, 321}), 27);
        double great = MatterEngine.asks(new float[] {18, 134, -29, 1019}); assertTrue(great > 415 && great < 520, "300 kt: " + great);
        assertTrue(MatterEngine.asks(new float[] {409, 68, 409, 272}) > 617, "25 kt in its first tenths");
        assertEquals(0, MatterEngine.asks(new float[] {0, -3, 0, 100}), "it sinks"); assertEquals(0, MatterEngine.asks(new float[0]));
    }

    @Test
    void aRaidOfManyBlastsIsNone() {
        Runaway r = new Runaway();
        for (int i = 0; i < 400; i++) assertNull(r.of(i * .05, true, 100, 100, 390, 20, 0));
        assertNull(r.of(20, false, 100, 100, 390, 20, 0));
        assertNotNull(r.of(20.5, false, 100, 100, 390, 20, 0));
    }

    @Test
    void aCellWithoutANumberIsTold() {
        assertNotNull(new Runaway().of(0, false, 0, 0, 0, 0, 1));
    }

    @Test
    void aNewTimeIsToldAnew() {
        Runaway r = new Runaway();
        assertNotNull(r.of(100, false, 500, 100, 0, 0, 0));
        assertNotNull(r.of(2, false, 500, 100, 0, 0, 0));
    }
}
