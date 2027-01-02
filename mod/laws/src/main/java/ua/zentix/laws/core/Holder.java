package ua.zentix.laws.core;

/** Who can own an amount. The last ones are names for what enters and leaves. */
public enum Holder {
    BLOCKS, PIECES, ITEMS,
    /** What a deed gave. */ GIVEN,
    /** What burns or bursts of itself has its heat from here. */ FUEL,
    /** The weight of the place, which pulls. */ WEIGHT,
    /** What a push or a fall is stopped by. */ GROUND,
    /** Open air, which keeps no state. */ SKY,
    /** What had burnt of a block that is whole again, for the game knows no half ones. */ WHOLE,
    /** The game: what a player or a claim kept from us. */ GAME;

    /** What is counted: milligrams, hundredths of a joule, thousandths of N·s along x, y, z. */
    public static final int KG = 0, J = 1, NX = 2, NY = 3, NZ = 4, KINDS = 5;
}
