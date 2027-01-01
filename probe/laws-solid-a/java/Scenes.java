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
}
