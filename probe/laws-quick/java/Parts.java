package ua.zentix.destruction.law;
import java.lang.reflect.*;
import java.util.*;
/** The parts of the solid alone, us a call, warm. */
final class Parts {
    public static void main(String[] a) throws Exception {
        Object[][] calls = {{"ways", 4}, {"ways", 0}, {"loads"}, {"stuck", 1.}, {"rubble"}, {"land"}};
        StringBuilder b = new StringBuilder();
        for (Object[] c : calls) {
            Method m = Arrays.stream(Stand.class.getDeclaredMethods()).filter(q -> q.getName().equals(c[0]) && q.getParameterCount() == c.length - 1).findFirst().orElseThrow(); m.setAccessible(true);
            Object[] args = Arrays.copyOfRange(c, 1, c.length);
            double best = 1e18;
            for (int h = 0; h < 3; h++) { Stand s = new Stand(Blown.stand((Town) Home.OF[h][1], Houses.BLOCKS.get((Town) Home.OF[h][1])));
                for (int t = 0; t < 12; t++) { long z = System.nanoTime(); for (int i = 0; i < 300; i++) m.invoke(s, args); best = Math.min(best, (System.nanoTime() - z) / 300e3); } }
            b.append(String.format(Locale.ROOT, "%s%s %.0f; ", c[0], c.length > 1 ? " " + c[1] : "", best));
        }
        System.out.println(b);
    }
}
