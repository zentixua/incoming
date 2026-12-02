package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import java.util.Arrays;

/**
 * Screen tile lists of the hero volumes ({@code hero.glsl} heroSetup): the frame is cut into {@link #TILES_X} × {@link #TILES_Y}
 * tiles in normalised device coordinates; each tile lists every cloud and matter row whose boxes cover it (a cloud's column and
 * its low parts' discs, HeroShape texels 13 and 15; a matter row's capsules), nearest box first. A ray marches only its tile's
 * clouds, front to back, and stops once opaque: a raid's 150 clouds cost a pixel the few that are in front of it, not all of
 * them. The lists share one pool after the cloud rows in the mushroom table ({@link MushroomField#HERO_ROW} +
 * {@link MushroomField#HERO_ROWS}): {@link #HEADER} texels of tile headers (first entry, count), then four cloud numbers + 1 a
 * texel (the clustered-shading index list). A raid's peak asks 231 entries of its densest tile and 53 000 in all (pool 95 000)
 * ({@code RaidTilesTest}); a fixed list of 64 a tile dropped the far half of them (holes and pops at 135–140 s of the rig's
 * raid). Past the pool every tile keeps the same most, its nearest.
 */
public final class HeroTiles {
    /** Tiles across and down (hero.glsl HERO_TILES_X, HERO_TILES_Y). */
    public static final int TILES_X = 32, TILES_Y = 18;
    /** Header texels before the pool (hero.glsl HERO_POOL): one a tile (its first entry, its count), whole rows. */
    public static final int HEADER = (TILES_X * TILES_Y + MushroomField.WIDTH - 1) / MushroomField.WIDTH * MushroomField.WIDTH;
    /** Entries the pool holds: four cloud numbers a texel after the headers. */
    static final int POOL = (MushroomField.HERO_LIST_ROWS * MushroomField.WIDTH - HEADER) * 4;
    private static final int[] DEMAND = new int[TILES_X * TILES_Y], START = new int[TILES_X * TILES_Y];
    private static final float[] LAST = new float[TILES_X * TILES_Y];

    private static final int MAX = MushroomField.HERO_ROWS * MushroomField.WIDTH / HeroShape.TEXELS;
    /** Rects per row: a cloud's column and low parts (2), a matter row's capsules (5). */
    private static final int RECTS = 5;
    private static final int[] RECT = new int[MAX * RECTS * 4];
    /** Squared box distance (float bits, order-preserving for non-negative values) above, slot below. */
    private static final long[] ORDER = new long[MAX];
    private static final int[] FILL = new int[TILES_X * TILES_Y];
    private static final Vector4f V = new Vector4f();
    /** Box corners in clip space. */
    private static final float[] C = new float[32];
    /** Clip w of the eye plane the boxes are cut at (blocks in front of the eye). */
    private static final float NEAR_W = 0.05f;
    /** Box edges by corner (bit 0 x, 1 y, 2 z). */
    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    /** Last binning: clouds listed, tile entries, entries dropped by a full pool, most a tile asked for, rows filled (scenario log). */
    static int listed, entries, dropped, maxDemand, rowsUsed;

    private HeroTiles() {}

