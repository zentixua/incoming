package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Grad salvo into a bay seen from 950 m (clip 3 of the 3.15.0 clips, the SAM shot): 28 rockets in the water within 70 m, 5–7 s
 * old, from the shot's eye. Each burst's products drew a pure soot cap (0.20 kg, optical depth 15 across a 13 m ball at 7 s):
 * stacked, one flat dark band over the water, optical depth 40–200 through it. The column's water quenches the ball, its soot
 * rides the spray and the surge low over the water, and the detonation leaves the soot measured in open detonations.
 */
class WaterSmudgeTest {
    /** Age (s), x, z of each strike in the water at the shot's 25.8 s (the probe log's bound centres); the water at y 62. */
    static final double[][] SALVO = {
            {7.1, -424, -338}, {6.9, -427, -350}, {6.9, -396, -332}, {6.8, -440, -336}, {6.8, -409, -312}, {6.8, -442, -336},
            {6.6, -414, -308}, {6.6, -418, -345}, {6.6, -440, -314}, {6.5, -435, -336}, {6.5, -426, -329}, {6.3, -388, -324},
            {6.3, -416, -342}, {6.2, -391, -334}, {6.1, -416, -359}, {6.1, -422, -297}, {6.0, -426, -318}, {5.9, -406, -326},
            {5.9, -412, -311}, {5.8, -395, -292}, {5.7, -412, -306}, {5.6, -404, -359}, {5.6, -406, -304}, {5.4, -406, -336},
            {5.3, -424, -356}, {5.2, -414, -304}, {5.1, -402, -276}, {5.0, -393, -278}};
    static final double WATER_Y = 62;
    static final double[] EYE = {-1298, 106, 8};

    static CloudModel model(WeaponType w) {
        BlastSource src = BlastSource.of(w, false);
        return new CloudModel(src, CloudModel.Air.STANDARD, BlastTarget.of(GroundMaterial.WATER, src.chargeKg(), 0), 0, GroundDust.Ground.BARE);
    }

    static WaterBlast water(WeaponType w, CloudModel m) {
        return new WaterBlast(w.spec().charge(), 0, Double.POSITIVE_INFINITY, CloudModel.Air.STANDARD, m.quenched ? m.soot : 0);
    }

    /** One water strike's matter at age t as the event emits it (FarBlasts.Event.emit): the model's clumps, then the water's. */
    static MatterRows.Capture emit(CloudModel m, WaterBlast w, double t, double x, double y, double z, long seed) {
        MatterRows.Capture c = new MatterRows.Capture(MatterRowsTest.source(0));
        c.begin();
        m.blobs(t, (bx, by, bz, sh, sv, soot, dust, wt, k, rise) -> c.blob(x + bx, y + by, z + bz, sh, sv, soot, dust, wt, 0.5f, 0.5f, 0.5f, k, rise));
        w.blobs(t, c, x, y, z, seed, 0, m.waterSoot(t));
        return c;
    }

    /** Soot carried by a capture, kg. */
    static double soot(MatterRows.Capture c) {
        double s = 0;
        for (int i = 0; i < c.n; i++) s += c.c[i * 12 + 8];
        return s / CloudModel.SOOT_K;
    }

    /** Optical depth (column {@code k}: 7 all matter, 8 soot) along the unit ray d from e through a capture's clumps. */
    static double tau(MatterRows.Capture c, int k, double[] e, double[] d) {
        double sum = 0;
        for (int j = 0; j < c.n; j++) {
            int o = j * 12;
            double ext = c.c[o + k];
            if (!(ext > 0)) continue;
            double sg = c.c[o + 6], ax = c.c[o + 3], ay = c.c[o + 4], az = c.c[o + 5], a = Math.sqrt(ax * ax + ay * ay + az * az);
            double peak = ext / (2 * Math.PI * sg * sg * 2 * a + Math.pow(2 * Math.PI, 1.5) * sg * sg * sg);
            double s0 = (c.c[o] - e[0]) * d[0] + (c.c[o + 1] - e[1]) * d[1] + (c.c[o + 2] - e[2]) * d[2], reach = 4 * sg + a, ds = sg / 8;
            for (double s = s0 - reach; s <= s0 + reach; s += ds) {
                double rx = e[0] + d[0] * s - c.c[o], ry = e[1] + d[1] * s - c.c[o + 1], rz = e[2] + d[2] * s - c.c[o + 2];
                double u = a > 1e-9 ? Math.clamp((rx * ax + ry * ay + rz * az) / (a * a), -1, 1) : 0;
                double qx = rx - u * ax, qy = ry - u * ay, qz = rz - u * az;
                sum += peak * Math.exp(-(qx * qx + qy * qy + qz * qz) / (2 * sg * sg)) * ds;
            }
        }
        return sum;
    }

