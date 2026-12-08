// Volume table layout shared (needs pall.glsl's pallBox) by the volume ray (hero.glsl) and the pall composite (fx_pall_composite: the volumes' share in
// front of a see-through surface): mushroom table (Sampler7) row HERO_ROW, HERO_TEXELS texels per cloud or matter row.

const int HERO_ROW = 6;
const int HERO_TEXELS = 16;
// clouds per table row (MushroomField.WIDTH / HERO_TEXELS) and the screen tile lists after the cloud rows (HeroTiles):
// HERO_TILES_X × HERO_TILES_Y tiles over the frame, a header texel each (first entry, count), then from texel HERO_POOL the
// pool of cloud numbers + 1, four per texel, each tile's nearest first
const int HERO_PER_ROW = 16;
const int HERO_LIST_ROW = HERO_ROW + 32;
const int HERO_TILES_X = 32;
const int HERO_TILES_Y = 18;
const int HERO_POOL = 768;
// the screen grid's clusters (HeroTiles, the volumes the grid draws: hero.glsl heroGridCell) after the tile lists: GRID_TX ×
// GRID_TY tiles (two by two of the ray's) × GRID_BINS depth bins of the grid's slices, a header texel each (first entry, count,
// entries whose boxes begin in an earlier bin: listed first), from texel GRID_POOL the pool of entries four a texel, nearest first; an entry is the volume's number + 1 + 1024 · its first
// slice in the cluster's tile + 65536 · its last (HeroTiles.packed)
const int GRID_ROW = HERO_LIST_ROW + 96;
// the ground under each cloud's low dust (LowGround, hero.glsl heroGround) after the grid's lists: GROUND_PER_ROW clouds a row,
// GROUND_TEXELS texels each: a header (centre x, steepest slope, centre z, half size), then the node rows, each GROUND_N − 1 texels:
// node i and node i + 1 of the row, each its stand (where the layer's profile stands) and floor (how deep it fills the hollows under it)
const int GROUND_ROW = GRID_ROW + 288;
const int GROUND_N = 15;
const int GROUND_TEXELS = 211;
const int GROUND_PER_ROW = 1;
const int GRID_TX = 16;
const int GRID_TY = 9;
const int GRID_BINS = 16;
const int GRID_POOL = 2304;
// noise-free envelope samples a grid volume's span takes in a cell (stratified, jittered): an old cloud's rolled-up cap and thin
// stem fill a fifth of their parts' bounds, and three samples found none in most frames over most of a raid's cloud
const int GRID_ENVELOPE = 4;
// volumes a cell evaluates at most, and the cell's optical depth past which it takes no more: its cost stays bounded at any
// number of strikes (what a cell holds past them is hidden in a cell that deep, or behind the first few)
const int GRID_WALK = 24;
const int GRID_MOST = 4;
// grid volumes whose bounds a pixel's carve crosses at most (a ray under a raid's base crosses more than 64 plumes' bounds). A ray
// it stops draws the cells' blur past the stop, and its neighbour in the next tile, stopped elsewhere or not at all, its own
// depth: a straight seam on the tile line through a raid's cloud. A 150-strike raid seen from 400 m and from 2 km crosses up to 193
// (ScreenGridRev3ProbeTest.carveWalkCost)
const int GRID_CARVE = 240;
// grid list entries a pixel's carve reads at most, each bin from its first volume begun there (HeroTiles.gridLists: a volume is
// listed in every bin its boxes reach; read from the list's start, the re-listed ones stopped 48 % of rays inside a 150-strike raid
// here, with the same seam on the tile lines). No ray of a 150-strike raid stops at it, inside it or seen from 400 m, 2 km or the
// final raid clip's camera 1a (ScreenGridRev3ProbeTest.carveWalkCost)
const int GRID_CARVE_READS = 640;
// near crossings whose entries cut a pixel's ray into the stretches its carve reads the grid in (hero.glsl heroCuts: past the
// fourth, the rest follows the cells; a pixel's ray takes 1-3 near crossings in a raid)
const int GRID_CUTS = 4;
// a grid letting more than this through is not carved (its blur is under a hundredth of opacity)
const float GRID_CLEAR = 0.99;
// crossings with noise-free envelope on its ray a pixel's carve checks at most (their billows are its cost)
const int GRID_ENVELOPED = 16;
// a grid stretch's opacity below which its own light per opacity is no colour (heroGridTo takes the whole ray's)
const float GRID_COLOURED = 0.05;
// optical depth on a ray below which a grid volume's matter does not count as the ray's nearest (heroCarve)
const float GRID_VISIBLE = 0.03;
// the path, m, over which the dust at the eye smooths the billows of the crossing the eye stands in (heroEyeDepth; presentation,
// owner's call, no measurement behind the value: dust with a visibility 3.9/σ of 40 m is 62 % envelope, of 400 m 9 %, so a fog
// one cannot see far in is smooth and thin haze keeps its billows)
const float HERO_EYE_SMOOTH = 10.0;
// optical depth on a ray below which a grid volume's envelope counts as none (its bounds without matter)
const float GRID_TRACE = 0.002;
const float GRID_OPAQUE = 6.0;
// a cell behind less than this share of what lies in front still seen is hidden (fx_hero_froxel keeps its value)
const float GRID_HIDDEN = 0.02;