    /**
     * Bins the {@code count} clouds of {@code table} (eye-relative bounds, texels 10 and 11) by {@code viewProjection} (eye-relative
     * world to clip) into the tile list rows of the same table.
     */
    public static void bin(float[] table, int count, Matrix4f viewProjection) {
        int base = MushroomField.HERO_ROW * MushroomField.WIDTH * 4, lists = (MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4;
        Arrays.fill(FILL, 0);
        Arrays.fill(DEMAND, 0);
        int n = 0;
        count = Math.min(count, MAX);
        for (int k = 0; k < count; k++) {
            int at = base + k * HeroShape.TEXELS * 4;
            if (!(table[at + 7 * 4 + 3] > 0)) continue;
            float x0 = table[at + 40], y0 = table[at + 41], z0 = table[at + 42], x1 = table[at + 44], y1 = table[at + 45], z1 = table[at + 46];
            if (!(x1 >= x0 && y1 >= y0 && z1 >= z0)) continue;
            // two boxes: the column (cap and stem) and the low parts (skirt, ground dust), each within the bounds; one box
            // around both projected a raid's 140 m ground discs and 100 m columns into rects of mostly clear air (full lists)
            float cx = table[at + 60], low = table[at + 61], cz = table[at + 62], half = table[at + 63];
            int r = n * RECTS * 4;
            for (int q = 0; q < RECTS; q++) RECT[r + q * 4] = -1;
            boolean any = false;
            float near = Float.MAX_VALUE;
            if (table[at + 43] > 2.5f) {
                // the raid's haze: its grid's box (HazeField)
                float d = rect(x0, y0, z0, x1, y1, z1, viewProjection, r);
                if (d >= 0) { any = true; near = d; } else RECT[r] = -1;
            } else if (table[at + 43] > 1.5f) {
                // a fire plume: its path's segments' own boxes (PlumeShape.SEGMENTS), as a matter row's capsules
                for (int j = 0; j < 5; j++) {
                    int[] seg = ua.zentix.incoming.client.fx.smoke.PlumeShape.SEGMENTS[j];
                    ua.zentix.incoming.client.fx.smoke.PlumeShape.segmentBox(table, at, seg[0], seg[1], BOX);
                    float d = rect(BOX[0], BOX[1], BOX[2], BOX[3], BOX[4], BOX[5], viewProjection, r + j * 4);
                    if (d >= 0) { any = true; near = Math.min(near, d); } else RECT[r + j * 4] = -1;
                }
            } else if (table[at + 43] > 0.5f) {
                // a matter row: each capsule's own box (a bent plume's one box listed every tile under its bend)
                for (int j = 0; j < 5; j++) {
                    int ta = at + CAPSULE_A[j] * 4, tb = at + CAPSULE_B[j] * 4;
                    if (!(table[tb + 3] > 0)) continue;
                    float e = (float) ua.zentix.incoming.client.far.MatterRows.reach(table[tb + 3], table[ta + 3]), ex = Math.abs(table[tb]) + e, ey = Math.abs(table[tb + 1]) + e, ez = Math.abs(table[tb + 2]) + e;
                    float d = rect(table[ta] - ex, table[ta + 1] - ey, table[ta + 2] - ez, table[ta] + ex, table[ta + 1] + ey, table[ta + 2] + ez,
                            viewProjection, r + j * 4);
                    if (d >= 0) { any = true; near = Math.min(near, d); } else RECT[r + j * 4] = -1;
                }
            } else if (half > 0) {
                float d = rect(Math.max(x0, cx - half), y0, Math.max(z0, cz - half), Math.min(x1, cx + half), y1, Math.min(z1, cz + half),
                        viewProjection, r);
                if (d >= 0) { any = true; near = d; } else RECT[r] = -1;
            } else RECT[r] = -1;
            if (table[at + 43] <= 0.5f && low > y0) {
                // the low parts' own discs (skirt texels 5/6, ground dust 13/14), not the cloud's bounds: a drifted cap put a
                // 400 m slab of clear air over the ground in every raid tile under its path
                float lx0 = Float.MAX_VALUE, lz0 = Float.MAX_VALUE, lx1 = -Float.MAX_VALUE, lz1 = -Float.MAX_VALUE;
                for (int part = 0; part < 2; part++) {
                    int c = at + (part == 0 ? 5 : 13) * 4;
                    if (!(table[at + (part == 0 ? 6 : 14) * 4 + 1] > 0)) continue;
                    float rr = table[c + 3];
                    lx0 = Math.min(lx0, table[c] - rr); lx1 = Math.max(lx1, table[c] + rr);
                    lz0 = Math.min(lz0, table[c + 2] - rr); lz1 = Math.max(lz1, table[c + 2] + rr);
                }
                float d = rect(Math.max(x0, lx0), y0, Math.max(z0, lz0), Math.min(x1, lx1), Math.min(low, y1), Math.min(z1, lz1), viewProjection, r + 4);
                if (d >= 0) { any = true; near = Math.min(near, d); } else RECT[r + 4] = -1;
            }
            if (!any) continue;
            ORDER[n] = ((long) Float.floatToIntBits(near) << 32) | n;
            // RECT is by slot n; keep the cloud number with it
            SLOT[n] = k;
            n++;
        }
        Arrays.sort(ORDER, 0, n);
        // pass 1: each tile's demand (a tile its boxes overlap lists the cloud once: its boxes are binned one after the other)
        Arrays.fill(LAST, 0f);
        long demand = 0;
        for (int i = 0; i < n; i++) {
            int s = (int) ORDER[i];
            float id = SLOT[s] + 1;
            for (int b = 0; b < RECTS; b++) {
                int r = (s * RECTS + b) * 4;
                if (RECT[r] < 0) continue;
                for (int ty = RECT[r + 1]; ty <= RECT[r + 3]; ty++) {
                    for (int tx = RECT[r]; tx <= RECT[r + 2]; tx++) {
                        int tile = ty * TILES_X + tx;
                        if (LAST[tile] == id) continue;
                        LAST[tile] = id;
                        DEMAND[tile]++;
                        demand++;
                    }
                }
            }
        }
        // the pool's share of each tile: all it asks while the pool holds the frame's demand, else the same most for every tile
        // (water filling: sparse tiles keep their whole lists, the densest keep their nearest)
        int most = Integer.MAX_VALUE;
        if (demand > POOL) {
            int lo = 0, hi = POOL;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                long sum = 0;
                for (int t = 0; t < DEMAND.length; t++) sum += Math.min(DEMAND[t], mid);
                if (sum <= POOL) lo = mid;
                else hi = mid - 1;
            }
            most = lo;
        }
        int offset = 0, densest = 0;
        for (int t = 0; t < DEMAND.length; t++) {
            int take = Math.min(DEMAND[t], most);
            START[t] = offset;
            table[lists + t * 4] = offset;
            table[lists + t * 4 + 1] = take;
            table[lists + t * 4 + 2] = 0;
            table[lists + t * 4 + 3] = 0;
            offset += take;
            densest = Math.max(densest, DEMAND[t]);
        }
        // pass 2: the lists, nearest box first
        int pool = lists + HEADER * 4, e = 0, lost = 0;
        Arrays.fill(LAST, 0f);
        for (int i = 0; i < n; i++) {
            int s = (int) ORDER[i];
            float id = SLOT[s] + 1;
            for (int b = 0; b < RECTS; b++) {
                int r = (s * RECTS + b) * 4;
                if (RECT[r] < 0) continue;
                for (int ty = RECT[r + 1]; ty <= RECT[r + 3]; ty++) {
                    for (int tx = RECT[r]; tx <= RECT[r + 2]; tx++) {
                        int tile = ty * TILES_X + tx;
                        if (LAST[tile] == id) continue;
                        LAST[tile] = id;
                        if (FILL[tile] >= most) {
                            lost++;
                            continue;
                        }
                        table[pool + START[tile] + FILL[tile]] = id;
                        FILL[tile]++;
                        e++;
                    }
                }
            }
        }
        listed = n;
        entries = e;
        dropped = lost;
        maxDemand = densest;
        rowsUsed = (HEADER + (e + 3) / 4 + MushroomField.WIDTH - 1) / MushroomField.WIDTH;
    }

