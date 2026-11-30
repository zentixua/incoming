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
                        new FarView.Sun(0, 1, 0, 0.8f));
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

    static double lstar(double y) {
        return y > 0.008856 ? 116 * Math.cbrt(y) - 16 : 903.3 * y;
    }
}
