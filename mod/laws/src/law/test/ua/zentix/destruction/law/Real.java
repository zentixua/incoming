package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.Predicate;

/**
 * Real, published cases of what stood and what fell, in blocks, with a band for each; written down and committed before any law was run on them. Knows no law. Sources, and what each loses by blocks of a metre:
 * docs/design/laws/laws-cases.md. Everything is a building of blocks in the game.
 */
final class Real {
    /** What happens. */
    sealed interface Event {}
    /** Blocks taken away, by boxes. */
    record Take(int[]... boxes) implements Event {}
    /** Air of these boxes is at so many Pa for so long, falling to nought: it presses every face that looks into it. */
    record Air(int[][] boxes, double[] pa, double seconds) implements Event {}
    /** m/s, and which way: 0 +x, 4 +z. */
    record Wind(double speed, int way) implements Event {}
    /** Share of g, and along what: 0 x, 4 z. */
    record Shake(double g, int way) implements Event {}
    /** Heat let go in a room: TNT's worth, by the joined law. */
    record Gift(double kg, int x, int y, int z) implements Event {}

    /** Of the blocks {@code which} says, those taken by hand left out, a share between the two is lost. */
    record Band(String of, Predicate<int[]> where, Predicate<Stuff> what, double low, double high) {}
    record Case(String id, String family, String name, Town town, Event event, Band... bands) {}
    /** How much harder a thicker thing is to bring down: the limit of the second over that of the first. */
    record Ratio(String id, String family, String name, Town thin, Town thick, boolean wind, double low, double high) {}

    static final Stuff B = Stuffs.BOARDS, L = Stuffs.LOG, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE, G = Stuffs.GLASS, O = Stuff.AIR;

    static int[] box(int... b) { return b; }
    static List<int[]> blocks(Town t) { return Trial.blocks(t, -2, 0, -2, 80, 90, 40); }
    static boolean in(int[] b, int[] p) { return p[0] >= b[0] && p[1] >= b[1] && p[2] >= b[2] && p[0] <= b[3] && p[1] <= b[4] && p[2] <= b[5]; }
    static Band all(double lo, double hi) { return new Band("all", p -> true, s -> true, lo, hi); }
    static Band part(String of, double lo, double hi, int[]... b) { return new Band(of, p -> Arrays.stream(b).anyMatch(q -> in(q, p)), s -> true, lo, hi); }
    static Band panes(String of, double lo, double hi, int[]... b) { return new Band(of, p -> Arrays.stream(b).anyMatch(q -> in(q, p)), s -> s == G, lo, hi); }
    static Band walls(String of, double lo, double hi) { return new Band(of, p -> true, s -> s != G, lo, hi); }

    /** 22 storeys of concrete plates, 25 x 19, held up by nothing but walls: five across, one along the middle; four flats and a middle bay a floor. */
    static Town ronan() {
        Town t = new Town();
        for (int s = 0; s < 22; s++) {
            int y = 4 * s;
            for (int x = 0; x <= 24; x += 6) t.box(x, y, 0, x, y + 2, 18, C);
            t.box(0, y, 9, 24, y + 2, 9, C);
            for (int z : new int[]{0, 18}) { t.box(0, y, z, 24, y + 2, z, C); for (int x = 2; x < 24; x += 3) if (x % 6 != 0) t.set(x, y + 1, z, G); }
            for (int x = 3; x < 24; x += 6) t.box(x, y, 9, x, y + 1, 9, O);
            t.box(0, y + 3, 0, 24, y + 3, 18, C);
        }
        return t;
    }

    /** Six storeys of concrete on posts five apart. */
    static Town frame() {
        Town t = new Town();
        for (int s = 0; s < 6; s++) { for (int x = 0; x <= 25; x += 5) for (int z = 0; z <= 20; z += 5) t.box(x, 4 * s, z, x, 4 * s + 2, z, C); t.box(0, 4 * s + 3, 0, 25, 4 * s + 3, 20, C); }
        return t;
    }

