package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The hero volume is the cloud model's emitted matter in an analytic shape: same mass, same size, same place, by part. */
class HeroShapeTest {
    private static final float[] DUST = {0.85f, 0.78f, 0.70f};

    /** The puffs' Gaussians by part, summed independently of HeroShape. */
    private static final class Sums implements CloudModel.Blobs {
        double cap, stem, stemSoot, skirt, footSigma = -1, topSigma, capTop = -1e9, capBottom = 1e9;
        final double k = SmokeGrid.dustK(DUST[0], DUST[1], DUST[2]);

        @Override
        public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
            cap += CloudModel.SOOT_K * soot + k * dust;
        }

        @Override
        public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

        @Override
        public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            skirt += k * dust;
        }

        @Override
        public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                         double sootB, double dustB, double kelvin, double rise) {
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            stem += (CloudModel.SOOT_K * 0.5 * (sootA + sootB) + k * 0.5 * (dustA + dustB)) * len;
            stemSoot += CloudModel.SOOT_K * 0.5 * (sootA + sootB) * len;
            if (footSigma < 0) footSigma = sa;
            topSigma = sb;
        }
    }

    /** Integrated extinction of each part (profile × volume) equals the model's Gaussians of that part (the skirt at its fine share); the stem keeps its taper. */
    @Test
    void partsHoldTheModelsMatter() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
            float[] out = new float[HeroShape.TEXELS * 4];
            for (double t : new double[]{0.5, 2, 5, 10, 20, 40, 60, 120}) {
                if (!HeroShape.write(m, t, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
                Sums sums = new Sums();
                m.blobs(t, sums);
                double r = out[3], rv = out[4], torus = out[5], sigma = out[6];
                double cap = sigma * HeroShape.capVolume(torus) * r * r * rv;
                assertEquals(sums.cap, cap, 1e-3 * sums.cap + 1e-9, w + " cap " + t);
                if (sums.stem > 0) {
                    double len = Math.sqrt(sq(out[16] - out[12]) + sq(out[17] - out[13]) + sq(out[18] - out[14]));
                    // the drawn straight axis is no longer than the model's bent row, and holds its matter per metre
                    assertTrue(out[19] * len <= sums.stem * 1.0001, w + " stem " + t);
                    assertEquals(sums.stem, out[19] * len, 0.05 * sums.stem, w + " stem matter " + t);
                    assertEquals(HeroShape.TUBE_SIGMAS * sums.footSigma, out[15], 1e-3 * out[15], w + " foot " + t);
                    assertEquals(HeroShape.TUBE_SIGMAS * sums.topSigma, out[48], 1e-3 * out[48], w + " top " + t);
                    assertEquals(sums.stemSoot / sums.stem, out[49], 1e-4, w + " stem soot " + t);
                }
                if (sums.skirt > 0) {
                    double rs = out[23], hs = out[24], ks = out[25];
                    assertEquals(HeroShape.SKIRT_FINE * sums.skirt, ks * HeroShape.SKIRT_VOLUME * rs * rs * hs, 1e-3 * HeroShape.SKIRT_FINE * sums.skirt, w + " skirt " + t);
                }
                System.out.printf(Locale.ROOT, "%s t=%4.0f cap c(%.0f,%.0f,%.0f) R %.1f Rv %.1f torus %.2f σ %.3f soot %.2f | stem r %.1f→%.1f soot %.2f | skirt R %.1f H %.1f σ %.4f%n",
                        w, t, out[0], out[1], out[2], r, rv, torus, sigma, out[7], out[15], out[48], out[49], out[23], out[24], out[25]);
            }
        }
    }

    /**
     * The wave-lifted ground dust is a fourth part holding the model's ground blobs' matter at the fine share, and the skirt at its fine
     * share is thin at the foot over a meadow: side-on, 2 m up through its centre, optical depth near the footage's 0.35–0.55
     * at +2…+16 s and below 1 throughout (launch-report §3: Mk-82 skirt over a field), where the model's whole skirt mass gives 2–15.
     */
    @Test
    void groundDustHeldAndSkirtThinAtTheFoot() {
        // a meadow: the footage's field (Mk-82 drop 5)
        CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
        float[] out = new float[HeroShape.TEXELS * 4];
        double k = SmokeGrid.dustK(DUST[0], DUST[1], DUST[2]);
        double peak = 0;
        for (double t : new double[]{1, 2, 5, 10, 16, 20, 40}) {
            if (!HeroShape.write(m, t, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
            double[] ground = {0};
            m.blobs(t, new CloudModel.Blobs() {
                @Override
                public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {}

                @Override
                public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                    // the ground dust at its law (GroundDust's size bins); the skirt's sand-size share is the skirt's alone
                    ground[0] += k * dust;
                }
            });
            double rg = out[13 * 4 + 3], hg = out[14 * 4], kg = out[14 * 4 + 1];
            if (ground[0] > 0) assertEquals(ground[0], kg * HeroShape.SKIRT_VOLUME * rg * rg * hg, 1e-3 * ground[0], "ground " + t);
            double rs = out[23], hs = out[24], ks = out[25], tau = 0;
            if (ks > 0) {
                double y = 2 / hs, dx = rs / 400;
                for (double x = -rs; x <= rs; x += dx) {
                    double d = HeroShape.skirtDistance(Math.abs(x) / rs, y);
                    if (d < 1) tau += ks * (1 - d * d) * dx;
                }
            }
            peak = Math.max(peak, tau);
            if (t >= 2 && t <= 16) assertTrue(tau > 0.3 && tau < 0.7, "skirt foot τ at " + t + " s: " + tau);
            System.out.printf(Locale.ROOT, "t=%4.0f skirt R %.1f H %.1f foot τ %.2f | ground R %.1f H %.1f σ %.5f%n", t, rs, hs, tau, rg, hg, kg);
        }
        assertTrue(peak < 1.0 && peak > 0.2, "skirt foot τ " + peak);
    }

    private static double sq(double x) {
        return x * x;
    }

    /**
     * The cap rolls up by its own vortex's turn, ln(R/R0)/(α·b) of the model's radius, over its fuel ball's burning: smoothly, a
     * tick at a time, and never back. A turn by ln(z/z0) of the centre's height (R = αz, not this model's R = R0 + αΔz) rolled a
     * Grad or Lancet cap up in a tick inside its glow; tied to the rise to the apex (π/N), a cap stayed a ball for minutes.
     */
    @Test
    void capRollsUpOverItsBurning() {
        double b = CloudModel.ALPHA * (1 - HeroShape.RING * HeroShape.TORUS_MAX);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET, WeaponType.LOITER}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
            double rolled = Double.NaN, last = 0;
            for (double t = 0; t <= 60; t += 0.05) {
                double torus = HeroShape.torus(m, t);
                double u = Math.min(1, Math.log(m.radius(t) / m.radius(0)) / b / HeroShape.ROLLED);
                assertEquals(HeroShape.TORUS_MAX * u * u * (3 - 2 * u), torus, 1e-9, w + " the vortex law at " + t);
                assertTrue(torus >= last - 1e-9 && torus - last < 0.1, w + " a tick's step at " + t + ": " + (torus - last));
                if (Double.isNaN(rolled) && torus >= 0.95 * HeroShape.TORUS_MAX) rolled = t;
                last = torus;
            }
            System.out.printf(java.util.Locale.ROOT, "ROLLUP %s rolled %.2f s, burning %.2f s%n", w, rolled, m.burnSeconds);
            assertTrue(rolled > 0.3 * m.burnSeconds && rolled < 2 * m.burnSeconds + 1, w + " rolls up over its burning: " + rolled);
        }
    }

    /** The cap profile's volume falls continuously from the plateau ball (3.88 R³) as the ring rolls up. */
    @Test
    void ballVolumeIsThePlateau() {
        assertEquals(3.884, HeroShape.capVolume(0), 0.04);
        double last = HeroShape.capVolume(0);
        for (int k = 1; k <= 10; k++) {
            double v = HeroShape.capVolume(k / 10.0);
            assertTrue(Math.abs(v - last) < 0.15, "continuous " + k);
            last = v;
        }
    }

    /** hero.glsl's soot and dust constants are the Java matter's ({@link SmokeGrid#SOOT_W}, {@code SOOT_G}, {@code DUST_G}), its skirt bound the superellipsoid's. */
    @Test
    void shaderMatterIsTheJavaMatter() throws java.io.IOException {
        String glsl;
        try (var in = HeroShapeTest.class.getResourceAsStream("/assets/incoming/shaders/include/hero.glsl")) {
            glsl = new String(java.util.Objects.requireNonNull(in).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        var c = new java.util.HashMap<String, Double>();
        var m = java.util.regex.Pattern.compile("const\\s+float\\s+((?:SMOKE|HERO)_\\w+)\\s*=\\s*([-0-9.eE]+)\\s*;").matcher(glsl);
        while (m.find()) c.put(m.group(1), Double.parseDouble(m.group(2)));
        assertEquals(SmokeGrid.SOOT_W, c.get("SMOKE_SOOT_W"), 1e-6);
        assertEquals(SmokeGrid.SOOT_G, c.get("SMOKE_SOOT_G"), 1e-6);
        assertEquals(SmokeGrid.DUST_G, c.get("SMOKE_DUST_G"), 1e-6);
    }
}
