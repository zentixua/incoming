package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

/**
 * Light of the drawn skirt and column (strike-smoke review, shape round 3): the production plan of one strike at noon (sun
 * overhead, direct share 0.8 as {@code FxLayer.sunLight}), every drawn puff's vertex colour, shade exponent and sun share
 * ({@code sixSun}), summed by alpha in height bands and inside/outside the column's radius. The shader's sixway light at a
 * map value of 1 is 0.8·sun + 0.2 (diffuse): a puff with sun 0 shows a fifth of its thick-layer colour. {@code SKIRT_LIGHT=1}.
 */
class SkirtLightProbe {
    static final class Lit extends SmokeFillTest.Screen {
        final double[][] sum = new double[2 * 8][6];
        final double eyeY, column;

        Lit(FarView view, double eyeY, double column) {
            super(view);
            this.eyeY = eyeY;
            this.column = column;
        }

        void add(double dx, double dy, double dz, float shade, float r, float g, float b, float a, float sun) {
            double y = dy + eyeY, rad = Math.hypot(dx - view.camera().x * 0 - 0, 0);
            Vec3 c = view.camera();
            double wx = c.x + dx, wz = c.z + dz;
            int band = y < 3 ? 0 : y < 6 ? 1 : y < 10 ? 2 : y < 15 ? 3 : y < 25 ? 4 : y < 40 ? 5 : y < 70 ? 6 : 7;
            int out = Math.hypot(wx, wz) > column ? 1 : 0;
            double[] s = sum[band * 2 + out];
            s[0] += a;
            s[1] += a * r;
            s[2] += a * g;
            s[3] += a * b;
            s[4] += a * sun;
            s[5] += a * shade;
        }

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a, float sun, float blur) {
            add(dx, dy, dz, shade, r, g, b, a, sun);
            super.puff6(dx, dy, dz, halfA, halfB, sprite, mix, shade, r, g, b, a);
        }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix,
                              float shade, float r, float g, float b, float a, float sun, float blur) {
            add(dx, dy, dz, shade, r, g, b, a, sun);
            super.puff6Flat(dx, dy, dz, halfA, halfB, soft, angle, sprite, mix, shade, r, g, b, a);
        }
    }

    @Test
    void probe() {
        Assumptions.assumeTrue(System.getenv("SKIRT_LIGHT") != null);
        String[] bands = {"0-3", "3-6", "6-10", "10-15", "15-25", "25-40", "40-70", "70+"};
        for (WeaponType weapon : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            for (double t : new double[]{5, 10, 20, 40, 60}) {
                double now = 1000, d = 150, up = 25;
                ShapeRenderProbe.Shot shot = new ShapeRenderProbe.Shot(weapon, now - t);
                double top = shot.model.height(t) + 1.2 * shot.model.radius(t), half = Math.toRadians(35);
                double foot = Math.atan2(-up, d), crown = Math.atan2(top - up, d), pitch = Math.min(0.5 * (foot + crown), foot + 0.85 * half);
                Vec3 eye = new Vec3(0, up, -d);
                FarView base = SmokeFillTest.view(eye, new Vector3f(0, (float) Math.tan(pitch), 1));
                FarView view = new FarView(base.camera(), base.forward(), base.left(), base.up(), base.partial(), base.far(), base.pixel(), base.edge(),
                        base.ambient(), base.exposure(), base.sky(), base.range(), base.world(), base.clouds(), base.rain(), base.air(),
                        sun());
                double column = 1.5 * shot.model.sigmaH(t);
                Lit screen = null;
                SmokePuffs.resetBudget();
                FarFlightView.reset();
                for (int frame = 0; frame < 3; frame++) {
                    screen = new Lit(view, up, column);
                    FarFlightView.budget();
                    shot.emit(now, SmokePuffs.sink(view, screen, shot, now));
                    SmokePuffs.flush();
                }
                System.out.printf(Locale.ROOT, "LIGHT %s %3.0f s (column radius %.0f m)%n", weapon.name().toLowerCase(Locale.ROOT), t, column);
                for (int k = 0; k < 16; k++) {
                    double[] s = screen.sum[k];
                    if (s[0] < 0.05) continue;
                    double sun = s[4] / s[0], lin = Math.pow(s[2] / s[0], 2.2) * (0.8 * sun + 0.2);
                    System.out.printf(Locale.ROOT, "  %-6s m %s: alpha %6.1f, vertex rgb %.2f %.2f %.2f, sun %.2f, shade %.2f -> green lit %.3f (L* %.0f)%n",
                            bands[k / 2], k % 2 == 0 ? "in " : "out", s[0], s[1] / s[0], s[2] / s[0], s[3] / s[0], sun, s[5] / s[0], lin, lstar(lin));
                }
            }
        }
        SmokePuffs.resetBudget();
        FarFlightView.reset();
    }

    /** The sun: {@code SKIRT_SUN} "x,y,z" (toward the sun), default overhead (day time 6000). */
    static FarView.Sun sun() {
        String e = System.getenv("SKIRT_SUN");
        if (e == null) return new FarView.Sun(0, 1, 0, 0.8f);
        String[] v = e.split(",");
        double x = Double.parseDouble(v[0]), y = Double.parseDouble(v[1]), z = Double.parseDouble(v[2]), n = Math.sqrt(x * x + y * y + z * z);
        return new FarView.Sun((float) (x / n), (float) (y / n), (float) (z / n), 0.8f);
    }

    /** The model's own Gaussians below 15 m outside the column radius, by kind ({@code SKIRT_LIGHT=1}): what stands in front of the skirt. */
    @Test
    void lowMatter() {
        Assumptions.assumeTrue(System.getenv("SKIRT_LIGHT") != null);
        for (double t : new double[]{5, 10, 20}) {
            ShapeRenderProbe.Shot shot = new ShapeRenderProbe.Shot(WeaponType.DRONE, 0);
            double column = 1.5 * shot.model.sigmaH(t);
            double[][] sum = new double[5][3];
            String[] kinds = {"cap blob", "stem piece", "ground dust", "crushed skirt", "tube"};
            shot.model.blobs(t, new ua.zentix.incoming.client.fx.smoke.CloudModel.Blobs() {
                void add(int k, double x, double y, double z, double soot, double dust) {
                    if (y > 15 || Math.hypot(x, z) <= column) return;
                    sum[k][0]++;
                    sum[k][1] += soot;
                    sum[k][2] += dust;
                }
                public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) { add(0, x, y, z, soot, dust); }
                public void ground(double x, double y, double z, double sh, double sv, double dust, double k) { add(2, x, y, z, 0, dust); }
                public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) { add(3, x, y, z, 0, dust); }
                public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                                 double sootB, double dustB, double k, double rise) {
                    add(1, ax, ay, az, sootA, dustA);
                    System.out.printf(Locale.ROOT, "  stem piece %.0f-%.0f m at x %.0f..%.0f, sigma %.1f-%.1f, soot %.3f dust %.3f kg/m%n", ay, by, ax, bx, sa, sb, sootA, dustA);
                }
                public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) { add(4, ax, ay, az, 0, dA); }
            });
            System.out.printf(Locale.ROOT, "LOW %.0f s (column %.0f m, cap sigma-h %.1f m, height %.0f m):%n", t, column, shot.model.sigmaH(t), shot.model.height(t));
            for (int k = 0; k < 5; k++) if (sum[k][0] > 0) System.out.printf(Locale.ROOT, "  %-13s n %.0f soot %.3f dust %.3f%n", kinds[k], sum[k][0], sum[k][1], sum[k][2]);
        }
    }

    static double lstar(double y) {
        return y > 0.008856 ? 116 * Math.cbrt(y) - 16 : 903.3 * y;
    }
}
