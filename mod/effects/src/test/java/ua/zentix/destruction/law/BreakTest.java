package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BreakTest {
    static final double PSI = 6895;

    /** Incident pressure, Pa, that takes the middle of the wall of a 9 × 9 house, 3 high, in a long wave. */
    static double takes(Stuff wall) {
        Town t = new Town().house(0, 0, 9, 9, 3, wall, wall);
        double lo = 10, hi = 1e7;
        for (int k = 0; k < 60; k++) {
            double p = Math.sqrt(lo * hi);
            // 1 s long: a nuclear wave
            if (Break.breaks(Break.ask(t, 4, 1, 0, p, p / 2, 0, 0, 1))) hi = p; else lo = p;
        }
        return hi / PSI / Break.uneven(4, 1, 0);
    }

    static double pressure(double r, double kg) {
        double z = r / Math.cbrt(kg * 1.8), a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35;
        return 101325 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d));
    }

    static double impulse(double r, double kg) {
        double w = Math.cbrt(kg * 1.8), z = r / w, a = z / .23, b = z / 1.55;
        return 100 * w * .067 * Math.sqrt(1 + a * a * a * a) / (z * z * Math.cbrt(1 + b * b * b));
    }

    /** Distance, m, at which a ground burst still takes the middle of the wall. */
    static double reach(Stuff wall, double kg) {
        Town t = new Town().house(0, 0, 9, 9, 3, wall, wall);
        double far = 0;
        for (double r = .5; r < 400; r += .1) if (Break.breaks(Break.ask(t, 4, 1, 0, pressure(r, kg), impulse(r, kg), 0, 0, 1))) far = r;
        return far;
    }

    @Test
    void longWaveMatchesDamageTables() {
        for (Stuff s : new Stuff[]{Stuffs.GLASS, Stuffs.BOARDS, Stuffs.LOG, Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE, Stuffs.METAL})
            System.out.printf("%-9s long wave %.2f psi; reach of 20 / 50 / 200 / 1000 kg: %.1f %.1f %.1f %.1f m%n", s.name(), takes(s), reach(s, 20), reach(s, 50), reach(s, 200), reach(s, 1000));
        between(.3, 1, takes(Stuffs.GLASS));
        between(1, 3, takes(Stuffs.BOARDS));
        between(4, 10, takes(Stuffs.BRICK));
        between(5, 15, takes(Stuffs.CONCRETE));
        assertTrue(takes(Stuffs.CONCRETE) > takes(Stuffs.BRICK));
    }

    /** Jarrett 1968, brick houses: beyond repair past B, demolished within A; one wall's middle goes between the two. */
    @Test
    void brickMatchesTheHousesOfJarrett() {
        for (double kg : new double[]{50, 200, 1000}) {
            double unit = Math.cbrt(kg) / Math.pow(1 + Math.pow(3175 / kg, 2), 1 / 6.0);
            between(3.8 * unit * .85, 5.6 * unit * 1.1, reach(Stuffs.BRICK, kg));
        }
    }

    static void between(double lo, double hi, double v) {
        assertTrue(v >= lo && v <= hi, v + " not in " + lo + ".." + hi);
    }

    @Test
    void middleGoesBeforeTheEdges() {
        Town t = new Town().house(0, 0, 9, 9, 3, Stuffs.BRICK, Stuffs.CONCRETE);
        double r = reach(Stuffs.BRICK, 50) * .9;
        assertTrue(Break.breaks(Break.ask(t, 4, 1, 0, pressure(r, 50), impulse(r, 50), 0, 0, 1)));
        assertFalse(Break.breaks(Break.ask(t, 1, 2, 0, pressure(r, 50), impulse(r, 50), 0, 0, 1)));
    }

    @Test
    void aWideWallIsWeakerThanANarrowOne() {
        Town wide = new Town().house(0, 0, 21, 9, 6, Stuffs.BRICK, Stuffs.CONCRETE), narrow = new Town().house(8, 0, 5, 9, 6, Stuffs.BRICK, Stuffs.CONCRETE);
        double p = 60e3, i = 900;
        assertTrue(Break.breaks(Break.ask(wide, 10, 3, 0, p, i, 0, 0, 1)));
        assertFalse(Break.breaks(Break.ask(narrow, 10, 3, 0, p, i, 0, 0, 1)));
    }

    @Test
    void groundDoesNotBend() {
        assertFalse(Break.breaks(Break.ask(new Town(), 0, -1, 0, 5e6, 5000, 0, -1, 0)));
    }

    @Test
    void theAnswerSpeaksOfWhatGoesOn() {
        Town t = new Town().house(0, 0, 9, 9, 3, Stuffs.GLASS, Stuffs.CONCRETE);
        long far = Break.ask(t, 4, 1, 0, 60e3, 600, 0, 0, 1), none = Break.ask(t, 4, 1, 0, 500, 5, 0, 0, 1);
        assertTrue(Break.breaks(far) && Break.impulseShare(far) > .3 && Break.speed(far) > 5, Break.impulseShare(far) + " " + Break.speed(far));
        assertEquals(1, Break.wayZ(far));
        assertFalse(Break.breaks(none));
        assertEquals(0, Break.impulseShare(none));
        assertEquals(1, Break.peakShare(Break.ask(t, 4, 5, -4, 1e5, 500, 0, 0, 1)));
    }

    @Test
    void roomGasPushesWallsOut() {
        Town t = new Town().house(0, 0, 9, 9, 3, Stuffs.BRICK, Stuffs.CONCRETE);
        assertTrue(Break.breaks(Break.ask(t, 4, 1, 0, 3e5, 8000, 0, 0, 0)));
    }

    @Test
    void pulseIsContinuousAndRises() {
        assertEquals(Break.pulse(2 - 1e-9), Break.pulse(2 + 1e-9), 1e-6);
        for (double p = 1; p < 20; p += .1) assertTrue(Break.pulse(p + .1) >= Break.pulse(p));
    }

    @Test
    void asksAreCheap() {
        Town t = new Town().house(0, 0, 9, 9, 3, Stuffs.BRICK, Stuffs.CONCRETE);
        Stuff[] flat = new Stuff[16 * 16 * 16];
        for (int i = 0; i < flat.length; i++) flat[i] = t.at((i & 15) - 3, (i >> 8) - 3, (i >> 4 & 15) - 3);
        Cells c = (x, y, z) -> (x + 3 | y + 3 | z + 3) >>> 4 != 0 ? Stuff.AIR : flat[x + 3 | z + 3 << 4 | y + 3 << 8];
        long n = 2_000_000, sum = 0, at = 0;
        for (int round = 0; round < 3; round++) {
            at = System.nanoTime();
            for (int i = 0; i < n; i++) sum += Break.ask(c, i % 9, i % 3, 0, 1e5 + i % 100, 900, 0, 0, 1);
            at = System.nanoTime() - at;
        }
        System.out.printf("one ask %.0f ns (%d)%n", at / (double) n, sum & 1);
    }

    /** What a wall bent and held is not forgotten: hit again and again by the same wave it goes. */
    @Test
    void aWallThatHeldGoesInTheEnd() {
        Town t = new Town().house(0, 0, 9, 9, 3, Stuffs.BRICK, Stuffs.BRICK);
        double[] was = {0};
        Cells c = new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                return t.at(x, y, z);
            }

            @Override
            public double strain(int x, int y, int z) {
                return was[0];
            }
        };
        double r = 60;
        while (Break.strain(Break.ask(t, 4, 1, 0, pressure(r, 50), impulse(r, 50), 0, 0, 1)) < .4) r -= .1;
        int hits = 0;
        long a;
        do {
            a = Break.ask(c, 4, 1, 0, pressure(r, 50), impulse(r, 50), 0, 0, 1);
            assertTrue(Break.strain(a) > was[0] && Break.strain(a) <= 1);
            assertTrue(Break.breaks(a) || Break.speed(a) == 0);
            was[0] = Break.strain(a);
            hits++;
        } while (!Break.breaks(a));
        assertEquals(3, hits, "0.4 of what it can take each time");
    }
}
