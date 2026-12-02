package ua.zentix.incoming.client.far;

/** Test access to FarBlasts' package-private share laws. */
public final class FarBlastsAccess {
    private FarBlastsAccess() {}

    public static double[] shares(double slot, double cover, boolean hazeOk) {
        return FarBlasts.shares(slot, cover, hazeOk);
    }
}