    /**
     * Tile rect of an eye-relative box into {@link #RECT} at {@code r} (x0, y0, x1, y1 tiles); its squared distance from the
     * eye, or −1 when it is off screen or behind the eye.
     */
    private static float rect(float x0, float y0, float z0, float x1, float y1, float z1, Matrix4f viewProjection, int r) {
        if (!(x1 >= x0 && y1 >= y0 && z1 >= z0)) return -1;
        double dx = Math.max(Math.max(x0, -x1), 0), dy = Math.max(Math.max(y0, -y1), 0), dz = Math.max(Math.max(z0, -z1), 0);
        float nx0 = Float.MAX_VALUE, ny0 = Float.MAX_VALUE, nx1 = -Float.MAX_VALUE, ny1 = -Float.MAX_VALUE;
        boolean inside = x0 <= 0 && x1 >= 0 && y0 <= 0 && y1 >= 0 && z0 <= 0 && z1 >= 0;
        if (inside) {
            nx0 = ny0 = -1;
            nx1 = ny1 = 1;
        } else {
            int front = 0;
            for (int c = 0; c < 8; c++) {
                V.set((c & 1) == 0 ? x0 : x1, (c & 2) == 0 ? y0 : y1, (c & 4) == 0 ? z0 : z1, 1f);
                viewProjection.transform(V);
                C[c * 4] = V.x; C[c * 4 + 1] = V.y; C[c * 4 + 2] = V.z; C[c * 4 + 3] = V.w;
                if (V.w > NEAR_W) front++;
            }
            if (front == 0) return -1;
            // corners in front project as they are; an edge through the eye plane adds its crossing (the box's part in
            // front of the eye), so a box reaching behind the eye lists only the tiles its front part covers
            for (int c = 0; c < 8; c++) {
                if (C[c * 4 + 3] > NEAR_W) {
                    float px = C[c * 4] / C[c * 4 + 3], py = C[c * 4 + 1] / C[c * 4 + 3];
                    nx0 = Math.min(nx0, px); nx1 = Math.max(nx1, px);
                    ny0 = Math.min(ny0, py); ny1 = Math.max(ny1, py);
                }
            }
            if (front < 8) {
                for (int[] edge : EDGES) {
                    int a = edge[0] * 4, b = edge[1] * 4;
                    float wa = C[a + 3], wb = C[b + 3];
                    if ((wa > NEAR_W) == (wb > NEAR_W)) continue;
                    float u = (NEAR_W - wa) / (wb - wa);
                    float px = (C[a] + (C[b] - C[a]) * u) / NEAR_W, py = (C[a + 1] + (C[b + 1] - C[a + 1]) * u) / NEAR_W;
                    nx0 = Math.min(nx0, px); nx1 = Math.max(nx1, px);
                    ny0 = Math.min(ny0, py); ny1 = Math.max(ny1, py);
                }
            }
            if (nx1 < -1 || nx0 > 1 || ny1 < -1 || ny0 > 1) return -1;
        }
        RECT[r] = tile(nx0, TILES_X);
        RECT[r + 1] = tile(ny0, TILES_Y);
        RECT[r + 2] = tile(nx1, TILES_X);
        RECT[r + 3] = tile(ny1, TILES_Y);
        return (float) (dx * dx + dy * dy + dz * dz);
    }

