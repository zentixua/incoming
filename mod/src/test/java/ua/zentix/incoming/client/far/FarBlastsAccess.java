package ua.zentix.incoming.client.far;

/** Test access to FarBlasts' package-private share laws. */
public final class FarBlastsAccess {
    private FarBlastsAccess() {}

    public static double handedOver(double life, double t) {
        return FarBlasts.handedOver(life, t);
    }

    public static double[] shares(double slot, double handed, double cover, boolean hazeOk) {
        return FarBlasts.shares(slot, handed, cover, hazeOk);
    }
}
