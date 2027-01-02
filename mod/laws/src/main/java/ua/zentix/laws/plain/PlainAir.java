package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Air;
import ua.zentix.laws.seam.Struck;

import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/** One piece of air for the whole box, shut. What is given stays in it. */
public final class PlainAir implements Air {
    private static final double CP = 1005, CV = 718, RHO = 1.225, CALM = 288.15, P0 = 101_325;

    @Override public Room again(Shut shut, byte[] saved) { return null; }

    @Override public Room room(Shut shut, int x0, int y0, int z0, int x1, int y1, int z1) {
        int free = 0;
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!shut.at(x, y, z)) free++;
        int size = free;
        return new Room() {
            private final Map<String, Double> has = new TreeMap<>(Map.of("oxygen", .232 * RHO * size));
            private double heat;
            private int room = size;

            @Override public int at(int x, int y, int z) { return x < x0 || y < y0 || z < z0 || x > x1 || y > y1 || z > z1 || shut.at(x, y, z) ? -1 : 0; }
            @Override public double over(int p) { return p < 0 || room == 0 ? 0 : P0 * (warmth(p) / CALM * size / room - 1); }
            @Override public double warmth(int p) { return p < 0 || room == 0 ? CALM : CALM + heat / (RHO * size * CV); }
            @Override public double kg(int p, String s) { return p < 0 ? 0 : has.getOrDefault(s, 0.); }
            @Override public double size(int p) { return p < 0 ? 0 : room; }
            @Override public double give(int p, double joules, SortedMap<String, Double> kg) {
                if (p < 0) return 0;
                double j = Math.max(joules, -heat);
                heat += j;
                kg.forEach((s, k) -> has.merge(s, k, (a, b) -> Math.max(0, a + b)));
                return j;
            }
            @Override public void changed(Shut now, int x, int y, int z) { room += now.at(x, y, z) ? -1 : 1; }
            @Override public void on(double seconds) {}
            @Override public boolean calm() { return true; }
            @Override public List<Struck.Out> out() { return List.of(); }
            @Override public byte[] save() { return new byte[0]; }
        };
    }
}
