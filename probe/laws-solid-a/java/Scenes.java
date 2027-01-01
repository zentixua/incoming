package ua.zentix.destruction.law;

/** Buildings of this trial beside {@link Buildings}. */
final class Scenes {
    /** Five storeys of concrete on posts, 16 x 11 (from the trial of force). */
    static Town storeys() {
        Town t = new Town();
        for (int s = 0; s < 5; s++) {
            int y = 5 * s;
            for (int x = 0; x <= 15; x += 5) for (int z = 0; z <= 10; z += 5) t.box(x, y, z, x, y + 3, z, Stuffs.CONCRETE);
            t.box(0, y + 4, 0, 15, y + 4, 10, Stuffs.CONCRETE);
        }
        return t;
    }

    /** The judges' house of two storeys, 17 x 11, two rooms a floor, doors, windows, a stair hole: 0 wood, 1 brick with concrete floors, 2 stone with floors of boards. */
    static Town home(int of) {
        Stuff w = new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.MASONRY}[of], post = of == 0 ? Stuffs.LOG : w, floor = of == 1 ? Stuffs.CONCRETE : Stuffs.BOARDS;
        Town t = new Town();
        for (int s = 0; s < 2; s++) {
            int y = 5 * s;
            t.box(0, y, 0, 16, y + 3, 10, w).box(1, y, 1, 15, y + 3, 9, Stuff.AIR).box(8, y, 1, 8, y + 3, 9, w).box(8, y, 5, 8, y + 1, 5, Stuff.AIR);
            for (int x : new int[]{0, 8, 16}) for (int z : new int[]{0, 10}) t.box(x, y, z, x, y + 3, z, post);
            for (int x : new int[]{3, 5, 11, 13}) for (int z : new int[]{0, 10}) t.set(x, y + 2, z, Stuffs.GLASS);
            for (int z : new int[]{3, 7}) for (int x : new int[]{0, 16}) t.set(x, y + 2, z, Stuffs.GLASS);
            t.box(0, y + 4, 0, 16, y + 4, 10, floor);
        }
        return t.box(4, 0, 0, 4, 1, 0, Stuff.AIR).box(14, 4, 8, 14, 4, 9, Stuff.AIR);
    }

    static final Stuff W = Stuffs.BOARDS, L = Stuffs.LOG, B = Stuffs.BRICK, M = Stuffs.MASONRY, C = Stuffs.CONCRETE, GL = Stuffs.GLASS, O = Stuff.AIR;

    /** One room, 9 x 7 outside, 4 high, flat roof, a door, two windows. */
    static Town cabin(Stuff w, Stuff post, Stuff roof) {
        Town t = new Town().box(0, 0, 0, 8, 3, 6, w).box(1, 0, 1, 7, 3, 5, O).box(0, 4, 0, 8, 4, 6, roof);
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 6}) t.box(x, 0, z, x, 3, z, post);
        return t.box(4, 0, 0, 4, 1, 0, O).set(0, 2, 3, GL).set(8, 2, 3, GL);
    }
    /** One room 15 x 15, 5 high, a flat roof of boards on two beams of logs. */
    static Town hall() {
        Town t = new Town().box(0, 0, 0, 14, 4, 14, W).box(1, 0, 1, 13, 4, 13, O).box(0, 5, 0, 14, 5, 14, W);
        for (int x = 0; x <= 14; x += 7) for (int z = 0; z <= 14; z += 7) if (x % 14 == 0 || z % 14 == 0) t.box(x, 0, z, x, 4, z, L);
        for (int z : new int[]{5, 9}) t.box(0, 5, z, 14, 5, z, L);
        for (int z : new int[]{3, 11}) t.set(0, 2, z, GL).set(14, 2, z, GL);
        return t.box(6, 0, 0, 8, 2, 0, O).set(7, 3, 0, L);
    }
    static Town mast() { return new Town().box(0, 0, 0, 0, 23, 0, L); }
    /** Posts every four blocks, walls of boards, a steep roof, both gates open: 11 x 17. */
    static Town barn() {
        Town t = new Town();
        for (int z = 0; z <= 16; z++) for (int x : new int[]{0, 10}) t.box(x, 0, z, x, 4, z, z % 4 == 0 ? L : W);
        for (int z : new int[]{0, 16}) for (int y = 0; y <= 9; y++) for (int x = Math.max(1, y - 4); x <= Math.min(9, 14 - y); x++) if (y > 3 || x < 3 || x > 7) t.set(x, y, z, W);
        for (int k = 0; k <= 5; k++) for (int z = -1; z <= 17; z++) { t.set(k, 5 + k, z, W).set(10 - k, 5 + k, z, W); if (k > 0) t.set(k, 4 + k, z, W).set(10 - k, 4 + k, z, W); }
        for (int z = 0; z <= 16; z += 4) t.box(1, 4, z, 9, 4, z, L);
        return t;
    }
    /** A flight of stairs in the air, 3 wide, 16 high, one block a step; it stands at its foot alone. */
    static Town stair() { Town t = new Town(); for (int k = 0; k < 16; k++) t.box(0, k, k, 2, k, k, M).box(0, k, k + 1, 2, k, k + 1, M); return t; }
    static Town plaza() { return new Town().box(10, 0, 10, 10, 7, 10, M).box(0, 8, 0, 20, 8, 20, M); }
    static Town aloft() { Town t = new Town().box(0, 20, 0, 8, 24, 6, W).box(1, 21, 1, 7, 23, 5, O); return t.box(4, 21, 0, 4, 22, 0, O); }
    /** Two blocks thick, 5 wide, between two blocks of stone. */
    static Town arch() {
        Town t = new Town().box(-3, 0, 0, -1, 4, 4, M).box(15, 0, 0, 17, 4, 4, M);
        int[] h = {3, 5, 6, 7, 7, 8, 8, 8, 8, 8, 7, 7, 6, 5, 3};
        for (int x = 0; x < 15; x++) { int next = Math.min(h[Math.max(0, x - 1)], h[Math.min(14, x + 1)]); t.box(x, Math.min(h[x] - 1, next), 0, x, h[x], 4, M); }
        return t;
    }
    static Town chimney() { return new Town().box(0, 0, 0, 2, 23, 2, B).box(1, 0, 1, 1, 23, 1, O); }
    static Town tank() {
        Town t = new Town().box(0, 8, 0, 6, 11, 6, W).box(1, 9, 1, 5, 11, 5, Stuffs.GOODS);
        for (int x : new int[]{1, 5}) for (int z : new int[]{1, 5}) t.box(x, 0, z, x, 7, z, L);
        return t.box(1, 4, 1, 5, 4, 1, L).box(1, 4, 5, 5, 4, 5, L).box(1, 4, 1, 1, 4, 5, L).box(5, 4, 1, 5, 4, 5, L);
    }
    /** Four brick houses of two storeys, 7 wide each, party walls between. */
    static Town row() {
        Town t = new Town();
        for (int s = 0; s < 2; s++) { int y = 4 * s;
            t.box(0, y, 0, 28, y + 2, 8, B).box(0, y + 3, 0, 28, y + 3, 8, s == 0 ? C : W);
            for (int h = 0; h < 4; h++) { t.box(7 * h + 1, y, 1, 7 * h + 6, y + 2, 7, O); for (int z : new int[]{0, 8}) t.set(7 * h + 2, y + 1, z, GL).set(7 * h + 5, y + 1, z, GL); if (s == 0) t.box(7 * h + 4, 0, 0, 7 * h + 4, 1, 0, O); }
        }
        return t;
    }
    static Town bunker() { return new Town().box(0, 0, 0, 10, 5, 8, C).box(2, 0, 2, 8, 3, 6, O).box(5, 0, 0, 5, 1, 1, O); }
    static Town glass() {
        Town t = new Town().box(0, 0, 0, 8, 3, 6, GL).box(1, 0, 1, 7, 3, 5, O).box(0, 4, 0, 8, 4, 6, GL);
        for (int x : new int[]{0, 4, 8}) { for (int z : new int[]{0, 6}) t.box(x, 0, z, x, 3, z, Stuffs.METAL); t.box(x, 4, 0, x, 4, 6, Stuffs.METAL); }
        return t.box(2, 0, 0, 2, 1, 0, O);
    }
}
