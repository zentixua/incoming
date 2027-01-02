package ua.zentix.laws.core;

/**
 * A piece that went to bits in the place it stood in, as the law sent it off: for who shows it, and for no law. As a {@link Note} it stands in no record.
 *
 * @param crushed by what touched it; else it was too light to fly whole
 * @param vx      blocks a tick
 */
public record Bits(Write.Piece piece, boolean crushed, double vx, double vy, double vz) {}