    /** Six storeys, brick all round with panes, board floors, wooden posts within; the long wall at x = 0. */
    static Town davenport() {
        Town t = new Town();
        for (int s = 0; s < 6; s++) {
            int y = 4 * s;
            t.box(0, y, 0, 15, y + 2, 30, K).box(1, y, 1, 14, y + 2, 29, O);
            for (int z = 2; z < 30; z += 3) t.set(0, y + 1, z, G).set(15, y + 1, z, G);
            for (int x = 5; x <= 10; x += 5) for (int z = 5; z <= 25; z += 5) t.box(x, y, z, x, y + 2, z, L);
            t.box(0, y + 3, 0, 15, y + 3, 30, B);
        }
        return t;
    }

    /** A wall four high; what is taken from under its top row leaves a beam of {@code span}. */
    static Town strip(Stuff s, int span) { return new Town().box(0, 0, 0, span + 1, 3, 0, s); }
    static Take under(int span) { return new Take(box(1, 0, 0, span, 2, 0)); }
    static int[] beam(int span) { return box(1, 3, 0, span, 3, 0); }

    /** Five brick houses under one roof, 8 x 9, two storeys, board floors. */
    static Town terrace() {
        Town t = new Town();
        for (int h = 0; h < 5; h++) for (int s = 0; s < 2; s++) { Twenty.storey(t, 7 * h, 4 * s, 0, 8, 9, K, K, B); if (s == 0) t.box(7 * h + 3, 0, 0, 7 * h + 3, 1, 0, O); }
        return t;
    }

    /** Two storeys of stone, board floor and roof, no wall within. */
    static Town stone(int w, int d) { Town t = new Town(); for (int s = 0; s < 2; s++) Twenty.storey(t, 0, 4 * s, 0, w, d, S, S, B); return t.box(2, 0, 0, 2, 1, 0, O); }

    /** Three storeys of wood: the lowest open but for posts and its back wall. */
    static Town meadows() {
        Town t = new Town();
        for (int x = 0; x <= 20; x += 5) for (int z = 0; z <= 5; z += 5) t.box(x, 0, z, x, 2, z, L);
        t.box(0, 0, 10, 20, 2, 10, B).box(0, 3, 0, 20, 3, 10, B);
        for (int s = 1; s < 3; s++) { Twenty.storey(t, 0, 4 * s, 0, 21, 11, B, L, B); for (int x = 5; x < 20; x += 5) t.box(x, 4 * s, 1, x, 4 * s + 2, 9, B).box(x, 4 * s, 5, x, 4 * s + 1, 5, O); }
        return t;
    }

    /** Seven stone arches of 8 on piers 2 thick, 8 wide: two bodies of 4 side by side, as Tadcaster's. */
    static Town arches() {
        Town t = new Town().box(0, 0, 0, 71, 8, 7, S);
        for (int a = 0; a < 7; a++) for (int i = 0; i < 8; i++) t.box(10 * a + 2 + i, 0, 0, 10 * a + 2 + i, 2 + (int) Math.round(Math.sqrt(16.5 - (i - 3.5) * (i - 3.5))), 7, O);
        return t;
    }

    /** A bare ring of stone over 11, two thick and three wide, between blocks of stone 3 thick. */
    static Town ring() {
        Town t = new Town().box(0, 0, 0, 2, 5, 2, S).box(16, 0, 0, 18, 5, 2, S);
        for (int x = 0; x <= 18; x++) for (int y = 4; y < 14; y++) { double r = Math.hypot(x - 9, y - 4); if (r > 6 && r < 7.9) t.box(x, y, 0, x, y, 2, S); }
        return t;
    }

    static Town deck() { return new Town().box(0, 0, 0, 0, 4, 4, S).box(8, 0, 0, 8, 4, 4, S).box(4, 0, 2, 4, 4, 2, S).box(0, 5, 0, 8, 5, 4, S); }

    /** Concrete deck of six spans of 10, on walls across. */
    static Town spans() { Town t = new Town().box(0, 8, 0, 66, 8, 5, C); for (int x = 0; x <= 66; x += 11) t.box(x, 0, 0, x, 7, 5, C); return t; }

    static Town hut(int w, int d, Stuff wall) { return new Town().house(0, 0, w, d, 3, wall, B).box(w / 2, 0, 0, w / 2, 1, 0, O); }

