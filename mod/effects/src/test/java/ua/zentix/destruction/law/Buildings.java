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

    /** Blocks of flats of {@code storeys}, the second of the second row {@code high}, on one slab over one cellar, 14 wide every 24 blocks: their walls go down to its floor, posts bear the slab between them. */
    public static Town quarter(int storeys, int n, int high) {
        Town t = new Town();
        int far = 24 * n;
        t.box(-6, -7, -6, far, -7, far, Stuffs.CONCRETE).box(-6, -6, -6, far, -2, far, Stuff.AIR).box(-6, -1, -6, far, -1, far, Stuffs.CONCRETE);
        for (int x = -6; x <= far; x += 5) for (int z = -6; z <= far; z += 5) t.box(x, -6, z, x, -2, z, Stuffs.CONCRETE);
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) for (int s = 0; s < (i == 1 && k == 1 ? high : storeys); s++) {
            int x = 24 * i, z = 24 * k, y = 4 * s;
            t.box(x, y, z, x + 13, y + 2, z + 13, Stuffs.BRICK).box(x + 1, y, z + 1, x + 6, y + 2, z + 12, Stuff.AIR).box(x + 8, y, z + 1, x + 12, y + 2, z + 12, Stuff.AIR);
            t.box(x, y + 3, z, x + 13, y + 3, z + 13, Stuffs.CONCRETE);
            // every third block of a cellar's wall is a way through
            if (s == 0) for (int u = 0; u < 14; u++) for (int v = 0; v < 14; v++) if ((u % 13 == 0 || v % 13 == 0 || u == 7) && (u + v) % 3 != 1) t.box(x + u, -6, z + v, x + u, -2, z + v, Stuffs.CONCRETE);
        }
        return t;
    }

    /**
     * A tower as builders of the game make one, 27 x 37: floors one block thick on a core and four posts, panes all round, lines of blocks between them that end over a glazed
     * ground floor: nothing but the storeys holds them. {@code of}: its floors and lines.
     */
    public static Town lobby(int storeys, Stuff of) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, 26, y + 2, 36, Stuffs.GLASS).box(1, y, 1, 25, y + 2, 35, Stuff.AIR).box(0, y + 3, 0, 26, y + 3, 36, of);
            if (s > 0) for (int k = 0; k <= 35; k += 5) {
                t.box(0, y, k, 0, y + 2, k, of).box(26, y, k, 26, y + 2, k, of);
                if (k <= 25) t.box(k, y, 0, k, y + 2, 0, of).box(k, y, 36, k, y + 2, 36, of);
            }
            t.box(10, y, 14, 16, y + 2, 22, Stuffs.CONCRETE).box(11, y, 15, 15, y + 2, 21, Stuff.AIR);
            for (int x : new int[]{6, 20}) for (int z : new int[]{9, 27}) t.box(x, y, z, x, y + 2, z, Stuffs.CONCRETE);
        }
        return t;
    }

    /** Floors of concrete on a core and one post every {@code bay} blocks, glass fronts with a line of concrete every {@code line}, but on the ground floor; {@code beams}: under the ceilings from post to post. */
    public static Town core(int w, int d, int storeys, int core, int bay, int line, boolean beams) {
        Town t = new Town();
        Stuff of = Stuffs.CONCRETE;
        int cx = (w - core) / 2, cz = (d - core) / 2;
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, w - 1, y + 2, d - 1, Stuffs.GLASS).box(1, y, 1, w - 2, y + 2, d - 2, Stuff.AIR).box(0, y + 3, 0, w - 1, y + 3, d - 1, of);
            if (line > 0 && s > 0) {
                for (int k = 0; k < d; k += line) t.box(0, y, k, 0, y + 2, k, of).box(w - 1, y, k, w - 1, y + 2, k, of);
                for (int k = 0; k < w; k += line) t.box(k, y, 0, k, y + 2, 0, of).box(k, y, d - 1, k, y + 2, d - 1, of);
            }
            t.box(cx, y, cz, cx + core - 1, y + 2, cz + core - 1, of).box(cx + 1, y, cz + 1, cx + core - 2, y + 2, cz + core - 2, Stuff.AIR).box(cx, y, cz + core / 2, cx + core - 1, y + 2, cz + core / 2, of);
            for (int x = bay / 2; x < w; x += bay) for (int z = bay / 2; z < d; z += bay) if (x < cx || x >= cx + core || z < cz || z >= cz + core) t.box(x, y, z, x, y + 2, z, of);
            for (int x = bay / 2; beams && x < w; x += bay) t.box(x, y + 2, 1, x, y + 2, d - 2, of);
        }
        return t;
    }

    /** Stone bridge on five piers. */
    public static Town bridge() {
        Town t = new Town().box(0, 11, 0, 70, 11, 6, Stuffs.CONCRETE);
        for (int x : new int[]{0, 17, 35, 53, 69}) t.box(x, 0, 1, x + 1, 10, 5, Stuffs.MASONRY);
        return t;
    }

    /** Hills of soil on rock with a cave under them and a wood on top, 80 × 80. */
    public static Town hills() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int x = -40; x < 40; x++) for (int z = -40; z < 40; z++) {
            int top = height(x, z);
            for (int y = 0; y <= top; y++) if (!cave(x, y, z)) t.set(x, y, z, y > top - 3 ? Stuffs.SOIL : Stuffs.ROCK);
        }
        for (int x = -36; x < 38; x += 4) for (int z = -36; z < 38; z += 4) {
            int tx = x + (int) (Break.hash(x, 1, z) * 3), tz = z + (int) (Break.hash(x, 2, z) * 3), y = height(tx, tz) + 1, h = 5 + (int) (Break.hash(x, 3, z) * 3);
            for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) for (int j = h - 2; j <= h + 1; j++) if (Math.abs(i) + Math.abs(k) < (j > h - 1 ? 2 : 4) && t.at(tx + i, y + j, tz + k) == Stuff.AIR) t.set(tx + i, y + j, tz + k, Stuffs.LEAVES);
            t.box(tx, y, tz, tx, y + h - 1, tz, Stuffs.LOG);
        }
        return t;
    }

    /** A mountain of rock under soil, 160 x 160 and up to some 70 high, riddled with caves as the game digs them: most of it lies on no land right under it, and is land all the same. */
    public static Town mountain() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int x = 0; x < 160; x++) for (int z = 0; z < 160; z++) {
            int top = (int) (48 + 14 * Math.sin(x * .05) * Math.cos(z * .045) + 6 * Math.sin(x * .13 + z * .11));
            for (int y = 0; y <= top; y++) {
                double hollow = Math.sin(x * .19 + y * .07) + Math.sin(z * .17 - y * .11) + Math.sin(y * .31 + x * .05 + z * .04);
                if (hollow < 0.6 || y > top - 4) t.set(x, y, z, y > top - 3 ? Stuffs.SOIL : Stuffs.ROCK);
            }
        }
        return t;
    }

    /** Rock full of holes of all sizes, 160 x 160 and 72 high, as the caves of the game: hardly a block of it lies on whole rock down to the bottom. */
    public static Town caves() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int x = 0; x < 160; x++) for (int z = 0; z < 160; z++) for (int y = 0; y < 72; y++) {
            double hollow = Math.sin(x * .31 + y * .17) + Math.sin(z * .27 - y * .21) + Math.sin(y * .43 + x * .11 + z * .07) + .6 * Math.sin(x * .7 + z * .6) + .6 * Math.sin(y * .9 - z * .5);
            if (hollow < .1) t.set(x, y, z, Stuffs.ROCK);
        }
        return t;
    }

    /** Streets of plain stone, one block thick, on the posts of one cellar, and blocks of stone on them: natural all of it, and none of it land. */
    public static Town paved() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        t.box(0, 0, 0, 159, 5, 159, Stuff.AIR).box(0, 6, 0, 159, 6, 159, Stuffs.ROCK);
        for (int x = 4; x < 160; x += 8) for (int z = 4; z < 160; z += 8) t.box(x, 0, z, x, 5, z, Stuffs.CONCRETE);
        for (int x = 10; x < 150; x += 12) for (int z = 10; z < 150; z += 12) t.box(x, 7, z, x + 3, 14, z + 3, Stuffs.ROCK);
        return t;
    }

    public static int height(int x, int z) {
        return (int) (12 + 7 * Math.sin(x * .11) * Math.cos(z * .09) + 3 * Math.sin(x * .31 + z * .23));
    }

    private static boolean cave(int x, int y, int z) {
        double a = x * .2, b = (y - 7) * .45, c = Math.sin(z * .15) * 2;
        return (a - c) * (a - c) + b * b < 1.6;
    }

    /**
     * A dense town as people build one: a tower of {@code high} storeys, 31 wide, with eight rows of houses round it one to three blocks away, of every material, furnished, with panes and carpets, on paved streets
     * over one cellar that goes under all of them.
     */
    public static Town dense(int high) {
        Town t = new Town();
        Stuff[] walls = {Stuffs.BRICK, Stuffs.CONCRETE, Stuffs.MASONRY, Stuffs.METAL, Stuffs.BOARDS}, floors = {Stuffs.CONCRETE, Stuffs.BOARDS, Stuffs.MASONRY};
        int far = 160;
        t.box(-5, -6, -5, far, -6, far, Stuffs.CONCRETE).box(-5, -5, -5, far, -2, far, Stuff.AIR).box(-5, -1, -5, far, -1, far, Stuffs.MASONRY);
        for (int x = -5; x <= far; x += 5) for (int z = -5; z <= far; z += 5) t.box(x, -5, z, x, -2, z, Stuffs.CONCRETE);
        for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) {
            boolean tower = i == 2 && k == 2;
            int n = i * 5 + k * 3, x0 = 32 * i, z0 = 32 * k, w = tower ? 31 : 29 + n % 3, d = tower ? 31 : 29 + (n + 1) % 3, storeys = tower ? high : 5 + n * 7 % 11;
            Stuff wall = tower ? Stuffs.CONCRETE : walls[n % 5], floor = tower ? Stuffs.CONCRETE : floors[n % 3];
            for (int s = 0; s < storeys; s++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
                int y = 4 * s, q = Math.floorMod(x * 31 + z * 17 + s * 7, 100);
                boolean out = x == 0 || z == 0 || x == w - 1 || z == d - 1, part = x % 6 == 0 && z % 6 != 3 || z % 6 == 0 && x % 6 != 3;
                for (int h = 0; h < 3; h++) if (out || part) t.set(x0 + x, y + h, z0 + z, out && h > 0 && (x + z) % 6 > 1 ? Stuffs.GLASS : part && !out && n % 2 == 1 ? Stuffs.BRICK : wall);
                if (!out && !part && q < 45) t.set(x0 + x, y, z0 + z, q < 25 ? Stuffs.TRIFLE : q < 35 ? Stuffs.GOODS : Stuffs.BOARDS);
                t.set(x0 + x, y + 3, z0 + z, floor);
            }
            for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) if ((u % 6 == 0 || v % 6 == 0) && (u + v) % 3 != 1) t.box(x0 + u, -5, z0 + v, x0 + u, -2, z0 + v, Stuffs.CONCRETE);
        }
        return t;
    }
}
