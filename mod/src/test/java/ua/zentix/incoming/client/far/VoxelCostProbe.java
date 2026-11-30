package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.List;
import java.util.Locale;

/**
 * Cost of the voxel prototype ({@link VoxelSmoke}) on the 100-strike raid fixture ({@link SmokeRaidTest#raid}), the bench's
 * three cameras: the planned billboard puffs' fill (screens) against the cubes' face fill (screens: each face's projected
 * area, clipped to the frame, summed), cubes, faces and the CPU of deposit + faces per frame. {@code VOXEL_PROBE=1}.
 */
class VoxelCostProbe {
    /** Planned frame: billboards measured by {@link SmokeFillTest.Screen}, the same puffs into the voxel grid. */
    static final class Both extends SmokeFillTest.Screen {
        final VoxelSmoke voxel;
        long nanos;

        Both(FarView view, VoxelSmoke voxel) {
            super(view);
            this.voxel = voxel;
        }

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a) {
            super.puff6(dx, dy, dz, halfA, halfB, sprite, mix, shade, r, g, b, a);
            long t = System.nanoTime();
            voxel.add(dx, dy, dz, halfA * VoxelSmoke.SIGMA, halfB * VoxelSmoke.SIGMA, r, g, b, a, false);
            nanos += System.nanoTime() - t;
        }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix,
                              float shade, float r, float g, float b, float a) {
            super.puff6Flat(dx, dy, dz, halfA, halfB, soft, angle, sprite, mix, shade, r, g, b, a);
            long t = System.nanoTime();
            double sh = Math.sqrt(halfA * halfB) * VoxelSmoke.SIGMA;
            voxel.add(dx, dy, dz, sh, Math.max(0.3, 0.15 * sh), r, g, b, a, true);
            nanos += System.nanoTime() - t;
        }
    }

    /** Screen share of a face: its four corners projected, polygon area clipped to the frame's rectangle by its bounds. */
    static double faceScreens(FarView v, float[] c) {
        Vector3f f = v.forward(), l = v.left(), up = v.up();
        double[] u = new double[4], w = new double[4];
        for (int i = 0; i < 4; i++) {
            double x = c[3 * i], y = c[3 * i + 1], z = c[3 * i + 2];
            double d = x * f.x + y * f.y + z * f.z;
            if (d < 0.3) return 0;
            u[i] = (x * l.x + y * l.y + z * l.z) / d;
            w[i] = (x * up.x + y * up.y + z * up.z) / d;
        }
        double area = 0, u0 = 9, u1 = -9, w0 = 9, w1 = -9;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            area += u[i] * w[j] - u[j] * w[i];
            u0 = Math.min(u0, u[i]); u1 = Math.max(u1, u[i]); w0 = Math.min(w0, w[i]); w1 = Math.max(w1, w[i]);
        }
        area = Math.abs(area) / 2;
        double box = (u1 - u0) * (w1 - w0);
        if (box <= 0) return 0;
        double cw = Math.max(0, Math.min(u1, SmokeFillTest.W) - Math.max(u0, -SmokeFillTest.W)), ch = Math.max(0, Math.min(w1, SmokeFillTest.H) - Math.max(w0, -SmokeFillTest.H));
        return area * (cw * ch / box) / (4 * SmokeFillTest.W * SmokeFillTest.H);
    }

    @Test
    void cost() {
        Assumptions.assumeTrue("1".equals(System.getenv("VOXEL_PROBE")));
        double now = 60;
        List<SmokeGrid.Source> raid = SmokeRaidTest.raid(now);
        VoxelSmoke.CAP = Integer.getInteger("voxel.cap", Integer.parseInt(System.getenv().getOrDefault("VOXEL_CAP", "16000")));
        double[][] variants = {{12, 1}, {7, 0}};
        for (double[] var : variants) {
            double px = var[0];
            VoxelSmoke.CUBE_PX = px;
            VoxelSmoke.HULL = var[1];
          {
            for (int cam = 0; cam < 3; cam++) {
                FarView view = SmokeRaidTest.view(cam);
                VoxelSmoke voxel = new VoxelSmoke();
                Both s = new Both(view, voxel);
                double was = SmokePuffs.budget;
                SmokePuffs.resetBudget();
                FarFlightView.reset();
                double fill = 0, faceFill = 0, faceAlpha = 0;
                long faceNanos = 0, addNanos = 0;
                int frames = 30, measured = 0;
                for (int frame = 0; frame < frames; frame++) {
                    s.clear();
                    s.nanos = 0;
                    voxel.begin(view);
                    FarFlightView.budget();
                    for (SmokeGrid.Source b : raid) b.emit(now, SmokePuffs.sink(view, s, b, now));
                    SmokePuffs.flush();
                    double[] ff = new double[2];
                    // thread CPU time (the shared host's load does not count), with a sink that only takes the face
                    var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
                    long t = cpu.getCurrentThreadCpuTime();
                    voxel.faces((key, c, r, g, b, a, unfold) -> ff[0] += a);
                    long dt = cpu.getCurrentThreadCpuTime() - t;
                    ff[0] = 0;
                    voxel.faces((key, c, r, g, b, a, unfold) -> {
                        double sc = faceScreens(view, c);
                        ff[0] += sc;
                        ff[1] += sc * a;
                    });
                    if (frame >= frames - 10) {
                        measured++;
                        fill += s.fill();
                        faceFill += ff[0];
                        faceAlpha += ff[1];
                        faceNanos += dt;
                        addNanos += s.nanos;
                    }
                }
                SmokePuffs.budget = was;
                System.out.printf(Locale.ROOT, "VOXELCOST hull %.0f cap %d px %.0f %-14s billboard quads %d fill %.2f screens | cubes %d faces %d refused %d lod+%d face fill %.2f screens (alpha-weighted %.2f) | CPU add %.2f ms, thread CPU of deposit and faces %.2f ms (last deposit wall %.2f)%n",
                        VoxelSmoke.HULL, VoxelSmoke.CAP, px, SmokeRaidTest.NAMES[cam], s.puffs.size(), fill / measured, voxel.lastCubes, voxel.lastFaces, voxel.lastRefused, voxel.lastBias,
                        faceFill / measured, faceAlpha / measured, addNanos / 1e6 / measured, faceNanos / 1e6 / measured, voxel.lastDepositMs);
            }
          }
        }
    }
}
