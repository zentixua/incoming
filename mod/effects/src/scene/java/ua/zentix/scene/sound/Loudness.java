package ua.zentix.scene.sound;

import ua.zentix.base.api.sound.Propagation;

/**
 * Game volume from sound level at the ear: one reference for engines and for world sounds with a law of their source.
 * <ul>
 * <li>A level becomes game gain by a law ({@link Law}): as a rule {@link Law#QUARTER}, a quarter of the
 * decibels between the ambience the player hears and the ceiling; what flies by {@link Law#FLIGHT}, jets by {@link Law#JET}; a source whose sounds were built for it by
 * {@link Law#HALF}. presentation: a mapping to speakers, not a propagation law; not physical.</li>
 * <li>Several sources summed into one voice or loop (crater fires in quarters, all engine layers) sum their real
 * power at the ear first and map once ({@link PowerMix}), as blasts do ({@code Mix}): mapped one by one, N equal
 * sources would play 10·lg N dB louder instead of the law's fraction of it.</li>
 * <li>The scale stands on what the game itself plays ({@link #GAME_TNT_LUFS} and the others): a near blast ({@link #BLAST_LUFS})
 * is over its TNT, a near engine over its creatures and blocks. An engine reaches its ceiling at {@link #CEILING_LEVEL} dBA. Engine and launch files are built near it
 * ({@link #MOTOR_LUFS}), so volume grows with level until then, not clipping at file loudness: with a
 * quieter file, everything louder than the file would sound the same ({@code SoundAssetsTest}).</li>
 * <li>Sound sinks into background over the final {@link Propagation#FADE} dB above it in its octave (partial masking):
 * daytime and rain have higher background, and the same sound is audible over a shorter range. Audibility is the
 * margin over background, never the game volume: the server decides by the same margin ({@code Hearing.audible}).</li>
 * </ul>
 * Gain {@link #gain} is relative to {@link #ENGINE_LUFS} (also used by {@link VoiceBudget} to select layers);
 * Minecraft receives {@link #volume}: the same adjusted for file loudness.
 */
public final class Loudness {
    /**
     * Loudness reference, LUFS (maximum momentary): sound at ear level {@link #REF} plays this loud — same value as
     * {@code ENGINE_LUFS} in {@code tools/build_sounds.py} (checked by {@code LoudnessTest}). presentation: mixing
     * reference, not SPL.
     */
    public static final double ENGINE_LUFS = -19;
    /**
     * What the game itself plays, LUFS (maximum momentary) and at the speakers, measured by recording its output: the scale the mod's own
     * loudness stands on. An explosion of TNT 5 blocks off (the file: −10), a creeper's fuse, a zombie and a blow to the player at
     * 1–3 blocks, a cow at 3, breaking a block. Ours are 1–2 dB lower at the speakers than in the numbers of this class (a mono file before the listener).
     */
    public static final double GAME_TNT_LUFS = -12.6, GAME_FUSE_LUFS = -26, GAME_ZOMBIE_LUFS = -23, GAME_HURT_LUFS = -23, GAME_COW_LUFS = -28, GAME_BREAK_LUFS = -31;
    /** Ceiling of fires and other sounds of the world, LUFS (presentation). */
    public static final double CEILING_LUFS = -13.5;
    /**
     * Loudness of a blast's recordings and of the ceiling their sum is mixed under, LUFS: a near blast at 1 psi
     * ({@code BlastMix.NEAR_LUFS}, checked by {@code LoudnessTest}; presentation). The mix as a whole plays {@link #LIFT} louder.
     */
    public static final double BLAST_LUFS = -11;
    /** How much louder than their files our loudest sounds play ({@link Loud}), dB and gain: with peaks under −1 dBFS at the speakers. */
    public static final double LIFT_DB = 1.5;
    public static final float LIFT = (float) Math.pow(10, LIFT_DB / 20);
    /**
     * Engine-loop and launch one-shot file loudness, LUFS ({@code MOTOR_LUFS} in {@code tools/build_sounds.py},
     * {@code SoundAssetsTest} measures actual files): at the ceiling so game volume does not hit file limit before it.
     */
    public static final double MOTOR_LUFS = CEILING_LUFS;

