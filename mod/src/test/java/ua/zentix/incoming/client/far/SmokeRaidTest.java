package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.Ejecta;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Price of smoke raid from 100 impacts (scene bench 25.10, scene “100”: filling 41/104/175 screens outside/from the edge/inside with
 *  budget 4, GPU 13,5/39,4/55,5 ms vs 2,9/5,8/6,4 for 3.4.1): 100 Shahed by Vogel's sunflower in the circle 120 m,
 *  through 1,5 s, windows - through 35 s after the last one; fuel in the crater burns 150 s - 70 trail fires; wind 4 m/s,
 * class D. Clouds - model ({@link CloudModel}: cap, stem tube, dust near the ground), fire plume - strip pieces ({@link #lay}); frame
 *  lays out the same layer receiver as in the game ({@link SmokePuffs}), three cameras of the stand. Half of the frame (one billow per
 *  gauss and ribbon piece) is up to 10 times higher than the budget.
 */
class SmokeRaidTest {
    /**
     * A fire plume as strip pieces (fixture of the puff budget tests only: fire plumes draw as plume rows,
     * {@code FirePlumeRowTest}): ten pieces between axis positions at path far·(k/10)², soot per metre of axis, the smoke's edge
     * from the source history inside a piece; the source burning for {@code burning} s places the matter along the strip as
     * {@code FireSmoke.tubes} does.
     */
    static void lay(FireSmoke.Fuel fuel, double x, double y, double z, double wx, double wz, double u, double stability, double far, double burning,
                    java.util.function.DoubleUnaryOperator blocks, java.util.function.DoubleUnaryOperator fire, SmokeGrid.Sink out) {
        int n = 10 + 1;
        double[] path = new double[n], b = new double[n];
        for (int k = 0; k < n; k++) {
            double f = (double) k / 10;
            path[k] = far * f * f;
            b[k] = blocks.applyAsDouble(path[k]);
        }
        FirePlume[] plume = new FirePlume[n];
        for (int k = 0; k < n; k++) if (b[k] > 0) plume[k] = new FirePlume(Math.max(fire.applyAsDouble(path[k]), b[k]) * fuel.watts(), Math.sqrt(Math.max(fire.applyAsDouble(path[k]), b[k]) * fuel.area() / Math.PI), fuel.sootPerJoule() * b[k] / Math.max(fire.applyAsDouble(path[k]), b[k]), u, stability);
        // where nothing burned: no soot, geometry from nearest burning position (matter falls to zero along segment)
        for (int k = 0; k < n; k++) {
            if (plume[k] != null) continue;
            for (int j = 1; j < n && plume[k] == null; j++) {
                if (k - j >= 0 && b[k - j] > 0) plume[k] = plume[k - j];
                else if (k + j < n && b[k + j] > 0) plume[k] = plume[k + j];
            }
            if (plume[k] == null) return;
        }
        for (int k = 1; k < n; k++) {
            boolean burnA = b[k - 1] > 0, burnB = b[k] > 0;
            // always submit the segment (empty means no soot): segment index seeds its billows at the sink; dropping a segment must not
            // shift billows throughout the plume farther downwind
            if (!burnA && !burnB) {
                empty(out, x, y, z, wx, wz, path[k - 1], path[k], plume[k - 1], plume[k], u, burning);
                continue;
            }
            double xa = path[k - 1], xb = path[k];
            FirePlume pa = plume[k - 1], pb = plume[k];
            // smoke edge (source ignited/extinguished within segment) follows source history: segment starts there, with full matter to
            // the edge; edge travels steadily downwind instead of ramping node to node and snapping as it crosses a node
            if (burnA != burnB) {
                double lo = xa, hi = xb;
                for (int i = 0; i < 24; i++) {
                    double m = 0.5 * (lo + hi);
                    if (blocks.applyAsDouble(m) > 0 == burnA) lo = m;
                    else hi = m;
                }
                if (burnA) {
                    xb = lo;
                    pb = pa;
                } else {
                    xa = hi;
                    pa = pb;
                }
            }
            // center optical depth at both ends below visibility threshold: segment invisible
            if (Math.max(pa.tau(xa), pb.tau(xb)) < CloudModel.SEEN) {
                empty(out, x, y, z, wx, wz, xa, xb, pa, pb, u, burning);
                continue;
            }
            double ha = pa.rise(xa), hb = pb.rise(xb), mid = 0.5 * (xa + xb);
            // plume soot is ṁ/u per downwind path meter; per segment-axis meter, reduced by axis/path length ratio
            // (near source where plume rises steeply)
            double dx = xb - xa, len = Math.sqrt(dx * dx + (hb - ha) * (hb - ha)), along = len > 0 ? dx / len : 1;
            double kelvin = CloudModel.T_AIR_K + pb.excess(0.5 * (ha + hb)), wind = Math.max(u, 1e-3), ride = wind * burning;
            out.strip(x + wx * xa, y + ha, z + wz * xa, pa.sigmaY(xa), pa.sigmaZ(xa), pa.sootPerMetre() * along, 0, x + wx * xb, y + hb,
                    z + wz * xb, pb.sigmaY(xb), pb.sigmaZ(xb), pb.sootPerMetre() * along, 0, 1, 1, 1, kelvin, pb.riseSpeed(mid), ride - xa, ride - xb,
                    xa / wind, xb / wind);
        }
    }

    /** Soot-free plume segment (nothing burned or invisible): only segment index at the sink. */
    static void empty(SmokeGrid.Sink out, double x, double y, double z, double wx, double wz, double xa, double xb, FirePlume pa,
                              FirePlume pb, double u, double burning) {
        double wind = Math.max(u, 1e-3), ride = wind * burning;
        out.strip(x + wx * xa, y + pa.rise(xa), z + wz * xa, pa.sigmaY(xa), pa.sigmaZ(xa), 0, 0, x + wx * xb, y + pb.rise(xb), z + wz * xb,
                pb.sigmaY(xb), pb.sigmaZ(xb), 0, 0, 1, 1, 1, CloudModel.T_AIR_K, 0, ride - xa, ride - xb, xa / wind, xb / wind);
    }

    /**
     * Fuel fire in a Shahed crater (as in {@code PlumeContinuityTest.POOL}): burns for 150 s after impact.
     */
    record Fire(double x, double z, double born, long seed) implements SmokeGrid.Source {
        static final FireSmoke.Fuel POOL = new FireSmoke.Fuel(2.2e6, Math.PI * 4, 0.04 / 43.4e6);
        static final double WIND = 4, BURNS = 150;

        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            double age = seconds - born;
            FirePlume plume = new FirePlume(POOL.watts(), Math.sqrt(POOL.area() / Math.PI), POOL.sootPerJoule(), WIND, Stability.D);
            lay(POOL, x, 0, z, 1, 0, WIND, Stability.D, plume.visible(FireSmoke.REACH), Math.max(age, 0),
                    p -> age - p / WIND > 0 && age - p / WIND < BURNS ? 1 : 0, p -> 1, out);
            return true;
        }

        @Override
        public long seed() {
            return seed;
        }
    }

    /**
     * The Shahed strike on the target target - the same billows as the event {@code FarBlasts} ({@code Event.emit}): the model cloud (cap,
     *  leg like a tube, dust near the ground), the dust of a fragmented target in its appearance - in loose ejection frames, in a coherent one - crushing
     *  (its mass is a fraction small substances: near the soil - dust that went into the air, near the stone - 10% destroyed), a curtain of emission from
     *  soil ({@code FarBlasts.curtain}).
     */
    static final class Strike implements SmokeGrid.Source {
        final CloudModel model;
        final Ejecta curtain;
        final double curtainK, x, z, born;
        final long seed;
        final FarBlasts.StemRow stemRow = new FarBlasts.StemRow();
        final float dustR, dustG, dustB, matterR, matterG, matterB, clodR, clodG, clodB;

        Strike(CloudModel.Air air, GroundMaterial material, double x, double z, double born, long seed) {
            BlastSource source = BlastSource.of(WeaponType.DRONE, false);
            BlastTarget target = BlastTarget.of(material, source.chargeKg(), 0);
            this.model = new CloudModel(source, air, target, 0, GroundDust.Ground.uniform(0, 1));
            this.x = x;
            this.z = z;
            this.born = born;
            this.seed = seed;
            float[] dust = FarBlasts.dustColour(material);
            dustR = SmokeGrid.dustAlbedo(dust[0]);
            dustG = SmokeGrid.dustAlbedo(dust[1]);
            dustB = SmokeGrid.dustAlbedo(dust[2]);
            BlastTarget.Matter m = target.matter();
            matterR = SmokeGrid.dustAlbedo(m.r);
            matterG = SmokeGrid.dustAlbedo(m.g);
            matterB = SmokeGrid.dustAlbedo(m.b);
            clodR = SmokeGrid.dustAlbedo(material.r);
            clodG = SmokeGrid.dustAlbedo(material.g);
            clodB = SmokeGrid.dustAlbedo(material.b);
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
                    out.blob(x + bx, by, z + bz, sh, sv, soot, dustKg, water, cr, cg, cb, kelvin, rise);
                }

                @Override
                public void ground(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.look(SmokeGrid.Look.SMOKE, 0);
                    out.blob(x + bx, by, z + bz, sh, sv, 0, dustKg, 0, dustR, dustG, dustB, kelvin, 0);
                }

                @Override
                public void crushed(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.look(crush, crushFrame);
                    out.blob(x + bx, by, z + bz, sh, sv, 0, dustKg, 0, matterR, matterG, matterB, kelvin, 0);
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
            stemRow.flush(out, x, 0, z, dustR, dustG, dustB);
            out.look(SmokeGrid.Look.SMOKE, 0);
            if (curtain != null && t < curtain.life) FarBlasts.curtainClubs(curtain, t, seed, x, 0, z, curtainK, clodR, clodG, clodB, out);
            return true;
        }

        @Override
        public double puffGrowth(double seconds) {
            double t = Math.max(0, seconds - born);
            return model.sigmaH(t) / Math.max(model.sigmaH(0), 1e-6);
        }

        @Override
        public long seed() {
            return seed;
        }

        @Override
        public boolean drawsGlow() {
            return true;
        }
    }

    /**
     * Stand attack on the ground: 100 impacts in a circle 120 m, the last one - for 35 s to frame; every third - into stone (crushed
     *  dust of the coherent), the rest - into the ground (veil of ejection); those whose fuel is still burning - trail.
     */
    static List<SmokeGrid.Source> raid(double now) {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, Fire.WIND, 0, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> out = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            double x = r * Math.cos(a), z = r * Math.sin(a), born = now - 35 - 1.5 * (99 - i);
            out.add(new Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, x, z, born, 1000L + i));
            if (now - born < Fire.BURNS + 60) out.add(new Fire(x, z, born, 5000L + i));
        }
        return out;
    }

    /** Stand cameras (tools/stand/scenes.json): outside - 200 m, 30 m above the ground; from the edge - 120 m, 10 m; inside - in the middle, 4 m. */
    static final Vec3[] EYES = {new Vec3(-200, 30, 0), new Vec3(0, 10, -120), new Vec3(0, 4, 0)};
    static final Vec3[] AIMS = {new Vec3(0, 15, 0), new Vec3(0, 10, 0), new Vec3(100, 20, 0)};
    static final String[] NAMES = {"outside", "from the edge", "inside"};

    static FarView view(int camera) {
        Vec3 e = EYES[camera], a = AIMS[camera];
        return SmokeFillTest.view(e, new Vector3f((float) (a.x - e.x), (float) (a.y - e.y), (float) (a.z - e.z)));
    }

    /** For frames {@link #frame} the greatest number of ribbon pieces and billows of clouds in the plan and filling above the plan (from the first frame). */
    static int maxRibbons, maxBlobs;
    static double worstOverPlan;

    /** Raid frame with budget budget: several frames in a row (merge level and cluster share follow the frames before). */
    static SmokeFillTest.Screen frame(List<SmokeGrid.Source> raid, double now, FarView view, double budget) {
        SmokeFillTest.Screen s = new SmokeFillTest.Screen(view);
        double was = SmokePuffs.budget;
        SmokePuffs.budget = budget;
        try {
            SmokePuffs.resetBudget();
            FarFlightView.reset();
            maxRibbons = maxBlobs = 0;
            worstOverPlan = Double.NEGATIVE_INFINITY;
            for (int frame = 0; frame < 40; frame++) {
                s.clear();
                for (SmokeGrid.Source b : raid) b.emit(now, SmokePuffs.sink(view, s, b, now));
                SmokePuffs.flush();
                maxRibbons = Math.max(maxRibbons, SmokePuffs.lastRibbons());
                maxBlobs = Math.max(maxBlobs, SmokePuffs.lastBlobs());
                worstOverPlan = Math.max(worstOverPlan, s.fill() - SmokePuffs.lastFill());
            }
        } finally {
            SmokePuffs.budget = was;
        }
        return s;
    }

    /**
     * Passing the plaque substance itself along the beam (u, v) of the screen: e^(−Στ) through each gauss of clouds ({@link SmokePuffs#sightDepth})
     *  and through the tubes of legs and strips - by gauss through σ/2 along the axis (their sum - the same tube); the fire body has a share of smoke, like
     *  for the layer receiver. Without squares: both frames are checked against it - full and in budget.
     */
    static double[] truth(List<SmokeGrid.Source> raid, double now, FarView view) {
        double[] parts = new double[18];
        Vector3f f = view.forward(), l = view.left(), up = view.up();
        Matter matter = new Matter(view);
        for (SmokeGrid.Source s : raid) {
            matter.glow = s.drawsGlow();
            s.emit(now, matter);
        }
        List<double[]> gs = matter.gaussians;
        for (int i = 0; i < 48; i++) {
            for (int j = 0; j < 27; j++) {
                double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / 48, v = -SmokeFillTest.H + (j + 0.5) * 2 * SmokeFillTest.H / 27;
                double rx = f.x + u * l.x + v * up.x, ry = f.y + u * l.y + v * up.y, rz = f.z + u * l.z + v * up.z, n = Math.sqrt(rx * rx + ry * ry + rz * rz);
                double tau = 0;
                for (double[] g : gs) {
                    if (!(g[5] > 0) || !(g[6] > 0)) continue;
                    double along = SmokePuffs.sightDepth(g[0], g[1], g[2], g[3], g[4], g[5], rx / n, ry / n, rz / n);
                    tau -= Math.log(1 - Math.min(g[6] * (1 - Math.exp(-along)), 1 - 1e-12));
                }
                parts[i / 8 * 3 + j / 9] += Math.exp(-tau) / 72;
            }
        }
        return parts;
    }

    /** The substance of the sources by gauss from the eye: middle, σh, σv, weakening of the entire mass, fraction of smoke (at the body of fire). */
    static final class Matter implements SmokeGrid.Sink {
        final List<double[]> gaussians = new ArrayList<>();
        final FarView view;
        boolean glow;

        Matter(FarView view) {
            this.view = view;
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
            Vec3 eye = view.camera();
            // segment (curtain jet) - Gaussians through σ/2 along it, like a tube
            double len = 2 * Math.sqrt(ax * ax + ay * ay + az * az), ext = CloudModel.SOOT_K * soot + SmokeGrid.dustK(dustR, dustG, dustB) * dust;
            int n = (int) Math.max(1, Math.ceil(len / (0.5 * Math.min(sh, sv))));
            for (int j = 0; j < n; j++) {
                double f = n == 1 ? 0 : (j + 0.5) / n * 2 - 1;
                gaussians.add(new double[]{x + ax * f - eye.x, y + ay * f - eye.y, z + az * f - eye.z, sh, sv, ext / n,
                        SmokePuffs.smokeShare(glow, kelvin, view.skyLuminance())});
            }
        }

        /** Strip - Gaussians through σ/2 along the axis: their sum is the same tube (section √(σh·σv), like that of the layer receiver). */
        @Override
        public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                          double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                          double alongA, double alongB, double ageA, double ageB) {
            Vec3 eye = view.camera();
            double share = SmokePuffs.smokeShare(glow, kelvin, view.skyLuminance());
            double k = SmokeGrid.dustK(albedoR, albedoG, albedoB), len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            double sa = Math.sqrt(sha * sva), sb = Math.sqrt(shb * svb);
            int n = (int) Math.max(1, Math.ceil(len / (0.5 * Math.min(sa, sb))));
            for (int j = 0; j < n; j++) {
                double u = (j + 0.5) / n, s = sa + (sb - sa) * u;
                double e = CloudModel.SOOT_K * (sootA + (sootB - sootA) * u) + k * (dustA + (dustB - dustA) * u);
                gaussians.add(new double[]{ax + (bx - ax) * u - eye.x, ay + (by - ay) * u - eye.y, az + (bz - az) * u - eye.z, s, s, e * len / n, share});
            }
        }
    }

    /**
     * A raid of 100 impacts on the ground (with a curtain of ejection and crushed stone dust) from three cameras of the stand. Without a budget, half the frame
     *  from the edge and from the inside above the budget; with a budget, the squares fill no more than the plan, the plan - no more than the budget (in each frame from the first), the floor -
     * , no more than the budget, the Gaussian veil - no more than {@link SmokePuffs#VEIL_MAX}, the billows of clouds in the plan - no
     *  more than {@link SmokePuffs#BLOBS} in each frame from the first. Passing through the 18 parts of the frame against the very substance of the model ({@link #truth}) is no further than that of the
     *  full frame, more than the noise details of the billows (0,08, {@code SmokeFillTest.clusterDetailNoise}).
     */
    @Test
    void raidOfAHundredStaysInTheBudgetAtTheSameDensity() throws IOException {
        double now = 1000;
        List<SmokeGrid.Source> raid = raid(now);
        double[][] prof = PlumeContinuityTest.profiles();
        boolean ok = true;
        StringBuilder all = new StringBuilder();
        for (int c = 0; c < 3; c++) {
            FarView v = view(c);
            SmokeFillTest.Screen free = frame(raid, now, v, Double.POSITIVE_INFINITY);
            double freeFloor = SmokePuffs.lastRaw();
            SmokeFillTest.Screen budget = frame(raid, now, v, SmokePuffs.FILL_BUDGET);
            double raw = SmokePuffs.lastRaw(), floor = SmokePuffs.lastFloor();
            int level = SmokePuffs.lastLevel(), veils = SmokePuffs.lastVeils(), clusters = SmokePuffs.lastItems();
            double over = worstOverPlan;
            int ribbons = maxRibbons, blobs = maxBlobs;
            double[] real = truth(raid, now, v);
            double worstFree = SmokeFillTest.worstBlock(free, real, prof), worst = SmokeFillTest.worstBlock(budget, real, prof);
            String got = String.format(Locale.ROOT,
                    "%s: without budget %d squares, %.1f screens (floor %.1f); with budget %d, %.1f (floor %.1f, before merger %.1f, level %d, veil %d of Gaussians, heaps %d); worst part against substance: full %.3f, in budget %.3f%n substance %s%n full %s%n budget %s",
                    NAMES[c], free.quads.size(), free.fill(), freeFloor, budget.quads.size(), budget.fill(), floor, raw, level, veils, clusters, worstFree,
                    worst, row(real), row(SmokeFillTest.blocks(free, prof)), row(SmokeFillTest.blocks(budget, prof)));
            System.out.println("RAID " + got);
            all.append(got).append('\n');
            String bounds = String.format(Locale.ROOT, "  filling in excess of plan %.4f, plan %.2f; ribbon pieces up to %d, billows clouds up to %d", over,
                    SmokePuffs.lastFill(), ribbons, blobs);
            System.out.println("RAID " + bounds);
            all.append(bounds).append('\n');
            ok &= c == 0 || raw > SmokePuffs.FILL_BUDGET;
            ok &= over <= 1e-9 && SmokePuffs.lastFill() <= SmokePuffs.FILL_BUDGET + 1e-9 && floor <= SmokePuffs.FILL_BUDGET + 1e-9;
            ok &= veils <= SmokePuffs.VEIL_MAX && blobs <= SmokePuffs.BLOBS;
            ok &= worst <= worstFree + 0.08;
        }
        SmokePuffs.resetBudget();
        assertTrue(ok, all.toString());
    }

    /**
     * The work of the frame plan does not grow with the raid: 400 impacts on the ground (clouds without fires) - billows of clouds in the plan are no more than
     * {@link SmokePuffs#BLOBS} (over - merge to the plan and are selected by contribution) in each frame from the first, filling - in
     *  budget.
     */
    @Test
    void planWorkStaysBoundedAtFourHundredStrikes() {
        double now = 1000;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, Fire.WIND, 0, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> raid = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < 400; i++) {
            double r = 240 * Math.sqrt((i + 0.5) / 400), a = i * golden;
            raid.add(new Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a), r * Math.sin(a), now - 35 - 0.5 * (399 - i),
                    7000L + i));
        }
        SmokeFillTest.Screen s = frame(raid, now, view(0), SmokePuffs.FILL_BUDGET);
        String got = String.format(Locale.ROOT, "billows of clouds in plan %d, heaps %d, fill %.1f (floor %.1f, before merging %.1f)", SmokePuffs.lastBlobs(),
                SmokePuffs.lastItems(), s.fill(), SmokePuffs.lastFloor(), SmokePuffs.lastRaw());
        System.out.println("RAID 400: " + got);
        SmokePuffs.resetBudget();
        assertTrue(maxBlobs <= SmokePuffs.BLOBS && worstOverPlan <= 1e-9 && s.fill() <= SmokePuffs.FILL_BUDGET + 1e-9,
                got + ", billows of clouds in terms of up " + maxBlobs);
    }

    /** Single gauss source (σh, σv) with attenuation ext in (x, y, z), soot. */
    static SmokeGrid.Source blob(double x, double y, double z, double sh, double sv, double ext, long seed) {
        return new SmokeGrid.Source() {
            @Override
            public boolean emit(double seconds, SmokeGrid.Sink out) {
                out.blob(x, y, z, sh, sv, ext / SmokeGrid.SOOT_K, 0, 0, 0.6f, 0.55f, 0.45f, 300, 0);
                return true;
            }

            @Override
            public long seed() {
                return seed;
            }
        };
    }

    /**
     * Review #460: the plan considered a fractional heap, and ⌈heaps⌉ of squares with a spread of size and space are drawn - 12 overlapping
     * gaussians (σ 6,4 m, thickness of the middle 3) in 30 m: plan 8, screen squares 11,3. Now the squares are filled no more than the plan,
     * plan - no more than the budget, with budgets 4, 8 and the present.
     */
    @Test
    void drawnFillNeverExceedsThePlan() {
        double now = 0, sigma = 6.4, ext = 3 * 2 * Math.PI * sigma * sigma;
        List<SmokeGrid.Source> group = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            double a = 2 * Math.PI * i / 12;
            group.add(blob(30 + 1.5 * sigma * Math.cos(a), 10 + 0.5 * sigma * Math.sin(a), 1.5 * sigma * Math.sin(a), sigma, sigma, ext, 100 + i));
        }
        FarView v = SmokeFillTest.view(new Vec3(0, 10, 0), new Vector3f(1, 0, 0));
        for (double budget : new double[]{4, 8, SmokePuffs.FILL_BUDGET}) {
            SmokeFillTest.Screen s = frame(group, now, v, budget);
            String got = String.format(Locale.ROOT, "budget %.0f: squares %.3f, plan %.3f, share of heap %.2f", budget, s.fill(), SmokePuffs.lastFill(),
                    SmokePuffs.lastShare());
            System.out.println("PLAN " + got);
            assertTrue(worstOverPlan <= 1e-9 && SmokePuffs.lastFill() <= budget + 1e-9, got);
        }
        SmokePuffs.resetBudget();
    }

    /**
     * Review #460: the limit of billows clouds merged in cells endlessly - 2001 gauss σ 1 m with a grid through 40 m came out as gauss σ 20 m,
     *  smoke in empty gaps. Now the merger is no further than two edges, the remainder is selected by contribution: billows in terms of no more than
     * {@link SmokePuffs#BLOBS}, and not a single square is larger than the edge of its Gaussian (with growth to a pixel and spread).
     */
    @Test
    void blobLimitDoesNotSmearOverClearSky() {
        double sigma = 1, ext = 2 * 2 * Math.PI * sigma * sigma;
        List<SmokeGrid.Source> one = new ArrayList<>();
        one.add(new SmokeGrid.Source() {
            @Override
            public boolean emit(double seconds, SmokeGrid.Sink out) {
                for (int i = 0; i < 2001; i++) out.blob(40 * (i % 45 - 22), 0, 40 * (i / 45 - 22), sigma, sigma, ext / SmokeGrid.SOOT_K, 0, 0, 0.6f, 0.55f,
                        0.45f, 300, 0);
                return true;
            }
        });
        FarView v = SmokeFillTest.view(new Vec3(0, 300, -200), new Vector3f(0, -300, 200));
        SmokeFillTest.Screen s = frame(one, 0, v, SmokePuffs.FILL_BUDGET);
        double depthMin = 250, biggest = 0;
        for (double[] q : s.quads) biggest = Math.max(biggest, Math.max(q[2], q[3]));
        // the edge of a thick Gaussian - up to 4σ, for a single billows - without scatter; square on the screen - no more than (edge)/(depth) with a pixel floor
        double most = Math.max(4 * sigma / depthMin, 2 * SmokeFillTest.PIXEL);
        String got = String.format(Locale.ROOT, "billows of clouds in plan up to %d, squares %d, largest half-size %.4f (edge - up to %.4f)", maxBlobs,
                s.quads.size(), biggest, most);
        System.out.println("THIN " + got);
        SmokePuffs.resetBudget();
        assertTrue(maxBlobs <= SmokePuffs.BLOBS && !s.quads.isEmpty() && biggest <= most, got);
    }

    /**
     * Review #460: near the merge budget boundary, merging switched on and off: floor 8.28↔7.80 as the camera moved,
     * level 1↔0, clusters 1↔60. Previous frame level stays until the floor falls below 0.8 of budget, then decreases.
     */
    @Test
    void mergeLevelHoldsAtTheBudgetBorder() {
        // a row of pale billows of different sources across the view: they do not hide each other, but lie on top of each other - merge
        double now = 0, sigma = 3, ext = 0.5 * 2 * Math.PI * sigma * sigma;
        List<SmokeGrid.Source> row = new ArrayList<>();
        for (int i = 0; i < 40; i++) row.add(blob(60, 10, 1.5 * (i - 20), sigma, sigma, ext, 300 + i));
        FarView v = SmokeFillTest.view(new Vec3(0, 10, 0), new Vector3f(1, 0, 0));
        double was = SmokePuffs.budget;
        try {
            SmokePuffs.budget = Double.POSITIVE_INFINITY;
            SmokePuffs.resetBudget();
            SmokeFillTest.Screen s = new SmokeFillTest.Screen(v);
            step(row, now, v, s);
            double raw = SmokePuffs.lastRaw();
            // above budget: merge; just below (floor at 0.95 of budget), hold level; below 0.8, decrease
            SmokePuffs.budget = raw / 1.3;
            step(row, now, v, s);
            int over = SmokePuffs.lastLevel();
            SmokePuffs.budget = raw / 0.95;
            step(row, now, v, s);
            int near = SmokePuffs.lastLevel();
            SmokePuffs.budget = raw / 0.7;
            step(row, now, v, s);
            int under = SmokePuffs.lastLevel();
            String got = "floor " + raw + ": level above budget " + over + ", on budget " + near + ", under 0,8 - " + under;
            System.out.println("HYST " + got);
            assertTrue(over > 0 && near > 0 && under == 0, got);
        } finally {
            SmokePuffs.budget = was;
            SmokePuffs.resetBudget();
        }
    }

    private static void step(List<SmokeGrid.Source> raid, double now, FarView v, SmokeFillTest.Screen s) {
        s.clear();
        for (SmokeGrid.Source b : raid) b.emit(now, SmokePuffs.sink(v, s, b, now));
        SmokePuffs.flush();
    }

    /**
     * Review #460, circle 2: ribbons past the budget - 300 standing tubes (100 m, σ 1 m) in 30 m would pour 29,5 screens for the budget 16,
     *  1000 - 75. The ribbon is also a fill: in the plan and budget, if it doesn’t fit, it’s not drawn.
     *  In each frame from the first, the squares and ribbons are filled in no more than the plan, the plan - no more than the budget.
     */
    @Test
    void ribbonsStayInTheBudget() {
        double sigma = 1, soot = 1.0 * Math.sqrt(2 * Math.PI) * sigma / CloudModel.SOOT_K;
        for (int n : new int[]{300, 1000}) {
            List<SmokeGrid.Source> tubes = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                double x = 30 + 3 * (i / 30), z = -45 + 3 * (i % 30);
                long seed = 9000L + i;
                tubes.add(new SmokeGrid.Source() {
                    @Override
                    public boolean emit(double seconds, SmokeGrid.Sink out) {
                        for (int k = 0; k < 10; k++) out.strip(x, 10 * k, z, sigma, sigma, soot, 0, x, 10 * (k + 1), z, sigma, sigma, soot, 0, 0.6f, 0.55f,
                                0.45f, 300, 0, 10 * k, 10 * (k + 1), 0, 0);
                        return true;
                    }

                    @Override
                    public long seed() {
                        return seed;
                    }
                });
            }
            SmokeFillTest.Screen s = frame(tubes, 0, SmokeFillTest.view(new Vec3(0, 20, 0), new Vector3f(1, 0, 0)), SmokePuffs.FILL_BUDGET);
            String got = String.format(Locale.ROOT, "%d tubes: filling %.2f (plan %.2f), over plan up to %.4f, ribbon pieces up to %d, strips of tape %d", n,
                    s.fill(), SmokePuffs.lastFill(), worstOverPlan, maxRibbons, s.polygons.size());
            System.out.println("RIBBONS " + got);
            assertTrue(worstOverPlan <= 1e-9 && s.fill() <= SmokePuffs.FILL_BUDGET + 1e-9 && maxRibbons > 0, got);
        }
        SmokePuffs.resetBudget();
    }

    /**
     * Review #460, circle 2: the plan took the area of the lying dust with a rectangle at the depth of the middle, and for a square on the horizontal at a
     *  angle, the near edge on the screen is many times wider - 300 flat Gaussians (σh 20 m, σv 0,2 m, thickness 0,01) in 40 m, eye on 5 m:
     * plan 15,4, squares 36,7 screen. Now for the four peaks: what is drawn is no more than the plan, the plan is no more than the budget.
     */
    @Test
    void lyingDustIsMeasuredByItsCorners() {
        double sh = 20, sv = 0.2, ext = 0.01 * 2 * Math.PI * sh * sh;
        List<SmokeGrid.Source> layer = new ArrayList<>();
        for (int i = 0; i < 300; i++) layer.add(blob(0, 0, 40, sh, sv, ext, 400 + i));
        SmokeFillTest.Screen s = frame(layer, 0, SmokeFillTest.view(new Vec3(0, 5, 0), new Vector3f(0, 0, 1)), SmokePuffs.FILL_BUDGET);
        String got = String.format(Locale.ROOT, "filling %.2f (plan %.2f), above the plan up to %.4f, lying %d", s.fill(), SmokePuffs.lastFill(), worstOverPlan,
                s.polygons.size());
        System.out.println("FLAT " + got);
        SmokePuffs.resetBudget();
        assertTrue(worstOverPlan <= 1e-9 && s.fill() <= SmokePuffs.FILL_BUDGET + 1e-9 && !s.polygons.isEmpty(), got);
    }

    /** Frame parts in rows from top to bottom. */
    static String row(double[] parts) {
        StringBuilder b = new StringBuilder();
        for (int j = 2; j >= 0; j--) {
            b.append(j == 2 ? "[" : " / ");
            for (int i = 0; i < 6; i++) b.append(String.format(Locale.ROOT, i == 0 ? "%.2f" : " %.2f", parts[i * 3 + j]));
        }
        return b.append(']').toString();
    }
}
