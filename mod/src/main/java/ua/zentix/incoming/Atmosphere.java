package ua.zentix.incoming;

/**
 * How a nuclear flash is shown and heard by this player, as one choice ({@code atmosphere} of the client settings). What a person standing there would feel is in LIFE and
 * CINEMA alike; the devices of film only in CINEMA. LIFE and CINEMA fix every {@link Switch}, CUSTOM takes the switches as set. Read live through {@link IncomingConfig.Client}.
 */
public enum Atmosphere {
    LIFE, CINEMA, CUSTOM;

    /** How long a gesture of the body lasts: a reflex, or until the ball is revealed ({@code client/nuclear/moment/SceneClock}). */
    public enum Length { OFF, SHORT, LONG }

    /**
     * The parts of the scene a player can switch. {@code shown}: the effect is in the game, so the settings show its switch; the task that brings an effect sets its flag.
     */
    public enum Switch {
        /** The dull double blow at the flash. */
        FLASH_STRIKE(false),
        /** Deaf with ringing ears from the flash until the reveal. */
        FLASH_DEAFNESS(false),
        /** The roar that rises at the reveal and sinks to a hush before the wave. */
        MUSHROOM_ROAR(false),
        /** The wide haze of the blast. */
        WIDE_HAZE(false),
        /** The arm before the eyes. */
        FLASH_HAND(false),
        /** The eyelids. */
        FLASH_EYES(false);

        private final boolean shown;

        Switch(boolean shown) { this.shown = shown; }

        /** For work on the settings before the effects are there: {@code -Dincoming.atmosphere.all=true} shows all. */
        public boolean shown() { return shown || Boolean.getBoolean("incoming.atmosphere.all"); }

        /** Name in the settings file. */
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }

        public static boolean anyShown() {
            for (Switch s : values()) if (s.shown()) return true;
            return false;
        }
    }

    /** A device of film: off in LIFE, on in CINEMA; {@code custom} is the switch as set. */
    public boolean film(boolean custom) { return this == CUSTOM ? custom : this == CINEMA; }

    /** A gesture of the body: a reflex in LIFE, held to the reveal in CINEMA; {@code custom} is the switch as set. */
    public Length gesture(Length custom) { return this == CUSTOM ? custom : this == CINEMA ? Length.LONG : Length.SHORT; }
}
