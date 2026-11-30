package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;

/**
 * {@code SKIRT_PROBE=1}: the strike skirt's opacity seen from the side (the footage's view), 1 − e^(−τ) along a horizontal
 * line of sight at the foot (2 m and 5 m up) at offsets across the view, from the ground layer and crushed skirt only.
 * Footage at the foot: Mk-82 drop 5 skirt opacity ≈ 0.29–0.42 at +2…+16 s (launch-report §3).
 */
class SkirtOpacityProbe {
    /** MatterProbeTest's air: class C, wind 3 m/s along x (the view is along z, across the wind). */
    private static final CloudModel.Air AIR = new CloudModel.Air(ua.zentix.incoming.util.Stability.brunt(3), 3, 0, ua.zentix.incoming.util.Stability.alpha(3), 3, 0.5);
    @Test
    void print() {
        if (System.getenv("SKIRT_PROBE") == null) return;
        for (String surface : new String[]{"turf", "bare"})
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            GroundDust.Ground g = "turf".equals(surface) ? GroundDust.Ground.uniform(0, 1) : GroundDust.Ground.BARE;
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR, false, 0, g);
            System.out.printf(java.util.Locale.ROOT, "%s %s W %.0f kg%n", surface, w, BlastSource.of(w, false).chargeKg());
            for (double t : new double[]{2, 5, 10, 16, 20, 40, 60}) {
                java.util.List<double[]> c = new java.util.ArrayList<>();
                m.blobs(t, new CloudModel.Blobs() {
                    public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {}
                    public void ground(double x, double y, double z, double sh, double sv, double dust, double k) { c.add(new double[]{x, y, z, sh, sv, dust, 0}); }
                    public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) { c.add(new double[]{x, y, z, sh, sv, dust, 1}); }
                    public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {}
                });
                StringBuilder sb = new StringBuilder();
                double[] mass = new double[2];
                for (double[] b : c) mass[(int) b[6]] += b[5];
                sb.append(String.format(java.util.Locale.ROOT, " wave %.1f kg skirt %.1f kg; tau at -30/0/+30 m, 2 m up: wave", mass[0], mass[1]));
                for (int part = 0; part < 2; part++) {
                    for (double x : new double[]{-30, 0, 30}) {
                        double tau = 0;
                        for (double[] b : c) {
                            if ((int) b[6] != part) continue;
                            double dx = x - b[0], dy = 2 - b[1];
                            tau += DustModel.K_MIX * b[5] * Math.exp(-dx * dx / (2 * b[3] * b[3]) - dy * dy / (2 * b[4] * b[4])) / (2 * Math.PI * b[3] * b[4]);
                        }
                        sb.append(String.format(java.util.Locale.ROOT, " %.2f", tau));
                    }
                    if (part == 0) sb.append(" skirt");
                }
                for (double h : new double[]{2, 5}) {
                    sb.append(String.format(java.util.Locale.ROOT, " | h %.0f:", h));
                    for (double x = -60; x <= 60; x += 10) {
                        double tau = 0;
                        for (double[] b : c) {
                            double dx = x - b[0], dy = h - b[1];
                            tau += DustModel.K_MIX * b[5] * Math.exp(-dx * dx / (2 * b[3] * b[3]) - dy * dy / (2 * b[4] * b[4])) / (2 * Math.PI * b[3] * b[4]);
                        }
                        sb.append(String.format(java.util.Locale.ROOT, " %.2f", 1 - Math.exp(-tau)));
                    }
                }
                System.out.printf(java.util.Locale.ROOT, "  t %3.0f clumps %d%s%n", t, c.size(), sb);
            }
        }
    }
}
