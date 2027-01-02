package ua.zentix.destruction.law;
/** The bare ground's answer from a quarter of the box against the whole box: the largest difference, Pa. */
final class Mirror {
    public static void main(String[] a) {
        for (double kg : new double[]{1, 7, 19}) for (int y : new int[]{0, 5}) {
            long z = System.nanoTime(); Blown.Bare q = new Blown.Bare(kg, y, 1, false); long m = System.nanoTime(); Blown.Bare f = new Blown.Bare(kg, y, 1, true); long e = System.nanoTime();
            System.out.printf("%.0f kg at %d: %s, %.0f ms for %.0f%n", kg, y, q.apart(f), (m - z) / 1e6, (e - m) / 1e6);
        }
    }
}
