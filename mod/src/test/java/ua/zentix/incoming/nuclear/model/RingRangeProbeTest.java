package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

/** Review probe: ring and muffle range per weapon, ring length at 1 block. */
class RingRangeProbeTest {
    @Test
    void ranges() {
        for (WeaponType w : WeaponType.values()) {
            double kg = w.spec().charge();
            if (!(kg > 0)) continue;
            double ring = 0, muffle = 0;
            for (double m = 1; m < 2000; m += 0.5) {
                double s = HearingModel.shift(HearingModel.blastExposureAt(kg, m));
                if (HearingModel.rings(s)) ring = m;
                if (s > 0) muffle = m;
            }
            double s1 = HearingModel.shift(HearingModel.blastExposureAt(kg, 3));
            double t = 0;
            while (HearingModel.ringingAfter(s1, t) > 0) t += 0.05;
            System.out.printf(Locale.ROOT, "PROBE %s %.1f kg: rings to %.1f m, muffles to %.1f m, at 3 m shift %.1f ring %.1f s%n", w, kg, ring, muffle, s1, t);
        }
    }
}
