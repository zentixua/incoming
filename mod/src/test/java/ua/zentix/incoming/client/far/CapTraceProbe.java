package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Where the drawn cloud gains height over its matter (shape-report round 6): each Gaussian the model emits (by slot) against the
 * quads the plan draws for it (by identity), at the frame probe's 150 m view. Model top = centre + the visible edge (τ 0.05) along the
 * screen's vertical; drawn top = the highest quad's centre + its half-height × the baked frame's reach (alpha 0.05 at 0.88 of the
 * half-size). {@code CAP_TRACE=1}.
 */
class CapTraceProbe {
    static final double FRAME_REACH = 0.88;

    @Test
    void trace() {
        Assumptions.assumeTrue(System.getenv("CAP_TRACE") != null);
        for (double t : new double[]{10, 20}) {
            double now = 1000, d = 150, up = 25;
            ShapeRenderProbe.Shot shot = new ShapeRenderProbe.Shot(WeaponType.DRONE, now - t);
            CloudModel m = shot.model;
            double top = m.height(t) + 1.2 * m.radius(t), half = Math.toRadians(35);
            double foot = Math.atan2(-up, d), crown = Math.atan2(top - up, d), pitch = Math.min(0.5 * (foot + crown), foot + 0.85 * half);
            Vec3 eye = new Vec3(0, up, -d);
            FarView view = SmokeFillTest.view(eye, new Vector3f(0, (float) Math.tan(pitch), 1));
            // the model's Gaussians by slot
            Map<Integer, double[]> model = new TreeMap<>();
            int[] slot = {-1};
            m.blobs(t, new CloudModel.Blobs() {
                @Override
                public void slot(int id) { slot[0] = id; }

                @Override
                public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                    double across = SmokePuffs.projected(sh, sv, x - eye.x, y - eye.y, z - eye.z);
                    double ext = CloudModel.SOOT_K * soot + ua.zentix.incoming.nuclear.model.DustModel.K_MIX * dust;
                    double tau = ext / (2 * Math.PI * sh * across);
                    model.put(slot[0], new double[]{y, sh, sv, across, tau, y + SmokePuffs.edge(tau) * across});
                }
            });
            final class Trace extends SmokeFillTest.Screen {
                int id;
                final Map<Integer, double[]> drawn = new TreeMap<>();

                Trace(FarView v) { super(v); }

                @Override
                public void identity(long key, long seed, int id, int child) { this.id = id; }

                @Override
                public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                                  float g, float b, float a) {
                    double[] q = drawn.computeIfAbsent(id, k -> new double[]{-1e9, 0, 0, 0});
                    double topY = eye.y + dy + FRAME_REACH * halfB;
                    q[0] = Math.max(q[0], topY);
                    q[1]++;
                    q[2] = Math.max(q[2], halfB);
                    q[3] = Math.max(q[3], eye.y + dy);
                    super.puff6(dx, dy, dz, halfA, halfB, sprite, mix, shade, r, g, b, a);
                }
            }
            Trace screen = null;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
            for (int frame = 0; frame < 3; frame++) {
                screen = new Trace(view);
                FarFlightView.budget();
                shot.emit(now, SmokePuffs.sink(view, screen, shot, now));
                SmokePuffs.flush();
            }
            System.out.printf(Locale.ROOT, "CAPTRACE t %.0f s: cloud centre %.1f m, σh %.1f, σv %.1f%n", t, m.height(t), m.sigmaH(t), m.sigmaV(t));
            for (var e : model.entrySet()) {
                double[] g = e.getValue(), q = screen.drawn.get(e.getKey() * SmokePuffs.SEGMENT_CLUBS) != null ? screen.drawn.get(e.getKey() * SmokePuffs.SEGMENT_CLUBS)
                        : screen.drawn.get(e.getKey());
                System.out.printf(Locale.ROOT, "  slot %3d: y %.1f σh %.1f σv %.1f across %.1f τ %.2f -> model top %.1f | drawn %s%n", e.getKey(), g[0], g[1], g[2], g[3], g[4], g[5],
                        q == null ? "none" : String.format(Locale.ROOT, "%.0f quads, top %.1f (+%.1f m), highest centre %.1f, largest half-height %.1f", q[1], q[0], q[0] - g[5], q[3], q[2]));
            }
            System.out.println("  drawn ids: " + screen.drawn.keySet());
        }
        SmokePuffs.resetBudget();
        FarFlightView.reset();
    }
}
