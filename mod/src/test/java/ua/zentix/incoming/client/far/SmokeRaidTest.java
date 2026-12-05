package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.Ejecta;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scene bench's raid of 100 impacts (scene “100”): 100 Shaheds by Vogel's sunflower in a circle of 120 m, 1.5 s apart, the frame
 * 35 s after the last; the fuel in each crater burns 150 s (fire plumes laid as strip pieces, {@link #lay}); wind 4 m/s, class D. The
 * frame lays its sources as the game does ({@link SmokeRibbons#collect}: each to its matter rows, strips into the ribbons), from the
 * bench's three cameras: the ribbons fill no more than the plan, the plan no more than {@link SmokeRibbons#FILL_BUDGET}.
 */
class SmokeRaidTest {
    /**
     * A fire plume as strip pieces (a fixture of strips for the ribbons: fire plumes draw as plume rows in the game,
     * {@code FirePlumeRowTest}): ten pieces between axis positions at path far·(k/10)², soot per metre of axis, the smoke's edge
     * from the source history inside a piece; the source burning for {@code burning} s places the matter along the strip.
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
     * A Shahed strike on the ground: the same clumps as the {@code FarBlasts} event ({@code Event.emit}): the model cloud (cap,
     * stem, dust near the ground), the dust of the crushed target (near the soil the dust that went into the air, near the stone 10 %
     * of what was destroyed), the ejecta curtain from soil ({@code FarBlasts.curtain}).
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
            if (t < 0 || t >= model.life()) return false;
            double share = model.capMatterShare(t);
            float cr = FarBlasts.mix(matterR, dustR, share), cg = FarBlasts.mix(matterG, dustG, share), cb = FarBlasts.mix(matterB, dustB, share);
            model.blobs(t, new CloudModel.Blobs() {
                @Override
                public void slot(int id) {
                    out.slot(id);
                }

                @Override
                public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dustKg, double water, double kelvin, double rise) {
                    out.blob(x + bx, by, z + bz, sh, sv, soot, dustKg, water, cr, cg, cb, kelvin, rise);
                }

                @Override
                public void ground(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.blob(x + bx, by, z + bz, sh, sv, 0, dustKg, 0, dustR, dustG, dustB, kelvin, 0);
                }

                @Override
                public void crushed(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                    out.blob(x + bx, by, z + bz, sh, sv, 0, dustKg, 0, matterR, matterG, matterB, kelvin, 0);
                }

                @Override
                public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb, double massB,
                                 double kelvin, double rise) {
                    stemRow.add(ax, ay, az, sa, 0, massA, bx, by, bz, sb, 0, massB, kelvin, rise);
                }

                // the stem as FarBlasts draws it: one row
                @Override
                public void stem(double ax, double ay, double az, double sa, double sootA, double massA, double bx, double by, double bz, double sb,
                                 double sootB, double massB, double kelvin, double rise) {
                    stemRow.add(ax, ay, az, sa, sootA, massA, bx, by, bz, sb, sootB, massB, kelvin, rise);
                }
            });
            stemRow.flush(out, x, 0, z, dustR, dustG, dustB);
            if (curtain != null && t < curtain.life) FarBlasts.curtainClubs(curtain, t, seed, x, 0, z, curtainK, clodR, clodG, clodB, out);
            return true;
        }

        @Override
        public long seed() {
            return seed;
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
        return LayerScreen.view(e, new Vector3f((float) (a.x - e.x), (float) (a.y - e.y), (float) (a.z - e.z)));
    }

    /** For frames {@link #frame}: the most ribbon pieces in the plan and the fill above the plan (from the first frame). */
    static int maxRibbons;
    static double worstOverPlan;

    /** Raid frame with budget budget: several frames in a row (the veil merge level follows the frames before). */
    static LayerScreen.Screen frame(List<SmokeGrid.Source> raid, double now, FarView view, double budget) {
        LayerScreen.Screen s = new LayerScreen.Screen(view);
        double was = SmokeRibbons.budget;
        SmokeRibbons.budget = budget;
        try {
            SmokeRibbons.resetBudget();
            FarFlightView.reset();
            maxRibbons = 0;
            worstOverPlan = Double.NEGATIVE_INFINITY;
            for (int frame = 0; frame < 40; frame++) step(raid, now, view, s);
        } finally {
            SmokeRibbons.budget = was;
        }
        return s;
    }

    private static long frameId;

    /** One frame: every source into its matter-rows sink (its strips into the ribbons), then the plan. */
    static void step(List<SmokeGrid.Source> raid, double now, FarView v, LayerScreen.Screen s) {
        s.clear();
        long frame = ++frameId;
        for (SmokeGrid.Source b : raid) b.emit(now, MatterRows.sink(b, frame, v, s));
        SmokeRibbons.flush();
        maxRibbons = Math.max(maxRibbons, SmokeRibbons.lastRibbons());
        worstOverPlan = Math.max(worstOverPlan, s.fill() - SmokeRibbons.lastFill());
    }

    /** The raid's fire plumes as ribbons from the bench's cameras: within the plan and the budget in every frame from the first. */
    @Test
    void raidRibbonsStayInTheBudget() {
        double now = 200;
        List<SmokeGrid.Source> raid = raid(now);
        for (int camera = 0; camera < EYES.length; camera++) {
            LayerScreen.Screen s = frame(raid, now, view(camera), SmokeRibbons.FILL_BUDGET);
            String got = String.format(Locale.ROOT, "%s: fill %.2f (plan %.2f, before the budget %.2f), over plan up to %.4f, ribbon pieces up to %d",
                    NAMES[camera], s.fill(), SmokeRibbons.lastFill(), SmokeRibbons.lastRaw(), worstOverPlan, maxRibbons);
            System.out.println("RAID " + got);
            assertTrue(worstOverPlan <= 1e-9 && s.fill() <= SmokeRibbons.FILL_BUDGET + 1e-9 && maxRibbons > 0, got);
        }
        SmokeRibbons.resetBudget();
    }

    /**
     * Review #460, circle 2: ribbons past the budget - 300 standing tubes (100 m, σ 1 m) in 30 m would pour 29,5 screens for the budget 16,
     * 1000 - 75. The ribbon is a fill: in the plan and budget; what does not fit is not drawn. In each frame from the first the
     * ribbons fill no more than the plan, the plan no more than the budget.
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
            LayerScreen.Screen s = frame(tubes, 0, LayerScreen.view(new Vec3(0, 20, 0), new Vector3f(1, 0, 0)), SmokeRibbons.FILL_BUDGET);
            String got = String.format(Locale.ROOT, "%d tubes: filling %.2f (plan %.2f), over plan up to %.4f, ribbon pieces up to %d, strips of tape %d", n,
                    s.fill(), SmokeRibbons.lastFill(), worstOverPlan, maxRibbons, s.polygons.size());
            System.out.println("RIBBONS " + got);
            assertTrue(worstOverPlan <= 1e-9 && s.fill() <= SmokeRibbons.FILL_BUDGET + 1e-9 && maxRibbons > 0, got);
        }
        SmokeRibbons.resetBudget();
    }

}
