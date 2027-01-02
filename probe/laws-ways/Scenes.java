/** Places with walls, the same for the judge and for the engine: who asks for what. */
final class Scenes {
    interface Solid { boolean at(int x, int y, int z); }
    record Case(Solid solid, double[] at, double kg, double[][] gauges, int[] box, double most) {}
    static final double S = 1 / .28575, C4 = 1.127, KG = .3402 * C4 * S * S * S;

    static Case of(String name) {
        switch (name) {
            // the shapes of WES SL-84-22, as T15 has them: a mouth in a plate, 5 blocks, then a corner or a side way
            case "55", "57", "46": {
                boolean side = name.equals("46");
                double off = (name.equals("55") ? .875 : .402) * S;
                Solid w = (x, y, z) -> {
                    boolean one = x >= 0 && x <= (side ? 14 : 5) && y == 0 && z == 0, two = x == 5 && y == 0 && z <= 0 && z >= -9;
                    return !(one || two) && x >= 0 && x <= 15 && Math.abs(y) <= 3 && z <= 3 && z >= -9;
                };
                double[] d = {.762, 1.0668}, t = {.6096, .9144, 1.6764, 2.286};
                double[][] g = new double[side ? 8 : 6][];
                for (int i = 0; i < 2; i++) g[i] = new double[]{d[i] * S, .5, .5};
                for (int i = 0; i < 4; i++) g[i + 2] = new double[]{5.5, .5, .5 - t[i] * S};
                if (side) { g[6] = new double[]{5.5 + (2.286 - 1.6764) * S, .5, .5}; g[7] = new double[]{5.5 + (2.5908 - 1.6764) * S, .5, .5}; }
                return new Case(w, new double[]{Math.floor(-off) + .5, .5, .5}, KG, g, new int[]{-8, -4, -10, 17, 5, 5}, .032);
            }
            // what each of the two walls of that mouth gives: no walls at all; the plate alone is not asked; a straight way without a turn, with the plate and without
            case "free", "free8", "free19": {
                double[][] g = new double[12][];
                for (int i = 0; i < 12; i++) g[i] = new double[]{i + 1.5, .5, .5};
                return new Case((x, y, z) -> false, new double[]{.5, .5, .5}, name.equals("free") ? KG : Double.parseDouble(name.substring(4)), g, new int[]{-5, -7, -7, 15, 8, 8}, .025);
            }
            case "go57", "go55", "bare57", "bare55": {
                double off = (name.endsWith("55") ? .875 : .402) * S;
                int face = name.startsWith("go") ? 3 : 1;
                double[][] g = new double[12][];
                for (int i = 0; i < 12; i++) g[i] = new double[]{i + .5, .5, .5};
                return new Case((x, y, z) -> x >= 0 && (y != 0 || z != 0) && Math.abs(y) <= (x == 0 ? face : 1) && Math.abs(z) <= (x == 0 ? face : 1), new double[]{Math.floor(-off) + .5, .5, .5}, KG, g, new int[]{-8, -5, -5, 15, 6, 6}, .03);
            }
            // a charge in the middle of a straight way, w blocks wide and high
            case "in1", "in3", "in5": {
                int h = (name.charAt(2) - '0') / 2;
                double[] r = {1, 2, 3, 4, 6, 8, 12, 16, 24, 32};
                double[][] g = new double[r.length][];
                for (int i = 0; i < r.length; i++) g[i] = new double[]{r[i] + .5, .5, .5};
                return new Case((x, y, z) -> Math.abs(y) > h || Math.abs(z) > h, new double[]{.5, .5, .5}, h == 0 ? 8 : 19, g, new int[]{-40, -h - 1, -h - 1, 41, h + 2, h + 2}, .09);
            }
            // a street 7 wide between houses 9 high, the charge on its ground in the middle; then 5 wide, 15 high; then 7 wide, 2, 4 and 7 high
            case "street7", "street5", "low2", "low4", "low7": {
                int w = name.equals("street5") ? 2 : 3, top = name.startsWith("low") ? name.charAt(3) - '0' : w == 3 ? 9 : 15;
                double[] r = {2, 4, 6, 8, 12, 16, 24, 32};
                double[][] g = new double[r.length][];
                for (int i = 0; i < r.length; i++) g[i] = new double[]{r[i] + .5, 1.5, .5};
                return new Case((x, y, z) -> y < 0 || y < top && Math.abs(z) > w && Math.abs(z) < w + 5, new double[]{.5, .5, .5}, 19, g, new int[]{-4, -1, -14, 38, 24, 15}, .09);
            }
            // flat ground, to see what the judge itself loses
            case "ground": {
                double[] r = {2, 4, 6, 8, 12, 16, 24, 32};
                double[][] g = new double[r.length][];
                for (int i = 0; i < r.length; i++) g[i] = new double[]{r[i] + .5, 1.5, .5};
                return new Case((x, y, z) -> y < 0, new double[]{.5, .5, .5}, 19, g, new int[]{-4, -1, -14, 38, 24, 15}, .09);
            }
            // three wide: a corner, a side way; the charge 4 before the mouth
            case "turn3", "side3": {
                boolean side = name.equals("side3");
                Solid w = (x, y, z) -> {
                    boolean one = x >= 0 && x <= (side ? 30 : 13) && Math.abs(y) <= 1 && Math.abs(z) <= 1, two = x >= 11 && x <= 13 && Math.abs(y) <= 1 && z <= 0 && z >= -20;
                    return !(one || two) && x >= 0 && x <= 31 && Math.abs(y) <= 4 && z <= 4 && z >= -20;
                };
                double[][] g = {{4.5, .5, .5}, {8.5, .5, .5}, {12.5, .5, -4.5}, {12.5, .5, -8.5}, {12.5, .5, -14.5}, {18.5, .5, .5}, {24.5, .5, .5}};
                if (!side) g = java.util.Arrays.copyOf(g, 5);
                return new Case(w, new double[]{-3.5, .5, .5}, 19, g, new int[]{-9, -5, -21, 33, 6, 6}, .09);
            }
            // T15's cave: the charge in a hall 9 x 5 x 9, a way out 3 wide that is 6 blocks long, and one that turns and is 35 long
            case "cave": {
                Solid w = (x, y, z) -> {
                    if (x > 10 || z < -28) return false;
                    if (x >= -4 && x <= 4 && y >= 0 && y <= 4 && z >= -4 && z <= 4) return false;
                    if (y >= 0 && y <= 2 && z >= -1 && z <= 1 && x >= -12 && x <= 10) return false;
                    return !(y >= 0 && y <= 2 && x >= -12 && x <= -10 && z <= 1);
                };
                return new Case(w, new double[]{.5, 2.5, .5}, 19, new double[][]{{5.5, 1.5, .5}, {7.5, 1.5, .5}, {9.5, 1.5, .5}, {10.5, 1.5, .5}, {-6.5, 1.5, .5}, {-10.5, 1.5, -4.5}, {-10.5, 1.5, -12.5}, {-10.5, 1.5, -20.5}, {-10.5, 1.5, -27.5}}, new int[]{-14, -2, -33, 16, 8, 7}, .11);
            }
            default: throw new IllegalArgumentException(name);
        }
    }
}
