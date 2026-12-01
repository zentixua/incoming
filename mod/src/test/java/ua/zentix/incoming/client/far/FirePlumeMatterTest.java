package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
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
 * fullvol fire plumes draw the fire law's smoke: a Shahed-136 crater-fuel plume (2.2 MW, 120 s, wind 3 m/s) laid into matter
 * rows, its optical depth across the axis as the volume draws it on average over its billows ({@code hero.glsl} matterAt: each
 * capsule eroded against its own peak, {@code heroErode} read from the shader) against the law's capsules. Eroded against the
 * row's largest peak, the bent part drew 27 % and 6 % of the law 60 and 120 m downwind.
 */
class FirePlumeMatterTest {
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

    @Test
    void plumeDrawsTheLawsOpticalDepth() throws Exception {
        String src = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/hero.glsl")).replaceAll("//[^\n]*", "");
        GlslFunction erode = GlslFunction.parse(src, "heroErode");
        // the erosion's mean, tabulated (b on 0..1)
        int table = 200;
        double[] mean = new double[table + 1];
        for (int i = 0; i <= table; i++) mean[i] = eroded(erode, (double) i / table);

        BlastSource source = BlastSource.of(WeaponType.DRONE, false);
        double u = 3, stab = Stability.D, age = 120;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, u, 0, 0.15, (int) stab, 0.5);
        CloudModel model = new CloudModel(source, air, BlastTarget.of(GroundMaterial.DIRT, source.chargeKg(), 0), 0, GroundDust.Ground.uniform(0, 1));
        FuelPool pool = model.pool;
        double sootPerJ = pool.fuel().sootYield / pool.fuel().heatJPerKg;
        FireSmoke.Fuel fuel = new FireSmoke.Fuel(pool.watts(), pool.area(), sootPerJ);
        FirePlume plume = new FirePlume(pool.watts(), Math.sqrt(pool.area() / Math.PI), sootPerJ, u, stab);
        double far = Math.min(plume.visible(FireSmoke.REACH), u * age);
        MatterRows.Capture c = new MatterRows.Capture(MatterRowsTest.source(0));
        c.begin();
        FireSmoke.lay(fuel, 0, 0, 0, 1, 0, u, stab, far, plume.size, p -> 1, p -> 1, c);
        double[] bins = new double[10 * 12];
        int nb = Math.min(10, c.n);
        MatterRows.bin(c, nb, bins, 0);
        float[] row = new float[2 * 16 * 4];
        MatterRows.writeRow(row, 0, bins, 0, 5, Vec3.ZERO, c);
        MatterRows.writeRow(row, 64, bins, 5, nb - 5, Vec3.ZERO, c);
        // soot at the law's extinction: the capsules' sum is the plume's soot × CloudModel.SOOT_K
        double soot = 0, ext = 0;
        for (int i = 0; i < c.n; i++) { soot += c.c[i * 12 + 8]; ext += c.c[i * 12 + 7]; }
        assertEquals(soot, ext, 1e-9 * ext, "a fire plume is soot only");
        // the shader's keeps: the erosion's mean over a Gaussian cross-section (area ∝ db/b at level b) and a Gaussian ball
        // (volume ∝ r db/b, r = √(2 ln 1/b))
        double section = 0, ball = 0, ballW = 0;
        for (int i = 1; i <= table; i++) {
            double b = (i - 0.5) / table, m = 0.5 * (mean[i - 1] + mean[i]), rr = Math.sqrt(2 * Math.log(1 / b));
            section += m / b / table;
            ball += m * rr / b / table;
            ballW += rr / table;
        }
        ball /= ballW;
        double keepSection = constant(src, "HERO_KEEP_SECTION"), keepBall = constant(src, "HERO_KEEP_BALL");
        assertEquals(section, keepSection, 0.005, "hero.glsl HERO_KEEP_SECTION against heroErode's mean over a Gaussian section");
        assertEquals(ball, keepBall, 0.005, "hero.glsl HERO_KEEP_BALL against heroErode's mean over a Gaussian ball");
        // each capsule's matter as drawn (its mean over the noise) against the law's, and the optical depth on the plume's axis at
        // each capsule's station (a crosswind ray), the law's smooth capsules against the drawn mean
        for (int r = 0; r < 2; r++) {
            for (int j = 0; j < 5; j++) {
                int ta = r * 64 + MatterRows.CAPSULE_TEXELS[2 * j] * 4, tb = r * 64 + MatterRows.CAPSULE_TEXELS[2 * j + 1] * 4;
                double pk = row[tb + 3];
                if (!(pk > 0)) continue;
                double sg = row[ta + 3], ax = row[tb], ay = row[tb + 1], az = row[tb + 2], a = Math.sqrt(ax * ax + ay * ay + az * az);
                double body = 2 * a, ends = Math.sqrt(2 * Math.PI) * sg, keep = (body * keepSection + ends * keepBall) / (body + ends);
                double h = Math.max(sg / 6, 0.4), reach = 5 * sg, law = 0, drawn = 0;
                for (double x = -Math.abs(ax) - reach; x <= Math.abs(ax) + reach; x += h)
                    for (double y = -Math.abs(ay) - reach; y <= Math.abs(ay) + reach; y += h)
                        for (double z = -Math.abs(az) - reach; z <= Math.abs(az) + reach; z += h) {
                            double g = gauss(x, y, z, ax, ay, az, sg);
                            law += pk * g;
                            drawn += pk * lookup(mean, g) / keep;
                        }
                double mass = drawn / law;
                // axis: a crosswind (z) ray through the capsule's centre, every capsule of the plume
                double x0 = row[ta], y0 = row[ta + 1], lawAxis = 0, drawnAxis = 0;
                for (double z = -150; z <= 150; z += 0.1) {
                    for (int q = 0; q < 2; q++) {
                        for (int i = 0; i < 5; i++) {
                            int qa = q * 64 + MatterRows.CAPSULE_TEXELS[2 * i] * 4, qb = q * 64 + MatterRows.CAPSULE_TEXELS[2 * i + 1] * 4;
                            double qk = row[qb + 3];
                            if (!(qk > 0)) continue;
                            double qx = row[qb], qy = row[qb + 1], qz = row[qb + 2], qs = row[qa + 3], ql = Math.sqrt(qx * qx + qy * qy + qz * qz);
                            double g = gauss(x0 - row[qa], y0 - row[qa + 1], z - row[qa + 2], qx, qy, qz, qs);
                            double qkeep = (2 * ql * keepSection + Math.sqrt(2 * Math.PI) * qs * keepBall) / (2 * ql + Math.sqrt(2 * Math.PI) * qs);
                            lawAxis += qk * g * 0.1;
                            drawnAxis += qk * lookup(mean, g) / qkeep * 0.1;
                        }
                    }
                }
                double axis = drawnAxis / lawAxis;
                System.out.printf(Locale.ROOT, "capsule %d.%d at %.0f m downwind, %.0f m up: matter %.1f %%, axis tau law %.3f drawn %.3f (%.0f %%)%n", r, j,
                        x0, y0, 100 * mass, lawAxis, drawnAxis, 100 * axis);
                assertEquals(1, mass, 0.03, String.format(Locale.ROOT, "capsule %d.%d at %.0f m: matter", r, j, x0));
                assertTrue(axis > 0.95, String.format(Locale.ROOT, "capsule %d.%d at %.0f m: axis %.0f %% of the law", r, j, x0, 100 * axis));
            }
        }
    }

    static double constant(String src, String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(name + " = ([0-9.]+)").matcher(src);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }

    /** A capsule's profile at p (relative to its centre): Gaussian of σ around the segment ±a. */
    static double gauss(double px, double py, double pz, double ax, double ay, double az, double sg) {
        double l2 = ax * ax + ay * ay + az * az, t = l2 > 1e-6 ? Math.clamp((px * ax + py * ay + pz * az) / l2, -1, 1) : 0;
        double dx = px - ax * t, dy = py - ay * t, dz = pz - az * t;
        return Math.exp(-Math.min((dx * dx + dy * dy + dz * dz) / (2 * sg * sg), 30));
    }

    static double lookup(double[] mean, double g) {
        int table = mean.length - 1;
        double f = g * table;
        int lo = (int) Math.floor(f);
        return lo >= table ? mean[table] : mean[lo] + (mean[lo + 1] - mean[lo]) * (f - lo);
    }
}