    @Test
    void aSalvoIntoTheBayDrawsNoDarkBand() {
        CloudModel m = model(WeaponType.ROCKET);
        WaterBlast w = water(WeaponType.ROCKET, m);
        double cx = 0, cz = 0;
        for (double[] s : SALVO) {
            cx += s[1] / SALVO.length;
            cz += s[2] / SALVO.length;
        }
        double dx = cx - EYE[0], dz = cz - EYE[2], dl = Math.hypot(dx, dz), px = -dz / dl, pz = dx / dl;
        double aloft0 = 0, worst = 0, worstAt = 0, worstH = 0;
        // the shot's moment and the minutes after it, as the soot lies in the surge and spreads
        for (double later : new double[]{0, 10, 30, 60, 100}) {
            MatterRows.Capture[] salvo = new MatterRows.Capture[SALVO.length];
            for (int i = 0; i < SALVO.length; i++) salvo[i] = emit(m, w, SALVO[i][0] + later, SALVO[i][1], WATER_Y, SALVO[i][2], 1000 + i);
            // rays from the eye through a screen 120 m across the salvo, from the water to 33 m over it (the caps hung at 13–26 m)
            double aloft = 0, aloftH = 0, cover = 0, coverH = 0, coverAll = 0;
            for (double h = 0; h <= 33; h += 1) {
                for (double l = -60; l <= 60; l += 2.5) {
                    double[] d = {cx + px * l - EYE[0], WATER_Y + h - EYE[1], cz + pz * l - EYE[2]};
                    double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                    d[0] /= len; d[1] /= len; d[2] /= len;
                    double soot = 0, all = 0;
                    for (MatterRows.Capture c : salvo) {
                        soot += tau(c, 8, EYE, d);
                        all += tau(c, 7, EYE, d);
                    }
                    if (h >= 7.5 && soot > aloft) { aloft = soot; aloftH = h; }
                    // the share of what lies behind that soot hides: opacity times soot's share of the extinction
                    double c = all > 0 ? (1 - Math.exp(-all)) * soot / all : 0;
                    if (c > cover) { cover = c; coverH = h; coverAll = all; }
                }
            }
            System.out.printf(Locale.ROOT, "salvo +%3.0f s: soot optical depth 7.5-33 m over the water %.3f (at %.0f m); most of the view soot hides %.2f at %.0f m (all matter %.1f)%n",
                    later, aloft, aloftH, cover, coverH, coverAll);
            // pure soot caps: optical depth 40-200 at 13-26 m over the water, the view behind hidden by soot alone (1.00): a flat dark
            // band. Quenched, the soot rides the column down into the surge and spreads there as gas: no ray over the water is
            // hidden by soot more than a fraction, at the shot or in the minutes after (in the drops' layer it hid all, 1.00 at +60 s)
            if (later == 0) aloft0 = aloft;
            if (cover > worst) { worst = cover; worstAt = later; worstH = coverH; }
        }
        assertTrue(aloft0 < 0.1, String.format(Locale.ROOT, "soot optical depth %.2f over the water at the shot", aloft0));
        assertTrue(worst < 0.3, String.format(Locale.ROOT, "+%.0f s: soot hides %.2f of the view at %.0f m over the water", worstAt, worst, worstH));
    }

