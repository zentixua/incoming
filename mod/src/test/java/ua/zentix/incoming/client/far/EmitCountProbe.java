package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.Locale;

/** What one strike emits in its first seconds (bench2 landing): blobs and segments by look. {@code EMIT_COUNT=1}. */
class EmitCountProbe {
    @Test
    void count() {
        Assumptions.assumeTrue(System.getenv("EMIT_COUNT") != null);
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        for (GroundMaterial g : new GroundMaterial[]{GroundMaterial.DIRT, GroundMaterial.STONE}) {
            SmokeRaidTest.Strike s = new SmokeRaidTest.Strike(air, g, 0, 0, 0, 1000L);
            for (double t : new double[]{0.25, 0.5, 1, 2, 3, 5, 10}) {
                int[] n = new int[4];
                java.util.Map<String, Integer> looks = new java.util.TreeMap<>();
                String[] look = {"?"};
                s.emit(t, new SmokeGrid.Sink() {
                    @Override public void look(SmokeGrid.Look l, double frame) { look[0] = l.name(); }
                    @Override public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, float r, float gg,
                                               float b, double kelvin, double rise) { n[0]++; looks.merge(look[0], 1, Integer::sum); }
                    @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot,
                                                  double dust, double water, float r, float gg, float b, double kelvin, double rise) {
                        n[1]++; looks.merge(look[0] + " segment", 1, Integer::sum);
                        n[2] += (int) Math.ceil(2 * Math.sqrt(ax * ax + ay * ay + az * az) / (1.2 * Math.min(sh, sv)));
                    }
                });
                System.out.printf(Locale.ROOT, "EMITCOUNT %s t %.2f: blobs %d, segments %d (~%d puffs), by look %s%n", g, t, n[0], n[1], n[2], looks);
            }
        }
    }
}
