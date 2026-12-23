package ua.zentix.matter;

/**
 * What the user lets the engine spend. The flow, its laws and its amounts are the same under every setting, only the cells differ.
 *
 * @param bricks the most bricks of 16³ cells it keeps; another number is taken when the air is clean
 * @param few    how few of them in use let the cells be finer than the view asks
 * @param angle  the largest angle of a cell seen from the eye, rad
 * @param budget time of a frame on the graphics card it aims to stay in, ms: past it the cells grow
 */
public record MatterSettings(int bricks, int few, float angle, double budget) {
    /** For weak cards. */
    public static final MatterSettings LOW = new MatterSettings(320, 64, .018f, 4);
    /** For most cards. */
    public static final MatterSettings MEDIUM = new MatterSettings(448, 102, .011f, 7);
    /** For strong cards. */
    public static final MatterSettings HIGH = new MatterSettings(640, 205, .008f, 12);
}
