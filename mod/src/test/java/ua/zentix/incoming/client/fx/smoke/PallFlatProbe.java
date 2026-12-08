package ua.zentix.incoming.client.fx.smoke;

import java.util.Locale;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

/** Probe: the drawn low dust of a town strike whose wind carries it over a meadow 6 m lower (screens of 08.12). */
@Tag("probe")
class PallFlatProbe {
    static double relief(double x, double z) {
        if (x >= 80) return -6;
        return Math.floorMod((long) Math.floor(z), 24) < 6 ? -2 : 0;
    }

    static GroundDust.Ground terrace() {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (int k = 0; k < GroundDust.SECTORS; k++)
            for (int b = 0; b < GroundDust.BANDS.length; b++) {
                double a = 2 * Math.PI * (k + 0.5) / GroundDust.SECTORS, r = GroundDust.BANDS[b];
                h[k][b] = relief(r * Math.cos(a), r * Math.sin(a));
            }
        return new GroundDust.Ground(GroundDust.Ground.filled(0), GroundDust.Ground.filled(0.5), GroundDust.Ground.filled(0.5), h,
                PallFlatProbe::relief);
    }

    @Test
    void probe() {
        float[] w = {0.6f, 0.55f, 0.5f};
        for (double wind : new double[]{1, 2})
        for (WeaponType wt : new WeaponType[]{WeaponType.BUNKER, WeaponType.MISSILE}) {
            CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, wind, 0, 0.1, (int) Stability.D, 0.5);
            ua.zentix.incoming.warhead.BuriedBlast law = new ua.zentix.incoming.warhead.BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
            CloudModel m = wt == WeaponType.BUNKER
                    ? CloudModel.buried(BlastSource.buried(-10, 0), air, law, false, terrace()).ejecta(law, ua.zentix.incoming.warhead.GroundMaterial.DIRT)
                    : new CloudModel(BlastSource.of(wt, false), air, false, 0, terrace());
            System.out.printf(Locale.ROOT, "%s wind %.0f life %.0f s%n", wt, wind, m.life());
            for (double t : new double[]{10, 30, 60, 120, 200}) {
                if (t >= m.life()) break;
                float[] o = new float[HeroShape.TEXELS * 4];
                if (!HeroShape.write(m, t, w, w, w, 1, true, HeroShape.SKIRT_FINE, o, 0)) continue;
                LowGround g = new LowGround();
                double r = Math.max(Math.abs(o[20]) + o[23], Math.abs(o[52]) + o[55]);
                g.build((bx, bz) -> relief(bx + 0.5, bz + 0.5), -r, -r, r, r, 0, 0);
                System.out.printf(Locale.ROOT,
                        "  t %3.0f skirt c(%.0f,%.1f,%.0f) R %.0f h %.1f k %.2e gmin %.1f | ground c(%.0f,%.1f,%.0f) R %.0f h %.1f k %.2e gmax %.1f%n",
                        t, o[20], o[21], o[22], o[23], o[24], o[25], g.min(), o[52], o[53], o[54], o[55], o[56], o[57], g.max());
                for (double x : new double[]{0, 40, 80, 120, 160, 220}) {
                    double ground = relief(x, 0), lo = Double.NaN, hi = Double.NaN, tau = 0;
                    for (double y = ground - 10; y < ground + 40; y += 0.1) {
                        double s = HeroShape.lowSmooth(o, 0, x, y, 0, g.at(x, 0));
                        if (s > 0) {
                            if (Double.isNaN(lo)) lo = y;
                            hi = y;
                        }
                        if (y >= ground) tau += s * 0.1;
                    }
                    double eye = HeroShape.lowSmooth(o, 0, x, ground + 1.6, 0, g.at(x, 0));
                    System.out.printf(Locale.ROOT, "    x %3.0f ground %4.1f dust from %6.1f to %6.1f (bottom %+.1f over ground) tau up %.2f eye-σ %.3f%n",
                            x, ground, lo, hi, lo - ground, tau, eye);
                }
            }
        }
    }
}