    /** Brick walls, a board roof on logs every five, 25 across and nothing under it. */
    static Town rink() { Town t = new Town().house(0, 0, 25, 25, 5, K, B); for (int z = 0; z < 25; z += 4) t.box(0, 5, z, 24, 5, z, L); return t.box(12, 0, 0, 13, 2, 0, O); }

    static Town tree() {
        Town t = new Town().box(0, 5, 0, 4, 7, 4, Stuffs.LEAVES).box(1, 8, 1, 3, 8, 3, Stuffs.LEAVES);
        return t.box(2, 0, 2, 2, 7, 2, L);
    }

    static Town wall(int thick, int high) { return new Town().box(0, 0, 0, 12, high - 1, thick - 1, K); }

    static Town post(Stuff s, int thick, int high) { return new Town().box(0, 0, 0, thick - 1, high - 1, thick - 1, s); }

    /** Mitcham's: 38 high, 6 across, a block of brick thick. */
    static Town stack() { return new Town().box(0, 0, 0, 5, 37, 5, K).box(1, 0, 1, 4, 37, 4, O); }

    /** A hut on boards round a trunk of 2 x 2, six up. */
    static Town treeHouse() {
        Town t = new Town().box(3, 0, 3, 4, 6, 4, L).box(0, 6, 0, 7, 6, 7, B).box(3, 6, 3, 4, 6, 4, L);
        return t.box(0, 7, 0, 7, 9, 7, B).box(1, 7, 1, 6, 9, 6, O).box(0, 10, 0, 7, 10, 7, B).box(3, 7, 0, 3, 8, 0, O).set(0, 8, 4, G).set(7, 8, 4, G);
    }

    /** All round a house and over it: the side the wave meets has {@code face} Pa, the rest {@code side}. */
    static Air wave(double side, double face, double seconds, int w, int h, int d) {
        return new Air(new int[][]{box(0, 0, -1, w - 1, h - 1, -1), box(-1, 0, 0, -1, h - 1, d - 1), box(w, 0, 0, w, h - 1, d - 1), box(0, 0, d, w - 1, h - 1, d), box(0, h, 0, w - 1, h, d - 1)}, new double[]{face, side, side, side, side}, seconds);
    }

