package ua.zentix.matter;

/**
 * What the lab and the runs from the sources may set by hand, to measure a part of the engine or to compare two pictures. In the game everything here stays as it is
 * written: no setting, command, packet, key or Java argument reaches it. What sets it is the lab's ({@code LabFlags}, not in the jar).
 */
public final class Checks {
    private Checks() {}

    /** Every step is made and waited for, however long a frame is: films and pictures on the processor. */
    public static boolean exact;
    /** The log tells how long the render thread is in each part of the pass ({@link MatterCalls}). */
    public static boolean calls;
    /** And what each pass costs the card. */
    public static boolean passes;
    /** A program's runs in a row are a named group, for a tool that looks at the card's work from outside. */
    public static boolean names;
    /** Rare steps whatever they cost. */
    public static boolean rare;
    /** Buffers as where the driver cannot keep them mapped. */
    public static boolean unmapped;
    /** Thrown grains and the front's rolling are in the picture. */
    public static boolean grains = true, rolls = true;
    /** Cells across a shut room from which it takes the long steps of still air. */
    public static double calm = 8;
    /** Cells this many times the setting's; 0: by what they cost. */
    public static double cells;
    /** The picture's share of its rays; 0: by what they cost. */
    public static double rays;
    /** Bricks on the card; 0: by the setting and the card's memory. */
    public static int bricks;
    /** Seconds of clean air after which the engine gives its memory back. */
    public static long clean = 180;
}
