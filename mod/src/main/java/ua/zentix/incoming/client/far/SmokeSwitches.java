package ua.zentix.incoming.client.far;

import java.util.Locale;

/**
 * Diagnostic switches of the smoke frame plan, read once per frame from the system property {@code incoming.smoke.off}
 * (a comma list: {@code merge}, {@code fit}, {@code conceal}, {@code sort}, {@code light}, {@code share}, or {@code all});
 * unset, nothing changes. Each turns one discrete step of the plan off, so a rig run can name the step that moves
 * drawn quads frame to frame ({@code alt/jitter2-rig-plan.md}). Off, the frame may exceed the fill budget: these are for
 * measurement, never for play.
 *
 * @param merge  no cross-source merge levels ({@code Draw.mergeLevel})
 * @param fit    no budget cut: neither the plan's {@code Draw.fit} nor the drawn recording's {@code Recording.trim}
 * @param conceal no occlusion of hidden puffs ({@code Draw.conceal})
 * @param sort   smoke quads drawn in a fixed order by identity instead of far to near ({@link FarSprites})
 * @param light  shade and direct-sun share of every quad fixed at 1 (the per-frame light terms)
 * @param share  cluster share fixed at 1 (no fill-share choice)
 */
record SmokeSwitches(boolean merge, boolean fit, boolean conceal, boolean sort, boolean light, boolean share) {
    static final SmokeSwitches NONE = new SmokeSwitches(false, false, false, false, false, false);
    static final String PROPERTY = "incoming.smoke.off";

    private static volatile SmokeSwitches current = NONE;
    private static String read;

    /** The frame's switches (client thread, once per frame); the plan's Draw keeps its own copy. */
    static SmokeSwitches frame() {
        String v = System.getProperty(PROPERTY);
        if (v == null) return current = NONE;
        if (v.equals(read)) return current;
        read = v;
        return current = parse(v);
    }

    /** The switches of the frame being drawn. */
    static SmokeSwitches current() {
        return current;
    }

    static SmokeSwitches parse(String v) {
        String s = "," + v.toLowerCase(Locale.ROOT).replace(" ", "") + ",";
        boolean all = s.contains(",all,") || s.contains(",unbounded,");
        return new SmokeSwitches(all || s.contains(",merge,"), all || s.contains(",fit,"), all || s.contains(",conceal,"), all || s.contains(",sort,"),
                all || s.contains(",light,"), all || s.contains(",share,"));
    }

    boolean any() {
        return merge || fit || conceal || sort || light || share;
    }

    /** Short label for the log ({@code -} for none). */
    String label() {
        if (!any()) return "-";
        StringBuilder b = new StringBuilder();
        if (merge) b.append("merge+");
        if (fit) b.append("fit+");
        if (conceal) b.append("conceal+");
        if (sort) b.append("sort+");
        if (light) b.append("light+");
        if (share) b.append("share+");
        return b.substring(0, b.length() - 1);
    }

    /**
     * Sort key of a smoke quad in the fixed order: identities spread over [1e5, 2e5) m, behind every other effect quad
     * (float spacing there ~0.008 m: ~1.2e7 distinct places).
     */
    static float orderKey(long id) {
        long h = id * 0x9E3779B97F4A7C15L;
        return 1e5f + (float) (h >>> 40) * (1e5f / (1 << 24));
    }
}
