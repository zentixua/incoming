package ua.zentix.fire.law;

/** The looks of a burnt block in one number, as it travels to the clients. */
public final class Looks {
    private Looks() {}

    static int of(int charred, int soot, int ember, int flames) {
        return charred | soot << 3 | ember << 5 | flames << 7;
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
}
