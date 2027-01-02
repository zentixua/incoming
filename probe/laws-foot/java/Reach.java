package ua.zentix.destruction.law;

/** How far the blocks of Ronan Point's corner are from what holds them, at one height, once the two walls are gone: any way, then by each side. Reach <y>. */
final class Reach {
    public static void main(String[] a) throws Exception {
        Real.Case c = Real.cases().getFirst();
        Stand s = Blown.stand(c.town(), Real.blocks(c.town()));
        for (int i = 0; i < s.n; i++) for (int[] b : ((Real.Take) c.event()).boxes()) if (Real.in(b, new int[]{s.x[i], s.y[i], s.z[i]})) s.here[i] = false;
        var m = Stand.class.getDeclaredMethod("ways", int.class); m.setAccessible(true);
        int y = Integer.parseInt(a[0]);
        for (int k : new int[]{4, 0, 1, 2, 3}) {
            int[] w = (int[]) m.invoke(s, k);
            System.out.println("side " + k);
            for (int z = 0; z <= 9; z++) { StringBuilder l = new StringBuilder(); for (int x = 0; x <= 7; x++) { int i = s.at(x, y, z); l.append(String.format("%6s", i < 0 || !s.here[i] ? "." : w[i] > 99999 ? "-" : "" + w[i])); } System.out.println(l); }
        }
    }
}
