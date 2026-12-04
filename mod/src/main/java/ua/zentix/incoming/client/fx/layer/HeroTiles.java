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
 * <p>
 * Near and far (as Frostbite's and Unreal's local fog volumes in their froxel grid): in frames of the conventional volumes alone
 * every one goes to the screen grid ({@code hero.glsl} heroGridCell, the near volume's froxels), listed per screen tile with each
 * entry's slices ({@link #packed}: a cell skips a volume outside its slice without reading it), {@code MushroomField.GRID_ROW};
 * the per-pixel ray restores their billows by the carve and marches only what the grid does not hold (a volume past its far
 * reach). Its flag (texel 11.w): 1 in the ray's lists, 0 in the grid's. The grid's cost stays with its cells whatever the number
 * of strikes (a 100-strike raid's ~100 crater-fire plumes crossed every ray one by one: 13-17 ms of the volume ray at
 * 2560 × 1600); a few volumes marched by the ray beside it drew hard planes and straight cuts where the two met in a raid
 * (frames against the all-ray reference), and the grid alone draws them as the split did from 140 m (Shahed-136, Grad frames).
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

    /** Each listed row's rects' view depths (near, far; clip w) for the grid's slices. */
    private static final float[] DEPTH = new float[MAX * RECTS * 2];
    /** Each listed row's flag: 1 drawn by the per-pixel ray, 0 by the screen grid. */
    private static final float[] WEIGHT = new float[MAX];

    /**
     * The grid's clusters (as clustered lighting's): {@link #GRID_TX} × {@link #GRID_TY} screen tiles (two by two of the ray's) ×
     * {@link #BINS} depth bins of the grid's slices; a cell walks only its own cluster. One list a tile walked by every cell of the
     * tile cost a 300-strike raid 16-18 ms of cells (every cell read the tile's few hundred entries); clusters of the ray's tiles ×
     * 4 bins asked 330 000 entries there. Each entry keeps its box's slices ({@link #packed}): a cell outside them skips it unread.
     */
    public static final int GRID_TX = TILES_X / 2, GRID_TY = TILES_Y / 2, BINS = 16;
    public static final int GRID_CLUSTERS = GRID_TX * GRID_TY * BINS;
    /** The grid's cluster headers before its pool (hero_list.glsl GRID_POOL), whole rows. */
    public static final int GRID_HEADER = (GRID_CLUSTERS + MushroomField.WIDTH - 1) / MushroomField.WIDTH * MushroomField.WIDTH;
    /** Entries the grid's pool holds: four volume numbers a texel after the headers. */
    static final int GRID_POOL = (MushroomField.GRID_ROWS * MushroomField.WIDTH - GRID_HEADER) * 4;
    /** Slices of the grid (pall.glsl PALL_FROXEL_SLICES) and its first boundary's depth (PallPass.VOLUME_NEAR), blocks. */
    static final int SLICES = 64;
    static final float GRID_NEAR = 1;
    /**
     * The grid's far boundary: the farthest grid volume's far depth, rounded up to a power of two (a few changes as strikes come
     * and go, each reprojected), within these: a slice is 9-15 % of its distance deep at 256-16384 blocks.
     */
    static final float GRID_FAR_MIN = 256, GRID_FAR_MAX = 16384;
    private static final int[] GRID_DEMAND = new int[GRID_CLUSTERS], GRID_LAST = new int[GRID_CLUSTERS];
    /** Entries a cluster's scratch list holds: a cluster lists a volume once, so every volume the table holds at most. */
    static final int GRID_SCRATCH = MAX;
    private static final int[] SCRATCH = new int[GRID_CLUSTERS * GRID_SCRATCH];
    /** Last binning's grid: its far boundary (0: no grid), volumes listed, cluster entries, entries dropped, rows filled. */
    static float gridFar;
    static int gridListed, gridEntries, gridDropped, gridRowsUsed, nearListed;
    static long gridDemand;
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
     * world to clip) into the tile list rows of the same table, every one in the per-pixel ray (flag 1, no grid).
     */
    public static void bin(float[] table, int count, Matrix4f viewProjection) {
        bin(table, count, viewProjection, false);
    }

    /**
     * Bins the {@code count} volumes of {@code table}: with {@code grid}, every one into the grid's cluster lists but those wholly
     * past its far reach ({@link #GRID_FAR_MAX}), which keep the per-pixel ray's tile lists; without, every one into the ray's
     * lists. Writes each volume's flag (1 ray, 0 grid) into its texel 11.w.
     */
    public static void bin(float[] table, int count, Matrix4f viewProjection, boolean grid) {
        int base = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;
        int n = 0;
        count = Math.min(count, MAX);
        for (int k = 0; k < count; k++) {
            int at = base + k * HeroShape.TEXELS * 4;
            table[at + 47] = 0;
            if (!(table[at + 7 * 4 + 3] > 0)) continue;
            float x0 = table[at + 40], y0 = table[at + 41], z0 = table[at + 42], x1 = table[at + 44], y1 = table[at + 45], z1 = table[at + 46];
            if (!(x1 >= x0 && y1 >= y0 && z1 >= z0)) continue;
            // two boxes: the column (cap and stem) and the low parts (skirt, ground dust), each within the bounds; one box
            // around both projected a raid's 140 m ground discs and 100 m columns into rects of mostly clear air (full lists)
            float cx = table[at + 60], low = table[at + 61], cz = table[at + 62], half = table[at + 63];
            int r = n * RECTS * 4;
            for (int q = 0; q < RECTS; q++) RECT[r + q * 4] = -1;
            boolean any = false;
            float nearest = Float.MAX_VALUE;
            if (table[at + 43] > 1.5f) {
                // a fire plume: its path's segments' own boxes (PlumeShape.SEGMENTS), as a matter row's capsules
                for (int j = 0; j < 5; j++) {
                    int[] seg = ua.zentix.incoming.client.fx.smoke.PlumeShape.SEGMENTS[j];
                    ua.zentix.incoming.client.fx.smoke.PlumeShape.segmentBox(table, at, seg[0], seg[1], BOX);
                    float d = rect(BOX[0], BOX[1], BOX[2], BOX[3], BOX[4], BOX[5], viewProjection, r + j * 4);
                    if (d >= 0) { any = true; nearest = Math.min(nearest, d); } else RECT[r + j * 4] = -1;
                }
            } else if (table[at + 43] > 0.5f) {
                // a matter row: each capsule's own box (a bent plume's one box listed every tile under its bend)
                for (int j = 0; j < 5; j++) {
                    int ta = at + CAPSULE_A[j] * 4, tb = at + CAPSULE_B[j] * 4;
                    if (!(table[tb + 3] > 0)) continue;
                    float e = (float) ua.zentix.incoming.client.far.MatterRows.reach(table[tb + 3], table[ta + 3]), ex = Math.abs(table[tb]) + e, ey = Math.abs(table[tb + 1]) + e, ez = Math.abs(table[tb + 2]) + e;
                    float d = rect(table[ta] - ex, table[ta + 1] - ey, table[ta + 2] - ez, table[ta] + ex, table[ta + 1] + ey, table[ta + 2] + ez,
                            viewProjection, r + j * 4);
                    if (d >= 0) { any = true; nearest = Math.min(nearest, d); } else RECT[r + j * 4] = -1;
                }
            } else if (half > 0) {
                float d = rect(Math.max(x0, cx - half), y0, Math.max(z0, cz - half), Math.min(x1, cx + half), y1, Math.min(z1, cz + half),
                        viewProjection, r);
                if (d >= 0) { any = true; nearest = d; } else RECT[r] = -1;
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
                if (d >= 0) { any = true; nearest = Math.min(nearest, d); } else RECT[r + 4] = -1;
            }
            if (!any) continue;
            ORDER[n] = ((long) Float.floatToIntBits(nearest) << 32) | n;
            // RECT is by slot n; keep the cloud number with it
            SLOT[n] = k;
            n++;
        }
        Arrays.sort(ORDER, 0, n);
        // a volume wholly past the grid's farthest boundary stays in the ray (the grid's cells end there)
        nearListed = 0;
        for (int s = 0; s < n; s++) {
            WEIGHT[s] = !grid || nearestDepth(s) > GRID_FAR_MAX ? 1 : 0;
            if (WEIGHT[s] > 0) nearListed++;
        }
        for (int i = 0; i < n; i++) table[base + SLOT[i] * HeroShape.TEXELS * 4 + 47] = WEIGHT[i];
        int lists = (MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4;
        int rayEntries = lists(table, lists, HEADER, POOL, n);
        listed = nearListed;
        entries = rayEntries;
        dropped = lastLost;
        maxDemand = lastDensest;
        rowsUsed = (HEADER + (rayEntries + 3) / 4 + MushroomField.WIDTH - 1) / MushroomField.WIDTH;
        gridFar = 0;
        gridListed = gridEntries = gridDropped = 0;
        // no grid this frame: its headers empty (the composite's surface split reads them in every frame of the volumes)
        int gridLists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4;
        gridRowsUsed = GRID_HEADER / MushroomField.WIDTH;
        Arrays.fill(table, gridLists, gridLists + GRID_HEADER * 4, 0f);
        if (!grid) return;
        // the grid's far boundary from its volumes' far depths
        float far = 0;
        int inGrid = 0;
        for (int s = 0; s < n; s++) {
            if (WEIGHT[s] >= 1) continue;
            inGrid++;
            for (int b = 0; b < RECTS; b++) if (RECT[(s * RECTS + b) * 4] >= 0) far = Math.max(far, DEPTH[(s * RECTS + b) * 2 + 1]);
        }
        if (inGrid == 0) return;
        gridFar = farBoundary(far);
        gridEntries = gridLists(table, gridLists, n, gridFar);
        gridListed = inGrid;
        gridDropped = lastLost;
        gridDemand = lastDemand;
        gridRowsUsed = (GRID_HEADER + (gridEntries + 3) / 4 + MushroomField.WIDTH - 1) / MushroomField.WIDTH;
    }

    /** The nearest view depth of listed row {@code s}'s boxes. */
    private static float nearestDepth(int s) {
        float d = Float.MAX_VALUE;
        for (int b = 0; b < RECTS; b++) if (RECT[(s * RECTS + b) * 4] >= 0) d = Math.min(d, DEPTH[(s * RECTS + b) * 2]);
        return d;
    }

    /** The grid's far boundary for volumes reaching view depth {@code far}: the next power of two within the grid's range. */
    static float farBoundary(float far) {
        float f = GRID_FAR_MIN;
        while (f < far && f < GRID_FAR_MAX) f *= 2;
        return f;
    }

    /** Slice of view depth w in a grid reaching {@code far} (pall.glsl froxelBoundary from GRID_NEAR; slice 0 from the eye). */
    static int slice(float w, float far) {
        double growth = Math.log(far / GRID_NEAR) / SLICES;
        int k = w <= GRID_NEAR ? 0 : (int) Math.floor(Math.log(w / GRID_NEAR) / growth);
        return Math.clamp(k, 0, SLICES - 1);
    }

    /**
     * A grid list entry: volume number + 1 (at most {@code MushroomField.HERO_ROWS} × 16 = 512) and the first and last slice of
     * the depth its boxes over the cluster span (each box's whole depth), exact in a float (hero.glsl heroGridEntry): number +
     * 1024 · first + 65536 · last.
     */
    static float packed(int id, int first, int last) {
        return id + 1024f * first + 65536f * last;
    }

    private static int lastLost, lastDensest;
    static long lastDemand;

    /**
     * The ray's lists of the listed rows the ray draws (their numbers + 1), nearest box first, into {@code table} at
     * {@code lists}: {@code header} tile headers, then the pool of {@code pool} entries. Returns the entries written.
     */
    private static int lists(float[] table, int lists, int header, int pool, int n) {
        int tiles = TILES_X * TILES_Y;
        Arrays.fill(DEMAND, 0);
        Arrays.fill(FILL, 0);
        // pass 1: each tile's demand (a tile its boxes overlap lists the row once: its boxes are binned one after the other)
        Arrays.fill(LAST, 0f);
        long demand = 0;
        for (int i = 0; i < n; i++) {
            int s = (int) ORDER[i];
            if (WEIGHT[s] <= 0) continue;
            float id = SLOT[s] + 1;
            for (int b = 0; b < RECTS; b++) {
                int r = (s * RECTS + b) * 4;
                if (RECT[r] < 0) continue;
                for (int ty = RECT[r + 1]; ty <= RECT[r + 3]; ty++)
                    for (int tx = RECT[r]; tx <= RECT[r + 2]; tx++) {
                        int c = ty * TILES_X + tx;
                        if (LAST[c] == id) continue;
                        LAST[c] = id;
                        DEMAND[c]++;
                        demand++;
                    }
            }
        }
        int most = waterLevel(DEMAND, tiles, demand, pool);
        int offset = 0, densest = 0;
        for (int t = 0; t < tiles; t++) {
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
        int at = lists + header * 4, e = 0, lost = 0;
        Arrays.fill(LAST, 0f);
        for (int i = 0; i < n; i++) {
            int s = (int) ORDER[i];
            if (WEIGHT[s] <= 0) continue;
            float id = SLOT[s] + 1;
            for (int b = 0; b < RECTS; b++) {
                int r = (s * RECTS + b) * 4;
                if (RECT[r] < 0) continue;
                for (int ty = RECT[r + 1]; ty <= RECT[r + 3]; ty++)
                    for (int tx = RECT[r]; tx <= RECT[r + 2]; tx++) {
                        int c = ty * TILES_X + tx;
                        if (LAST[c] == id) continue;
                        LAST[c] = id;
                        if (FILL[c] >= most) {
                            lost++;
                            continue;
                        }
                        table[at + START[c] + FILL[c]] = id;
                        FILL[c]++;
                        e++;
                    }
            }
        }
        lastLost = lost;
        lastDensest = densest;
        lastDemand = demand;
        return e;
    }

    /**
     * The grid's cluster lists of the listed rows the grid draws, nearest box first, into {@code table} at {@code
     * lists}: {@link #GRID_HEADER} cluster headers (first entry, entries, entries whose boxes begin in an earlier bin, 0), then
     * the pool. Each entry is the volume with the slices its boxes over the
     * cluster span (each box's whole depth); its boxes over one cluster make one entry, their slices joined. One pass over the
     * boxes into each cluster's scratch list (at most {@link #GRID_SCRATCH}, nearest first), then the pool's share of each
     * (water filling past the pool) copied: two passes over the boxes were the render thread's largest cost of the mod at a raid's
     * peak (JFR, 150 strikes). Returns the entries written.
     */
    private static int gridLists(float[] table, int lists, int n, float far) {
        Arrays.fill(GRID_DEMAND, 0);
        Arrays.fill(GRID_LAST, 0);
        int perBin = SLICES / BINS, lost = 0;
        long demand = 0;
        for (int i = 0; i < n; i++) {
            int s = (int) ORDER[i];
            if (WEIGHT[s] >= 1) continue;
            int id = SLOT[s] + 1;
            for (int b = 0; b < RECTS; b++) {
                int r = (s * RECTS + b) * 4;
                if (RECT[r] < 0) continue;
                int s0 = slice(DEPTH[(s * RECTS + b) * 2], far), s1 = slice(DEPTH[(s * RECTS + b) * 2 + 1], far);
                int y0 = RECT[r + 1] / 2, y1 = RECT[r + 3] / 2, x0 = RECT[r] / 2, x1 = RECT[r + 2] / 2;
                for (int bin = s0 / perBin; bin <= s1 / perBin; bin++)
                    for (int ty = y0; ty <= y1; ty++) {
                        int row = (bin * GRID_TY + ty) * GRID_TX;
                        for (int tx = x0; tx <= x1; tx++) {
                            int c = row + tx, k = GRID_DEMAND[c];
                            if (GRID_LAST[c] == id) {
                                // the row's earlier box over this cluster: one entry, the slices joined
                                if (k > 0 && k <= GRID_SCRATCH) {
                                    int at = c * GRID_SCRATCH + k - 1, v = SCRATCH[at];
                                    if ((v & 1023) == id) SCRATCH[at] = id + 1024 * Math.min((v >> 10) & 63, s0) + 65536 * Math.max(v >> 16, s1);
                                }
                                continue;
                            }
                            GRID_LAST[c] = id;
                            GRID_DEMAND[c] = k + 1;
                            demand++;
                            if (k < GRID_SCRATCH) SCRATCH[c * GRID_SCRATCH + k] = id + 1024 * s0 + 65536 * s1;
                        }
                    }
            }
        }
        int most = Math.min(waterLevel(GRID_DEMAND, GRID_CLUSTERS, demand, GRID_POOL), GRID_SCRATCH);
        int offset = 0, densest = 0, at = lists + GRID_HEADER * 4;
        for (int c = 0; c < GRID_CLUSTERS; c++) {
            int take = Math.min(GRID_DEMAND[c], most), bin = c / (GRID_TX * GRID_TY), earlier = 0;
            // the volumes whose boxes begin in an earlier bin first (they are nearer: the order stays nearest first), their count
            // in the header: the carve takes a volume in the bin its boxes begin in and reads from there (hero.glsl heroCarve;
            // read whole, the re-listed ones ran a ray inside a raid past GRID_CARVE_READS: seams on the tile lines)
            for (int k = 0; k < take; k++) {
                int v = SCRATCH[c * GRID_SCRATCH + k];
                if (((v >> 10) & 63) / perBin < bin) table[at + offset + earlier++] = v;
            }
            for (int k = 0, here = earlier; k < take; k++) {
                int v = SCRATCH[c * GRID_SCRATCH + k];
                if (((v >> 10) & 63) / perBin >= bin) table[at + offset + here++] = v;
            }
            table[lists + c * 4] = offset;
            table[lists + c * 4 + 1] = take;
            table[lists + c * 4 + 2] = earlier;
            table[lists + c * 4 + 3] = 0;
            offset += take;
            lost += GRID_DEMAND[c] - take;
            densest = Math.max(densest, GRID_DEMAND[c]);
        }
        lastDensest = densest;
        lastLost = lost;
        lastDemand = demand;
        return offset;
    }

    /** The water level of the pool's share: all each list asks while the pool holds the frame's demand, else the same most for every list. */
    private static int waterLevel(int[] demandOf, int lists, long demand, int pool) {
        if (demand <= pool) return Integer.MAX_VALUE;
        int lo = 0, hi = pool;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            long sum = 0;
            for (int t = 0; t < lists; t++) sum += Math.min(demandOf[t], mid);
            if (sum <= pool) lo = mid;
            else hi = mid - 1;
        }
        return lo;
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
        float wmin = 0, wmax = 0;
        if (inside) {
            nx0 = ny0 = -1;
            nx1 = ny1 = 1;
            // from the eye to the farthest corner
            wmax = (float) Math.sqrt(Math.max(x0 * x0, x1 * x1) + Math.max(y0 * y0, y1 * y1) + Math.max(z0 * z0, z1 * z1));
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
            // view depths: the front corners' and the eye plane's where the box reaches behind it
            wmin = Float.MAX_VALUE;
            for (int c = 0; c < 8; c++) {
                float w = C[c * 4 + 3];
                if (w > NEAR_W) wmin = Math.min(wmin, w);
                wmax = Math.max(wmax, w);
            }
            if (front < 8) wmin = 0;
        }
        DEPTH[r / 2] = wmin;
        DEPTH[r / 2 + 1] = wmax;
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

    /** The grid's far boundary in the last binning, blocks (0: no volume in the grid). */
    public static float gridFar() {
        return gridFar;
    }

    /** Grid list rows the last binning filled (headers and entries), the rows to upload. */
    public static int gridRowsUsed() {
        return gridRowsUsed;
    }

    /** Grid cluster {@code c}'s list length in {@code table} (tests). */
    static int gridCount(float[] table, int c) {
        return (int) table[MushroomField.GRID_ROW * MushroomField.WIDTH * 4 + c * 4 + 1];
    }

    /** Entry i of grid cluster {@code c}'s list: volume number + 1 (tests; the slices are dropped). */
    static float gridEntry(float[] table, int c, int i) {
        int lists = MushroomField.GRID_ROW * MushroomField.WIDTH * 4;
        return ((int) table[lists + GRID_HEADER * 4 + (int) table[lists + c * 4] + i]) & 1023;
    }

    /** Scenario log. */
    public static String describe() {
        return "tiles listed " + listed + " entries " + entries + " dropped " + dropped + " densest " + maxDemand + "; grid listed "
                + gridListed + " far " + (int) gridFar + " entries " + gridEntries + " of " + gridDemand + " dropped " + gridDropped;
    }
}
