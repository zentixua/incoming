package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

/** Temporary probe: printed matter split of the cloud by part and age. */
class MatterProbeTest {
    @Test
    void print() {
        if (System.getenv("MATTER_PROBE") == null) return;
        CloudModel.Air air = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);
        Object[][] cases = {{"shahed", BlastSource.of(WeaponType.DRONE, false)}, {"grad", BlastSource.of(WeaponType.ROCKET, false)},
                {"missile", BlastSource.of(WeaponType.MISSILE, false)}, {"fab500", new BlastSource(WeaponType.MISSILE, 300, 0, true, false)},
                {"mk84", new BlastSource(WeaponType.MISSILE, 450, 0, true, false)},
                {"dirtA4_41", new BlastSource(WeaponType.MISSILE, 41, 0, true, false)}, {"dirtB7_163", new BlastSource(WeaponType.MISSILE, 163, 0, true, false)}};
        for (Object[] c : cases) {
            BlastSource s = (BlastSource) c[1];
            CloudModel m = new CloudModel(s, air);
            System.out.printf(java.util.Locale.ROOT, "CASE %s W=%.1f fuel=%.1f soot=%.2f capDust=%.1f crushedLife=%.0f groundLife=%.0f life=%.0f topZ=%.0f@%.0fs%n",
                    c[0], s.chargeKg(), s.fuelKg(), m.soot, m.dust, m.crushed.life, m.ground.life, m.life, m.topZ, m.topSeconds);
            for (double t : new double[]{1, 2, 5, 10, 20, 40, 60, 120, 300, 600}) {
                double[][] a = new double[4][6]; // ext, ext*y, top, halfwidth, max tau, n
                int[] kind = {0};
                CloudModel.Blobs sink = new CloudModel.Blobs() {
                    public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                        add(kind[0], x, y, z, sh, sv, soot * CloudModel.SOOT_K + dust * DustModel.K_MIX);
                    }
                    public void ground(double x, double y, double z, double sh, double sv, double dust, double k) { add(2, x, y, z, sh, sv, dust * DustModel.K_MIX); }
                    public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) { add(3, x, y, z, sh, sv, dust * DustModel.K_MIX); }
                    public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {
                        kind[0] = 1; CloudModel.Blobs.super.tube(ax, ay, az, sa, dA, bx, by, bz, sb, dB, k, rise); kind[0] = 0;
                    }
                    void add(int p, double x, double y, double z, double sh, double sv, double e) {
                        if (e <= 0) return;
                        a[p][0] += e; a[p][1] += e * y; a[p][2] = Math.max(a[p][2], y + 2 * sv);
                        a[p][3] = Math.max(a[p][3], Math.hypot(x, z) + 2 * sh); a[p][4] = Math.max(a[p][4], e / (2 * Math.PI * sh * sv)); a[p][5]++;
                    }
                };
                m.blobs(t, sink);
                double tc = m.tau(t), k = tc > 0.05 ? Math.sqrt(2 * Math.log(tc / 0.05)) : 0;
                System.out.printf(java.util.Locale.ROOT, "  SIZE t=%4.0f zc %.0f sh %.1f sv %.1f tau %.1f visTop %.0f visWidth %.0f%n", t, m.height(t), m.sigmaH(t), m.sigmaV(t), tc,
                        m.height(t) + k * m.sigmaV(t), 2 * k * m.sigmaH(t));
                StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "  t=%4.0f", t));
                String[] names = {"cap", "stem", "wave", "skirt"};
                for (int p = 0; p < 4; p++) b.append(String.format(java.util.Locale.ROOT, " | %s ext %.0f m² zc %.1f top %.1f r %.1f tau %.2f", names[p], a[p][0],
                        a[p][0] > 0 ? a[p][1] / a[p][0] : 0, a[p][2], a[p][3], a[p][4]));
                System.out.println(b);
            }
        }
    }
}
