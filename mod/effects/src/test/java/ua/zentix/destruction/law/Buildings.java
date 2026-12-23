package ua.zentix.destruction.law;

/** Reference buildings of the support law. */
public final class Buildings {
    private Buildings() {}

    /** Nine storeys, 37 × 12: brick outside, brick cross walls, concrete floors, windows. */
    public static Town flats() {
        Town t = new Town();
        for (int f = 0; f < 9; f++) {
            int y = f * 4;
            for (int x = 0; x < 37; x++) for (int z = 0; z < 12; z++) {
                boolean out = x == 0 || x == 36 || z == 0 || z == 11, cross = x % 6 == 0 || z == 6 && x % 6 != 3;
                for (int k = 0; k < 3; k++) if (out || cross) t.set(x, y + k, z, out && k == 1 && (z == 0 || z == 11) && x % 3 == 1 ? Stuffs.GLASS : Stuffs.BRICK);
                t.set(x, y + 3, z, Stuffs.CONCRETE);
            }
        }
        return t;
    }

    /** Stone tower 7 × 7, 38 high, board floors. */
    public static Town tower() {
        Town t = new Town();
        for (int y = 0; y < 38; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) {
            boolean out = x == 0 || z == 0 || x == 6 || z == 6;
            if (out) t.set(x, y, z, y % 7 == 4 && (x == 3 || z == 3) ? Stuffs.GLASS : Stuffs.MASONRY);
            else if (y % 7 == 6) t.set(x, y, z, Stuffs.BOARDS);
        }
        return t;
    }

    /** Wooden house 11 × 9 under a roof of steps that touch along their edges alone. */
    public static Town cottage() {
        Town t = new Town();
        for (int y = 0; y < 5; y++) for (int x = 0; x < 11; x++) for (int z = 0; z < 9; z++) {
            boolean out = x == 0 || z == 0 || x == 10 || z == 8, post = (x == 0 || x == 10) && (z == 0 || z == 8);
            if (out && !(z == 0 && x == 5 && y < 2)) t.set(x, y, z, post ? Stuffs.LOG : y == 2 && (x == 3 || x == 7) ? Stuffs.GLASS : Stuffs.BOARDS);
        }
        for (int i = 0; i <= 4; i++) for (int x = -1; x <= 11; x++) t.set(x, 5 + i, i, Stuffs.BOARDS).set(x, 5 + i, 8 - i, Stuffs.BOARDS);
        return t;
    }

    /** Stone bridge on five piers. */
    public static Town bridge() {
        Town t = new Town().box(0, 11, 0, 70, 11, 6, Stuffs.CONCRETE);
        for (int x : new int[]{0, 17, 35, 53, 69}) t.box(x, 0, 1, x + 1, 10, 5, Stuffs.MASONRY);
        return t;
    }
}
