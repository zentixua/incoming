package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Fill of the young cloud by part (bench2 landing GPU): screens of quads (π·half², ×alpha) per slot group, 100 strikes, 1–5 s. {@code FILL_PROBE=1}. */
class FillProbe {
    static final String[] GROUP = {"cap", "stem", "wave layer", "skirt", "curtain", "condensation/water"};

    static int group(int slot) {
        return slot < 8 ? 0 : slot < 16 ? 1 : slot < 56 ? 2 : slot < 96 ? 3 : slot < 120 ? 4 : 5;
    }

    final class Area implements SmokePuffs.Out {
        final FarView view;
        final double[] fill = new double[6], alpha = new double[6];
        /** fill of flat (lying) quads, of upright quads under 24 px across (full resolution), of the rest (half resolution) */
        final double[] kind = new double[3];
        boolean flatNow;
        int id;
        boolean tube;

        Area(FarView v) { view = v; }

        @Override
        public void identity(long key, long seed, int id, int child) { this.id = id; tube = seed < 0; }

        void add(double dx, double dy, double dz, double ha, double hb, float a) {
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            double depth = dx * f.x + dy * f.y + dz * f.z;
            if (depth <= 0.3) return;
            // upright quads: halfA across the screen, halfB up it; a lying quad: the projected disc, taken as halfA across and halfA·|sin e| up
            double u = (dx * l.x + dy * l.y + dz * l.z) / depth, v = (dx * up.x + dy * up.y + dz * up.z) / depth;
            double ru = ha / depth, rv = (flatNow ? ha * Math.abs(dy) / Math.sqrt(dx * dx + dy * dy + dz * dz) : hb) / depth;
            double w = Math.max(0, Math.min(u + ru, SmokeFillTest.W) - Math.max(u - ru, -SmokeFillTest.W)), h = Math.max(0, Math.min(v + rv, SmokeFillTest.H) - Math.max(v - rv, -SmokeFillTest.H));
            double screen = Math.PI / 4 * w * h / (4 * SmokeFillTest.W * SmokeFillTest.H);
            int g = tube ? 1 : group(id >= SmokePuffs.SEGMENT_CLUBS * 8 ? id / SmokePuffs.SEGMENT_CLUBS : id);
            fill[g] += screen;
            double px = 2 * Math.min(ha, hb) / depth / SmokeFillTest.PIXEL;
            kind[flatNow ? 0 : px < 24 ? 1 : 2] += screen;
            alpha[g] += screen * Math.min(1, a);
        }

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a) { flatNow = false; add(dx, dy, dz, halfA, halfB, a); }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix,
                              float shade, float r, float g, float b, float a) { flatNow = true; add(dx, dy, dz, halfA, halfB, a); }

        @Override
        public void veil(SmokePuffs.Veil veil, int light) {}

        @Override
        public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz, double halfB,
                              float alphaB, int lightB, float r, float g, float b, float[] joint) { return true; }
    }

    @Test
    void landing() {
        Assumptions.assumeTrue(System.getenv("FILL_PROBE") != null);
        double now = 100;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> sources = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        java.util.Random rnd = new java.util.Random(5);
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            sources.add(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a), r * Math.sin(a),
                    now + 0.5 * rnd.nextDouble(), 1000L + i));
        }
        String[] e = System.getenv().getOrDefault("FILL_EYE", "-260,25,0").split(",");
        Vec3 eye = new Vec3(Double.parseDouble(e[0]), Double.parseDouble(e[1]), Double.parseDouble(e[2]));
        FarView view = SmokeFillTest.view(eye, new Vector3f(1, 0.05f, 0.2f));
        SmokePuffs.planner(null);
        SmokePuffs.reset();
        FarFlightView.reset();
        for (double t : new double[]{1, 2, 3, 5, 10, 30}) {
            Area out = null;
            for (int k = 0; k < 3; k++) {
                out = new Area(view);
                FarFlightView.budget();
                for (SmokeGrid.Source s : sources) s.emit(now + t, SmokePuffs.sink(view, out, s, now + t));
                SmokePuffs.flush();
            }
            StringBuilder b = new StringBuilder();
            double all = 0;
            for (int g = 0; g < 6; g++) { all += out.fill[g]; b.append(String.format(Locale.ROOT, " %s %.2f (×α %.2f)", GROUP[g], out.fill[g], out.alpha[g])); }
            System.out.printf(Locale.ROOT, "FILLPROBE t %4.0f s: drawn %.2f screens (flat %.2f, thin upright %.2f, half-res %.2f), plan floor %.2f, fill %.2f |%s%n", t, all,
                    out.kind[0], out.kind[1], out.kind[2], SmokePuffs.lastFloor(), SmokePuffs.lastFill(), b);
        }
        SmokePuffs.reset();
        FarFlightView.reset();
    }
}
