package ua.zentix.incoming.util;

/**
 * What the runs from the sources may set by hand, to measure a part or to look at the game without it. In the game everything here stays as it is written: no setting, command, packet, key or Java
 * argument reaches it. What sets it is not in the jar ({@code rig/DevFlags}).
 */
public final class Checks {
    private Checks() {}

    /** Ruins and burnt land are not built ahead of the wave. */
    public static boolean aheadOff;
    /** Nothing falls in the far picture. */
    public static boolean fallsOff;
    /** The log tells how many faces of falling pieces were drawn; it stops the card. */
    public static boolean fallsCount;
    /** Every two seconds a frame is taken apart pass by pass; it stops the card. */
    public static boolean fxDrain;
    /** The settings screen shows also what has no effect yet. */
    public static boolean atmosphereAll;
}
