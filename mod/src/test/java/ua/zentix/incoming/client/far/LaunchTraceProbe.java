package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.LaunchCloud;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code LAUNCH_TRACE=<dir>}: CPU-traced frames of launch clouds as the puff plan draws them (the planned squares with their
 * baked alpha, {@link SmokeFillTest.Screen}): a 40-rocket Grad salvo and one Shahed-136 booster launch, seen across the
 * launch axis from 150 m and 500 m at the given ages. Sky above the horizon, ground below, both behind the smoke; the
 * smoke is drawn by transmittance only (no sun). Self-contained so the same file runs on the base tree (launch-report §6).
 */
class LaunchTraceProbe {
    static List<SmokeGrid.Source> launch(WeaponType w, double now, double age) {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        var motor = ua.zentix.incoming.client.ClientWeaponSpec.of(w).airframe(false).far().stage(ua.zentix.incoming.entity.FlightPhase.BOOST).motor();
        boolean grad = w == WeaponType.ROCKET;
        int n = grad ? 40 : 1;
        double deg = grad ? 45 : 15, accel = grad ? 300 : 20, burn = grad ? 1.9 : 2.5, h0 = grad ? 2.5 : 2;
        double sin = Math.sin(Math.toRadians(deg)), cos = Math.cos(Math.toRadians(deg));
        List<LaunchCloud> clouds = new ArrayList<>();
        // the first rocket leaves at now − age; the ripple follows every 0.5 s
        for (int i = 0; i < n; i++) {
            double born = now - age + 0.5 * i;
            if (born > now) break;
            var c = new LaunchCloud(air, 0, 1, 0.6f, 0.53f, 0.45f, born);
            for (double t = 0; t < burn && born + t <= now; t += 0.05) {
                double d = 0.5 * accel * t * t;
                if (!c.feed(motor, 0.05, born + t, d * cos, h0 + d * sin, 0.15 * (i % 8), -cos, -sin, 0) && t > 0.2) break;
            }
            clouds.add(c);
        }
        while (LaunchCloud.settle(clouds, Double.POSITIVE_INFINITY) != null) {}
        return new ArrayList<>(clouds);
    }

    @Test
    void frames() throws java.io.IOException {
        String dir = SmokeJitterTest.env("LAUNCH_TRACE");
        Assumptions.assumeTrue(dir != null);
        int w = 480, h = 270;
        for (WeaponType weapon : new WeaponType[]{WeaponType.ROCKET, WeaponType.DRONE}) for (int dist : new int[]{150, 500}) {
            for (double age : new double[]{1, 3, 6, 10, 20, 40, 60, 120}) {
                double now = 200;
                List<SmokeGrid.Source> sources = launch(weapon, now, age);
                double up = dist <= 200 ? 12 : 25;
                Vec3 eye = new Vec3(0, up, -dist), aim = new Vec3(0, 0.55 * dist * 0.3 + 2, 0);
                FarView view = SmokeFillTest.view(eye, new Vector3f((float) (aim.x - eye.x), (float) (aim.y - eye.y), (float) (aim.z - eye.z)));
                SmokePreparation prep = new SmokePreparation();
                SmokePuffs.resetBudget();
                FarFlightView.reset();
                SmokeFillTest.Screen screen = null;
                for (int k = -30; k <= 0; k++) {
                    double seconds = now + k / 60.0;
                    SmokeFillTest.Screen s = new SmokeFillTest.Screen(view);
                    FarFlightView.budget();
                    Vec3 e = view.camera();
                    ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, e.x, e.y, e.z, b -> true,
                            (src, at) -> SmokePuffs.sink(view, s, src, at), System::nanoTime);
                    SmokePuffs.flush();
                    screen = s;
                }
                java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
                Vector3f f = view.forward(), l = view.left(), u0 = view.up();
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    double u = -SmokeFillTest.W + (x + 0.5) * 2 * SmokeFillTest.W / w, v = SmokeFillTest.H - (y + 0.5) * 2 * SmokeFillTest.H / h;
                    double dx = f.x + u * l.x + v * u0.x, dy = f.y + u * l.y + v * u0.y, dz = f.z + u * l.z + v * u0.z;
                    double t = screen.texturedTransmittanceRay(dx, dy, dz);
                    boolean ground = dy < 0;
                    double br = ground ? 0.33 : 0.60, bg = ground ? 0.40 : 0.72, bb = ground ? 0.24 : 0.88;
                    int r = (int) (255 * (br * t + 0.80 * (1 - t))), g = (int) (255 * (bg * t + 0.76 * (1 - t))), b = (int) (255 * (bb * t + 0.70 * (1 - t)));
                    im.setRGB(x, y, r << 16 | g << 8 | b);
                }
                var g = im.createGraphics();
                g.setColor(java.awt.Color.BLACK);
                g.drawString(String.format(Locale.ROOT, "%s %d m +%.0f s", weapon == WeaponType.ROCKET ? "Grad x40" : "Shahed-136", dist, age), 4, 12);
                g.dispose();
                java.io.File out = new java.io.File(dir);
                out.mkdirs();
                javax.imageio.ImageIO.write(im, "png", new java.io.File(out, String.format(Locale.ROOT, "%s_%dm_%03ds.png",
                        weapon == WeaponType.ROCKET ? "grad" : "shahed", dist, (int) age)));
            }
        }
        SmokePuffs.resetBudget();
        FarFlightView.reset();
    }
}