// the cloud or matter row number at pool entry e of the tile lists (−1: none)
int heroListEntry(sampler2D table, int e) {
    vec4 v = texelFetch(table, ivec2((e / 4) % 256, HERO_LIST_ROW + e / 1024), 0);
    // the component by a mask: a vector indexed at run time goes through scratch memory on AMD's compiler
    return int(dot(v, vec4(equal(ivec4(e % 4), ivec4(0, 1, 2, 3)))) + 0.5) - 1;
}

// the volumes' boxes on this pixel's ray (tile of ndc, the first HERO_LIST_SCAN entries, n rows): their summed length in front
// of distances endA and endB and in all, up to the world at distance world (x, y, z); the composite splits the volumes' matter
// at a surface by it (their densities are not in its noiseless field). One loop for both of a pixel's surfaces
const int HERO_LIST_SCAN = 64;
// grid list entries a pixel's surface split reads at most (twice the volumes it takes)
const int GRID_SPLIT_READS = 128;
vec4 heroBoxesTo(sampler2D table, vec3 dir, vec2 ndc, float endA, float endB, float world, int n) {
    vec4 sum = vec4(0.0);
    if (n <= 0) return sum;
    ivec2 tile = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(HERO_TILES_X, HERO_TILES_Y))), ivec2(0), ivec2(HERO_TILES_X - 1, HERO_TILES_Y - 1));
    int tileAt = tile.y * HERO_TILES_X + tile.x;
    vec4 head = texelFetch(table, ivec2(tileAt % 256, HERO_LIST_ROW + tileAt / 256), 0);
    int first = int(head.x + 0.5), count = min(int(head.y + 0.5), HERO_LIST_SCAN);
    for (int j = 0; j < count; j++) {
        int k = heroListEntry(table, HERO_POOL * 4 + first + j);
        if (k < 0 || k >= n) continue;
        ivec2 at = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
        vec3 lo = texelFetch(table, at + ivec2(10, 0), 0).xyz, hi = texelFetch(table, at + ivec2(11, 0), 0).xyz;
        vec2 sp = pallBox(dir, lo, hi);
        float a = sp.x, b = min(sp.y, world);
        if (b <= a) continue;
        sum += vec4(max(min(b, endA) - a, 0.0), max(min(b, endB) - a, 0.0), b - a, 0.0);
    }
    // and the screen grid's volumes (the ray holds them in frames of the volumes alone, HeroTiles): its clusters of this pixel's
    // tile, each volume once, in the bin its boxes begin in (blind to them, the split laid grid clouds in front of a pane behind it)
    ivec2 gt = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(GRID_TX, GRID_TY))), ivec2(0), ivec2(GRID_TX - 1, GRID_TY - 1));
    // bounded by entries read, not only by volumes taken: each bin from its first volume begun there (HeroTiles.gridLists lists the
    // ones begun in an earlier bin first); the front bins come first, the ones a surface splits
    int scanned = 0, read = 0;
    for (int bin = 0; bin < GRID_BINS; bin++) {
        int c = (bin * GRID_TY + gt.y) * GRID_TX + gt.x;
        vec4 gh = texelFetch(table, ivec2(c % 256, GRID_ROW + c / 256), 0);
        int gFirst = int(gh.x + 0.5), gCount = int(gh.y + 0.5);
        for (int j = int(gh.z + 0.5); j < gCount; j++) {
            if (scanned >= HERO_LIST_SCAN || read >= GRID_SPLIT_READS) return sum;
            read += 1;
            int e = GRID_POOL * 4 + gFirst + j;
            vec4 v = texelFetch(table, ivec2((e / 4) % 256, GRID_ROW + e / 1024), 0);
            int x = int(dot(v, vec4(equal(ivec4(e % 4), ivec4(0, 1, 2, 3)))) + 0.5);
            int k = (x & 1023) - 1;
            if (k < 0 || k >= n || ((x >> 10) & 63) / (64 / GRID_BINS) != bin) continue;
            scanned += 1;
            ivec2 at = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
            vec4 hi = texelFetch(table, at + ivec2(11, 0), 0);
            vec2 sp = pallBox(dir, texelFetch(table, at + ivec2(10, 0), 0).xyz, hi.xyz);
            float a = sp.x, b = min(sp.y, world);
            if (b <= a) continue;
            sum += vec4(max(min(b, endA) - a, 0.0), max(min(b, endB) - a, 0.0), b - a, 0.0);
        }
    }
    return sum;
}
