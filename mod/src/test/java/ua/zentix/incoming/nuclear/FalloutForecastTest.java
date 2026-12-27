package ua.zentix.incoming.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.nuclear.model.FalloutModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The trace the map shows before launch is the one that lies after the burst ({@link Detonation#forecast}). */
class FalloutForecastTest {
    /** Near the burst the trace lies under the drifting cloud, along the burst's wind; far away it has gone its own way. */
    @Test
    void theTraceLeavesAlongTheBurstsWind() {
        double far = 0;
        for (int k = 0; k < 200; k++) {
            Detonation d = Detonation.forecast(new Vec3(k * 7001, 70, -k * 3001), 15, false, 1, k * 9001L);
            double near = Math.toDegrees(d.falloutModel().bend(300));
            assertTrue(Math.abs(near) < 5, "burst " + k + " leaves at " + near + "° to its wind");
            far = Math.max(far, Math.abs(d.falloutModel().bend(40_000)));
        }
        assertTrue(Math.toDegrees(far) > 30, "no trace bends by more than " + Math.toDegrees(far));
    }

    @Test
    void theForecastIsTheTrace() {
        long tick = 123_456;
        Wind w = Wind.at(tick);
        Vec3 target = new Vec3(1000.5, 70, -2000.5);
        for (float scale : new float[]{1, 0.1f}) {
            // the real burst: its own number and seed, a block off the target
            Detonation real = new Detonation(9, target.add(1, 0, -1), 70, 100, true, tick, (float) w.direction(), (float) w.speed(), 5000, 987654321L, scale, true, 0.35f);
            Detonation forecast = Detonation.forecast(target, 100, false, scale, tick);
            assertTrue(Math.abs(forecast.falloutModel().bend(30_000)) > 0 && forecast.falloutModel().patches() != FalloutModel.EVEN, "an even forecast");
            for (double r : new double[]{2_000, 10_000, 30_000}) {
                double[] p = real.falloutAxis(r * scale);
                assertEquals(real.falloutH1(p[0], p[1]), forecast.falloutH1(p[0], p[1]), 0.05 * real.falloutH1(p[0], p[1]), r + " m at scale " + scale);
                assertEquals(real.falloutArrivalSeconds(p[0], p[1]), forecast.falloutArrivalSeconds(p[0], p[1]), 5);
                assertEquals(r * scale, Math.hypot(p[0] - real.burst().x, p[1] - real.burst().z), 0.01);
            }
        }
        assertEquals(0, Detonation.forecast(target, 100, true, 1, tick).falloutH1(1000, -2000), 0, "an air burst leaves no trace");
    }
}
