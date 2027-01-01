import java.util.*;

/** The same air wherever it lies: a scene is moved by 1 to 7 blocks against the grid of cubes, with the open ground before it in the grid, and held against the judge. Written by the one who was asked to refute the trial. */
final class Places {
    private static final double[] AT = {.05, .1, .25, .5, 1, 2, 4};

    /** The blocks, the box, the charge, the part whose pressure is asked, a second one or null, and until when the judge goes. */
    private record Scene(World w, int[] box, double x, double y, double z, double kg, int[] one, int[] two, double until, double dx) {}

    private Places() {}

    private static Scene of(String name) {
        return switch (name) {
            case "cave" -> new Scene(World.CAVE, new int[]{-10, -1, -16, 64, 31, 48}, 15.5, 3.5, 12.5, 200, new int[]{0, 0, 0, 30, 10, 30}, new int[]{-9, 0, 10, -1, 5, 18}, 4, 1);
            case "two" -> new Scene((x, y, z) -> !(World.in(y, 0, 7) && World.in(z, 0, 23) && (World.in(x, 0, 23) || World.in(x, 25, 48)) || x == 24 && World.in(y, 0, 1) && z == 12), new int[]{-1, -1, -1, 50, 9, 25}, 12.5, 3.5, 12.5, 20,
                    new int[]{0, 0, 0, 24, 8, 24}, new int[]{25, 0, 0, 49, 8, 24}, 2, 1);
            case "roof" -> new Scene((x, y, z) -> !(World.in(x, 0, 19) && World.in(y, 0, 9) && World.in(z, 0, 19) || World.in(x, 8, 10) && World.in(z, 8, 10) && World.in(y, 10, 13) || y >= 14), new int[]{-1, -1, -1, 21, 40, 21}, 4.5, 3.5, 4.5, 50,
                    new int[]{0, 0, 0, 20, 10, 20}, null, 4, 1);
            case "mouth5" -> new Scene((x, y, z) -> !(World.in(x, 0, 29) && World.in(y, 0, 9) && World.in(z, 0, 29) || World.in(x, 30, 31) && World.in(y, 0, 4) && World.in(z, 10, 14) || x >= 32 && y >= 0), new int[]{-1, -1, -1, 56, 24, 31}, 15.5, 3.5, 12.5, 50,
                    new int[]{0, 0, 0, 30, 10, 30}, null, 4, 1);
            case "tunnel" -> new Scene((x, y, z) -> !(World.in(x, 0, 95) && World.in(y, 0, 2) && World.in(z, 0, 2)), new int[]{-1, -1, -1, 96, 4, 4}, 20.5, 1.5, 1.5, 20, new int[]{0, 0, 0, 48, 3, 3}, new int[]{48, 0, 0, 96, 3, 3}, 1, 1);
            // one room of a house, a door of 1 x 2 to the open
            case "room" -> new Scene((x, y, z) -> y < 0 || World.in(x, -1, 5) && World.in(z, -1, 5) && y <= 3 && !(World.in(x, 0, 4) && World.in(y, 0, 2) && World.in(z, 0, 4) || x == 5 && y < 2 && z == 2), new int[]{-6, -1, -6, 18, 12, 12}, 2.5, 1.5, 2.5, 5,
                    new int[]{0, 0, 0, 5, 3, 5}, null, .5, .5);
            default -> throw new IllegalArgumentException(name);
        };
    }

    static void run(String name, int cube) {
        Scene s = of(name);
        int[] b = s.box;
        System.out.println(name + ", " + (int) s.kg + " kg; t s: " + Arrays.toString(AT));
        Euler e = new Euler(s.w, s.dx, b[0], b[1], b[2], b[3], b[4], b[5]);
        double reach = Math.min(3, Math.max(1, .5 * Math.cbrt(s.kg)));
        e.give(s.x, s.y, s.z, reach, s.kg * Trial.HEAT, s.kg, s.kg);
        double[][] v = new double[3][AT.length];
        for (double[] r : v) Arrays.fill(r, Double.NaN);
        double push = 0;
        for (int k = 0; k < AT.length && AT[k] <= s.until; k++) {
            while (e.time < AT[k] - 1e-9) {
                double dt = Math.min(AT[k] - e.time, e.longest(.45));
                e.step(dt);
                if (s.until <= .5) push += Math.max(0, e.over(in(s.one))) * dt;
            }
            v[0][k] = e.over(in(s.one)) / 1000;
            if (s.two != null) v[1][k] = e.over(in(s.two)) / 1000;
            v[2][k] = s.kg - e.sum(5, in(s.one)) - (s.two == null ? 0 : e.sum(5, in(s.two)));
        }
        tell("judge", v, push);
        for (boolean plain : new boolean[]{true, false}) for (int by = 0; by < cube; by++) {
            Mesh.plain = plain;
            int d = by;
            World w = (x, y, z) -> s.w.solid(x - d, y - d, z - d);
            Mesh m = Mesh.of(w, b[0] + d, b[1] + d, b[2] + d, b[3] + d, b[4] + d, b[5] + d, Mesh.even(cube), true);
            Flow f = new Flow(m);
            f.give(s.x + d, s.y + d, s.z + d, reach, s.kg * Trial.HEAT, s.kg, s.kg);
            int t = 0, steps = 0;
            for (int k = 0; k < AT.length; k++) {
                for (; t * .05 < AT[k] - 1e-9; t++) steps += f.tick(.05, 1, 10);
                v[0][k] = mean(f, w, s.one, d, f.p) / 1000 - Flow.P0 / 1000;
                if (s.two != null) v[1][k] = mean(f, w, s.two, d, f.p) / 1000 - Flow.P0 / 1000;
                v[2][k] = s.kg - dark(f, w, s.one, d) - (s.two == null ? 0 : dark(f, w, s.two, d));
            }
            tell((plain ? "cubes " : "necks ") + "moved " + by + ", " + steps + " steps", v, s.until <= .5 ? mean(f, w, s.one, d, f.push) : 0);
        }
        Mesh.plain = false;
    }

    private static void tell(String name, double[][] v, double push) {
        System.out.printf("%-26s kPa%s |%s | gone kg%s%s%n", name, row(v[0]), row(v[1]), row(v[2]), push > 0 ? String.format(" | push %.1f kPa s", push / 1000) : "");
    }

    private static String row(double[] v) {
        StringBuilder s = new StringBuilder();
        for (double x : v) s.append(Double.isNaN(x) ? "      -" : String.format("%7.1f", x));
        return s.toString();
    }

    private static Euler.In in(int[] r) {
        return (x, y, z) -> x > r[0] && x < r[3] && y > r[1] && y < r[4] && z > r[2] && z < r[5];
    }

    /** Block by block, so that a piece that lies on both sides of a wall counts on both. */
    private static double mean(Flow f, World w, int[] r, int d, double[] of) {
        double s = 0;
        int n = 0;
        for (int x = r[0] + d; x < r[3] + d; x++) for (int y = r[1] + d; y < r[4] + d; y++) for (int z = r[2] + d; z < r[5] + d; z++) if (!w.solid(x, y, z)) {
            s += of[f.m.at(x, y, z)];
            n++;
        }
        return s / n;
    }

    private static double dark(Flow f, World w, int[] r, int d) {
        double s = 0;
        for (int x = r[0] + d; x < r[3] + d; x++) for (int y = r[1] + d; y < r[4] + d; y++) for (int z = r[2] + d; z < r[5] + d; z++) if (!w.solid(x, y, z)) {
            int i = f.m.at(x, y, z);
            s += f.smoke[i] / f.m.vol[i];
        }
        return s;
    }
}
