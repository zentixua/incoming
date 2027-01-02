package ua.zentix.fire.law;

/** The looks of a burnt block in one number, as it travels to the clients. */
public final class Looks {
    private Looks() {}

    static int of(int charred, int soot, int ember, int flames, boolean wet) {
        return charred | soot << 3 | ember << 5 | flames << 7 | (wet ? 1 << 9 : 0);
    }

    /** What of it is on the block itself: char, soot and embers. */
    public static int skin(int looks) {
        return looks & 127;
    }

    /** 0..4. */
    public static int charred(int looks) {
        return looks & 7;
    }

    /** 0..3. */
    public static int soot(int looks) {
        return looks >> 3 & 3;
    }

    /** 0..2. */
    public static int ember(int looks) {
        return looks >> 5 & 3;
    }

    /** 0..3. */
    public static int flames(int looks) {
        return looks >> 7 & 3;
    }

    /** Water has just put it out. */
    public static boolean wet(int looks) {
        return (looks & 1 << 9) != 0;
    }
}