    /**
     * The ambience the player hears by day and by night, LUFS (maximum momentary, file level): measured in the friends
     * pack (AmbientSounds 6.3.11, its default regions, plains, scenario WAV 10.12) at −47 and −38.6 LUFS integrated,
     * +4 dB to file level (mono plays into stereo ~4 dB below file loudness, {@code client-sound.md}).
     */
    public static final double AMBIENCE_DAY_LUFS = -43, AMBIENCE_NIGHT_LUFS = -35;
    /**
     * Where the quiet-night background ({@link Propagation#NIGHT}) plays under {@link Law#QUARTER}, LUFS: between the
     * day and night ambience the player hears. presentation.
     */
    public static final double BACKGROUND_LUFS = (AMBIENCE_DAY_LUFS + AMBIENCE_NIGHT_LUFS) / 2;
    /**
     * A-level at the ear that plays at the ceiling {@link #CEILING_LUFS} under {@link Law#QUARTER}, dBA (presentation:
     * an engine as loud as a near blast at 1 psi).
     */
    public static final double CEILING_LEVEL = 137;
    /** Knee of {@link Law#FLIGHT}: this level, dBA (a piston engine ten metres off, a small jet at a hundred), plays at this, LUFS (presentation). */
    public static final double NEAR_LEVEL = 88, NEAR_LUFS = -13.5;
    /**
     * Drop of the quiet-night background under {@link #ENGINE_LUFS} in {@link Law#HALF}, dB: 20·lg 200.
     */
    public static final double HALF_DROP = 20 * Math.log10(200);

    /**
     * How a level at the ear becomes game gain: a fraction ({@link #slope}) of its decibels, {@link #ENGINE_LUFS} at
     * {@link #ref} dBA, no louder than {@link #ceilingLufs}. presentation: a mapping to speakers, not a propagation
     * law (propagation itself, {@link Propagation}, uses full decibels); not physical.
     */
    public enum Law {
        /**
         * The usual law: a quarter of the decibels between the background anchor ({@link #BACKGROUND_LUFS} at
         * {@link Propagation#NIGHT}) and the ceiling anchor ({@link #CEILING_LUFS} at {@link #CEILING_LEVEL}). Outside
         * spans ~100 dB from quiet night to launch roar, a game ~25 dB from its ambience to its loudest sound (vanilla
         * TNT nearby); a steeper law left an engine passing 80 m away under a creeper's fuse at 3 m and AmbientSounds'
         * crickets ({@code LoudnessTest.passingEnginesPlayOverTheAmbience}).
         */
        QUARTER((CEILING_LUFS - BACKGROUND_LUFS) / (CEILING_LEVEL - Propagation.NIGHT), CEILING_LEVEL, CEILING_LUFS),
        /**
         * Half the decibels, for sounds built and accepted with it: the
         * background {@link #HALF_DROP} under {@link #ENGINE_LUFS}, ceiling {@link #ENGINE_LUFS}.
         */
        HALF(0.5, Propagation.NIGHT + HALF_DROP / 0.5, ENGINE_LUFS),
        /**
         * What flies by: engines and the air round a body. From the background to {@link #NEAR_LEVEL}, where nearly all that a player meets in flight lies,
         * nearly half of the decibels, as blasts have; above it, jets overhead, the little that is left up to the ceiling. By
         * {@link #QUARTER} a piston engine passing at 50 m played at −29.5 LUFS at the speakers, under a cow at 3 m and a creeper's fuse
         * ({@code LoudnessTest.nearEnginesStandOverTheGame}).
         */
        FLIGHT(BACKGROUND_LUFS, NEAR_LUFS, MOTOR_LUFS + LIFT_DB, true),
        /**
         * Jets of motors that burn their own store and what they lift: 100 dBA at 400 m and 137 beside it, all above the knee of {@link #FLIGHT}, which would play the far one
         * as loud as the near. One slope from the background to the ceiling.
         */
        JET((MOTOR_LUFS + LIFT_DB - BACKGROUND_LUFS) / (CEILING_LEVEL - Propagation.NIGHT), CEILING_LEVEL, MOTOR_LUFS + LIFT_DB);

