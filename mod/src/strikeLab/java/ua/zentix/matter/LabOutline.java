package ua.zentix.matter;

import java.nio.FloatBuffer;
import java.util.Locale;

/**
 * The outline of a strike's smoke in numbers: what the cells hold about it, looked at along the south, less the haze that stands beside it. The same strike alone and in another's smoke is so told apart without a picture's light.
 */
final class LabOutline {
    private LabOutline() {}

    /** Half the width and the height of what is looked at, and half its depth along the sight, m. */
    private static final int WIDE = 120, HIGH = 200, DEEP = 120;

    /** One line: how high and wide it is where it takes half of the light, over how many m its edge fades ({@code edge}), the longest upright piece of its sides ({@code cut}), its amounts and the cells it lies in. */
    static String of(MatterEngine e, float x, float base, float z) {
        FloatBuffer m = LabMushroom.volume(e.m); int p = MatterEngine.PAD, w = e.ax * p, h = e.ay * p; double[][] depth = new double[HIGH][2 * WIDE]; double[] cells = new double[MatterGrid.LEVELS]; double all = 0, lift = 0;
        for (int j = 0; j < HIGH; j++) for (int i = 0; i < 2 * WIDE; i++) for (double k = -DEEP; k < DEEP; ) {
            double px = x - WIDE + i + .5, py = base + j + .5, pz = z + k; Brick b = null; int l = 0, cx = 0, cy = 0, cz = 0;
            for (; l < e.grid.deep; l++) { cx = (int) Math.floor(px / MatterGrid.ACROSS[l]); cy = (int) Math.floor(py / MatterGrid.UP[l]); cz = (int) Math.floor((pz + 1e-3) / MatterGrid.ACROSS[l]); b = e.grid.get(l, cx >> 4, cy >> 4, cz >> 4); if (b != null) break; }
            double step = b == null ? 8 - (pz + 1e-3 - Math.floor((pz + 1e-3) / 8) * 8) : Math.min((cz + 1) * MatterGrid.ACROSS[l] - pz, DEEP - k); k += Math.max(step, .01); if (b == null) continue;
            int c = 4 * (((b.slot / (e.ax * e.ay) * p + (cz & 15) + 1) * h + b.slot / e.ax % e.ay * p + (cy & 15) + 1) * w + b.slot % e.ax * p + (cx & 15) + 1);
            double t = (m.get(c) + m.get(c + 1) + m.get(c + 2)) * step; depth[j][i] += t; cells[l] += t;
        }
        // the haze it stands in is that of the clearer of the two borders at each height
        double[][] through = new double[HIGH][2 * WIDE]; int top = 0, left = 2 * WIDE, right = 0; double fades = 0, round = 0;
        for (int j = 0; j < HIGH; j++) { double haze = Math.min(depth[j][2], depth[j][2 * WIDE - 3]); for (int i = 0; i < 2 * WIDE; i++) { double own = Math.max(depth[j][i] - haze, 0); all += own; lift += own * (j + .5); through[j][i] = Math.exp(-own); if (through[j][i] < .5) { top = j + 1; left = Math.min(left, i); right = Math.max(right, i + 1); } } }
        for (int j = 0; j < HIGH - 1; j++) for (int i = 0; i < 2 * WIDE - 1; i++) { double t = through[j][i]; if (t > .2 && t < .8) fades++; if (t < .5 != through[j][i + 1] < .5) round++; if (t < .5 != through[j + 1][i] < .5) round++; }
        // a contour of whole metres is 4/pi longer than a smooth one
        round *= Math.PI / 4; StringBuilder by = new StringBuilder(); double sum = 0; for (double c : cells) sum += c; for (int l = 0; l < cells.length; l++) if (cells[l] > .01 * sum) by.append(String.format(Locale.ROOT, " %.4gm:%.0f%%", MatterGrid.ACROSS[l], 100 * cells[l] / sum));
        return String.format(Locale.ROOT, "OUTLINE t=%.2f high %d wide %d edge %.2f cut %d/%d amount %.0f middle %.1f;%s; tight %.2f far %s bricks %d refused %d", e.time(), top, Math.max(right - left, 0), round == 0 ? 0 : fades / round, side(through, true), side(through, false), all, all == 0 ? 0 : lift / all, by, e.tight(), e.giving(), e.bricksInUse(), e.grid.refused);
    }

    /** The longest piece of a side that stays within a metre of an upright line, m. */
    private static int side(double[][] through, boolean left) {
        int most = 0; int[] at = new int[HIGH]; for (int j = 0; j < HIGH; j++) { at[j] = -1; for (int i = 0; i < 2 * WIDE; i++) { int k = left ? i : 2 * WIDE - 1 - i; if (through[j][k] < .5) { at[j] = k; break; } } }
        for (int j = 0; j < HIGH; j++) { int lo = at[j], hi = lo; for (int k = j; k < HIGH && at[k] >= 0; k++) { lo = Math.min(lo, at[k]); hi = Math.max(hi, at[k]); if (hi - lo > 1) break; most = Math.max(most, k - j + 1); } }
        return most;
    }
}
