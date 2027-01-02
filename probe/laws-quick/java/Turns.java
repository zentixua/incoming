package ua.zentix.destruction.law;
import java.util.*;
/** T2's scenes turned and mirrored, by which way: blocks other than as it stood. Args: seed, charges. */
final class Turns {
    public static void main(String[] a) {
        Mark.law = Joined::lost;
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        int n = Integer.parseInt(a[1]);
        int[] all = new int[8];
        for (Mark.Scene s : sc) {
            StringBuilder b = new StringBuilder(String.format("%-46s", s.name()));
            int[][] off = new int[n][8];
            java.util.stream.IntStream.range(0, 8 * n).parallel().forEach(i -> { if (i % 8 > 0) { double kg = Math.pow(19, (i / 8 + .41) / n); off[i / 8][i % 8] = Mark.apart(Mark.run(s, null, s.charge(), kg, 0, 1), Mark.turned(s, kg, i % 8 / 2, i % 2 == 1)); } });
            for (int k = 1; k < 8; k++) { int m = 0; for (int[] o : off) { m += o[k]; if (o[k] > 0) all[k]++; } b.append(String.format(" %d%s:%d", k / 2, k % 2 == 1 ? "m" : "", m)); }
            System.out.println(b);
        }
        System.out.println("runs other, by way: " + Arrays.toString(all) + " of " + n * sc.size());
    }
}
