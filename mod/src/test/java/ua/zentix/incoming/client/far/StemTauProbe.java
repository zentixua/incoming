package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

/** Stem pieces against the cap: optical depth across the axis as the puff renderer counts it (SHAPE_RENDER=1). */
class StemTauProbe {
    @Test
    void print() {
        Assumptions.assumeTrue(System.getenv("SHAPE_RENDER") != null);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) for (double t : new double[]{5, 10, 20, 40, 60}) {
            ShapeRenderProbe.Shot s = new ShapeRenderProbe.Shot(w, 0);
            double kd = SmokeGrid.dustK(s.dustR, s.dustG, s.dustB);
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "STEMTAU %s %3.0f s:", w.name().toLowerCase(Locale.ROOT), t));
            double[] cap = new double[3];
            s.model.blobs(t, new CloudModel.Blobs() {
                @Override
                public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                    cap[0] += SmokeGrid.SOOT_K * soot;
                    cap[1] += kd * dust;
                    cap[2] = Math.max(cap[2], sh);
                }

                @Override
                public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                                 double sootB, double dustB, double k, double rise) {
                    double ts = SmokeGrid.SOOT_K * 0.5 * (sootA + sootB) / (Math.sqrt(2 * Math.PI) * sa), td = kd * 0.5 * (dustA + dustB) / (Math.sqrt(2 * Math.PI) * sa);
                    b.append(String.format(Locale.ROOT, " [%.0f-%.0f m σ %.1f τ soot %.2f dust %.2f]", ay, by, sa, ts, td));
                }

                @Override
                public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {
                    stem(ax, ay, az, sa, 0, dA, bx, by, bz, sb, 0, dB, k, rise);
                }
            });
            b.append(String.format(Locale.ROOT, " | cap ext soot %.0f dust %.0f m², σh %.1f, τ centre ~ %.1f", cap[0], cap[1], cap[2],
                    (cap[0] + cap[1]) / (2 * Math.PI * s.model.sigmaH(t) * s.model.sigmaV(t))));
            System.out.println(b);
        }
    }
}
