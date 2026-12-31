import java.util.*;

/** S27: does a light gas gather under the ceiling and go on through a door. Two rooms of 8 x 4 x 8, a door of 2 between them, shut to the open but for a crack; methane from a pipe, 0.1 kg/s for 20 s; shares of the room's air, % by volume. */
final class Layer {
    public static void main(String[] a) {
        World w = (x, y, z) -> !(World.in(y, 0, 3) && World.in(z, 0, 7) && (World.in(x, 0, 7) || World.in(x, 9, 16)) || x == 8 && World.in(y, 0, 1) && z == 4 || x == -1 && y == 0 && z == 0);
        for (int way = 0; way < 6; way++) for (int high : new int[]{0, 3}) {
            int cube = way < 3 ? 8 : new int[]{7, 4, 1}[way - 3];
            Mesh.slices = way > 0;
            Flow.turns = way > 1;
            Flow f = new Flow(Mesh.of(w, -1, -1, -1, 18, 5, 9, Mesh.even(cube), true));
            f.gases.put("methane", new double[f.n]);
            int at = f.m.at(4, high, 4);
            System.out.println((way == 0 ? "cubes of 8" : way == 1 ? "slices of one block" : "slices, and what is lighter rises, pieces " + cube + " wide") + ", the pipe " + (high == 0 ? "at the floor" : "under the ceiling") + ": by height, room of the pipe | the next room");
            for (int t = 0; t < 1800; t++) {
                double dt = .05;
                if (t < 400) { double kg = .1 * dt; f.gases.get("methane")[at] += kg; f.mass[at] += kg; f.energy[at] += kg * 8.314 / .016 * Flow.T0 / Flow.G1; }
                f.tick(dt, 1, 10);
                if (t == 399 || t == 1799) {
                    StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "   after %2.0f s:", (t + 1) * dt));
                    for (int x : new int[]{4, 13}) { for (int y = 0; y < 4; y++) { int n = f.m.at(x, y, 4); s.append(String.format(Locale.ROOT, "%6.1f", 100 * f.gases.get("methane")[n] / f.m.vol[n] / .016 / (f.p[n] / 8.314 / Flow.T0))); } s.append(x == 4 ? "  |" : ""); }
                    double all = f.outOf.getOrDefault("methane", 0.);
                    for (double v : f.gases.get("methane")) all += v;
                    System.out.println(s + String.format(Locale.ROOT, "   (kg in all %.6f)", all));
                }
            }
        }
    }
}
