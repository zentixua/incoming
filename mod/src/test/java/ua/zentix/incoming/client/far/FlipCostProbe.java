package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cost of the whole-cloud flipbook against the puffs (alternative "flipbook"): the 100-strike fixture of {@link FillProbe} (Shahed-136,
 * 120 m disc), per cloud age: client-thread CPU per frame (emission into the sink and the frame's plan/flush, inline), quads and screens
 * of fill ({@link FillProbe.Area}). {@code FLIP_COST=1}; the mode follows {@code INCOMING_FLIPBOOK} (off, real, pixel); {@code FILL_EYE}.
 */
class FlipCostProbe {
    /** The fixture's strike as a flipbook cloud: base at the ground (0), rise share of its cap, age. */
    record Flip(SmokeRaidTest.Strike s) implements SmokeGrid.Source {
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            return s.emit(seconds, out);
        }

        @Override
        public long seed() {
            return s.seed();
        }

        @Override
        public boolean drawsGlow() {
            return s.drawsGlow();
        }

        @Override
        public double puffGrowth(double seconds) {
            return s.puffGrowth(seconds);
        }

        @Override
        public double settled(double seconds) {
            return s.settled(seconds);
        }

        @Override
        public boolean flipbook(double seconds, double[] out) {
            double t = seconds - s.born;
            out[0] = 0;
            out[1] = Math.clamp(s.model.height(t) / s.model.topZ, 0, 1);
            out[2] = t;
            return true;
        }
    }

    @Test
    void cost() {
        Assumptions.assumeTrue(System.getenv("FLIP_COST") != null);
        double now = 100;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> sources = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        java.util.Random rnd = new java.util.Random(5);
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            sources.add(new Flip(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a), r * Math.sin(a),
                    now + 0.5 * rnd.nextDouble(), 1000L + i)));
        }
        for (String spot : System.getenv().getOrDefault("FILL_EYE", "-300,40,0;-60,2,0").split(";")) {
            String[] e = spot.split(",");
            Vec3 eye = new Vec3(Double.parseDouble(e[0]), Double.parseDouble(e[1]), Double.parseDouble(e[2]));
            FarView view = SmokeFillTest.view(eye, new Vector3f((float) -eye.x, (float) (15 - eye.y) * 0.02f, (float) -eye.z + 1e-3f));
            SmokePuffs.planner(null);
            SmokePuffs.reset();
            FarFlightView.reset();
            for (double t : new double[]{1, 3, 5, 10, 20, 60, 120}) {
                FillProbe.Area out = null;
                long best = Long.MAX_VALUE;
                for (int k = 0; k < 8; k++) {
                    out = new FillProbe().new Area(view);
                    final FillProbe.Area o = out;
                    long t0 = System.nanoTime();
                    FarFlightView.budget();
                    for (SmokeGrid.Source s : sources) {
                        SmokeGrid.Sink flip = FlipbookClouds.take(view, o, s, now + t);
                        s.emit(now + t, flip != null ? flip : SmokePuffs.sink(view, o, s, now + t));
                    }
                    FlipbookClouds.finish();
                    SmokePuffs.flush();
                    if (k >= 2) best = Math.min(best, System.nanoTime() - t0);
                }
                double all = 0;
                for (double f : out.fill) all += f;
                int quads = FlipbookClouds.on() ? FlipbookClouds.lastQuads : 0;
                System.out.printf(Locale.ROOT, "FLIPCOST %s eye %s t %4.0f s: CPU %.2f ms/frame, fill %.2f screens (flat %.2f, upright<24px %.2f, half-res %.2f), flip quads %d%n",
                        FlipbookClouds.MODE, spot, t, best / 1e6, all, out.kind[0], out.kind[1], out.kind[2], quads);
            }
        }
        SmokePuffs.reset();
        FarFlightView.reset();
    }
}