    static List<Case> cases() {
        List<Case> l = new ArrayList<>();
        Town brick = Twenty.village(K, C), timbered = Twenty.village(K, B), wood = Cases.wood(), cottage = Buildings.cottage(), light = new Town();
        for (int s = 0; s < 2; s++) { Twenty.storey(light, 0, 4 * s, 0, 13, 9, B, L, B); light.box(6, 4 * s, 1, 6, 4 * s + 2, 7, B).box(6, 4 * s, 4, 6, 4 * s + 1, 4, O); }

        l.add(new Case("1", "support", "Ronan Point: the walls of a corner flat on the 18th of 22 gone", ronan(), new Take(box(0, 68, 0, 0, 70, 8), box(1, 68, 0, 5, 70, 0)), part("the corner above", .5, 1, box(0, 71, 0, 5, 87, 8)), part("the rest of the house", 0, .05, box(7, 0, 0, 24, 87, 18), box(0, 0, 10, 6, 87, 18))));
        l.add(new Case("2", "support", "Hotel San Diego: a corner post and the next, ground floor of six", frame(), new Take(box(0, 0, 0, 0, 2, 0), box(5, 0, 0, 5, 2, 0)), all(0, .03)));
        l.add(new Case("3", "spans", "Davenport: 13 of a brick wall's foot gone, six storeys", davenport(), new Take(box(0, 0, 9, 0, 2, 21)), part("the wall over it", .3, 1, box(0, 3, 9, 0, 23, 21)), all(.02, .5), part("the far side", 0, .05, box(9, 0, 0, 15, 23, 30))));
        l.add(new Case("4a", "spans", "brick house, ground floor gone but four corner columns", brick, new Take(box(1, 0, 0, 11, 2, 8), box(0, 0, 1, 0, 2, 7), box(12, 0, 1, 12, 2, 7)), all(.5, 1)));
        l.add(new Case("4b", "spans", "brick house, 11 of its front's foot gone, no beam put in", timbered, new Take(box(1, 0, 0, 11, 2, 0)), part("the front over it", .3, 1, box(1, 3, 0, 11, 7, 0)), all(0, .4)));
        l.add(new Case("4c", "spans", "brick house, a doorway of 3 cut, no beam put in", timbered, new Take(box(7, 0, 0, 9, 2, 0)), all(0, .03)));
        for (Object[] o : new Object[][]{{"5a", K, 3, 0., 0.}, {"5b", K, 15, .6, 1.}, {"5c", S, 4, 0., 0.}, {"5d", S, 24, .6, 1.}, {"5e", L, 8, 0., 0.}, {"5f", C, 5, 0., 0.}, {"5g", C, 24, .6, 1.}})
            l.add(new Case((String) o[0], "spans", "a beam one high of " + ((Stuff) o[1]).name() + " over " + o[2], strip((Stuff) o[1], (int) o[2]), under((int) o[2]), part("the beam", (double) o[3], (double) o[4], beam((int) o[2]))));
        l.add(new Case("6", "gas", "Heysham: a terraced house full of gas, 60 kPa", terrace(), new Air(new int[][]{box(15, 0, 1, 20, 2, 7), box(15, 4, 1, 20, 6, 7)}, new double[]{60e3, 60e3}, .2), part("that house", .6, 1, box(14, 0, 0, 21, 7, 8)), part("its neighbours", .1, .9, box(7, 0, 0, 13, 7, 8), box(22, 0, 0, 28, 7, 8)), part("the end houses", 0, .1, box(0, 0, 0, 6, 7, 8), box(29, 0, 0, 35, 7, 8))));
        int[][] room = {box(1, 0, 1, 5, 2, 7)};
        Band[] inBrick = {panes("panes of the room", .8, 1, box(0, 0, 0, 5, 2, 8)), walls("all but panes", 0, .1), part("upper floor", 0, .05, box(0, 4, 0, 12, 7, 8))}, inWood = {all(.02, .5), part("other half", 0, .15, box(7, 0, 0, 12, 7, 8))};
        l.add(new Case("7a", "gas", "gas in one room of a brick house, 13 kPa as measured", brick, new Air(room, new double[]{13.2e3}, .2), inBrick));
        l.add(new Case("7b", "gas", "the same in a house of boards", light, new Air(room, new double[]{13.2e3}, .2), inWood));
        // 13.2 kPa x 105 m³ / (0.4 x 15 MJ/kg)
        l.add(new Case("7c", "gas", "brick: heat for the same pressure, let go in the room", brick, new Gift(.23, 3, 1, 3), inBrick));
        l.add(new Case("7d", "gas", "boards: heat for the same pressure, let go in the room", light, new Gift(.23, 3, 1, 3), inWood));

        l.add(new Case("8a", "shake", "stone house of the shaking table, 0.315 g", stone(6, 5), new Shake(.315, 0), all(0, .02)));
        l.add(new Case("8b", "shake", "the same, 0.629 g, near its end", stone(6, 5), new Shake(.629, 0), all(0, .5)));
        l.add(new Case("8c", "shake", "Amatrice: stone house, 0.87 g", stone(9, 8), new Shake(.87, 0), all(.2, 1)));
        l.add(new Case("9", "shake", "Christchurch: brick of two storeys, board floors, 0.8 g", timbered, new Shake(.8, 0), all(.05, 1)));
        l.add(new Case("10", "shake", "wooden house of two storeys on the table, 0.84 g", wood, new Shake(.84, 0), all(0, .05)));
        l.add(new Case("11", "shake", "Northridge Meadows: wood over an open ground floor, 0.8 g", meadows(), new Shake(.8, 0), part("the floors above", .5, 1, box(0, 3, 0, 20, 11, 10))));

        Town arches = arches();
        l.add(new Case("12a", "arches", "Tadcaster: one pier of one body of nine arches", arches, new Take(box(30, 0, 0, 31, 7, 3)), part("its two arches", .3, 1, box(22, 0, 0, 39, 8, 3)), part("the other body", 0, .2, box(0, 0, 4, 71, 8, 7)), part("the other arches", 0, .02, box(0, 0, 0, 19, 8, 3), box(42, 0, 0, 71, 8, 3))));
        l.add(new Case("12b", "arches", "Avignon: arches gone, the others stand alone", arches, new Take(box(22, 0, 0, 49, 8, 7)), all(0, .05)));
        l.add(new Case("13a", "arches", "a bare ring loses its crown", ring(), new Take(box(8, 10, 0, 10, 13, 2)), part("the ring", .5, 1, box(3, 6, 0, 15, 13, 2)), part("what it stood on", 0, .05, box(0, 0, 0, 2, 5, 2), box(16, 0, 0, 18, 5, 2))));
        l.add(new Case("14a", "all or nothing", "Webbers Falls: a bridge of beams loses a pier", spans(), new Take(box(22, 0, 0, 22, 7, 5)), part("the two spans", .3, 1, box(12, 8, 0, 32, 8, 5)), part("the other spans", 0, .02, box(0, 8, 0, 10, 8, 5), box(34, 8, 0, 66, 8, 5)), part("piers and ends", 0, .02, box(0, 0, 0, 66, 7, 5))));
        l.add(new Case("14b", "all or nothing", "a stone deck on two end walls loses its middle post", deck(), new Take(box(4, 0, 2, 4, 4, 2)), part("the end walls", 0, .1, box(0, 0, 0, 0, 4, 4), box(8, 0, 0, 8, 4, 4)), part("the deck", .3, 1, box(1, 5, 0, 7, 5, 4))));
        l.add(new Case("15", "all or nothing", "a tree house, half a kilogram on its floor: the trunk stays", treeHouse(), new Gift(.5, 2, 7, 2), part("the trunk under it", 0, .1, box(3, 0, 3, 4, 5, 4)), part("the hut", .1, .95, box(0, 6, 0, 7, 10, 7))));

        Town flats = Buildings.flats();
        l.add(new Case("16", "pressure", "Chelyabinsk: 3.2 kPa on nine storeys", flats, wave(3200, 6400, 1, 37, 36, 12), panes("panes of the front", .02, 1, box(0, 0, 0, 36, 35, 0)), walls("all but panes", 0, .002)));
        l.add(new Case("17a", "pressure", "brick house in a wave of 1 kPa", timbered, wave(1000, 2000, .1, 13, 8, 9), walls("all but panes", 0, 0)));
        l.add(new Case("17b", "pressure", "7 kPa: partly broken, not to be lived in", timbered, wave(7000, 14500, .1, 13, 8, 9), panes("panes of the front", .5, 1, box(0, 0, 0, 12, 7, 0)), walls("all but panes", 0, .4)));
        l.add(new Case("17c", "pressure", "15 kPa: roof and walls fall in part", timbered, wave(15000, 32000, .1, 13, 8, 9), walls("all but panes", .03, .7)));
        l.add(new Case("17d", "pressure", "70 kPa: nothing unreinforced is left", timbered, wave(70000, 180000, .1, 13, 8, 9), walls("all but panes", .6, 1)));

        l.add(new Case("18a", "snow", "a small roof of 5 under 1 kPa", hut(7, 7, B), new Air(new int[][]{box(0, 4, 0, 6, 4, 6)}, new double[]{960}, 1e4), all(0, 0)));
        l.add(new Case("18b", "snow", "Bad Reichenhall: 23 free under 1.55 kPa", rink(), new Air(new int[][]{box(0, 6, 0, 24, 6, 24)}, new double[]{1550}, 1e4), part("the roof", .3, 1, box(1, 5, 1, 23, 5, 23)), part("the walls", 0, .3, box(0, 0, 0, 24, 4, 24))));

        l.add(new Case("19a", "wind", "wooden cottage, 29 m/s", cottage, new Wind(29, 0), all(0, .01)));
        l.add(new Case("19b", "wind", "wooden cottage, 54.5 m/s: much of the roof goes, most walls stay", cottage, new Wind(54.5, 0), all(.02, .6)));
        l.add(new Case("19c", "wind", "wooden cottage, 76 m/s: all walls down", cottage, new Wind(76, 0), all(.4, 1)));
        l.add(new Case("20a", "wind", "a tree, 27 m/s", tree(), new Wind(27, 0), all(0, 0)));
        l.add(new Case("20b", "wind", "a tree, 60 m/s", tree(), new Wind(60, 0), all(.7, 1)));
        l.add(new Case("21a", "thickness", "garden wall a brick thick, 1 high, 40 m/s", wall(1, 1), new Wind(40, 4), all(0, 0)));
        l.add(new Case("21b", "thickness", "garden wall a brick thick, 5 high, 40 m/s", wall(1, 5), new Wind(40, 4), all(.5, 1)));
        l.add(new Case("21c", "thickness", "garden wall twice as thick, 3 high, 40 m/s", wall(2, 3), new Wind(40, 4), all(0, 0)));
        l.add(new Case("22", "chimney", "Mitcham: half the foot of a chimney cut", stack(), new Take(box(0, 0, 0, 2, 2, 5)), part("over the cut", .7, 1, box(0, 3, 0, 5, 37, 5))));
        return l;
    }

