package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.client.nuclear.GlslFunction;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fire plumes as plume rows ({@link PlumeShape}, {@code hero.glsl} plumeSmooth/plumeAt, built by {@link FireSmoke#knots}): the
 * volume draws the Briggs plume's own matter, one continuous column (22.10 complaint: as puffs, fuel-pool smoke from 1–3 km was
 * a chain of separate clumps; the axis optical depth here follows the law at 39 stations, knots and between). A Shahed-136 crater-fuel plume (2.2 MW) in a 3 m/s day wind (class D) and a 1 m/s
 * evening calm (class F, where the axis climbs steeply near the source).
 */
class FirePlumeRowTest {
    record Case(String name, double u, double stability) {}

    static final Case[] CASES = {new Case("day 3 m/s D", 3, Stability.D), new Case("evening 1 m/s F", 1, Stability.F)};

    static FireSmoke.Fuel fuel() {
        BlastSource source = BlastSource.of(WeaponType.DRONE, false);
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 0, 0.15, (int) Stability.D, 0.5);
        CloudModel model = new CloudModel(source, air, BlastTarget.of(GroundMaterial.DIRT, source.chargeKg(), 0), 0, GroundDust.Ground.uniform(0, 1));
        FuelPool pool = model.pool;
        return new FireSmoke.Fuel(pool.watts(), pool.area(), pool.fuel().sootYield / pool.fuel().heatJPerKg);
    }

    static FirePlume law(FireSmoke.Fuel f, Case c) {
        return new FirePlume(f.watts(), Math.sqrt(f.area() / Math.PI), f.sootPerJoule(), c.u, c.stability);
    }

    /** The plume row of a steady source (source at the origin, wind toward +x), smoke edges from/to. */
    static float[] row(FireSmoke.Fuel f, Case c, double far, double from, java.util.function.DoubleUnaryOperator blocks) {
        int n = PlumeShape.KNOTS;
        double[] rise = new double[n], sy = new double[n], sz = new double[n], lambda = new double[n];
        FirePlume p = law(f, c);
        assertTrue(FireSmoke.knots(f, c.u, c.stability, far, p.size, blocks, x -> 1, rise, sy, sz, lambda));
        float[] t = new float[HeroShape.TEXELS * 4];
        assertTrue(PlumeShape.write(0, 0, 0, 1, 0, far, rise, sy, sz, lambda, from, far, 8, 0, t, 0));
        return t;
    }

    /** Extinction integrated over the vertical cross-section plane at downwind x (m²·1/m: the extinction per metre of path). */
    static double section(float[] t, double x, double rise, double s) {
        double sum = 0, h = s / 12;
        for (double c = -6 * s; c <= 6 * s; c += h)
            for (double y = rise - 12 * s; y <= rise + 12 * s; y += h) sum += PlumeShape.extinction(t, 0, x, y, c) * h * h;
        return sum;
    }

    /** Every metre of path carries the law's soot, ṁ/u at its extinction, near the steep source and far downwind alike. */
    @Test
    void eachMetreOfPathCarriesTheLawsMatter() {
        FireSmoke.Fuel f = fuel();
        for (Case c : CASES) {
            FirePlume p = law(f, c);
            double far = p.visible(FireSmoke.REACH), lambda = CloudModel.SOOT_K * p.sootPerMetre();
            float[] t = row(f, c, far, 0, x -> 1);
            for (double share : new double[]{0.02, 0.05, 0.13, 0.3, 0.5, 0.8}) {
                double x = share * far, s = Math.max(p.sigmaY(x), p.sigmaZ(x));
                double got = section(t, x, p.rise(x), Math.max(s, p.size));
                System.out.printf(Locale.ROOT, "%s x %.0f m: section %.4f law %.4f%n", c.name, x, got, lambda);
                assertEquals(lambda, got, 0.03 * lambda, c.name + " matter per metre at " + x + " m");
            }
        }
    }

    /**
     * Optical depth through the axis (the geometric mean of a crosswind and a vertical ray, the law's √(σ_y σ_z)) within ±20 % of
     * {@link FirePlume#tau} wherever the axis climbs no steeper than 45°, at knots and between them, short of the soft front.
     */
    @Test
    void axisOpticalDepthFollowsTheLaw() {
        FireSmoke.Fuel f = fuel();
        for (Case c : CASES) {
            FirePlume p = law(f, c);
            double far = p.visible(FireSmoke.REACH);
            float[] t = row(f, c, far, 0, x -> 1);
            int checked = 0;
            for (int i = 1; i < 40; i++) {
                double x = far * i / 40.0;
                double dx = 0.5, slope = (p.rise(x + dx) - p.rise(Math.max(x - dx, 0))) / (2 * dx);
                if (slope > 1) continue;
                double h = p.rise(x), s = Math.max(p.sigmaY(x), p.sigmaZ(x)), step = s / 40, across = 0, up = 0;
                // the front (the smoke's reach, soft over σ_y as a real plume front) is the window's, not the law's axis
                if (x > far - 2 * Math.max(p.sigmaY(x), 1)) continue;
                for (double c2 = -8 * s; c2 <= 8 * s; c2 += step) across += PlumeShape.extinction(t, 0, x, h, c2) * step;
                for (double y = h - 8 * s; y <= h + 8 * s; y += step) up += PlumeShape.extinction(t, 0, x, y, 0) * step;
                double drawn = Math.sqrt(across * up), lawTau = p.tau(x);
                System.out.printf(Locale.ROOT, "%s x %.0f m: axis τ %.4f law %.4f (%.0f %%)%n", c.name, x, drawn, lawTau, 100 * drawn / lawTau);
                assertEquals(lawTau, drawn, 0.2 * lawTau, String.format(Locale.ROOT, "%s at %.0f m: axis τ %.4f against the law's %.4f", c.name, x, drawn,
                        lawTau));
                checked++;
            }
            assertTrue(checked > 20, c.name + ": most of the path checked");
        }
    }

    /** A put-out source's last smoke moves off with the wind: its edge where the wind carried it, never stepping at a knot. */
    @Test
    void smokeOfAFireThatWentOutLeavesSmoothly() {
        FireSmoke.Fuel f = fuel();
        Case c = CASES[0];
        FirePlume p = law(f, c);
        double far = p.visible(FireSmoke.REACH), lambda = CloudModel.SOOT_K * p.sootPerMetre(), probe = 0.3 * far, prevEdge = -1, prevProbe = -1;
        for (double ago = 0; ago < 0.6 * far / c.u; ago += 0.5) {
            double gone = c.u * ago;
            float[] t = row(f, c, far, gone, x -> x < gone ? 0 : 1);
            // the edge: where the section reaches half the law's matter
            double lo = 0, hi = far;
            for (int it = 0; it < 30; it++) {
                double m = 0.5 * (lo + hi), s = Math.max(Math.max(p.sigmaY(m), p.sigmaZ(m)), p.size);
                if (section(t, m, p.rise(m), s) < 0.5 * lambda) lo = m;
                else hi = m;
            }
            double edge = 0.5 * (lo + hi), sy = Math.max(p.sigmaY(edge), 1);
            if (ago > 0) assertEquals(gone, edge, 0.5 * sy + 1, "edge at " + ago + " s");
            if (prevEdge >= 0) assertTrue(edge >= prevEdge - 1e-6, "the edge moves only with the wind");
            prevEdge = edge;
            // a station ahead of the edge keeps the law's matter until the edge reaches it (no thinning ramp between knots)
            double s = Math.max(Math.max(p.sigmaY(probe), p.sigmaZ(probe)), p.size), at = section(t, probe, p.rise(probe), s);
            if (gone < probe - 3 * Math.max(p.sigmaY(probe), 1)) assertEquals(lambda, at, 0.03 * lambda, "ahead of the edge at " + ago + " s");
            if (prevProbe >= 0) assertTrue(Math.abs(at - prevProbe) < 0.1 * lambda, "no step at the station at " + ago + " s");
            prevProbe = at;
        }
    }

    /** Mean of hero.glsl heroErode(b, n, 0.5) over n uniform in 0..1, from the shader's own function. */
    static double eroded(GlslFunction erode, double b) {
        if (b <= 0) return 0;
        Map<String, Double> a = new HashMap<>();
        double sum = 0;
        int k = 64;
        for (int i = 0; i < k; i++) {
            a.put("base", b);
            a.put("n", (i + 0.5) / k);
            a.put("e", 0.5);
            sum += erode.call(a);
        }
        return sum / k;
    }

    /**
     * The billows keep the matter: the erosion's mean over a Gaussian cross-section is hero.glsl's HERO_KEEP_SECTION (plumes and
     * capsule bodies divide by it) and over a Gaussian ball HERO_KEEP_BALL (capsule ends), from the shader's own heroErode.
     */
    @Test
    void billowsKeepTheMatter() throws Exception {
        String src = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/hero.glsl")).replaceAll("//[^\n]*", "");
        GlslFunction erode = GlslFunction.parse(src, "heroErode");
        int table = 200;
        double[] mean = new double[table + 1];
        for (int i = 0; i <= table; i++) mean[i] = eroded(erode, (double) i / table);
        double section = 0, ball = 0, ballW = 0;
        for (int i = 1; i <= table; i++) {
            double b = (i - 0.5) / table, m = 0.5 * (mean[i - 1] + mean[i]), rr = Math.sqrt(2 * Math.log(1 / b));
            section += m / b / table;
            ball += m * rr / b / table;
            ballW += rr / table;
        }
        ball /= ballW;
        assertEquals(section, constant(src, "HERO_KEEP_SECTION"), 0.005, "HERO_KEEP_SECTION against heroErode's mean over a Gaussian section");
        assertEquals(ball, constant(src, "HERO_KEEP_BALL"), 0.005, "HERO_KEEP_BALL against heroErode's mean over a Gaussian ball");
    }

    static double constant(String src, String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(name + " = ([0-9.]+)").matcher(src);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }
}
