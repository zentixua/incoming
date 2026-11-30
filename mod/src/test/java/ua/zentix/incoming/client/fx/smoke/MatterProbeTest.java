package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a surface strike's visible matter lies by age (strike-smoke review, matter round): the sourced split holds on the
 * whole cloud, not only on its constants. {@code MATTER_PROBE=1} prints the table by part and age for 50–450 kg.
 */
class MatterProbeTest {
    private static final CloudModel.Air AIR = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);

    /**
     * The low dust is not a decimetre film under a floating cap: through the first 20 s the skirt holds at least as much
     * extinction as the cap's dust (COMBIC: skirt 1.875 × cap and stem), is seen {@code SKIRT_TOP}·W^⅓ high (FM 3-50: 3.2–5.3·W^⅓
     * for 155 mm) and the stem joins it to the cloud bottom; the cloud ends at a·W^⅓ (Church, skyline footage), the low dust
     * sooner (Gaza: 300 of 430 s).
     */
    @Test
    void lowDustIsAPartOfTheCloud() {
        for (double kg : new double[]{6.4, 50, 300}) {
            CloudModel m = new CloudModel(new BlastSource(WeaponType.MISSILE, kg, 0, true, false), AIR);
            double w = Math.cbrt(kg);
            for (double t : new double[]{2, 5, 10, 20}) {
                double[] p = parts(m, t);
                double capDust = m.capDust(t) * DustModel.K_MIX;
                // by mass: the skirt's coarse grains carry SKIRT_COARSE of the fine mixture's extinction per kg
                assertTrue(p[3] / CloudModel.SKIRT_COARSE >= capDust, kg + " kg, " + t + " s: skirt " + p[3] / CloudModel.SKIRT_COARSE + " against cap dust " + capDust);
                // the turbulence of the air grows the layer later (Briggs): the measured heights are of the first ~10 s, and they are
                // seen tops (FM 3-50: 3.2–5.3·W^⅓ for 155 mm), so the skirt's visible edge is held, not its mass top
                double seen = ShapeProbeTest.skirtSeenTop(m, t);
                if (t <= 10) assertTrue(seen >= 3.2 * w && seen <= 5.3 * w, kg + " kg, " + t + " s: skirt seen top " + seen + " m");
                assertTrue(p[1] > 0, kg + " kg, " + t + " s: stem");
            }
            assertTrue(Math.abs(m.capLife - CloudModel.LIFE_SOIL * w) < 1e-6, kg + " kg: life " + m.capLife);
            assertTrue(m.groundLife <= m.capLife, kg + " kg: low dust ends first");
        }
    }

    /** Extinction (m²) of cap, stem, wave layer and skirt, then their visible tops (mass centre + 2σv), m. */
    static double[] parts(CloudModel m, double t) {
        double[] a = new double[8];
        int[] kind = {0};
        m.blobs(t, new CloudModel.Blobs() {
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                add(kind[0], y, sv, soot * CloudModel.SOOT_K + dust * DustModel.K_MIX);
            }
            public void ground(double x, double y, double z, double sh, double sv, double dust, double k) { add(2, y, sv, dust * DustModel.K_MIX); }
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) { add(3, y, sv, dust * DustModel.K_MIX); }
            public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                add(1, Math.max(ay, by), 0, 0.5 * (dA + dB) * len * DustModel.K_MIX);
            }
            void add(int p, double y, double sv, double e) {
                if (e <= 0) return;
                a[p] += e;
                a[4 + p] = Math.max(a[4 + p], y + 2 * sv);
            }
        });
        return a;
    }

    @Test
    void print() {
        if (System.getenv("MATTER_PROBE") == null) return;
        Object[][] cases = {{"shahed", BlastSource.of(WeaponType.DRONE, false)}, {"grad", BlastSource.of(WeaponType.ROCKET, false)},
                {"missile", BlastSource.of(WeaponType.MISSILE, false)}, {"fab500_300kgTNT", new BlastSource(WeaponType.MISSILE, 300, 0, true, false)},
                {"dirtA4_41", new BlastSource(WeaponType.MISSILE, 41, 0, true, false)}, {"dirtB7_163", new BlastSource(WeaponType.MISSILE, 163, 0, true, false)}};
        for (Object[] c : cases) {
            BlastSource s = (BlastSource) c[1];
            CloudModel m = new CloudModel(s, AIR);
            System.out.printf(java.util.Locale.ROOT, "CASE %s W=%.1f fuel=%.1f soot=%.2f stemDust=%.1f capLife=%.0f groundLife=%.0f%n",
                    c[0], s.chargeKg(), s.fuelKg(), m.soot, m.stemDust, m.capLife, m.groundLife);
            for (double t : new double[]{1, 2, 5, 10, 20, 40, 60, 120, 300, 600}) {
                double[] p = parts(m, t);
                double tc = m.tau(t), k = tc > 0.05 ? Math.sqrt(2 * Math.log(tc / 0.05)) : 0;
                System.out.printf(java.util.Locale.ROOT, "  t=%4.0f ext cap %.0f stem %.0f wave %.0f skirt %.0f | tops cap %.0f stem %.0f wave %.1f skirt %.1f"
                                + " | cap zc %.0f visTop %.0f visWidth %.0f shown %.2f/%.2f%n", t, p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7],
                        m.height(t), m.height(t) + k * m.sigmaV(t), 2 * k * m.sigmaH(t), m.fade(t), m.groundFade(t));
            }
        }
    }
}
