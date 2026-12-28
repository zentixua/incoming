package ua.zentix.incoming;

import org.jetbrains.annotations.Nullable;

/**
 * How this player wants to see and hear a strike, as one choice ({@code atmosphere} of the client settings; "Style" on screen). Apart from the effects quality, which is what
 * the machine can do, and from the map scale, which is the world's. A preset is one {@link Row}: what a person standing there would feel is in LIFE and CINEMA alike, the
 * devices of film only in CINEMA. CUSTOM has no row and takes every setting as the player set it.
 */
public enum Atmosphere {
    LIFE(new Row(false, false, false, false, Length.SHORT, Length.SHORT, 1.0, 1.0, 1.0, true)),
    CINEMA(new Row(true, true, true, true, Length.LONG, Length.LONG, 1.0, 1.0, 1.0, true)),
    CUSTOM(null);

    /** How long a gesture of the body lasts: a reflex, or until the ball is revealed ({@code client/nuclear/moment/SceneClock}). */
    public enum Length { OFF, SHORT, LONG }

    /** What a preset fixes; boxed, for it is read every frame. The settings themselves, with their meaning: {@link IncomingConfig.Client}. */
    record Row(Boolean flashStrike, Boolean flashDeafness, Boolean mushroomRoar, Boolean wideHaze, Length flashHand, Length flashEyes, Double flash, Double cameraShake,
               Double screenEffects, Boolean nukeTinnitus) {}

    @Nullable
    final Row row;

    Atmosphere(@Nullable Row row) { this.row = row; }
}
