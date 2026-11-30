package ua.zentix.incoming.client.fx.layer;

/**
 * Stylized ("toon") strike puffs, prototype of the strike-smoke review's alternative D: the same matter (CloudModel,
 * GroundDust) drawn as flat shapes cut from each puff's baked frame, with banded or smooth light (fx.fsh, {@code FxToon}).
 * Switched by the system property {@code incoming.smoke.toon} or the environment variable {@code INCOMING_TOON}:
 * {@code off}, {@code banded} (default), {@code soft}; read on every bind, so a running client follows a change of the property.
 */
public final class Toon {
    /** presentation: width of one light band, stops. */
    public static final float BAND = 0.9f;
    /** presentation: frame-alpha threshold of the thinnest puff (only its core stands). */
    public static final float THIN = 0.6f;
    /** presentation: frame-alpha threshold of the densest puff (nearly its whole frame). */
    public static final float DENSE = 0.3f;

    private Toon() {}

    /** 0 off, 1 banded, 2 soft. */
    public static float mode() {
        String m = System.getProperty("incoming.smoke.toon");
        if (m == null) m = System.getenv("INCOMING_TOON");
        // the prototype branch draws banded puffs unless told otherwise (the laptop rig films the branch's jar as is)
        if (m == null) return 1;
        return switch (m) {
            case "banded" -> 1;
            case "soft" -> 2;
            default -> 0;
        };
    }
}
