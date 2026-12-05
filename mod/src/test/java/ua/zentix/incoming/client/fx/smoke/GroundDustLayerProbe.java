package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.Locale;

/**
 * The wave-lifted ground dust of one Shahed-136 strike over time: mass-weighted layer σv, the settling integral ∫dt/(1.25σv) and
 * the extinction share still aloft ({@code DustModel.extinctionAloft}). Dev probe: {@code INCOMING_JITTER=1} (environment or
 * {@code build/jitter.properties}).
 */
class GroundDustLayerProbe {
    @Test
    void groundDustLayer() {
        Assumptions.assumeTrue(System.getenv("INCOMING_JITTER") != null || new java.io.File("build/jitter.properties").isFile());
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        BlastSource source = BlastSource.of(WeaponType.DRONE, false);
        CloudModel m = new CloudModel(source, air, BlastTarget.of(GroundMaterial.DIRT, source.chargeKg(), 0), 0, GroundDust.Ground.uniform(0, 1));
        for (double t : new double[]{0.5, 1, 2, 4, 8, 15, 30, 60, 120}) {
            double[] sum = new double[4];
            m.ground().probe(t, (x, y, z, sh, sv, dust, mass, src) -> {
                sum[0] += dust;
                sum[1] += dust * sv;
                sum[2] += dust * sh;
                sum[3] += mass;
            });
            System.out.printf(Locale.ROOT, "JLAYER t %.1f s: extinction-kg aloft %.3f, airborne mass %.3f kg, mean sigma_v %.2f m, mean sigma_h %.1f m%n",
                    t, sum[0], sum[3], sum[1] / Math.max(sum[0], 1e-12), sum[2] / Math.max(sum[0], 1e-12));
        }
    }
}