    static List<Ratio> ratios() {
        return List.of(new Ratio("23a", "thickness", "log mast 20 high, 2 thick against 1: wind", post(L, 1, 20), post(L, 2, 20), true, 1.5, 2.8),
                new Ratio("23b", "thickness", "log mast 20 high, 3 thick against 1: wind", post(L, 1, 20), post(L, 3, 20), true, 2, 4.5),
                new Ratio("23c", "thickness", "stone pillar 12 high, 3 thick against 1: shake", post(S, 1, 12), post(S, 3, 12), false, 2, 4.5));
    }

    /**
     * The second sitting: plans and events that a fresh examiner found unfair in the first, put right; the first stays as it was. Marked before it was run, but for 6' and 12a', whose numbers the examiner had already told.
     * Why each: docs/design/laws/laws-cases.md.
     */
    static List<Case> again() {
        List<Case> l = new ArrayList<>();
        Town timbered = Twenty.village(K, B), cottage = Buildings.cottage(), apart = new Town();
        for (int[] p : blocks(arches())) apart.set(p[0], p[1], p[2] < 4 ? p[2] : p[2] + 1, S);
        // 60 kPa x 252 m³ / (0.4 x 15 MJ/kg): the air finds its own way next door
        l.add(new Case("6'", "gas", "Heysham: heat for 60 kPa let go in the middle house", terrace(), new Gift(2.5, 17, 1, 4), part("that house", .6, 1, box(14, 0, 0, 21, 7, 8)), part("its neighbours", .1, .9, box(7, 0, 0, 13, 7, 8), box(22, 0, 0, 28, 7, 8)), part("the end houses", 0, .1, box(0, 0, 0, 6, 7, 8), box(29, 0, 0, 35, 7, 8))));
        l.add(new Case("12a'", "arches", "Tadcaster: the two bodies a block apart", apart, new Take(box(30, 0, 0, 31, 7, 3)), part("its two arches", .3, 1, box(22, 0, 0, 39, 8, 3)), part("the other body", 0, .02, box(0, 0, 5, 71, 8, 8)), part("the other arches", 0, .02, box(0, 0, 0, 19, 8, 3), box(42, 0, 0, 71, 8, 3))));
        Town ring = ring().box(-2, 0, 0, -1, 5, 2, S).box(19, 0, 0, 20, 5, 2, S);
        l.add(new Case("13a'", "arches", "the ring on blocks 5 thick, which hold half of it by weight", ring, new Take(box(8, 10, 0, 10, 13, 2)), part("the ring", .5, 1, box(3, 6, 0, 15, 13, 2)), part("what it stood on", 0, .05, box(-2, 0, 0, 2, 5, 2), box(16, 0, 0, 20, 5, 2))));
        l.add(new Case("5h", "spans", "a beam one high of brick over 13", strip(K, 13), under(13), part("the beam", .6, 1, beam(13))));
        l.add(new Case("19b'", "wind", "wooden cottage, 54.5 m/s, the other way", cottage, new Wind(54.5, 4), all(.02, .6)));
        l.add(new Case("21a'", "thickness", "garden wall a brick thick, 1 high, 30 m/s", wall(1, 1), new Wind(30, 4), all(0, 0)));
        l.add(new Case("21b'", "thickness", "garden wall a brick thick, 5 high, 30 m/s", wall(1, 5), new Wind(30, 4), all(.5, 1)));
        l.add(new Case("21c'", "thickness", "garden wall twice as thick, 3 high, 30 m/s", wall(2, 3), new Wind(30, 4), all(0, 0)));
        for (double t : new double[]{.05, .2}) for (Object[] o : new Object[][]{{"c", 15000., 32000., .03, .7}, {"d", 70000., 180000., .6, 1.}})
            l.add(new Case("17" + o[0] + " " + t + " s", "pressure", "the same wave for " + t + " s", timbered, wave((double) o[1], (double) o[2], t, 13, 8, 9), walls("all but panes", (double) o[3], (double) o[4])));
        return l;
    }

