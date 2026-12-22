package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Dust;
import ua.zentix.incoming.client.matter.source.Front;
import ua.zentix.incoming.client.matter.source.Grains;
import ua.zentix.incoming.client.matter.source.GroundWave;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.model.FireStormLaw;
import ua.zentix.incoming.nuclear.model.SmokeParcels;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/** What a nuclear strike gives the air over time: smoke at the fires' strength for each real second, dust as old as the air. */
class NuclearAirTest {
    private static final SmokeParcels ZONE = new SmokeParcels(15, 2000, 0, 4);

    /** Soot given in the real seconds {@code from} to {@code until}, the strike clock at a real age being {@code clock}. */
    private static double soot(double from, double until, double step, DoubleUnaryOperator clock) {
        Emitter e = NuclearHaze.fires(ZONE, 1).emitters().getFirst();
        double sum = 0;
        for (double t = from; t < until - 1e-9; t += step) {
            Release r = Release.of(e, 0, 0, 0, clock.applyAsDouble(t), clock.applyAsDouble(t + step), step);
            if (r != null) sum += r.amounts().soot();
        }
        return sum;
    }

    /** A vanilla day after the show: the strike clock 72 times faster than the air's. */
    private static double fast(double t) {
        return t < 1200 ? t : 1200 + 72 * (t - 1200);
    }

    @Test
    void aFastDayBurnsTheFiresOutSoonerNotStronger() {
        double full = ZONE.depth() * 2 * ZONE.fireRadiusM() * ZONE.wind();
        for (double at : new double[]{600, 1300, 1400}) {
            double law = full * FireStormLaw.smoke(fast(at), FireStormLaw.PEAK_S);
            assertEquals(law, soot(at, at + 1, 0.1, NuclearAirTest::fast), 0.12 * law, "smoke a second at " + at);
        }
        assertEquals(0, soot(2000, 2100, 0.1, NuclearAirTest::fast), "the fires are out ten minutes after the show");
        assertTrue(soot(2000, 2100, 0.1, t -> t) > 0, "in a real-time day they still burn");
    }

    @Test
    void theStepChangesNothing() {
        assertEquals(soot(0, 1800, 0.1, NuclearAirTest::fast), soot(0, 1800, 1, NuclearAirTest::fast), 1e-3 * soot(0, 1800, 1, NuclearAirTest::fast));
    }

    @Test
    void aLateViewerGetsWhatIsLeftOfTheWave() {
        Front wave = NuclearHaze.wave(15, 0, true, 20000, 60).wave();
        double before = Double.POSITIVE_INFINITY;
        for (double age : new double[]{wave.end(), 900, 1800, 3600}) {
            Amounts a = GroundWave.left(wave, age).total(Ground.SOIL.dust);
            double now = a.fine() + a.coarse();
            assertTrue(now < before, "less at " + age);
            assertEquals(0, a.heat(), "its layer has risen already");
            before = now;
        }
        assertTrue(GroundWave.left(wave, 900).gives(Waves.SEEN), "a quarter of an hour later the dust is still there");
        assertFalse(GroundWave.left(wave, 8 * 3600).gives(Waves.SEEN), "after a night it is gone");
        assertEquals(0, GroundWave.left(wave, 900).total(Ground.WATER.dust).mist(), "spray has fallen");
    }

    /** The engine's law of falling dust is that of the grains our sources give. */
    @Test
    void coarseDustFallsAsOurGrains() {
        assertEquals((float) Grains.COARSE_SETTLE, new MatterEngine.Law().fall);
    }

    /** More kinds of ground than the shader's table holds: the nearest one of the same behaviour stands in. */
    @Test
    void aFullTableOfGroundKindsTakesTheNearest() {
        List<Dust> met = new ArrayList<>(); for (int i = 0; i < 11; i++) { assertEquals(i, Waves.place(met, Dust.SAND)); met.add(Dust.of("grey " + i, .1 * i, .1 * i, .1 * i)); }
        met.add(Dust.WATER);
        assertEquals(7, Waves.place(met, Dust.of("another grey", .71, .71, .71)));
        assertEquals(11, Waves.place(met, new Dust("sea", .5f, .5f, true, false, 1)));
    }
}
