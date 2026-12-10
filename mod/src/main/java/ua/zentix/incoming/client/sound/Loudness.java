package ua.zentix.incoming.client.sound;

import ua.zentix.incoming.sound.Propagation;

/**
 * Game volume from sound level at the ear — one reference for all mod engine sounds and source-law world sounds.
 * <ul>
 * <li>A level becomes game gain by a law ({@link Law}): strike sounds by {@link Law#STRIKE}, a quarter of the
 * decibels between the ambience the player hears and the ceiling; the nuclear strike's sounds by its own
 * {@link Law#NUCLEAR}. presentation: a mapping to speakers, not a propagation law; not physical.</li>
 * <li>Several sources summed into one voice or loop (crater fires in quarters, all engine layers) sum their real
 * power at the ear first and map once ({@link PowerMix}), as blasts do ({@code Mix}): mapped one by one, N equal
 * sources would play 10·lg N dB louder instead of the law's fraction of it.</li>
 * <li>Ceiling is {@link #CEILING_LUFS}: a near blast at 1 psi ({@code BlastMix.NEAR_LUFS}), nothing in game is
 * louder; an engine reaches it at {@link #CEILING_LEVEL} dBA. Engine and launch files are built at the ceiling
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
    /** Game loudness ceiling, LUFS: near blast at 1 psi ({@code BlastMix.NEAR_LUFS}, checked by {@code LoudnessTest}; presentation). */
    public static final double CEILING_LUFS = -13.5;
    /**
     * Engine-loop and launch one-shot file loudness, LUFS ({@code MOTOR_LUFS} in {@code tools/build_sounds.py},
     * {@code SoundAssetsTest} measures actual files): at the ceiling so game volume does not hit file limit before it.
     */
    static final double MOTOR_LUFS = CEILING_LUFS;
    /**
     * MLRS launch rail exit file loudness, LUFS ({@code ROCKET_LAUNCH_LUFS} in build; presentation): a short impact
     * cannot reach ceiling without compression — 2 dB lower, hits file limit from
     * {@code CEILING_LEVEL − 2/SLOPE} ≈ 129 dBA at ear, within ~21 m of the launcher. Booster separation bang and catapult are at
     * {@link #ENGINE_LUFS}: neither exceeds {@link #REF} where a player can stand: the catapult at one metre, the
     * separation (in flight, tens of metres out) at two ({@code LoudnessTest}).
     */
    static final double ROCKET_LAUNCH_LUFS = MOTOR_LUFS - 2;

    /**
     * The ambience the player hears by day and by night, LUFS (maximum momentary, file level): measured in the friends
     * pack (AmbientSounds 6.3.11, its default regions, plains, scenario WAV 10.12) at −47 and −38.6 LUFS integrated,
     * +4 dB to file level (mono plays into stereo ~4 dB below file loudness, {@code client-sound.md}).
     */
    static final double AMBIENCE_DAY_LUFS = -43, AMBIENCE_NIGHT_LUFS = -35;
    /**
     * Where the quiet-night background ({@link Propagation#NIGHT}) plays under {@link Law#STRIKE}, LUFS: between the
     * day and night ambience the player hears. presentation.
     */
    static final double BACKGROUND_LUFS = (AMBIENCE_DAY_LUFS + AMBIENCE_NIGHT_LUFS) / 2;
    /**
     * A-level at the ear that plays at the ceiling {@link #CEILING_LUFS} under {@link Law#STRIKE}, dBA (presentation:
     * an engine as loud as a near blast at 1 psi). Missile and SAM ignition and booster roar near the launcher stay
     * below it.
     */
    static final double CEILING_LEVEL = 137;
    /**
     * Drop of the quiet-night background under {@link #ENGINE_LUFS} in the nuclear strike's law ({@link Law#NUCLEAR}),
     * dB: 20·lg 200, the level its sounds were built and accepted at.
     */
    static final double NUCLEAR_DROP = 20 * Math.log10(200);

    /**
     * How a level at the ear becomes game gain: a fraction ({@link #slope}) of its decibels, {@link #ENGINE_LUFS} at
     * {@link #ref} dBA, no louder than {@link #ceilingLufs}. presentation: a mapping to speakers, not a propagation
     * law (propagation itself, {@link Propagation}, uses full decibels); not physical.
     */
    public enum Law {
        /**
         * Every strike sound: a quarter of the decibels between the background anchor ({@link #BACKGROUND_LUFS} at
         * {@link Propagation#NIGHT}) and the ceiling anchor ({@link #CEILING_LUFS} at {@link #CEILING_LEVEL}). Outside
         * spans ~100 dB from quiet night to launch roar, a game ~25 dB from its ambience to its loudest sound (vanilla
         * TNT nearby); a steeper law left a Shahed-136 or a cruise missile passing 80 m away under a creeper's fuse at
         * 3 m and AmbientSounds' crickets ({@code LoudnessTest.passingEnginesPlayOverTheAmbience}).
         */
        STRIKE((CEILING_LUFS - BACKGROUND_LUFS) / (CEILING_LEVEL - Propagation.NIGHT), CEILING_LEVEL, CEILING_LUFS),
        /**
         * The nuclear strike's world sounds and the ICBM (sirens, launch, ruins, fire storm): half the decibels, the
         * background {@link #NUCLEAR_DROP} under {@link #ENGINE_LUFS}, ceiling {@link #ENGINE_LUFS}. Their sound is
         * fixed by design ({@code docs/DESIGN-nuke.md}): they keep the law they were accepted with
         * ({@code LoudnessTest.nuclearLawKeepsItsNumbers}).
         */
        NUCLEAR(0.5, Propagation.NIGHT + NUCLEAR_DROP / 0.5, ENGINE_LUFS);

        /** Fraction of the level's decibels heard in game. */
        final double slope;
        /** A-level at the ear that plays at {@link #ENGINE_LUFS}, dBA. */
        final double ref;
        /** Ceiling, LUFS, and the same as gain relative to {@link #ENGINE_LUFS}. */
        final double ceilingLufs, top;

        /** Slope {@code slope}; {@code ceilingLevel} dBA plays at {@code ceilingLufs}. */
        Law(double slope, double ceilingLevel, double ceilingLufs) {
            this.slope = slope;
            this.ceilingLufs = ceilingLufs;
            this.ref = ceilingLevel - (ceilingLufs - ENGINE_LUFS) / slope;
            this.top = Math.pow(10, (ceilingLufs - ENGINE_LUFS) / 20);
        }

        /** Game gain of ear A-level {@code level}, relative to {@link #ENGINE_LUFS}, before masking ({@link #fade}). */
        public double map(double level) {
            return Math.min(top, Math.pow(10, slope * (level - ref) / 20));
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

    /** {@link Law#STRIKE}'s slope, reference and ceiling gain (checks and derived file levels). */
    static final double SLOPE = Law.STRIKE.slope, REF = Law.STRIKE.ref, TOP = Law.STRIKE.top;

    private Loudness() {}

    /**
     * Gain multiplier bringing a {@code lufs} file to {@link #ENGINE_LUFS}: ear level sets game volume, not how
     * loudly the file was built.
     */
    static double fileGain(double lufs) {
        return Math.pow(10, (ENGINE_LUFS - lufs) / 20);
    }

    /** {@link Law#STRIKE} gain ({@link Law#gain}). */
    static double gain(double level, double margin) {
        return Law.STRIKE.gain(level, margin);
    }

    /**
     * Partial masking: sound sinks into background over the final {@link Propagation#FADE} dB of its best octave's
     * {@code margin} above it; 0 — inaudible. A factor on game gain after the mapping, so several sources summed into
     * one voice weigh it by their power ({@link PowerMix}).
     */
    static double fade(double margin) {
        return margin > 0 ? Propagation.smoothstep(0, Propagation.FADE, margin) : 0;
    }

    /** Minecraft volume (0..1) for gain {@code gain} ({@link #gain}) with a {@code fileLufs} file. */
    static float volume(double gain, double fileLufs) {
        return (float) Math.min(1, gain * fileGain(fileLufs));
    }

    /** Minecraft volume for {@code gain} with an engine or launch file ({@link #MOTOR_LUFS}). */
    static float motor(double gain) {
        return volume(gain, MOTOR_LUFS);
    }
}