    /** Posts that stand by themselves; bands: what weight and lever give by hand (3.2, 5.2 and 7.7 times), a third less to a half more. */
    static List<Ratio> ratiosAgain() {
        return List.of(new Ratio("23a'", "thickness", "brick post 2 high, 2 thick against 1: wind", post(K, 1, 2), post(K, 2, 2), true, 2.1, 4.8),
                new Ratio("23b'", "thickness", "brick post 2 high, 3 thick against 1: wind", post(K, 1, 2), post(K, 3, 2), true, 3.5, 7.8),
                new Ratio("23c'", "thickness", "stone pillar 3 high, 3 thick against 1: shake", post(S, 1, 3), post(S, 3, 3), false, 5.1, 11.5));
    }

    /** Plans to look at, no law asked: sizes, a front view, and that no band is empty. */
    public static void main(String[] a) {
        for (Case c : java.util.stream.Stream.concat(cases().stream(), again().stream()).toList()) {
            List<int[]> at = blocks(c.town);
            System.out.println(c.id + " " + c.name + ": " + at.size() + " blocks");
            for (Band b : c.bands) { long of = at.stream().filter(p -> b.where.test(p) && b.what.test(c.town.at(p[0], p[1], p[2])) && !(c.event instanceof Take t && Arrays.stream(t.boxes).anyMatch(q -> in(q, p)))).count(); System.out.printf(Locale.ROOT, "    %s: %d blocks, %.2f to %.2f%n", b.of, of, b.low, b.high); if (of == 0) throw new IllegalStateException("an empty band"); }
            if (c.event instanceof Take t) for (int[] q : t.boxes) if (at.stream().noneMatch(p -> in(q, p))) throw new IllegalStateException("nothing taken");
            if (c.event instanceof Gift g && c.town.at(g.x, g.y, g.z).solid()) throw new IllegalStateException("the heat is in a block");
            if (c.event instanceof Air w) for (int[] q : w.boxes) for (int x = q[0]; x <= q[3]; x++) for (int y = q[1]; y <= q[4]; y++) for (int z = q[2]; z <= q[5]; z++) if (c.town.at(x, y, z).solid()) throw new IllegalStateException("air in a block at " + x + " " + y + " " + z);
            if (a.length > 0 && a[0].equals(c.id)) view(c.town, at, Set.of());
        }
    }

    /** The building cut at three depths: # stands, x gone. */
    static void view(Town t, List<int[]> at, Set<Long> gone) {
        int[] lo = {999, 999, 999}, hi = {-999, -999, -999};
        for (int[] p : at) for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p[k]); hi[k] = Math.max(hi[k], p[k]); }
        for (int y = hi[1]; y >= lo[1]; y--) {
            StringBuilder s = new StringBuilder();
            for (int z : new int[]{lo[2], (lo[2] + hi[2]) / 2, hi[2]}) { for (int x = lo[0]; x <= hi[0]; x++) s.append(t.at(x, y, z).form() == Stuff.Form.VOID ? '.' : gone.contains(Town.key(x, y, z)) ? 'x' : t.at(x, y, z) == G ? 'o' : '#'); s.append("   "); }
            System.out.println(s);
        }
    }
}
