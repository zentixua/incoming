package ua.zentix.laws.v1;

/** Implemented by mods. True for each place that stays as it is; {@code what}: "break", "lay", "turn", "strike". New questions will come as new words. */
public interface Guard {
    boolean keeps(String what, Place at, Cause by);
}
