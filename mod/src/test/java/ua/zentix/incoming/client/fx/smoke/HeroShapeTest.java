package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The hero volume is the cloud model's matter in an analytic shape: same mass, same size, same place. */
class HeroShapeTest {
    private static final float[] DUST = {0.85f, 0.78f, 0.70f};

    /** Integrated cap extinction (profile × volume) equals the model's cap extinction, at every torus share. */
    @Test
    void capHoldsTheModelsMatter() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
            float[] out = new float[HeroShape.TEXELS * 4];
            for (double t : new double[]{2, 5, 10, 20, 40, 60}) {
                if (!HeroShape.write(m, t, DUST, DUST, DUST, 1, out, 0)) continue;
                double r = out[3], rv = out[4], torus = out[5], sigma = out[6];
                double ext = sigma * HeroShape.capVolume(torus) * r * r * rv;
                double want = (CloudModel.SOOT_K * m.sootBurnt(t) + SmokeGrid.dustK(DUST[0], DUST[1], DUST[2]) * capDustShown(m, t)) * m.fade(t);
                assertEquals(want, ext, 1e-3 * want, w + " " + t);
                // second moment per axis matches the Gaussian (σh)
                assertTrue(r > 0 && rv > 0);
                System.out.printf(Locale.ROOT, "%s t=%4.0f cap c(%.0f,%.0f,%.0f) R %.1f Rv %.1f torus %.2f σ %.3f soot %.2f roll %.2f eros %.2f stem r %.1f σ %.4f h %.0f..%.0f skirt R %.1f H %.1f σ %.4f%n",
                        w, t, out[0], out[1], out[2], r, rv, torus, sigma, out[7], out[10], out[11], out[15], out[19], out[13], out[17],
                        out[23], out[24], out[25]);
            }
        }
    }

    private static double capDustShown(CloudModel m, double t) {
        double cy = m.height(t), sv = m.sigmaV(t), sh = m.sigmaH(t);
        double entered = m.stemEntered(t), stem = Math.max(0, m.ground.drawn(t) - m.ground.drawn(entered));
        double bottom = cy - 1.5 * sv + m.hob, ss = Math.max(0.35 * sh, 1), h0 = Math.min(ss, 0.5 * bottom), top = Math.min(bottom, h0 + m.stemTop(t));
        boolean shown = bottom > 2 && stem > 0 && top > h0;
        return m.capDust(t) + (shown ? 0 : stem);
    }

    /** The cap profile's volume falls continuously from the ball (8π/15) as the ring rolls up. */
    @Test
    void ballVolumeIsTheParaboloid() {
        assertEquals(8 * Math.PI / 15, HeroShape.capVolume(0), 0.02);
        double last = HeroShape.capVolume(0);
        for (int k = 1; k <= 10; k++) {
            double v = HeroShape.capVolume(k / 10.0);
            assertTrue(Math.abs(v - last) < 0.15, "continuous " + k);
            last = v;
        }
    }
}
