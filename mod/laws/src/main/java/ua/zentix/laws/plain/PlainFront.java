package ua.zentix.laws.plain;

import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Front;

/** The open's curve along straight lines; each solid block on the line halves it. Nothing goes round a corner. */
public final class PlainFront implements Front {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** Below this nothing breaks, Pa. */
    private static final double LEAST = 5000;

    @Override public int reach(Curve c) { int r = 1; while (c.peak(r) > LEAST) r++; return r; }
    @Override public double arrives(Curve c, double r) { double s = 0; for (double a = .05; a < r; a += .1) s += .1 / Shock.front(c.peak(a)); return s; }

    @Override public Field run(Land land, int x, int y, int z, Curve c) {
        int reach = reach(c);
        return new Field() {
            @Override public void breaks(Each each) {
                for (int b = Math.max(land.low(), y - reach); b <= Math.min(land.high(), y + reach); b++) for (int a = x - reach; a <= x + reach; a++) for (int d = z - reach; d <= z + reach; d++) {
                    Stuff s = land.at(a, b, d);
                    if (!s.solid() || s.natural()) continue;
                    for (int k = 0; k < 6; k++) { Brings g = land.at(a + D[k][0], b + D[k][1], d + D[k][2]).solid() ? null : brings(a, b, d, k); if (g != null && Break.breaks(Break.press(land, a, b, d, g.peak(), g.push(), k ^ 1))) { each.at(a, b, d, s); break; } }
                }
            }

            @Override public Brings brings(int a, int b, int d, int face) {
                int dx = a + D[face][0] - x, dy = b + D[face][1] - y, dz = d + D[face][2] - z;
                double r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
                if (r > reach) return null;
                double share = 1;
                int n = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
                for (int k = 1; k < n; k++) if (land.at(x + Math.round((float) dx * k / n), y + Math.round((float) dy * k / n), z + Math.round((float) dz * k / n)).solid()) share /= 2;
                double peak = c.peak(r) * share, push = c.push(r) * share;
                return new Brings(peak < LEAST ? 0 : peak, push, Math.E * push / peak, arrives(c, r), share);
            }
        };
    }
}
