package ua.zentix.matter;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Two states beside each other, {@code one=} and {@code two=}: by level, how far the walls, the air and the matter of the same cells are apart, and where most. Fails where they are no longer the same cloud. Two runs of the game itself are
 * .3-.7 % of the matter and 3-8 % of the finest air apart at .4 s (a frame's clock passes a step's beginning at another moment each time), walls and bricks not at all.
 */
final class LabSame {
    /** Most of the walls, of the matter and of the bricks that may be another's. */
    private static final double WALLS = .001, MATTER = .02, BRICKS = .03;
    /** A kind that is less of all there is than this is the rounding of the volumes' halves: a surface burst's soot is a billionth of its dust. */
    private static final double TRACE = 1e-6;

    /** What the volumes hold: each is judged by itself too, over all levels by the cells' size, or heat would hide dust. */
    private static final String[] KINDS = {"soot", "fine dust", "coarse dust", "heat", "mist", "grains", null, null};

    private LabSame() {}

    static void run(Map<String, String> set) throws Exception {
        File[] of = {new File(set.get("one")), new File(set.get("two"))}; MatterEngine[] e = new MatterEngine[2]; FloatBuffer[][] v = new FloatBuffer[2][];
        for (int i = 0; i < 2; i++) {
            LabState.Head h = LabState.head(of[i]); LabWorld w = new LabWorld(0, 0, 1, 1, -16, 0); w.hills = (x, z) -> 65; e[i] = new MatterEngine(h.slots(), w); LabState.load(e[i], of[i]); System.out.println(of[i] + ": " + h.scene() + ", " + e[i].time() + " s, bricks " + e[i].bricksInUse());
            v[i] = new FloatBuffer[]{LabMushroom.volume(e[i].a), LabMushroom.volume(e[i].u), LabMushroom.volume(e[i].m), LabMushroom.volume(e[i].n)};
        }
        String[] names = {"walls", "air", "matter", "mist"}; int pad = MatterEngine.PAD, wide = e[0].ax * pad, high = e[0].ay * pad;
        int total = 0, strange = 0; double held = 0; double[] kindOff = new double[8], kind = new double[8]; List<String> parted = new ArrayList<>();
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            int both = 0, alone = 0; double[] off = new double[4], all = new double[4], most = new double[4]; double[][] apart = new double[2][4], whole = new double[2][4]; String[] at = {"", "", "", ""};
            for (Brick b : e[1].grid.at) if (b != null && b.level == l && e[0].grid.get(l, b.x, b.y, b.z) == null) alone++;
            for (Brick b : e[0].grid.at) {
                if (b == null || b.level != l) continue; Brick c = e[1].grid.get(l, b.x, b.y, b.z); if (c == null) { alone++; continue; } both++;
                for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int i = place(e[0], b, x, y, z, wide, high), j = place(e[1], c, x, y, z, wide, high);
                    for (int k = 0; k < 4; k++) { double d = 0, s = 0; for (int q = 0; q < (k == 1 ? 3 : 4); q++) { double p = v[0][k].get(i + q), r = v[1][k].get(j + q); d = Double.isNaN(p - r) ? Double.NaN : Math.max(d, Math.abs(p - r)); s = Math.max(s, Math.abs(p)); if (k > 1) { apart[k - 2][q] += Math.abs(p - r); whole[k - 2][q] += Math.max(Math.abs(p), Math.abs(r)); } }
                        off[k] += d; all[k] += s; if (d > most[k]) { most[k] = d; at[k] = String.format(Locale.ROOT, "%.4g at %.0f %.0f %.0f", d, (b.x * 16 + x + .5) * MatterGrid.ACROSS[l], (b.y * 16 + y + .5) * MatterGrid.UP[l], (b.z * 16 + z + .5) * MatterGrid.ACROSS[l]); } }
                }
            }
            if (both + alone == 0) continue; total += both + alone; strange += alone; if (!(off[0] <= WALLS * all[0])) parted.add("walls at level " + l); if (!(off[2] <= MATTER * all[2])) parted.add("matter at level " + l);
            double cell = (double) MatterGrid.ACROSS[l] * MatterGrid.ACROSS[l] * MatterGrid.UP[l]; for (int k = 0; k < 8; k++) { kindOff[k] += cell * apart[k / 4][k % 4]; kind[k] += cell * whole[k / 4][k % 4]; }
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "SAME L%d: %d bricks of both, %d of one;", l, both, alone));
            for (int k = 0; k < 4; k++) line.append(String.format(Locale.ROOT, " %s %.3g%% (%s)", names[k], 100 * off[k] / Math.max(all[k], 1e-12), at[k])); System.out.println(line);
        }
        for (int k = 0; k < 8; k++) if (KINDS[k] != null) held += kind[k];
        for (int k = 0; k < 8; k++) if (KINDS[k] != null && kind[k] > TRACE * held) { double part = kindOff[k] / kind[k]; System.out.printf(Locale.ROOT, "SAME %s: %.3g%%%n", KINDS[k], 100 * part); if (!(part <= MATTER)) parted.add(KINDS[k]); }
        if (total == 0) parted.add("no bricks at all"); if (held == 0) parted.add("no matter at all"); if (strange > BRICKS * total) parted.add(strange + " of " + total + " bricks"); if (Math.abs(e[0].time() - e[1].time()) > 1e-3) parted.add("their time");
        System.out.println(parted.isEmpty() ? "SAME: yes" : "SAME: NO, they part in " + String.join(", ", parted)); if (!parted.isEmpty()) System.exit(1);
    }

    private static int place(MatterEngine e, Brick b, int x, int y, int z, int wide, int high) { return 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * high + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * wide + b.slot % e.ax * MatterEngine.PAD + x + 1); }
}