        /** Fraction of the level's decibels heard in game. */
        public final double slope;
        /** A-level at the ear that plays at {@link #ENGINE_LUFS}, dBA. */
        public final double ref;
        /** Ceiling, LUFS, and the same as gain relative to {@link #ENGINE_LUFS}. */
        public final double ceilingLufs, top;

        /** Above {@link #kneeLevel} dBA the slope is {@link #high}. */
        private final double kneeLevel, high;

        /** From {@code background} at night to {@code near} at {@link #NEAR_LEVEL}, from there to {@code ceiling} at {@link #CEILING_LEVEL}. */
        Law(double background, double near, double ceiling, boolean knee) {
            this.slope = (near - background) / (NEAR_LEVEL - Propagation.NIGHT);
            this.ceilingLufs = ceiling;
            this.ref = NEAR_LEVEL - (near - ENGINE_LUFS) / slope;
            this.top = Math.pow(10, (ceiling - ENGINE_LUFS) / 20);
            this.kneeLevel = NEAR_LEVEL;
            this.high = (ceiling - near) / (CEILING_LEVEL - NEAR_LEVEL);
        }

        /** Slope {@code slope}; {@code ceilingLevel} dBA plays at {@code ceilingLufs}. */
        Law(double slope, double ceilingLevel, double ceilingLufs) {
            this.kneeLevel = Double.POSITIVE_INFINITY;
            this.high = slope;
            this.slope = slope;
            this.ceilingLufs = ceilingLufs;
            this.ref = ceilingLevel - (ceilingLufs - ENGINE_LUFS) / slope;
            this.top = Math.pow(10, (ceilingLufs - ENGINE_LUFS) / 20);
        }

        /** Game gain of ear A-level {@code level}, relative to {@link #ENGINE_LUFS}, before masking ({@link #fade}). */
        public double map(double level) {
            double db = slope * (Math.min(level, kneeLevel) - ref) + high * Math.max(0, level - kneeLevel);
            return Math.min(top, Math.pow(10, db / 20));
        }

        /**
         * Game gain for sound with ear A-level {@code level}, {@code margin} dB above background in the best octave
         * ({@link Propagation#margin}), relative to {@link #ENGINE_LUFS}, at most {@link #top}.
         */
        public double gain(double level, double margin) {
            return map(level) * fade(margin);
        }

        public double ceilingLufs() {
            return ceilingLufs;
        }
    }

    /** {@link Law#QUARTER}'s slope, reference and ceiling gain (checks and derived file levels). */
    public static final double SLOPE = Law.QUARTER.slope, REF = Law.QUARTER.ref, TOP = Law.QUARTER.top;

    private Loudness() {}

    /**
     * Gain multiplier bringing a {@code lufs} file to {@link #ENGINE_LUFS}: ear level sets game volume, not how
     * loudly the file was built.
     */
    public static double fileGain(double lufs) {
        return Math.pow(10, (ENGINE_LUFS - lufs) / 20);
    }

    /** {@link Law#QUARTER} gain ({@link Law#gain}). */
    public static double gain(double level, double margin) {
        return Law.QUARTER.gain(level, margin);
    }

    /**
     * Partial masking: sound sinks into background over the final {@link Propagation#FADE} dB of its best octave's
     * {@code margin} above it; 0 — inaudible. A factor on game gain after the mapping, so several sources summed into
     * one voice weigh it by their power ({@link PowerMix}).
     */
    public static double fade(double margin) {
        return margin > 0 ? Propagation.smoothstep(0, Propagation.FADE, margin) : 0;
    }

    /** Minecraft volume (0..1) for gain {@code gain} ({@link #gain}) with a {@code fileLufs} file. */
    public static float volume(double gain, double fileLufs) {
        return (float) Math.min(1, gain * fileGain(fileLufs));
    }

    /** Volume of a {@link Loud} sound, 0..{@link #LIFT}, for {@code gain} with a {@code fileLufs} file. */
    public static float loud(double gain, double fileLufs) {
        return (float) Math.min(LIFT, gain * fileGain(fileLufs));
    }

    /** {@link #loud} for an engine or launch file ({@link #MOTOR_LUFS}). */
    public static float motor(double gain) {
        return loud(gain, MOTOR_LUFS);
    }
}
