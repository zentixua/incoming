package ua.zentix.base.api;

/**
 * What the labs and the runs from the sources may set by hand, to measure a part or to look at the game without it. In the game everything here stays as it is written: no setting, command, packet,
 * key or Java argument reaches it. What sets it is not in the jar ({@code lab/Flags}, and the like in the mods that use the library).
 */
public final class Checks {
    private Checks() {}

    /** The log tells of every part of a building that is let go, and by what. */
    public static boolean fallsWhy;
    /** As on a machine the physics library does not know: falls go without motion. */
    public static boolean physicsOff;
    /** What depends on no wave is made before one comes. */
    public static boolean sweepAhead = true;
    /** Faces of falling pieces the card holds at once. */
    public static int sweepFaces = 3_600_000;
    /** The log tells the card's time for flames. */
    public static boolean flamesCost;
    /** Effects behind Voxy's far terrain are hidden by it. */
    public static boolean voxyDepth = true;
}
