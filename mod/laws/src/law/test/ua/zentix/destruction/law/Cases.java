package ua.zentix.destruction.law;

/** The house of the trials that the real cases borrow. */
final class Cases {
    static Town home(Stuff w, Stuff post, Stuff floor) {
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
    static Town wood() { return home(Stuffs.BOARDS, Stuffs.LOG, Stuffs.BOARDS); }
}
