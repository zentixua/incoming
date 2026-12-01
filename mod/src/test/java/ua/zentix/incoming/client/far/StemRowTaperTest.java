package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What FarBlasts.StemRow draws (review1 M1) against the stem the model emits. The model's pieces taper (CloudModel.stemSigma: 0.45 → 0.9
 * of the cap's σh) and bend (stemLean: the foot on the crater, the axis leaning over with height); StemRow sums them into one
 * straight segment of the length-weighted mean σ, tapered from the foot σ to the top σ. Prints foot/top σ of the pieces, the row's foot σ, and the bent axis's largest
 * distance from the row's straight axis in row σ. Fails when the drawn σ at the foot exceeds the model's by 25 %.
 */
class StemRowTaperTest {
    @Test
    void rowKeepsTheModelsStem() {
        CloudModel.Air air = new CloudModel.Air(Stability.brunt(3), 5, 0, Stability.alpha(3), 3, 0.5);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), air);
            for (double t : new double[]{5, 10, 20, 40}) {
                List<double[]> pieces = new ArrayList<>();
                FarBlasts.StemRow row = new FarBlasts.StemRow();
                m.blobs(t, new CloudModel.Blobs() {
                    @Override
                    public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {}

                    @Override
                    public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k,
                                     double rise) {
                        pieces.add(new double[]{ax, ay, az, sa, bx, by, bz, sb});
                        row.add(ax, ay, az, sa, 0, dA, bx, by, bz, sb, 0, dB, k, rise);
                    }

                    @Override
                    public void stem(double ax, double ay, double az, double sa, double sA, double dA, double bx, double by, double bz, double sb, double sB,
                                     double dB, double k, double rise) {
                        pieces.add(new double[]{ax, ay, az, sa, bx, by, bz, sb});
                        row.add(ax, ay, az, sa, sA, dA, bx, by, bz, sb, sB, dB, k, rise);
                    }
                });
                if (pieces.isEmpty()) continue;
                double[][] seg = new double[1][];
                row.flush(new SmokeGrid.Sink() {
                    @Override
                    public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                        double water, float r, float g, float b, double kelvin, double rise) {
                        seg[0] = new double[]{x, y, z, ax, ay, az, sh};
                    }

                    // the tapered row: σ at its foot end (−a)
                    @Override
                    public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                                        double dust, double water, float r, float g, float b, double kelvin, double rise) {
                        seg[0] = new double[]{x, y, z, ax, ay, az, sh * 2 / (1 + taper)};
                    }
                }, 0, 0, 0, 0.5f, 0.5f, 0.5f);
                double[] s = seg[0];
                double footSigma = pieces.get(0)[3], topSigma = pieces.get(pieces.size() - 1)[7];
                // largest distance of the pieces' joints from the row's straight axis
                double ax = s[0] - s[3], ay = s[1] - s[4], az = s[2] - s[5], dx = 2 * s[3], dy = 2 * s[4], dz = 2 * s[5], L2 = dx * dx + dy * dy + dz * dz;
                double off = 0;
                for (double[] p : pieces) {
                    double px = p[4] - ax, py = p[5] - ay, pz = p[6] - az, u = (px * dx + py * dy + pz * dz) / L2;
                    off = Math.max(off, Math.sqrt(Math.pow(px - u * dx, 2) + Math.pow(py - u * dy, 2) + Math.pow(pz - u * dz, 2)));
                }
                System.out.printf(Locale.ROOT, "STEMROW %s t %.0f pieces σ foot %.1f top %.1f | row σ %.1f (at its foot; foot ×%.2f, top ×%.2f) | bend off axis %.1f m = %.2f σ%n",
                        w, t, footSigma, topSigma, s[6], s[6] / footSigma, s[6] / topSigma, off, off / s[6]);
                org.junit.jupiter.api.Assertions.assertTrue(s[6] < 1.25 * footSigma, w + " " + t + " s: row σ " + s[6] + " vs foot " + footSigma);
            }
        }
    }
}
