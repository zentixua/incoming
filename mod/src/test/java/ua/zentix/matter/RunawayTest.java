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

    @Test
    void airThatStaysFastIsTold() {
        Runaway r = new Runaway();
        double at = -1;
        for (int i = 0; i < 20 && at < 0; i++) if (r.of(i * .05, false, 0, 0, 467, 3.97, 0) != null) at = i * .05;
        assertEquals(Runaway.LONG, at, .06);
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
