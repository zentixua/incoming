package ua.zentix.incoming.trial;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/** Land without end for the trial: a town of hollow houses with floors, cross walls, doors and windows on a grid of 24 blocks, drawn from the place; flat, or on hills. */
public final class TrialTown implements OneFront.Land {
    private static final Stuff BRICK = Stuff.of(Material.BRICK, 1), CONCRETE = Stuff.of(Material.CONCRETE, 1), BOARDS = Stuff.of(Material.BOARDS, 1), MASONRY = Stuff.of(Material.MASONRY, 1),
            GLASS = Stuff.of(Material.GLASS, 1), SOIL = Stuff.of(Material.SOIL, 1), ROCK = Stuff.of(Material.ROCK, 1);
    private static final Stuff[] WALLS = {BRICK, MASONRY, CONCRETE, BOARDS, BRICK};
    public static final int STEP = 24;
    private final double hills;
    /** Every how many-th plot is built on. */
    private final int every;

    public TrialTown(double hills, int every) {
        this.hills = hills;
        this.every = every;
    }

    private int ground(int x, int z) {
        return hills == 0 ? -1 : -1 + (int) Math.round(hills * (Math.sin(x / 97.0) * Math.cos(z / 131.0) + Math.sin((x + 2 * z) / 611.0)));
    }

    private static int hash(int px, int pz) {
        long h = px * 0x9E3779B97F4A7C15L ^ pz * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 31) * 0xD6E8FEB86659FD93L;
        return (int) (h >>> 34);
    }

    private static int storeys(int h) {
        return 1 + (h >> 4) % 6;
    }

    @Override
    public int top(int x, int z) {
        int px = Math.floorDiv(x, STEP), pz = Math.floorDiv(z, STEP), h = hash(px, pz);
        if (h % every == 0) {
            int w = 9 + (h >> 8) % 5, lx = x - px * STEP - 6, lz = z - pz * STEP - 6;
            if (lx >= 0 && lz >= 0 && lx < w && lz < w) return ground(px * STEP + 12, pz * STEP + 12) + 4 * storeys(h);
        }
        return ground(x, z);
    }

    @Override
    public Stuff at(int x, int y, int z) {
        int px = Math.floorDiv(x, STEP), pz = Math.floorDiv(z, STEP), h = hash(px, pz);
        if (h % every == 0) {
            int w = 9 + (h >> 8) % 5, lx = x - px * STEP - 6, lz = z - pz * STEP - 6;
            if (lx >= 0 && lz >= 0 && lx < w && lz < w) {
                int ly = y - ground(px * STEP + 12, pz * STEP + 12) - 1;
                if (ly < 0) return SOIL;
                if (ly >= 4 * storeys(h)) return Stuff.AIR;
                Stuff wall = WALLS[h % 5 * 7 % 5];
                int u = ly & 3;
                if (u == 3) return wall == BOARDS ? BOARDS : CONCRETE;
                boolean ex = lx == 0 || lx == w - 1, ez = lz == 0 || lz == w - 1;
                if (ex || ez) {
                    int along = ex ? lz : lx;
                    if (ly < 2 && lz == 0 && lx == w / 2) return Stuff.AIR;
                    return u == 1 && !(ex && ez) && along % 3 == 1 ? GLASS : wall;
                }
                return lx == w / 2 && lz != w / 2 ? wall : Stuff.AIR;
            }
        }
        int g = ground(x, z);
        return y > g ? Stuff.AIR : y > g - 3 ? SOIL : ROCK;
    }

    @Override
    public int low() {
        return hills == 0 ? -8 : -(int) (2 * hills) - 8;
    }

    @Override
    public int high() {
        // of the world, never of what is built: what stands somewhere else must not change what happens here
        return 255;
    }
}
