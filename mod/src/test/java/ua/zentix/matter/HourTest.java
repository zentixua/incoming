package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An hour of play by the laws of leaving alone, without a card: a cloud every half minute, each carried by the wind, mixed by its eddies and seen by an eye that looks down the whole row of them. The engine itself goes through it in the lab
 * ({@code run.sh hour}).
 */
class HourTest {
    private static final double SOOT = 12000, DUST = 30000, GAP = 30, DT = 2, REACH = 12000, AIR = 4.9e-5;

    /** Matter in the air, m², every minute, the account's miss at the end last. */
    private static double[] hour(double wind, int play, int all) {
        double k = new Gusts().mixes(64, Gusts.spread(wind, 0)); int n = (int) (play * 60 / GAP); double[] soot = new double[n], dust = new double[n], told = new double[all + 1]; double born = 0, settled = 0, dispersed = 0; int made = 0;
        for (int s = 1; s <= all * 60 / DT; s++) {
            double t = s * DT; if (made < n && t >= made * GAP) { soot[made] = SOOT; dust[made] = DUST; born += SOOT + DUST; made++; }
            double seen = 0; for (int i = 0; i < made; i++) { double age = t - i * GAP, wide = 14 * 14 + 2 * k * age, far = wind * age; if (far < REACH) seen += (soot[i] + dust[i]) / (2 * Math.PI * wide) * Math.exp(-AIR * far); }
            double held = 0;
            for (int i = 0; i < made; i++) {
                double age = t - i * GAP, high = 2 * Math.sqrt(14 * 14 + 2 * k * age), dense = (soot[i] + dust[i]) / Math.pow(high, 3), d = dust[i] * Leaving.left(dense, high, DT) / dense, b = soot[i] * Math.exp(-Leaving.SOOT_LAID * DT / high);
                settled += soot[i] + dust[i] - b - d; double left = Leaving.left(Leaving.pace(wind * age < REACH ? 1 - Math.exp(-seen) : 0), DT); soot[i] = b * left; dust[i] = d * left; dispersed += (b + d) * (1 - left); held += soot[i] + dust[i];
            }
            if (s * DT % 60 == 0) told[(int) (s * DT / 60) - 1] = held;
        }
        told[all] = (born - told[all - 1] - settled - dispersed) / born; return told;
    }

    @Test void anHoursSmokeLeavesTheAir() {
        double[] m = hour(5.4 * 1.35, 60, 95); double most = 0; for (int i = 0; i < 95; i++) most = Math.max(most, m[i]);
        assertTrue(most < 1.02 * m[39], "it does not heap up: " + most + " at most, " + m[39] + " after 40 minutes"); assertTrue(m[69] < .7 * most, "after ten quiet minutes " + m[69] / most); assertTrue(m[94] < .01 * most, "after the wind took the last " + m[94] / most);
        assertEquals(0, m[95], 1e-9, "the account closes");
    }

    /** In light air nothing is carried out of sight: it goes for being thinned. */
    @Test void oneCloudInLightAirIsGoneWithinTheHour() {
        double[] m = hour(1, 1, 90); assertTrue(m[4] > .8 * 2 * (SOOT + DUST), "a fresh one stays: " + m[4]); assertTrue(m[89] < .1 * m[4], "an old one goes: " + m[89] / m[4]); assertEquals(0, m[90], 1e-9);
    }
}