    private static final int[] SLOT = new int[MAX];
    private static final float[] BOX = new float[6];
    /** Matter row capsule texels (MatterRows.CAPSULE_TEXELS): centre and σ, half-axis and peak. */
    private static final int[] CAPSULE_A = {0, 2, 4, 6, 12}, CAPSULE_B = {1, 3, 5, 8, 13};

    private static int tile(float ndc, int tiles) {
        return Math.clamp((int) Math.floor((Math.clamp(ndc, -1f, 1f) * 0.5f + 0.5f) * tiles), 0, tiles - 1);
    }

    /** Entries dropped by a full pool in the last binning (0 unless the pool's water level cut the densest tiles). */
    public static int dropped() {
        return dropped;
    }

    /** Most boxes one tile asked for in the last binning. */
    public static int densest() {
        return maxDemand;
    }

    /** List rows the last binning filled (headers and entries), the rows to upload. */
    public static int rowsUsed() {
        return rowsUsed;
    }

    /** Tile {@code tile}'s list length in {@code table} (tests). */
    static int count(float[] table, int tile) {
        return (int) table[(MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4 + tile * 4 + 1];
    }

    /** Entry i of tile {@code tile}'s list: cloud number + 1 (tests). */
    static float entry(float[] table, int tile, int i) {
        int lists = (MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4;
        return table[lists + HEADER * 4 + (int) table[lists + tile * 4] + i];
    }

    /** Scenario log. */
    public static String describe() {
        return "tiles listed " + listed + " entries " + entries + " dropped " + dropped + " densest " + maxDemand;
    }
}
