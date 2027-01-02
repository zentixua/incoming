package ua.zentix.destruction.law;

/** Of a push that breaks a plate, the share it bore until it did. */
final class Bore {
    private Bore() {}

    static double bore(Cells c, int x, int y, int z, double p, double im, int way) {
        double lo = 0, hi = 1;
        for (int k = 0; k < 20; k++) {
            double mid = (lo + hi) / 2;
            if (Plates.breaks(Plates.press(c, x, y, z, p * mid, im * mid, way))) hi = mid;
            else lo = mid;
        }
        return lo;
    }
}
