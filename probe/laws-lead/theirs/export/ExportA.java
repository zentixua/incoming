package ua.zentix.destruction.law;
import java.util.*;
/** Road A's committed cases as plain text. */
final class ExportA {
    static void put(String name, Town t, List<int[]> at, String cause, String bands) { System.out.println("CASE|" + name + "|" + cause + "|" + bands); StringBuilder s = new StringBuilder(); for (int[] p : at) s.append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append(' ').append(t.at(p[0], p[1], p[2]).name()).append(';'); System.out.println(s); }
    static String box(int... b) { return Arrays.stream(b).mapToObj(Integer::toString).reduce((x, y) -> x + " " + y).get(); }
    public static void main(String[] a) {
        String all = "-999 -999 -999 999 999 999 ";
        for (Twenty.Cut c : Twenty.cuts()) put("A " + c.name(), c.t(), Look.blocks(c.t()), "take " + box(c.box()), all + c.from() / 100 + " " + c.to() / 100);
        double[] kg = {1, 4, 19};
        for (Twenty.Blow b : Twenty.blows()) for (int k = 0; k < 3; k++) put("A " + b.name() + ", " + (int) kg[k] + " kg", b.t(), Look.blocks(b.t()), "charge " + kg[k] + " " + box(b.at()), all + b.band()[2 * k] / 100 + " " + b.band()[2 * k + 1] / 100);
    }
}
