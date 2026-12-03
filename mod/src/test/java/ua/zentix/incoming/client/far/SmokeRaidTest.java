package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke ribbons of a raid within the frame budget ({@link SmokeRibbons#FILL_BUDGET}): 100 crater fires laid as strip ribbons
 * (fire plumes without the volume, {@link #lay}) seen from the three stand cameras, and hundreds of standing tubes. The same
 * layer receiver as the game ({@link SmokeRibbons}); every frame from the first draws no more than its plan, the plan no more than
 * the budget.
 */
class SmokeRaidTest {
    /**
     * A fire plume as strip pieces (a plume without the volume, {@code FireSmoke.tubes}; with it fire plumes draw as plume rows,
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
            // always submit the segment (empty means no soot): the ribbon's run ends there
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


    /** Stand raid: 100 crater fires in a circle of 120 m, the last struck 35 s before the frame, each burning 150 s. */
    static List<SmokeGrid.Source> raid(double now) {
        List<SmokeGrid.Source> out = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            double born = now - 35 - 1.5 * (99 - i);
            if (now - born < Fire.BURNS + 60) out.add(new Fire(r * Math.cos(a), r * Math.sin(a), born, 5000L + i));
        }
        return out;
    }

    /** Stand cameras (tools/stand/scenes.json): outside - 200 m, 30 m above the ground; from the edge - 120 m, 10 m; inside - in the middle, 4 m. */
    static final Vec3[] EYES = {new Vec3(-200, 30, 0), new Vec3(0, 10, -120), new Vec3(0, 4, 0)};
    static final Vec3[] AIMS = {new Vec3(0, 15, 0), new Vec3(0, 10, 0), new Vec3(100, 20, 0)};
    static final String[] NAMES = {"outside", "from the edge", "inside"};

    static FarView view(int camera) {
        Vec3 e = EYES[camera], a = AIMS[camera];
        return RibbonFrame.view(e, new Vector3f((float) (a.x - e.x), (float) (a.y - e.y), (float) (a.z - e.z)));
    }

    /** For frames {@link #frame} the greatest number of ribbon pieces in the plan and fill above the plan (from the first frame). */
    static int maxRibbons;
    static double worstOverPlan;

    /** Raid frame with budget budget: several frames in a row (the veil's merge level follows the frames before). */
    static RibbonFrame.Screen frame(List<SmokeGrid.Source> raid, double now, FarView view, double budget) {
        RibbonFrame.Screen s = new RibbonFrame.Screen(view);
        double was = SmokeRibbons.budget;
        SmokeRibbons.budget = budget;
        try {
            SmokeRibbons.resetBudget();
            FarFlightView.reset();
            maxRibbons = 0;
            worstOverPlan = Double.NEGATIVE_INFINITY;
            for (int frame = 0; frame < 40; frame++) {
                s.clear();
                for (SmokeGrid.Source b : raid) b.emit(now, SmokeRibbons.sink(view, s, b));
                SmokeRibbons.flush();
                maxRibbons = Math.max(maxRibbons, SmokeRibbons.lastRibbons());
                worstOverPlan = Math.max(worstOverPlan, s.fill() - SmokeRibbons.lastFill());
            }
        } finally {
            SmokeRibbons.budget = was;
        }
        return s;
    }

    /** The raid's fire ribbons from each stand camera: drawn fill within the plan, the plan within the budget. */
    @Test
    void raidOfAHundredFiresStaysInTheBudget() {
        double now = 140;
        List<SmokeGrid.Source> raid = raid(now);
        for (int camera = 0; camera < 3; camera++) {
            RibbonFrame.Screen s = frame(raid, now, view(camera), SmokeRibbons.FILL_BUDGET);
            String got = String.format(Locale.ROOT, "%s: fill %.2f (plan %.2f, before the budget %.2f), over plan up to %.4f, pieces up to %d", NAMES[camera],
                    s.fill(), SmokeRibbons.lastFill(), SmokeRibbons.lastRaw(), worstOverPlan, maxRibbons);
            System.out.println("RAID " + got);
            assertTrue(maxRibbons > 0 && worstOverPlan <= 1e-9 && SmokeRibbons.lastFill() <= SmokeRibbons.FILL_BUDGET + 1e-9, got);
        }
        SmokeRibbons.resetBudget();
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
            RibbonFrame.Screen s = frame(tubes, 0, RibbonFrame.view(new Vec3(0, 20, 0), new Vector3f(1, 0, 0)), SmokeRibbons.FILL_BUDGET);
            String got = String.format(Locale.ROOT, "%d tubes: filling %.2f (plan %.2f), over plan up to %.4f, ribbon pieces up to %d, strips of tape %d", n,
                    s.fill(), SmokeRibbons.lastFill(), worstOverPlan, maxRibbons, s.polygons.size());
            System.out.println("RIBBONS " + got);
            assertTrue(worstOverPlan <= 1e-9 && s.fill() <= SmokeRibbons.FILL_BUDGET + 1e-9 && maxRibbons > 0, got);
        }
        SmokeRibbons.resetBudget();
    }
}
