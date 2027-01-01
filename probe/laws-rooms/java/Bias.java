package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** One number fitted: blocks lost by the new form over all scenes of a draw against the sums of the older form, read from what SameRuin printed. Args: seed, that file. -Dswing. */
final class Bias {
    public static void main(String[] a) throws Exception {
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        int n = Mark.N;
        Random r = new Random(Long.decode("0x" + a[0]) + 1);
        double[][] kg = new double[sc.size()][n];
        for (double[] v : kg) { double u = r.nextDouble(); for (int i = 0; i < n; i++) v[i] = Math.pow(19, (i + u) / n); }
        int[][] old = java.nio.file.Files.readAllLines(java.nio.file.Path.of(a[1])).stream().filter(l -> l.contains("| older")).map(l -> Arrays.stream(l.substring(l.indexOf("| older") + 8).split("\\|")[0].trim().split(" ")).mapToInt(Integer::parseInt).toArray()).toArray(int[][]::new);
        int[] got = IntStream.range(0, sc.size() * n).parallel().map(j -> { Mark.Scene q = sc.get(j / n); return RoomsDoor.lost(q.town(), q.at(), null, q.charge(), kg[j / n][j % n], 0, 1).size(); }).toArray();
        double sum = 0, was = 0, log = 0, off = 0;
        for (int j = 0; j < got.length; j++) { int o = old[j / n][j % n]; sum += got[j]; was += o; off += Math.abs(got[j] - o); }
        System.out.printf(Locale.ROOT, "swing %s: lost %.0f for %.0f, %+.2f %%; apart by %.0f in all%n", System.getProperty("swing", "as it is"), sum, was, 100 * (sum / was - 1), off);
    }
}
