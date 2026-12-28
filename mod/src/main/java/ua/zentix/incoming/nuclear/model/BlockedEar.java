package ua.zentix.incoming.nuclear.model;

/**
 * The ear just after a close blast, as if water got into it: the world falls away within a second or two, highs far more than lows, holds so
 * for some seconds, then comes back, lows first and highs last. What stays for the game hours of {@link HearingModel}'s threshold shift is a
 * mild dullness ({@link #mild}): the shift's own loudness loss, true to life, was minutes of cotton wool in a player's headphones, and
 * players switched the feature off.
 * <p>
 * presentation: depth, times and the ceilings are chosen for the ear, not physical. How strong it is follows the blast's own threshold
 * shift ({@link #share}): whole at the trauma threshold (5 psi of a nuclear wave), nothing where the shift begins.
 */
public final class BlockedEar {
    /** Lows lost by the whole blocked ear, dB. */
    public static final double LOW_DB = 12;
    /**
     * Depth of the high shelf below the lows, dB. OpenAL's low-pass is a shelf round 5 kHz; measured in the game's sound, 2–4 kHz lose
     * three quarters of it, 1–2 kHz over half: with {@link #LOW_DB} about 38 and 32 dB. At 58 dB nothing was left above 1 kHz, and it
     * read as sound switched off, not as water in the ears.
     */
    public static final double SHELF_DB = 36;
    /** The ear closes by e in this many seconds: whole by about 2 s. */
    static final double CLOSE_S = 0.6;
    /** The whole blocked ear holds this long, s; a weaker one a proportionate share. */
    static final double HOLD_S = 5;
    /** Then lows and highs come back by e in this many seconds; a weaker blast's faster ({@link #pace}). */
    static final double LOW_S = 5, HIGH_S = 9;
    /** The most the hours-long shift and torn eardrums take from lows and from highs (whole, not below the lows), dB. */
    public static final double MILD_LOW_DB = 3, MILD_HIGH_DB = 9;
    /** Below this share of the whole nothing is left to hear. */
    private static final double GONE = 0.01;

    /** Lows and highs, each led by the blast that keeps it closed deepest. */
    private final Band low = new Band(LOW_S), high = new Band(HIGH_S);

    /** One end of the hearing: its blast's share, seconds since it, how far it is closed now (0..1). */
    private static final class Band {
        final double fall;
        double share, since, level;

        Band(double fall) {
            this.fall = fall;
        }

        double target() {
            return share <= 0 ? 0 : share * left(since, share, fall);
        }

        void blast(double s) {
            if (s <= 0 || s < target()) return;
            share = s;
            since = 0;
        }

        void step(double seconds) {
            if (share <= 0) return;
            since += seconds;
            level += (1 - Math.exp(-seconds / CLOSE_S)) * (target() - level);
            if (since > HOLD_S && level < GONE) clear();
        }

        void clear() {
            share = since = level = 0;
        }
    }

    /** Share of the whole blocked ear for a blast whose own threshold shift is {@code shift} dB. */
    public static double share(double shift) {
        return Math.max(0, Math.min(1, shift / HearingModel.TRAUMA_SHIFT));
    }

    /** What a lasting loss of {@code loss} dB plays as: itself while small, never above {@code most} dB. */
    public static double mild(double loss, double most) {
        return most * (1 - Math.exp(-Math.max(0, loss) / most));
    }

    /** A blast of share {@code s} reached the ear: lows and highs close anew unless closed deeper already. */
    public void blast(double s) {
        low.blast(s);
        high.blast(s);
    }

    /** {@code seconds} passed. */
    public void step(double seconds) {
        low.step(seconds);
        high.step(seconds);
    }

    /** How much of its depth a blocked ear of share {@code s} still keeps after {@code t} seconds. */
    private static double left(double t, double s, double fall) {
        return Math.exp(-Math.max(0, t - HOLD_S * s) / (fall * pace(s)));
    }

    /** A weak blast's ear opens sooner. */
    private static double pace(double s) {
        return 0.3 + 0.7 * s;
    }

    /** Loss of lows, dB, over a lasting loss of {@code lasting} dB (already {@link #mild}). */
    public double lowLoss(double lasting) {
        return lasting + Math.max(0, LOW_DB - lasting) * low.level;
    }

    /** Depth of the high shelf, dB, over a lasting one of {@code lasting} dB. */
    public double shelf(double lasting) {
        return lasting + Math.max(0, SHELF_DB - lasting) * high.level;
    }

    /** Whether the ear is still closed by a blast. */
    public boolean closed() {
        return low.share > 0 || high.share > 0;
    }

    public void clear() {
        low.clear();
        high.clear();
    }
}
