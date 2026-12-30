package ua.zentix.matter.source;

/** What an event's smoke and dust come of: one label for all it gives, by which births are summed. */
public enum Cause {
    /** A charge: its gas and soot, its fuel, crater and wave, whatever weapon or block it was. */
    STRIKE,
    /** Blows of what falls. */
    FALL,
    /** What burns. */
    FIRE,
    /** Water on what burns. */
    STEAM,
    /** Water a charge throws up. */
    WATER,
    /** A motor's jet, in the air and on the ground. */
    MOTOR,
    /** A nuclear detonation: cloud, wave, broken walls and fires. */
    NUKE
}
