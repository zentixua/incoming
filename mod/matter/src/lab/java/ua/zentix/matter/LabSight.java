package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.Locale;

/** What the eye sees of the matter by the cells themselves, read back from the card, beside what the bricks were told ({@code sheer.csh}). */
final class LabSight {
    private LabSight() {}

    /** Directions looked in, and between which heights over the horizon, as rise over way. */
    private static final int AROUND = 96;
    private static final double[] EDGES = {-.6, -.2, -.05, 0, .015, .03, .05, .08, .12, .16, .22, .3, .4, .55, .75, 1, 1.4, 2, 3, 6, 30};

    /** The plainest contrast by the cells, the same by the bricks, and the shares of rays that anybody and that nobody sees. */
    static String of(MatterEngine e) {
        int px = e.ax * MatterEngine.PAD, py = e.ay * MatterEngine.PAD, pz = e.az * MatterEngine.PAD; FloatBuffer[] all = {MemoryUtil.memAllocFloat(px * py * pz * 4), MemoryUtil.memAllocFloat(px * py * pz * 4)};
        for (int k = 0; k < 2; k++) { GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, k == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all[k]); }
        double most = 0, by = 0; int n = 0, seen = 0, some = 0; for (Brick b : e.grid.at) if (b != null) by = Math.max(by, b.contrast);
        for (int a = 0; a < AROUND; a++) for (int i = 0; i < EDGES.length - 1; i++) {
            double round = (a + .5) * 2 * Math.PI / AROUND, rise = (EDGES[i] + EDGES[i + 1]) / 2, l1 = Math.sqrt(1 + rise * rise), t = 0, depth = 0; double[] d = {Math.cos(round) / l1, rise / l1, Math.sin(round) / l1};
            while (t < e.reach()) {
                double x = e.eyeX + d[0] * t, y = e.eyeY + d[1] * t, z = e.eyeZ + d[2] * t; if (y < 0 || y > 12000) break;
                Brick b = null; int l = 0; for (; l < e.grid.deep && b == null; l++) b = e.grid.get(l, (int) Math.floor(x / (16 * MatterGrid.ACROSS[l])), (int) Math.floor(y / (16 * MatterGrid.UP[l])), (int) Math.floor(z / (16 * MatterGrid.ACROSS[l])));
                double step = b == null ? 32 : .5 * MatterGrid.UP[b.level];
                if (b != null) {
                    int cx = Math.floorMod((int) Math.floor(x / MatterGrid.ACROSS[b.level]), 16), cy = Math.floorMod((int) Math.floor(y / MatterGrid.UP[b.level]), 16), cz = Math.floorMod((int) Math.floor(z / MatterGrid.ACROSS[b.level]), 16);
                    int k = 4 * (b.slot % e.ax * MatterEngine.PAD + 1 + cx + px * (b.slot / e.ax % e.ay * MatterEngine.PAD + 1 + cy + py * (b.slot / (e.ax * e.ay) * MatterEngine.PAD + 1 + cz)));
                    depth += (all[0].get(k) + all[0].get(k + 1) + all[0].get(k + 2) + all[1].get(k) + all[1].get(k + 1)) * step * Math.exp(-t * e.air[0] * Math.exp(-Math.max(y - e.eyeY, 0) / 2 * e.air[1]));
                }
                t += step;
            }
            most = Math.max(most, depth); n++; if (1 - Math.exp(-depth) > Leaving.SEEN) seen++; else if (1 - Math.exp(-depth) > Leaving.UNSEEN) some++;
        }
        for (FloatBuffer f : all) MemoryUtil.memFree(f);
        double[] at = new double[6]; for (Brick b : e.grid.at) if (b != null) { int k = b.contrast <= 0 ? 0 : b.contrast < Leaving.UNSEEN ? 1 : b.contrast < Leaving.SEEN ? 2 : 3; at[k] += b.soot + b.dust; if (b.thin > 0) at[4] += b.soot + b.dust; at[5] += b.soot + b.dust; }
        System.out.printf(Locale.ROOT, "  matter by what is seen of it: out of reach %.3f, unseen %.3f, at the edge %.3f, seen %.3f; told to go %.3f%n", at[0] / at[5], at[1] / at[5], at[2] / at[5], at[3] / at[5], at[4] / at[5]);
        return String.format(Locale.ROOT, "contrast %.3f by the cells, %.3f by the bricks; %.1f %% of the rays plain, %.1f %% at the edge of sight", 1 - Math.exp(-most), by, 100. * seen / n, 100. * some / n);
    }
}
