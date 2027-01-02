package ua.zentix.destruction.law;
import air.Truth;
import front.OneFront;
import java.util.*;
import java.util.stream.*;
/** H4: the front on land without a building, and behind a screen on every bearing: what comes to a place as a share of what comes as far off on the plain, by the front and by the equations. Args: cell, m; words of the scenes. */
final class Brow {
    static final int F = 20, FAR = 24;
    interface Shape { boolean solid(int x, int y, int z); }
    record Scene(String name, Shape s, int cx, int[][] places) {}
    static Scene land(String n, Hills.Land l, int cx, int... xs) { return new Scene(n, (x, y, z) -> y < l.top(x, z), cx, Arrays.stream(xs).mapToObj(x -> new int[]{x, l.top(x, 0), 0}).toArray(int[][]::new)); }
    static Scene screen(int deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        // 16 wide, 5 high, 8 m off, a block thick and shut on the slant too
        Shape w = (x, y, z) -> { if (y < F) return true; if (y >= F + 5) return false; double on = x * c + z * s, by = -x * s + z * c; return Math.abs(by) <= 8 && Math.abs(on - 8) <= .5 * (Math.abs(c) + Math.abs(s)); };
        return new Scene("screen at " + deg, w, 0, IntStream.of(11, 14, 18, 22).mapToObj(r -> new int[]{(int) Math.round(r * c), F, (int) Math.round(r * s)}).toArray(int[][]::new));
    }
    static double[][] kept(String key, java.util.function.Supplier<double[][]> how) throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of(System.getProperty("kept", "results/equations-front.txt"));
        if (java.nio.file.Files.exists(p)) for (String l : java.nio.file.Files.readAllLines(p)) if (l.startsWith(key + " = ")) return Arrays.stream(l.substring(key.length() + 3).split(" \\| ")).map(q -> Arrays.stream(q.split(" ")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new);
        double[][] r = how.get();
        java.nio.file.Files.writeString(p, key + " = " + Arrays.stream(r).map(q -> Arrays.stream(q).mapToObj(v -> String.format(Locale.ROOT, "%.2f", v)).collect(Collectors.joining(" "))).collect(Collectors.joining(" | ")) + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        return r;
    }
    static List<Scene> all() {
        List<Scene> l = new ArrayList<>();
        for (double g : new double[]{.25, .5, 1}) { Hills.Land w = (x, z) -> F + (int) Math.floor(g * x + .5); l.add(land("slope " + g + ", down and up", w, 0, -16, -11, -7, -4, 4, 7, 11, 16)); }
        l.add(land("plain, then 1:1 down from 4 on", (x, z) -> F - Math.max(0, x - 3), 0, 3, 5, 7, 10, 14));
        l.add(land("plain, then a cliff of 12 from 4 on", (x, z) -> x > 3 ? F - 12 : F, 0, 3, 5, 8, 12, 16));
        l.add(land("plain, then 1:1 up from 4 on, 6 high, and on", (x, z) -> F + Math.max(0, Math.min(6, x - 3)), 0, 3, 6, 9, 12, 16));
        l.add(land("a ridge 1:1, 5 high, 4 off", (x, z) -> F + Math.max(0, 5 - Math.abs(x - 9)), 0, 6, 9, 12, 15, 19));
        l.add(land("before a cliff of 12, 5 off", (x, z) -> x > 4 ? F + 12 : F, 0, -12, -8, -4, 2, 4));
        for (int d : new int[]{0, 15, 30, 45}) l.add(screen(d));
        return l;
    }
    public static void main(String[] a) throws Exception {
        double dx = Double.parseDouble(a[0]), kg = 5;
        List<Scene> l = all().stream().filter(s -> a.length == 1 || Arrays.stream(a, 1, a.length).anyMatch(s.name::contains)).toList();
        int[] rs = IntStream.rangeClosed(2, FAR).toArray();
        double[][] plain = kept("plain, " + dx, () -> Truth.front((x, y, z) -> y < F, dx, new int[]{-3, F - 1, -8, FAR + 5, F + 14, 9}, new double[]{.5, F + .5, .5}, kg, Arrays.stream(rs).mapToObj(r -> new int[]{r, F, 0}).toArray(int[][]::new), .07));
        OneFront.Wave w = OneFront.Wave.tnt(kg);
        System.out.printf(Locale.ROOT, "on the plain, equations at %.3f m, kPa and Pa s by metres: %s%n", dx, IntStream.of(2, 6, 10, 14, 18).mapToObj(r -> String.format(Locale.ROOT, "%d: %.1f %.0f (curve %.1f %.0f)", rs[r], plain[r][0] / 1e3, plain[r][1], w.peak(rs[r]) / 1e3, w.impulse(rs[r]))).collect(Collectors.joining(", ")));
        int good = 0, all = 0;
        for (Scene s : l) {
            int cy = F; while (s.s.solid(s.cx, cy, 0)) cy++;
            int oy = cy;
            int[] b = {s.cx - 3, cy - 1, -8, s.cx + 4, cy + 12, 9};
            for (int[] p : s.places) for (int k = 0; k < 3; k++) { b[k] = Math.min(b[k], p[k] - (k == 1 ? 1 : 5)); b[k + 3] = Math.max(b[k + 3], p[k] + (k == 1 ? 8 : 6)); }
            int cy1 = cy;
            double[][] e = kept(s.name + ", " + dx, () -> Truth.front((x, y, z) -> s.s.solid(x, y, z), dx, b, new double[]{s.cx + .5, cy1 + .5, .5}, kg, s.places, .07));
            Stuff rock = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);
            OneFront f = new OneFront(new OneFront.Land() {
                public Stuff at(int x, int y, int z) { return s.s.solid(x + s.cx, y + oy, z) ? rock : Stuff.AIR; }
                public int top(int x, int z) { int y = F + 40; while (!s.s.solid(x + s.cx, y, z)) y--; return y - oy; }
                public int low() { return F - 60 - oy; }
                public int high() { return F + 41 - oy; }
            }, 0, 0, 0, w, 60);
            f.field(null);
            Shells h = Boolean.getBoolean("shells") ? new Shells((x, y, z) -> s.s.solid(x + s.cx, y + oy, z), w, FAR, Math.max(-FAR, -oy), FAR) : null;
            System.out.println(s.name);
            for (int k = 0; k < s.places.length; k++) {
                int[] p = s.places[k];
                double ax = p[0] - s.cx, ay = p[1] - cy, r = Math.sqrt(ax * ax + ay * ay + p[2] * p[2]), u = Math.max(0, Math.min(rs.length - 1.001, r - 2));
                int i = (int) u;
                double pp = Math.exp(Math.log(plain[i][0]) * (1 - u + i) + Math.log(plain[i + 1][0]) * (u - i)), pi = Math.exp(Math.log(plain[i][1]) * (1 - u + i) + Math.log(plain[i + 1][1]) * (u - i));
                double ep = e[k][0] / pp, ei = e[k][1] / pi, lp = h != null ? h.share((int) ax, (int) ay, p[2], false) : f.share((int) ax, (int) ay, p[2], false), li = h != null ? h.share((int) ax, (int) ay, p[2], true) : f.share((int) ax, (int) ay, p[2], true);
                StringBuilder q = new StringBuilder(String.format(Locale.ROOT, "   %3d %3d %3d, %4.1f m:", p[0], p[1] - F, p[2], r));
                for (double[] v : new double[][]{{lp, ep}, {li, ei}}) { boolean ok = v[0] / v[1] < 1.5 && v[1] / v[0] < 1.5; if (e[k][0] > 1000) { all++; if (ok) good++; } q.append(String.format(Locale.ROOT, "  %s %.2f / %.2f%s", v[0] == lp && v[1] == ep ? "peak" : "push", v[0], v[1], ok ? " " : "!")); }
                System.out.println(q);
            }
        }
        System.out.println("within 1.5 times: " + good + " of " + all);
    }
}
