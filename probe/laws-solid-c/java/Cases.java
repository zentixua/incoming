package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.List;

/** Buildings, what happens to each, and what one expects of it: written down and committed before the law was run ({@code EXPECTED.md} tells the reasons). */
final class Cases {
    /** What happens: blocks taken, a charge, wind (Pa of dynamic pressure), a shake of the ground (share of g), a push on the faces in a box (Pa, s). */
    sealed interface Event {}
    record Take(int[]... boxes) implements Event {}
    record Charge(double kg, int x, int y, int z) implements Event {}
    /** {@code way}: 0 +x, 1 -x, 4 +z, 5 -z. */
    record Wind(double pa, int way) implements Event {}
    record Shake(double g, int way) implements Event {}
    record Push(int[] box, int way, double pa, double seconds) implements Event {}

    /** Of the blocks in the box between {@code lo} and {@code hi} are lost, shares; those the event itself took do not count. */
    record Want(String of, int[] box, double lo, double hi) {}
    record Case(int id, String name, Town town, Event event, String expect, Want... wants) {}

    static final int[] ALL = {-999, -999, -999, 999, 999, 999};
    static final List<Case> LIST = new ArrayList<>();

    static int[] box(int... b) { return b; }
    static Want all(double lo, double hi) { return new Want("all", ALL, lo, hi); }
    static Want in(String of, int[] b, double lo, double hi) { return new Want(of, b, lo, hi); }
    private static void add(String name, Town t, Event e, String expect, Want... w) { LIST.add(new Case(LIST.size() + 1, name, t, e, expect, w)); }

    /** One room, a door and two windows, a flat roof. */
    static Town cabin(Stuff wall, Stuff roof, int w, int d) {
        Town t = new Town().house(0, 0, w, d, 4, wall, roof);
        return t.box(w / 2, 0, 0, w / 2, 1, 0, Stuff.AIR).set(w / 2, 2, d - 1, Stuffs.GLASS).set(0, 2, d / 2, Stuffs.GLASS);
    }

    /** The judges' house: two storeys, 17 x 11, two rooms a floor. */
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
    static Town brick() { return home(Stuffs.BRICK, Stuffs.BRICK, Stuffs.CONCRETE); }
    static Town stone() { return home(Stuffs.MASONRY, Stuffs.MASONRY, Stuffs.BOARDS); }

    /** Five storeys of concrete on posts five apart, 21 x 16, no walls. */
    static Town posts() {
        Town t = new Town();
        for (int s = 0; s < 5; s++) {
            t.box(0, 4 * s + 3, 0, 20, 4 * s + 3, 15, Stuffs.CONCRETE);
            for (int x = 0; x <= 20; x += 5) for (int z = 0; z <= 15; z += 5) t.box(x, 4 * s, z, x, 4 * s + 2, z, Stuffs.CONCRETE);
        }
        return t;
    }

