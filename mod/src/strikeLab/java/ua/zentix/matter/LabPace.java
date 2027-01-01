package ua.zentix.matter;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How fast the smoke of a charge moves, for {@code run.sh strike … pace=.25}: of all smoke and dust, thrown grains apart, by its extinction, how far from the charge half and nearly all of it is, how high, and at what speed it goes.
 * Beside a charge of another size the same line says whether the cloud grows and slows as it should: a size grows as ∛W, the pace of a cloud that its own heat lifts as √(g·size).
 */
record LabPace(double t, double half, double reach, double high, double top, double mean, double fast) {
    private record Cell(double much, double away, double high, double speed) {}

    static LabPace of(MatterEngine e, double t, double x0, double base, double z0) {
        FloatBuffer u = LabMushroom.volume(e.u), m = LabMushroom.volume(e.m); int P = MatterEngine.PAD, wide = e.ax * P, tall = e.ay * P; List<Cell> all = new ArrayList<>(); double sum = 0, rise = 0, mean = 0;
        for (Brick b : e.grid.at) if (b != null) {
            double w = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                int c = 4 * (((b.slot / (e.ax * e.ay) * P + z + 1) * tall + b.slot / e.ax % e.ay * P + y + 1) * wide + b.slot % e.ax * P + x + 1); double much = (m.get(c) + m.get(c + 1) + m.get(c + 2)) * w * w * h; if (!(much > 0)) continue;
                double high = (b.y * 16 + y + .5) * h - base, speed = Math.sqrt(u.get(c) * u.get(c) + u.get(c + 1) * u.get(c + 1) + u.get(c + 2) * u.get(c + 2));
                all.add(new Cell(much, Math.hypot((b.x * 16 + x + .5) * w - x0, (b.z * 16 + z + .5) * w - z0), high, speed)); sum += much; rise += much * high; mean += much * speed;
            }
        }
        return new LabPace(t, part(all, sum, .5, Cell::away), part(all, sum, .95, Cell::away), rise / sum, part(all, sum, .95, Cell::high), mean / sum, part(all, sum, .95, Cell::speed));
    }

    /** What {@code share} of the matter is under. */
    private static double part(List<Cell> all, double sum, double share, java.util.function.ToDoubleFunction<Cell> of) {
        all.sort(java.util.Comparator.comparingDouble(of)); double s = 0; for (Cell c : all) if ((s += c.much) >= share * sum) return of.applyAsDouble(c); return Double.NaN;
    }

    @Override public String toString() { return String.format(Locale.ROOT, "PACE %.2f s: half within %.1f m, 95 %% within %.1f; mean height %.1f m, 95 %% under %.1f; mean speed %.1f m/s, 95 %% under %.1f", t, half, reach, high, top, mean, fast); }
}
