package solidb;

import static ua.zentix.base.api.Material.*;

import ua.zentix.base.api.Material;

/** The buildings of EXPECTED.md. */
final class Homes {
    private Homes() {}

    static Site cabin() {
        Site t = new Site().walls(0, 0, 0, 8, 2, 6, BOARDS).box(0, 3, 0, 8, 3, 6, BOARDS);
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 6}) t.box(x, 0, z, x, 2, z, LOG);
        return t.box(4, 0, 0, 4, 1, 0, null).set(2, 1, 0, GLASS).set(6, 1, 0, GLASS);
    }

    static Site hall() {
        return new Site().walls(0, 0, 0, 14, 3, 14, BOARDS).box(0, 4, 0, 14, 4, 14, BOARDS).box(7, 0, 0, 7, 1, 0, null).box(7, 0, 4, 7, 3, 4, LOG).box(7, 0, 10, 7, 3, 10, LOG).set(3, 1, 0, GLASS).set(11, 1, 0, GLASS);
    }

    /** Two storeys, 17 x 11, a wall across the middle with doors, board or given floors. */
    static Site house(Material wall, Material floor) {
        Site t = new Site();
        for (int f = 0; f < 2; f++) {
            int y = 5 * f;
            t.walls(0, y, 0, 16, y + 3, 10, wall).box(8, y, 1, 8, y + 3, 9, wall).box(8, y, 5, 8, y + 1, 5, null).box(0, y + 4, 0, 16, y + 4, 10, floor);
            for (int x : new int[]{3, 5, 11, 13}) t.box(x, y + 1, 0, x, y + 2, 0, GLASS).box(x, y + 1, 10, x, y + 2, 10, GLASS);
        }
        return t.box(4, 0, 0, 4, 1, 0, null);
    }

    static Site posts() {
        Site t = new Site();
        for (int f = 0; f < 5; f++) {
            int y = 4 * f;
            for (int x = 0; x <= 15; x += 5) for (int z = 0; z <= 15; z += 5) t.box(x, y, z, x, y + 2, z, CONCRETE);
            t.box(0, y + 3, 0, 15, y + 3, 15, CONCRETE);
        }
        return t;
    }

    static Site tower() {
        Site t = new Site();
        for (int y = 0; y < 38; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) {
            boolean out = x == 0 || z == 0 || x == 6 || z == 6;
            if (out) t.set(x, y, z, y % 7 == 4 && (x == 3 || z == 3) ? GLASS : MASONRY);
            else if (y % 7 == 6) t.set(x, y, z, BOARDS);
        }
        return t;
    }

    static Site bridge() {
        Site t = new Site().box(0, 11, 0, 70, 11, 6, CONCRETE);
        for (int x : new int[]{0, 17, 35, 53, 69}) t.box(x, 0, 1, x + 1, 10, 5, MASONRY);
        return t;
    }

    static Site mast() { return new Site().box(0, 0, 0, 0, 23, 0, METAL); }

    /** A roof on twelve posts; braces: knees of blocks in both outer rows. */
    static Site barn(boolean braces) {
        Site t = new Site().box(0, 5, 0, 15, 5, 8, BOARDS);
        for (int x = 0; x <= 15; x += 5) for (int z : new int[]{0, 4, 8}) t.box(x, 0, z, x, 4, z, FENCE);
        if (braces) for (int z : new int[]{0, 8}) for (int x = 0; x < 15; x += 5) for (int k = 1; k < 5; k++) t.set(x + k, k, z, LOG);
        return t;
    }

    /** A heavy roof on two rows of thin concrete posts; braces: a diagonal of logs in the end bays of both. */
    static Site frame(boolean braces) {
        Site t = new Site().box(0, 6, 0, 15, 6, 5, CONCRETE);
        for (int x = 0; x <= 15; x += 5) for (int z : new int[]{0, 5}) t.box(x, 0, z, x, 5, z, LOG);
        if (braces) for (int z : new int[]{0, 5}) for (int k = 1; k < 5; k++) t.set(k, k, z, LOG).set(k, k + 1, z, LOG).set(15 - k, k, z, LOG).set(15 - k, k + 1, z, LOG);
        return t;
    }

    static Site wall(boolean ribs) {
        Site t = new Site().box(0, 0, 0, 10, 3, 0, BRICK);
        if (ribs) for (int x : new int[]{0, 5, 10}) t.box(x, 0, 1, x, 3, 2, BRICK);
        return t;
    }

    static Site stair() {
        Site t = new Site();
        for (int i = 0; i < 16; i++) { t.box(i, i, 0, i, i, 2, ROCK); t.box(i + 1, i, 0, i + 1, i, 2, ROCK); }
        return t;
    }

    static Site plate() { return new Site().box(0, 4, 0, 6, 4, 6, CONCRETE).box(3, 0, 3, 3, 3, 3, CONCRETE); }

    static Site village() {
        Site t = new Site().walls(0, 0, 0, 6, 0, 6, MASONRY).walls(0, 1, 0, 6, 3, 6, BOARDS);
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) t.box(x, 1, z, x, 3, z, LOG);
        for (int i = 0; i < 4; i++) for (int x = -1; x <= 7; x++) t.set(x, 4 + i, i, BOARDS).set(x, 4 + i, 6 - i, BOARDS);
        for (int x : new int[]{0, 6}) for (int i = 1; i < 4; i++) t.box(x, 4, i, x, 3 + i, 6 - i, BOARDS);
        return t.box(3, 0, 0, 3, 1, 0, DOOR).set(3, 2, 6, GLASS).set(0, 2, 3, GLASS).set(6, 2, 3, GLASS);
    }

    static Site cottage() {
        Site t = new Site();
        for (int y = 0; y < 5; y++) for (int x = 0; x < 11; x++) for (int z = 0; z < 9; z++) {
            boolean out = x == 0 || z == 0 || x == 10 || z == 8, post = (x == 0 || x == 10) && (z == 0 || z == 8);
            if (out && !(z == 0 && x == 5 && y < 2)) t.set(x, y, z, post ? LOG : y == 2 && (x == 3 || x == 7) ? GLASS : BOARDS);
        }
        for (int i = 0; i <= 4; i++) for (int x = -1; x <= 11; x++) t.set(x, 5 + i, i, BOARDS).set(x, 5 + i, 8 - i, BOARDS);
        return t;
    }

    static Site flats(int storeys) {
        Site t = new Site();
        for (int f = 0; f < storeys; f++) {
            int y = f * 4;
            for (int x = 0; x < 37; x++) for (int z = 0; z < 12; z++) {
                boolean out = x == 0 || x == 36 || z == 0 || z == 11, cross = x % 6 == 0 || z == 6 && x % 6 != 3;
                for (int k = 0; k < 3; k++) if (out || cross) t.set(x, y + k, z, out && k == 1 && (z == 0 || z == 11) && x % 3 == 1 ? GLASS : BRICK);
                t.set(x, y + 3, z, CONCRETE);
            }
        }
        return t;
    }

    /** Flats without any symmetry: five storeys, the east end two lower and shallower, a stairwell, a wide shop below. */
    static Site lopsided() {
        Site t = new Site();
        for (int f = 0; f < 5; f++) {
            int y = f * 4, wide = f < 3 ? 27 : 19, deep = 11;
            for (int x = 0; x <= wide; x++) for (int z = 0; z <= deep; z++) {
                if (x > 19 && z > 8) continue;
                int end = x > 19 ? 8 : deep;
                boolean out = x == 0 || x == wide || z == 0 || z == end || x == 19 && z >= 8, cross = x == 6 || x == 13 && f > 0 || x == 20 || z == 6 && x % 7 != 3 && !(f == 0 && x > 6 && x < 20);
                for (int k = 0; k < 3; k++) if (out || cross) t.set(x, y + k, z, out && k == 1 && x % 3 == 1 && x != 13 ? GLASS : BRICK);
                if (!(x > 14 && x < 18 && z > 6 && z < 10)) t.set(x, y + 3, z, CONCRETE);
            }
        }
        for (int x : new int[]{10, 15}) t.box(x, 0, 6, x, 2, 6, CONCRETE);
        return t.box(3, 0, 0, 3, 1, 0, null).box(9, 0, 0, 11, 1, 0, GLASS);
    }

    static Site arm() { return new Site().box(0, 0, 0, 2, 8, 2, ROCK).box(3, 8, 0, 22, 8, 2, ROCK); }

    static Site bigRoof() { return new Site().walls(0, 0, 0, 24, 3, 24, MASONRY).box(0, 4, 0, 24, 4, 24, MASONRY); }

    static Site island() { return new Site().box(0, 20, 0, 8, 23, 8, ROCK).box(9, 23, 4, 18, 23, 4, ROCK); }

    static Site tree() { return new Site().box(0, 0, 0, 0, 5, 0, LOG).box(-2, 4, -2, 2, 5, 2, LEAVES).box(-1, 6, -1, 1, 7, 1, LEAVES).box(0, 4, 0, 0, 5, 0, LOG); }
}
