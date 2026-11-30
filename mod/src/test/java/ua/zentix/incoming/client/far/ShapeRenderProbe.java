package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.Locale;

/**
 * The drawn silhouette of one strike cloud against its matter (strike-smoke review, shape round): the production puff path
 * (FarBlasts' sinks: stem as one soot-and-dust tube) planned as in the game, its squares ray-traced with their baked alpha
 * ({@link SmokeFillTest.Screen}), beside the matter's own transmittance along the same rays. Both measured by the footage
 * probe (edge at opacity 0.05): height over widest body row, widths at 0.1…0.75, neck, foot, and the opacity of the column
 * core (0.15–0.40 of the height) against the cap core (0.70–0.90). {@code SHAPE_RENDER=1}; PNGs into {@code SHAPE_RENDER_DIR}.
 */
class ShapeRenderProbe {
    static final CloudModel.Air AIR = air();

    /** Pasquill D, 3 m/s across the view; {@code SHAPE_WIND} "speed,class" sets the game run's air (shape-report round 6). */
    static CloudModel.Air air() {
        String e = System.getenv("SHAPE_WIND");
        if (e == null) return new CloudModel.Air(Stability.STANDARD_N, 3, 0, 0.15, (int) Stability.D, 0.5);
        String[] v = e.split(",");
        int c = Integer.parseInt(v[1]);
        return new CloudModel.Air(Stability.brunt(c), Double.parseDouble(v[0]), 0, Stability.alpha(c), c, 0.5);
    }

    /** One strike into dirt at the origin, emitting as {@code FarBlasts.Event.emit} does (stem with its soot in one tube). */
    static final class Shot implements SmokeGrid.Source {
        final CloudModel model;
        final float dustR, dustG, dustB, matterR, matterG, matterB;
        final double born;
        final FarBlasts.StemRow stemRow = new FarBlasts.StemRow();
        final float clodR, clodG, clodB;
        final double curtainK;
        final ua.zentix.incoming.client.fx.smoke.Ejecta curtain;

        Shot(WeaponType weapon, double born) {
            BlastSource source = BlastSource.of(weapon, false);
            BlastTarget target = BlastTarget.of(GroundMaterial.DIRT, source.chargeKg(), 0);
            model = new CloudModel(source, AIR, target, 0, GroundDust.Ground.uniform(0, 1));
            this.born = born;
            float[] dust = FarBlasts.dustColour(GroundMaterial.DIRT);
            dustR = SmokeGrid.dustAlbedo(dust[0]);
            dustG = SmokeGrid.dustAlbedo(dust[1]);
            dustB = SmokeGrid.dustAlbedo(dust[2]);
            BlastTarget.Matter m = target.matter();
            matterR = SmokeGrid.dustAlbedo(m.r);
            matterG = SmokeGrid.dustAlbedo(m.g);
            matterB = SmokeGrid.dustAlbedo(m.b);
            clodR = dustR;
            clodG = dustG;
            clodB = dustB;
            curtain = FarBlasts.curtain(model, source);
            curtainK = curtain == null ? 0 : m.extinction() / SmokeGrid.dustK(clodR, clodG, clodB);
        }

        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            double t = seconds - born;
            if (t < 0 || t >= model.life) return false;
            double growth = puffGrowth(seconds);
            boolean loose = model.target.matter().loose;
            SmokeGrid.Look crush = loose ? SmokeGrid.Look.EJECTA : SmokeGrid.Look.CRUSH;
            double crushFrame = FxAtlas.lifeFrame(crush, model.crushed.life > 0 ? t / model.crushed.life : 0);
            double share = model.capMatterShare(t);
            float cr = FarBlasts.mix(matterR, dustR, share), cg = FarBlasts.mix(matterG, dustG, share), cb = FarBlasts.mix(matterB, dustB, share);
            model.blobs(t, new CloudModel.Blobs() {
                @Override
                public void slot(int id) {
                    out.slot(id);
                }

                @Override
                public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dustKg, double water, double kelvin, double rise) {
                    out.look(SmokeGrid.Look.SMOKE, 0);
                    out.blob(bx, by, bz, sh, sv, soot, dustKg, water, cr, cg, cb, kelvin, rise);
                }

                @Override
                public void ground(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.look(SmokeGrid.Look.SMOKE, 0);
                    out.blob(bx, by, bz, sh, sv, 0, dustKg, 0, dustR, dustG, dustB, kelvin, 0);
                }

                @Override
                public void crushed(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.look(crush, crushFrame);
                    out.blob(bx, by, bz, sh, sv, 0, dustKg, 0, matterR, matterG, matterB, kelvin, 0);
                }

                @Override
                public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb, double massB,
                                 double kelvin, double rise) {
                    stemRow.add(ax, ay, az, sa, 0, massA, bx, by, bz, sb, 0, massB, kelvin, rise);
                }

