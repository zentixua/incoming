package ua.zentix.destruction.law;
import java.nio.file.*;
import java.util.*;
/** new lands against the equations, by Push's own gauges */
final class Atq {
    static final int F = Hills.F;
    static Hills.Scene scene(String n, Town t, int[] c, double kg) { Town h = Hills.rigid(); List<int[]> b = Hills.put(t, h, Trial.blocks(h), F); return new Hills.Scene(n, Arrays.toString(c), t, b, c, kg); }
    public static void main(String[] a) throws Exception {
        Blown.SURE = 0; double kg = 5, dx = Double.parseDouble(a[0]); Path file = Path.of(a[1]); Map<String, String> kept = new HashMap<>();
        if (Files.exists(file)) for (String l : Files.readAllLines(file)) { int i = l.indexOf(" = "); kept.put(l.substring(0, i), l.substring(i + 3)); }
        List<Hills.Scene> l = new ArrayList<>();
        int[] up = {12, F, 3}, far = {14, F, 3};
        l.add(scene("plain", Hills.land((x, z) -> F), up, kg));
        Town t = Hills.land((x, z) -> F + 12); t.box(-3, F, -3, 16, F + 5, 9, Stuff.AIR); l.add(scene("cavern 20x13, 6 high, outside the house", t, up, kg));
        t = Hills.land((x, z) -> F + 12); t.box(-3, F, -3, 16, F + 5, 9, Stuff.AIR); l.add(scene("cavern, in the house", t, new int[]{4, F, 3}, kg));
        t = Hills.land((x, z) -> x >= 9 && x <= 20 && z >= 2 && z <= 4 || x < 9 && x > -12 && z > -12 && z < 18 ? F : F + 8); l.add(scene("ravine 3 wide ending at the wall", t, far, kg));
        t = Hills.land((x, z) -> F); t.box(11, F - 8, 2, 13, F - 1, 4, Stuff.AIR); l.add(scene("charge at the bottom of a shaft 3x3, 8 deep", t, new int[]{12, F - 8, 3}, kg));
        l.add(scene("charge at the mouth of that shaft", t, new int[]{12, F, 3}, kg));
        t = Hills.land((x, z) -> F); t.box(11, F, -6, 11, F + 7, 12, Hills.WATER); l.add(scene("water curtain 1 thick", t, far, kg));
        t = Hills.land((x, z) -> x == 11 || x == 12 ? F + 3 : F); l.add(scene("ridge 2 wide, 3 high", t, new int[]{15, F, 3}, kg));
        t = Hills.land((x, z) -> F); t.box(9, F + 5, -8, 20, F + 8, 14, Stuffs.SOIL); t.box(17, F, -8, 20, F + 8, 14, Stuffs.SOIL); l.add(scene("under an overhang 8 deep, 5 up", t, up, kg));
        t = Hills.land((x, z) -> x < 9 && x >= 0 && z >= 0 && z < 7 ? F : F + 4); l.add(scene("house in a pit as large as itself, charge on the rim", t, new int[]{12, F + 4, 3}, kg));
        t = Hills.land((x, z) -> x < 11 && x >= -2 && z >= -2 && z < 9 ? F : F + 5); l.add(scene("pit 2 wider, charge in it", t, new int[]{10, F, 3}, kg));
        l.add(scene("charge 6 up in the air, plain", Hills.land((x, z) -> F), new int[]{13, F + 6, 3}, kg));
        for (Hills.Scene s : l) {
            if (a.length > 2 && Arrays.stream(a, 2, a.length).noneMatch(s.name()::contains)) continue;
            List<Push.Gauge> g = Push.gauges(s);
            double[][] w = Push.law(s, g), e = Push.truth(s, g, dx, kept, file);
            int ok = 0, all = 0; StringBuilder b = new StringBuilder();
            for (int k = 0; k < g.size(); k++) { b.append(String.format("   %-24s", g.get(k).name())); boolean any = false; for (int u = 0; u < 5; u++) { double x = w[k][u], y = e[k][u]; boolean r = Math.abs(x - y) < 30 || x / y < 1.5 && y / x < 1.5 && x * y > 0; if (x >= 30 || y >= 30) { all++; any = true; if (r) ok++; } b.append(String.format(Locale.ROOT, " %6.0f/%-6.0f%s", x, y, r ? " " : "!")); } b.append("\n"); }
            System.out.printf("%s: %d of %d that press%n%s", s.name(), ok, all, b); System.out.flush();
        }
    }
}
