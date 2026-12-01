package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fog-tint haze ({@code client/fx/HazeFog}) takes over a cloud's cap as one Gaussian ({@link CloudModel#haze}): the same
 * matter and moments the cap's puffs carry ({@link CloudModel#blobs}), so the handover from puffs to the haze moves the
 * cloud's matter, place and spread without changing them.
 */
class HazeMomentsTest {
    @Test
    void hazeCarriesTheCapsMatterAndMoments() {
        CloudModel.Air windy = new CloudModel.Air(ua.zentix.incoming.util.Stability.brunt(4), 5, 2, ua.zentix.incoming.util.Stability.alpha(4), 4, 0.5);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), windy);
            for (double k : new double[]{1.2, 2, 3}) {
                double t = Math.max(m.topSeconds, m.fireSeconds + 1) * k;
                if (t >= m.life) continue;
                double[] sum = new double[9];
                m.blobs(t, new CloudModel.Blobs() {
                    @Override
                    public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                        double e = CloudModel.SOOT_K * soot + DustModel.K_MIX * dust;
                        sum[0] += CloudModel.SOOT_K * soot;
                        sum[1] += DustModel.K_MIX * dust;
                        sum[2] += e;
                        sum[3] += e * x;
                        sum[4] += e * y;
                        sum[5] += e * z;
                        sum[6] += e * (x * x + z * z + 2 * sh * sh);
                        sum[7] += e * (y * y + sv * sv);
                    }

                    @Override
                    public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

                    @Override
                    public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

                    @Override
                    public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb,
                                     double massB, double kelvin, double rise) {}

                    @Override
                    public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz,
                                     double sb, double sootB, double dustB, double kelvin, double rise) {}
                });
                double[] g = new double[7];
                m.haze(t, g);
                String at = w + " at " + Math.round(t) + " s";
                assertTrue(sum[2] > 0, at);
                assertEquals(1, g[6] / sum[1], 1e-9, at + ": dust");
                assertTrue(g[5] >= sum[0] && g[5] <= 1.15 * sum[0], at + ": soot (the cap's, with the stem's few per cent) " + g[5] / sum[0]);
                double cx = sum[3] / sum[2], cy = sum[4] / sum[2], cz = sum[5] / sum[2];
                assertEquals(0, Math.hypot(cx - g[0], cz - g[2]) / g[3], 0.05, at + ": centre across");
                assertEquals(0, (cy - g[1]) / g[4], 0.05, at + ": centre height");
                double across = sum[6] / sum[2] - cx * cx - cz * cz, up = sum[7] / sum[2] - cy * cy;
                assertEquals(1, across / (2 * g[3] * g[3]), 0.1, at + ": horizontal spread");
                assertEquals(1, up / (g[4] * g[4]), 0.1, at + ": vertical spread");
            }
        }
    }
}
