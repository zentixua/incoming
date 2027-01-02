package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** The law's answers by one number, block for block and moment for moment: FROZEN=1 on its own air, without on the one that takes several charges. Args: seed. */
final class Same {
    public static void main(String[] a) {
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0])); double[] kg = {1, 4, 19};
        long[] h = IntStream.range(0, sc.size() * 3).parallel().mapToLong(i -> { Mark.Scene s = sc.get(i / 3); int[] c = s.charge(); long v = 0; for (Blown.Gone g : Blown.burst(s.town(), s.at(), c[0], c[1], c[2], kg[i % 3])) v = 31 * v + g.hashCode(); return v; }).toArray();
        System.out.println(h.length + " runs: " + Arrays.hashCode(h));
    }
}
