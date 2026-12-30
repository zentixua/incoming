package ua.zentix.incoming;

import org.jetbrains.annotations.Nullable;

/**
 * How this player wants to see and hear a strike, as one choice ({@code atmosphere} of the client settings; "Style" on screen): a {@link Preset}, each value one {@link Row}.
 * What a person standing there would have is in every style: CINEMA adds the devices of film, SOFT spares the eyes and the ears. The strike itself is the same in all.
 */
public enum Atmosphere {
    CINEMA(new Row(true, true, true, true, Length.LONG, Length.LONG, 1.0, 1.0, 1.0, true, true, 2.2)),
    LIFE(new Row(false, false, false, false, Length.SHORT, Length.SHORT, 1.0, 1.0, 1.0, true, true, 1.0)),
    /** No white screen, no blurred one, no blocked or ringing ears, hardly a shake, no hand and no lids, no frightened voices. */
    SOFT(new Row(false, false, false, false, Length.OFF, Length.OFF, 0.0, 0.15, 0.0, false, false, 0.5)),
    CUSTOM(null);

    /** How long a gesture of the body lasts: a reflex, or until the ball is revealed ({@code client/nuclear/moment/SceneClock}). */
    public enum Length implements net.neoforged.neoforge.common.TranslatableEnum {
        OFF, SHORT, LONG;

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() { return IncomingConfig.shown("gesture", this); }
    }

    record Row(boolean flashStrike, boolean flashDeafness, boolean mushroomRoar, boolean wideHaze, Length flashHand, Length flashEyes, double flash, double cameraShake,
               double screenEffects, boolean nukeTinnitus, boolean mobFlashVoices, double groundTremor) {}

    @Nullable
    final Row row;

    Atmosphere(@Nullable Row row) { this.row = row; }
}
