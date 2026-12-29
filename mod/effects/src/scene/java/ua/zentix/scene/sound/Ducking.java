package ua.zentix.scene.sound;

/**
 * What else sounds dips briefly when a loud blast reaches the ear and recovers in a second or two (without
 * Minecraft, covered by a unit test). Games with a “loudness window” (HDR audio) mix this way: loud sound briefly
 * sets the window, quiet sound beneath it is attenuated. The mix has a ceiling (full scale of the speakers), so a blast
 * gets above the rest by the rest making room, not by compressing it. Values are presentation: mixing, not auditory masking.
 */
public final class Ducking {
    /** Blasts below this at the ear (LUFS, before the lift) leave the rest alone; from {@link #FULL}, attenuate by the full depth. */
    public static final double FROM = Loudness.BLAST_LUFS - 10.5, FULL = Loudness.BLAST_LUFS - 1.5;
    /** Depth for projectile engines and for the ordinary sounds of the game, dB. */
    public static final double ENGINES = 8, WORLD = 12;
    /** Hold attenuation for this many ticks, then release at {@link #RELEASE} dB per tick. */
    public static final int HOLD = 4;
    /** Release, dB per tick (6 dB/s: engines in ~1.3 s, ordinary sounds in 2). */
    public static final double RELEASE = Mix.RELEASE;

    private final double depth;
    private double db;
    private int hold;

    public Ducking(double depth) {
        this.depth = depth;
    }

    /** Blast with direct-sound loudness lufs reached the ear. */
    public void blast(double lufs) {
        double t = Math.max(0, Math.min(1, (lufs - FROM) / (FULL - FROM)));
        double down = depth * t * t * (3 - 2 * t);
        if (down > db) {
            db = down;
            hold = HOLD;
        }
    }

    /** Once per tick. */
    public void tick() {
        if (hold > 0) hold--;
        else db = Math.max(0, db - RELEASE);
    }

    /** Volume multiplier. */
    public float factor() {
        return (float) Math.pow(10, -db / 20);
    }

    public void reset() {
        db = 0;
        hold = 0;
    }
}