                // the stem as FarBlasts draws it: one row of puffs
                @Override
                public void stem(double ax, double ay, double az, double sa, double sootA, double massA, double bx, double by, double bz, double sb,
                                 double sootB, double massB, double kelvin, double rise) {
                    stemRow.add(ax, ay, az, sa, sootA, massA, bx, by, bz, sb, sootB, massB, kelvin, rise);
                }
            });
            stemRow.flush(out, 0, 0, 0, dustR, dustG, dustB);
            out.look(SmokeGrid.Look.SMOKE, 0);
            // the ejecta curtain as FarBlasts.Event.emit draws it (its fill shares the frame budget with the cloud)
            if (curtain != null && t < curtain.life) FarBlasts.curtainClubs(curtain, t, 1234, 0, 0, 0, curtainK, clodR, clodG, clodB, out);
            return true;
        }

        @Override
        public double puffGrowth(double seconds) {
            double t = Math.max(0, seconds - born);
            return model.sigmaH(t) / Math.max(model.sigmaH(0), 1e-6);
        }

        @Override
        public long seed() {
            return 1234;
        }

        @Override
        public boolean drawsGlow() {
            return true;
        }

        /** The matter's transmittance along a ray from {@code eye} (unit f): every Gaussian and tube as the sinks draw them. */
        double truth(double t, Vec3 eye, double fx, double fy, double fz, double viewSky) {
            double[] tau = new double[1];
            double kd = SmokeGrid.dustK(dustR, dustG, dustB), km = SmokeGrid.dustK(matterR, matterG, matterB);
            double share = model.capMatterShare(t), kc = SmokeGrid.dustK(FarBlasts.mix(matterR, dustR, (float) share), FarBlasts.mix(matterG, dustG,
                    (float) share), FarBlasts.mix(matterB, dustB, (float) share));
            model.blobs(t, new CloudModel.Blobs() {
                void add(double x, double y, double z, double sh, double sv, double ext, double kelvin) {
                    double smoke = SmokePuffs.smokeShare(true, kelvin, viewSky);
                    if (!(ext > 0) || smoke <= 0) return;
                    double along = SmokePuffs.sightDepth(x - eye.x, y - eye.y, z - eye.z, sh, sv, ext, fx, fy, fz);
                    tau[0] -= Math.log(1 - Math.min(smoke * (1 - Math.exp(-along)), 1 - 1e-12));
                }

                @Override
                public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                    add(x, y, z, sh, sv, CloudModel.SOOT_K * soot + kc * dust, k);
                }

                @Override
                public void ground(double x, double y, double z, double sh, double sv, double dust, double k) {
                    add(x, y, z, sh, sv, kd * dust, k);
                }

                @Override
                public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) {
                    add(x, y, z, sh, sv, km * dust, k);
                }

                @Override
                public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                                 double sootB, double dustB, double k, double rise) {
                    double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                    int n = (int) Math.max(1, Math.ceil(len / (0.5 * Math.min(sa, sb))));
                    for (int i = 0; i < n; i++) {
                        double f = (i + 0.5) / n, s = sa + (sb - sa) * f;
                        add(ax + (bx - ax) * f, ay + (by - ay) * f, az + (bz - az) * f, s, s,
                                (CloudModel.SOOT_K * (sootA + (sootB - sootA) * f) + kd * (dustA + (dustB - dustA) * f)) * len / n, k);
                    }
                }

                @Override
                public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {
                    stem(ax, ay, az, sa, 0, dA, bx, by, bz, sb, 0, dB, k, rise);
                }
            });
            return Math.exp(-tau[0]);
        }
    }

    /**
     * Footage probe on an opacity map a[y][x] (rows top to bottom), ground row g: H, W (widest row above 0.15 H), h/w,
     * w10…w75, neck, foot, skirt width (widest row below 0.06 H) / W, opacity of column core and cap core.
     */
    static double[] measure(double[][] a, int g) {
        int h = a.length, w = a[0].length;
        int[] lo = new int[h], hi = new int[h];
        int top = -1;
        for (int y = 0; y < h; y++) {
            lo[y] = -1;
            for (int x = 0; x < w; x++)
                if (a[y][x] > 0.05) {
                    if (lo[y] < 0) lo[y] = x;
                    hi[y] = x;
                }
            if (lo[y] >= 0 && y <= g && top < 0) top = y;
        }
        if (top < 0) return null;
        int H = g - top;
        if (H < 3) return null;
        int bottom = top;
        for (int y = top; y <= g; y++) if (lo[y] >= 0) bottom = y;
        java.util.function.IntUnaryOperator width = y -> y < 0 || y >= h || lo[y] < 0 ? 0 : hi[y] - lo[y] + 1;
        double W = 0, skirt = 0;
        for (int y = top; y <= g - 0.15 * H; y++) W = Math.max(W, width.applyAsInt(y));
        for (int y = (int) (g - 0.06 * H); y <= g; y++) skirt = Math.max(skirt, width.applyAsInt(y));
        double[] r = new double[13];
        r[0] = H;
        r[1] = W;
        r[2] = H / W;
        double[] f = {0.10, 0.25, 0.50, 0.75};
        for (int k = 0; k < 4; k++) r[3 + k] = width.applyAsInt((int) Math.round(g - f[k] * H)) / W;
        double neck = Double.MAX_VALUE;
        for (int y = (int) (g - 0.6 * H); y <= g - 0.05 * H; y++) neck = Math.min(neck, width.applyAsInt(y) / W);
        r[7] = neck;
        r[8] = (double) (g - bottom) / H;
        r[9] = skirt / W;
        r[10] = core(a, lo, hi, (int) (g - 0.40 * H), (int) (g - 0.15 * H));
        r[11] = core(a, lo, hi, (int) (g - 0.90 * H), (int) (g - 0.70 * H));
        r[12] = r[10] / Math.max(r[11], 1e-9);
        return r;
    }

    private static double core(double[][] a, int[] lo, int[] hi, int y0, int y1) {
        double s = 0;
        int n = 0;
        for (int y = Math.max(0, y0); y <= y1 && y < a.length; y++) {
            if (lo[y] < 0) continue;
            int third = (hi[y] - lo[y]) / 3;
            for (int x = lo[y] + third; x <= hi[y] - third; x++) {
                s += a[y][x];
                n++;
            }
        }
        return n == 0 ? 0 : s / n;
    }

    static String row(String what, double[] r) {
        if (r == null) return what + " none";
        return String.format(Locale.ROOT, "%s H %.0f W %.0f h/w %.2f w10 %.2f w25 %.2f w50 %.2f w75 %.2f neck %.2f foot %.2f skirt %.2f | col %.2f cap %.2f col/cap %.2f",
                what, r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], r[10], r[11], r[12]);
    }

    @Test
    void probe() throws java.io.IOException {
        Assumptions.assumeTrue(System.getenv("SHAPE_RENDER") != null);
        String dir = System.getenv("SHAPE_RENDER_DIR");
        int w = 320, h = 180;
        for (WeaponType weapon : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            for (double d : new double[]{150, 500}) {
                for (double t : new double[]{2, 5, 10, 20, 40, 60, 120, 200}) {
                    double now = 1000;
                    Shot shot = new Shot(weapon, now - t);
                    if (t >= shot.model.life) continue;
                    // the scenario's camera (ClientScenario.matterLook): ground observer near, above the trees far
                    double up = d <= 200 ? 25 : 40, top = shot.model.height(t) + 1.2 * shot.model.radius(t), half = Math.toRadians(35);
                    double foot = Math.atan2(-up, d), crown = Math.atan2(top - up, d), pitch = Math.min(0.5 * (foot + crown), foot + 0.85 * half);
                    Vec3 eye = new Vec3(0, up, -d);
                    FarView view = SmokeFillTest.view(eye, new Vector3f(0, (float) Math.tan(pitch), 1));
                    SmokeFillTest.Screen screen = null;
                    SmokePuffs.resetBudget();
                    FarFlightView.reset();
                    for (int frame = 0; frame < 3; frame++) {
                        screen = new SmokeFillTest.Screen(view);
                        FarFlightView.budget();
                        shot.emit(now, SmokePuffs.sink(view, screen, shot, now));
                        SmokePuffs.flush();
                    }
                    double[][] drawn = new double[h][w], matter = new double[h][w];
                    Vector3f f = view.forward(), l = view.left(), u = view.up();
                    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(2 * w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        double su = -SmokeFillTest.W + (x + 0.5) * 2 * SmokeFillTest.W / w, sv = SmokeFillTest.H - (y + 0.5) * 2 * SmokeFillTest.H / h;
                        double rx = f.x + su * l.x + sv * u.x, ry = f.y + su * l.y + sv * u.y, rz = f.z + su * l.z + sv * u.z, n = Math.sqrt(rx * rx + ry * ry + rz * rz);
                        drawn[y][x] = 1 - screen.texturedTransmittanceRay(rx, ry, rz);
                        matter[y][x] = 1 - shot.truth(t, eye, rx / n, ry / n, rz / n, view.skyLuminance());
                        for (int k = 0; k < 2; k++) {
                            double tr = 1 - (k == 0 ? drawn : matter)[y][x];
                            int r = (int) (255 * (0.60 * tr + 0.30 * (1 - tr))), g = (int) (255 * (0.72 * tr + 0.29 * (1 - tr))), b = (int) (255 * (0.88 * tr + 0.27 * (1 - tr)));
                            im.setRGB(k * w + x, y, r << 16 | g << 8 | b);
                        }
                    }
                    // ground row: the strike point's image row
                    double depth = -eye.y * f.y + d * f.z, vv = (-eye.y * u.y + d * u.z) / depth;
                    int g = (int) Math.round((SmokeFillTest.H - vv) / (2 * SmokeFillTest.H) * h - 0.5);
                    g = Math.min(h - 1, g);
                    String tag = String.format(Locale.ROOT, "%s %4.0f m %4.0f s", weapon.name().toLowerCase(Locale.ROOT), d, t);
                    System.out.println("SHAPE " + row(tag + " drawn ", measure(drawn, g)));
                    System.out.println("SHAPE " + row(tag + " matter", measure(matter, g)));
                    if (dir != null) {
                        new java.io.File(dir).mkdirs();
                        javax.imageio.ImageIO.write(im, "png", new java.io.File(dir, String.format(Locale.ROOT, "%s_%.0fm_%03.0fs.png",
                                weapon.name().toLowerCase(Locale.ROOT), d, t)));
                    }
                }
            }
        }
        SmokePuffs.resetBudget();
        FarFlightView.reset();
    }
}