    /** One storey on four posts, 7 x 7; {@code braced}: a slanting log in each side. */
    static Town shed(boolean braced) {
        Town t = new Town().box(0, 6, 0, 6, 6, 6, Stuffs.BOARDS);
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) t.box(x, 0, z, x, 5, z, Stuffs.LOG);
        if (braced) for (int k = 0; k < 6; k++) t.set(k, k, 0, Stuffs.LOG).set(k, k, 6, Stuffs.LOG).set(0, k, k, Stuffs.LOG).set(6, k, k, Stuffs.LOG);
        return t;
    }

    /** A wall of brick 13 long and 5 high by itself; {@code ribs}: cross walls two deep behind it every four blocks. */
    static Town wall(boolean ribs) {
        Town t = new Town().box(0, 0, 0, 12, 4, 0, Stuffs.BRICK);
        if (ribs) for (int x = 0; x <= 12; x += 4) t.box(x, 0, 1, x, 4, 2, Stuffs.BRICK);
        return t;
    }

    static Town stair(int high) {
        Town t = new Town();
        for (int k = 0; k < high; k++) t.box(0, k, k, 2, k, k + 1, Stuffs.MASONRY);
        return t;
    }

    static Town plate() { return new Town().box(4, 0, 4, 4, 5, 4, Stuffs.MASONRY).box(0, 6, 0, 8, 6, 8, Stuffs.BOARDS); }

    static Town mast(int wide, int high) { return new Town().box(0, 0, 0, wide - 1, high - 1, wide - 1, Stuffs.LOG); }

    /** Log frame 21 x 13, boards, a roof of boards in steps over it, wide doors at both ends. */
    static Town barn() {
        Town t = new Town().house(0, 0, 21, 13, 5, Stuffs.BOARDS, Stuff.AIR);
        for (int x = 0; x <= 20; x += 5) for (int z : new int[]{0, 12}) t.box(x, 0, z, x, 4, z, Stuffs.LOG);
        t.box(0, 0, 5, 0, 3, 7, Stuff.AIR).box(20, 0, 5, 20, 3, 7, Stuff.AIR);
        for (int i = 0; i <= 6; i++) t.box(0, 5 + i, i, 20, 5 + i, i, Stuffs.BOARDS).box(0, 5 + i, 12 - i, 20, 5 + i, 12 - i, Stuffs.BOARDS);
        for (int x = 5; x <= 15; x += 5) t.box(x, 5, 1, x, 5, 11, Stuffs.LOG);
        for (int i = 1; i <= 5; i++) for (int x : new int[]{0, 20}) t.box(x, 5, i, x, 4 + i, i, Stuffs.BOARDS).box(x, 5, 12 - i, x, 4 + i, 12 - i, Stuffs.BOARDS);
        return t.box(0, 5, 6, 0, 10, 6, Stuffs.BOARDS).box(20, 5, 6, 20, 10, 6, Stuffs.BOARDS);
    }

    /** An island of soil in the air with a hut on it. */
    static Town island() {
        Town t = new Town().box(0, 30, 0, 12, 32, 12, Stuffs.SOIL), h = new Town().house(3, 3, 7, 7, 4, Stuffs.BOARDS, Stuffs.BOARDS);
        for (int x = 3; x < 10; x++) for (int z = 3; z < 10; z++) for (int y = 0; y < 5; y++) if (h.at(x, y, z) != Stuff.AIR) t.set(x, y + 33, z, h.at(x, y, z));
        return t;
    }

    /** Houses as the game's villages have them: boards between logs, a small stone one, one with a flat roof and a rim. */
    static Town village(int kind) {
        if (kind == 0) return Buildings.cottage();
        if (kind == 1) return cabin(Stuffs.MASONRY, Stuffs.BOARDS, 7, 6).box(2, 5, 1, 4, 5, 4, Stuffs.BOARDS);
        return new Town().house(0, 0, 9, 9, 4, Stuffs.BRICK, Stuffs.LOG).box(4, 0, 0, 4, 1, 0, Stuff.AIR).box(0, 5, 0, 8, 5, 0, Stuffs.BRICK).box(0, 5, 8, 8, 5, 8, Stuffs.BRICK);
    }

    /** Twelve storeys of concrete plates with nothing but walls to bear them, 13 x 13, four flats a floor. */
    static Town panels() {
        Town t = new Town();
        for (int s = 0; s < 12; s++) {
            int y = 4 * s;
            t.box(0, y, 0, 12, y + 2, 12, Stuffs.CONCRETE);
            for (int x : new int[]{1, 7}) for (int z : new int[]{1, 7}) t.box(x, y, z, x + 4, y + 2, z + 4, Stuff.AIR);
            t.box(0, y + 3, 0, 12, y + 3, 12, Stuffs.CONCRETE);
        }
        return t;
    }

    static {
        Stuff b = Stuffs.BOARDS, k = Stuffs.BRICK, m = Stuffs.MASONRY, c = Stuffs.CONCRETE;
        int[] left = box(0, 0, 0, 7, 99, 99), right = box(9, 0, 0, 99, 99, 99);
        add("cabin, wood, 1 kg inside", cabin(b, b, 9, 7), new Charge(1, 4, 1, 3), "most of it goes", all(.5, 1));
        add("cabin, brick, 1 kg inside", cabin(k, c, 9, 7), new Charge(1, 4, 1, 3), "walls open, much of it goes", all(.2, 1));
        add("hall, stone 15 x 15, 1 kg inside", cabin(m, b, 15, 15), new Charge(1, 7, 1, 7), "the roof and the middles of walls", all(.1, .85));
        add("two storeys, wood, 1 kg left room", wood(), new Charge(1, 4, 1, 5), "the left room opens, what hung on it falls; the right half stands", in("left", left, .25, .95), in("right", right, 0, .25));
        add("two storeys, brick, 1 kg left room", brick(), new Charge(1, 4, 1, 5), "the same, less", in("left", left, .02, .9), in("right", right, 0, .15));
        add("two storeys, stone, 1 kg left room", stone(), new Charge(1, 4, 1, 5), "the same", in("left", left, .05, .9), in("right", right, 0, .2));
        add("two storeys, wood, 19 kg left room", wood(), new Charge(19, 4, 1, 5), "flat or nearly", all(.6, 1));
        add("two storeys, brick, 19 kg left room", brick(), new Charge(19, 4, 1, 5), "half to all of it", all(.4, 1));
        add("two storeys, wood, 1 kg 3 m outside", wood(), new Charge(1, -4, 1, 5), "panes, some of the near wall", all(.005, .2));
        add("five storeys on posts, one inner post taken", posts(), new Take(box(10, 0, 5, 10, 2, 5)), "stands", all(0, .02));
        add("five storeys on posts, three edge posts taken", posts(), new Take(box(5, 0, 0, 5, 2, 0), box(10, 0, 0, 10, 2, 0), box(15, 0, 0, 15, 2, 0)), "the strip over them, all storeys; the rest stands", in("over them", box(6, 3, 0, 14, 99, 0), .5, 1), in("far side", box(0, 0, 10, 99, 99, 99), 0, .1));
        add("five storeys on posts, all ground posts but two taken", posts(), new Take(box(0, 0, 0, 20, 2, 10), box(0, 0, 15, 14, 2, 15)), "all comes down", all(.9, 1));
        add("five storeys on posts, 19 kg under it", posts(), new Charge(19, 7, 1, 7), "the near posts and the bays on them", all(.03, .8));
        add("stone tower 38 high, one side of its foot cut three high", Buildings.tower(), new Take(box(1, 0, 0, 5, 2, 0)), "stands", all(0, .05));
        add("stone tower, five sevenths of its foot cut", Buildings.tower(), new Take(box(0, 0, 0, 6, 2, 4)), "topples whole over the cut", all(.85, 1));
        add("stone tower, 1 kg at its foot outside", Buildings.tower(), new Charge(1, 3, 1, -1), "a hole at most", all(0, .05));
        add("bridge, one pier taken", Buildings.bridge(), new Take(box(17, 0, 1, 18, 10, 5)), "the two spans on it fall, the others stand", in("both spans", box(6, 11, 0, 29, 11, 6), .7, 1), in("others", box(37, 0, 0, 99, 99, 99), 0, .02));
        add("bridge, deck cut in the middle of a span", Buildings.bridge(), new Take(box(26, 11, 0, 27, 11, 6)), "what is left of that span falls but for stubs; the others stand", in("that span", box(22, 11, 0, 31, 11, 6), .5, 1), in("others", box(36, 0, 0, 99, 99, 99), 0, .02));
        add("mast of one log 20 high, storm of 45 m/s", mast(1, 20), new Wind(.6 * 45 * 45, 0), "breaks", all(.5, 1));
        add("mast of one log 20 high, wind of 15 m/s", mast(1, 20), new Wind(.6 * 15 * 15, 0), "stands", all(0, 0));
        add("mast of four by four, storm of 45 m/s", mast(4, 20), new Wind(.6 * 45 * 45, 0), "stands", all(0, 0));
        add("barn, one corner post taken", barn(), new Take(box(0, 0, 0, 0, 4, 0)), "stands but for what hung there", all(0, .06));
        add("barn, 1 kg in its middle", barn(), new Charge(1, 10, 1, 6), "roof and boards torn, not all of it", all(.05, .9));
        add("stair 16 high, one edge block near the foot taken", stair(16), new Take(box(0, 2, 2, 0, 2, 2)), "stands", all(0, .03));
        add("stair 16 high, a whole step near the foot taken", stair(16), new Take(box(0, 2, 2, 2, 2, 3)), "all above falls", in("above", box(0, 4, 0, 99, 99, 99), .95, 1));
        add("plate on a post, one edge block taken", plate(), new Take(box(0, 6, 4, 0, 6, 4)), "stands", all(0, .02));
        add("plate on a post, the post taken", plate(), new Take(box(4, 2, 4, 4, 2, 4)), "falls", in("plate", box(0, 3, 0, 8, 6, 8), 1, 1));
        add("cottage, one wall block taken", village(0), new Take(box(7, 1, 0, 7, 1, 0)), "stands", all(0, .01));
        add("small stone house, 1 kg inside", village(1), new Charge(1, 3, 1, 3), "roof off, walls open", all(.3, 1));
        add("flat-roofed house, 1 kg at its outer corner", village(2), new Charge(1, -2, 1, -2), "a hole at most", all(0, .15));
        add("nine storeys of flats, a ground front of 12 m taken", Buildings.flats(), new Take(box(12, 0, 0, 23, 2, 0)), "a local fall at most, the rest stands", all(0, .15));
        add("nine storeys of flats, 19 kg in a corner flat", Buildings.flats(), new Charge(19, 3, 1, 3), "the corner, not the house", in("near end", box(0, 0, 0, 6, 99, 99), .05, 1), in("far end", box(24, 0, 0, 99, 99, 99), 0, .1));
        add("twelve storeys of panels, outer walls of a corner flat on the ninth taken", panels(), new Take(box(0, 32, 0, 5, 34, 0), box(0, 32, 0, 0, 34, 5)), "that corner above it falls, the other three stand", in("other corners", box(7, 0, 7, 99, 99, 99), 0, .05), all(0, .35));
        add("island in the air, a hole dug in it", island(), new Take(box(0, 30, 0, 3, 32, 3)), "stays but for the hut's corner", all(0, .03));
        add("wall alone, 3 kPa for a tenth of a second across it", wall(false), new Push(box(0, 0, 0, 12, 4, 0), 4, 3000, .1), "goes over", all(.5, 1));
        add("the same wall with ribs, the same push", wall(true), new Push(box(0, 0, 0, 12, 4, 0), 4, 3000, .1), "stands", all(0, .05));
        add("wall alone, 3 kPa along it", wall(false), new Push(box(0, 0, 0, 0, 4, 0), 0, 3000, .1), "stands", all(0, 0));
        add("shed on four posts, a shake of 0.6 g", shed(false), new Shake(.6, 0), "falls", all(.9, 1));
        add("the same shed braced, the same shake", shed(true), new Shake(.6, 0), "stands", all(0, 0));
        add("five storeys on posts, a shake of 0.4 g", posts(), new Shake(.4, 0), "falls: no braces, no walls", all(.7, 1));
        add("two storeys, wood, a shake of 0.4 g", wood(), new Shake(.4, 0), "stands: light, and walls along the shake", all(0, .05));
        add("two storeys, wood, wind of 30 m/s", wood(), new Wind(540, 0), "stands", all(0, 0));
    }
}