    @Test
    void theColumnTakesTheBallsSootWithoutAStep() {
        for (WeaponType wt : WeaponType.values()) {
            if (wt == WeaponType.NUKE || wt.spec().charge() <= 0) continue;
            CloudModel m = model(wt);
            WaterBlast w = water(wt, m);
            assertTrue(m.quenched, wt + " on water is quenched");
            // the ball's, the jets' and the surge's soot together: born with the burn, then only thinning (no step where the ball
            // hands it to the water or where the jets land), and gone only once it is no longer seen
            double prev = 0, step = 0, at = 0, handed = 0, last = 0, end = w.mistLife();
            for (double t = 0.02; t < end + 1; t += 0.02) {
                MatterRows.Capture c = emit(m, w, t, 0, 0, 0, 7);
                double drawn = soot(c);
                if (t > m.burnSeconds + 0.04 && t < end && Math.abs(drawn - prev) > step) { step = Math.abs(drawn - prev); at = t; }
                if (Math.abs(t - (m.capLife + 0.1)) < 0.011) handed = drawn;
                if (drawn > 0) {
                    // the densest soot clump's optical depth across its centre, e/(2πσ²), in the last frame it is drawn
                    last = 0;
                    for (int i = 0; i < c.n; i++) last = Math.max(last, c.c[i * 12 + 8] / (2 * Math.PI * c.c[i * 12 + 6] * c.c[i * 12 + 6]));
                }
                prev = drawn;
            }
            System.out.printf(Locale.ROOT, "%s: soot %.3f kg, ball gone %.2f s (held %.3f of it), soot seen %.1f s, worst 0.02 s step %.4f of the soot at %.2f s, last optical depth %.3f%n",
                    wt, m.soot, m.capLife, handed / m.soot, end, step / m.soot, at, last);
            assertTrue(step / m.soot < 0.01, String.format(Locale.ROOT, "%s soot steps %.3f of itself at %.2f s", wt, step / m.soot, at));
            assertTrue(handed / m.soot > 0.9, String.format(Locale.ROOT, "%s keeps %.2f of its soot past the ball", wt, handed / m.soot));
            // its life ends at the visibility threshold (0.02), never by a cut through seen smoke
            assertTrue(last < 1.5 * CloudModel.SEEN, String.format(Locale.ROOT, "%s soot gone at optical depth %.3f", wt, last));
        }
    }

    @Test
    void theColumnsWaterHoldsTheBallsHeat() {
        // the heat in the cloud's gas (CloudModel.buoyancy = g·Q/(ρ·cp·T)) warms the column's water (WaterBlast.water) by under 2 % of
        // the ball's 1500 K over the air: the drops take it and the products rise no buoyant cap
        for (WeaponType wt : WeaponType.values()) {
            if (wt == WeaponType.NUKE || wt.spec().charge() <= 0) continue;
            CloudModel m = model(wt);
            WaterBlast w = water(wt, m);
            double heat = m.buoyancy * 1.225 * 1005 * 288.15 / 9.80665, warm = heat / (w.water * 4186);
            System.out.printf(Locale.ROOT, "%s: cloud heat %.1f MJ, column water %.1f t, warms it %.2f K%n", wt, heat * 1e-6, w.water * 1e-3, warm);
            assertTrue(warm < 0.02 * (CloudModel.HE_BALL_END - CloudModel.T_AIR_K), wt + " column water warms " + warm + " K");
        }
    }

    @Test
    void aGradCapIsDustNotSoot() {
        // the soot an open detonation leaves (CloudModel.SOOT_SURVIVES): a Grad cap over a field is its dust's colour, soot a fifth of
        // its extinction (the estimate 0.2 drew it two thirds soot: a dark ball)
        BlastSource src = BlastSource.of(WeaponType.ROCKET, false);
        CloudModel m = new CloudModel(src, CloudModel.Air.STANDARD, BlastTarget.of(GroundMaterial.DIRT, src.chargeKg(), 0), 0, GroundDust.Ground.BARE);
        for (double t : new double[]{5, 15, 40}) {
            double[] s = new double[2];
            m.blobs(t, (x, y, z, sh, sv, soot, dust, wt, k, rise) -> {
                if (y > 5) { s[0] += soot; s[1] += dust; }
            });
            double share = CloudModel.SOOT_K * s[0] / (CloudModel.SOOT_K * s[0] + ua.zentix.incoming.nuclear.model.DustModel.K_MIX * s[1]);
            System.out.printf(Locale.ROOT, "Grad over a field, %2.0f s: cap soot share of extinction %.2f%n", t, share);
            assertTrue(share < 0.3, String.format(Locale.ROOT, "cap soot share %.2f at %.0f s", share, t));
        }
        assertEquals(0.03, CloudModel.SOOT_SURVIVES, 1e-9);
    }
}
