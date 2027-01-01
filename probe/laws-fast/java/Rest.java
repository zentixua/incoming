package ua.zentix.destruction.law;

import java.util.*;

/** A building as it stands, with its proof: asked once for equal buildings, wherever they are. */
final class Rest {
    private static final Map<Town, double[][]> KNOWN = new IdentityHashMap<>();
    static boolean keeps = true;
    static long made, ns;

    static Quick of(Town t, List<int[]> at) {
        return new Quick(t, at, .8);
    }
}
