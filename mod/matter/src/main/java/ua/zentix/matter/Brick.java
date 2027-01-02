package ua.zentix.matter;

import java.util.Arrays;

/** 16³ cells of one level and their place in the atlas. */
final class Brick {
    final int slot, level, x, y, z;
    /** Tells a brick from an earlier one in the same slot when late readings arrive. */
    final int born;
    Brick parent;
    int octant, kids;
    final Brick[] child = new Brick[8], near = new Brick[27];
    /** Steps in a row without matter, heat or a source. */
    int idle;
    /** Its matter, as last read, is enough for a shadow that can be seen. Never so before the first reading. */
    boolean shades;
    /** Steps in a row in which its matter had no detail over the parent. */
    int smooth;
    /**
     * How far it is seen as its parent, in parts ({@link #PARENT} is all) of the samples ({@code march.csh}): lumps are drawn below the cell, so the same smoke had others in finer cells, and a brick that came
     * or went changed them at once, metres wide. It begins and ends as its parent, but
     * for one that a source makes in clear air.
     */
    int grain = PARENT;
    static final int PARENT = 16;
    /** Sides its matter comes near, as the last reading said: neighbours are wanted there. A bit each. */
    int sides;
    /** Matter of the brick beside it is about to enter, as the last reading said. */
    boolean claimed;
    /** It held no matter at the last reading. Never so before the first. */
    boolean empty;
    /** The card has its record and its cells ({@link MatterGrid#settle}). */
    boolean known;
    /** Soot and fine dust in its own cells at the last reading, m². */
    double soot, dust;
    /** Contrast of the plainest ray from the eye through it ({@code sheer.csh}), and how fast its matter goes for that ({@link Leaving#pace}). */
    double contrast = 1; int thin;
    double fast;
    /** What its blocks let through was read; its cells while they wait to be sent. */
    boolean opened;
    java.nio.ByteBuffer cells;
    /** A shut face has air on both sides, or some cell's air is apart: the picture has walls to ask about. */
    boolean walls;
    /** Some air in it has a shut face over it in the brick itself, as in every room and under rubble: it may have no way out. Bare ground has none. */
    boolean under;
    /** The same wherever that face is: the floor of a hall has its ceiling in a brick higher up ({@link #covered}). This is what the shaders are told. */
    boolean roofed;
    /** By column, x and z * 16: how many cells up the highest shut face lies, its top's included, 0: there is none; and whether its top cell has air and an open face over it. */
    private final byte[] lids = new byte[256]; private final boolean[] goesOn = new boolean[256];
    /** Reads them; {@code of} as {@link #air}. Returns whether they are others than before. */
    boolean lids(java.nio.ByteBuffer of) {
        boolean other = false;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int at = 4 * (x + 1 + 18 * 18 * (z + 1)), y = 16; while (y > 0 && of.get(at + 4 * 18 * (y + 1) + 1) != 0) y--;
            boolean on = y < 16 && of.get(at + 4 * 18 * 16 + 3) != 0; int k = x + 16 * z; other |= lids[k] != y || goesOn[k] != on; lids[k] = (byte) y; goesOn[k] = on;
        }
        lidded = false; for (byte l : lids) lidded |= l > 0;
        return other;
    }
    /** Some column has a shut face; the columns with one over the brick's top, as {@link #above} of the pass {@link #seen} found them, and whether there are any. */
    private boolean lidded, overAny; private final boolean[] over = new boolean[256]; private int seen;
    /** Whether some air in it has a shut face over it, here or higher up: in the bricks of its level that stand on it, and where these end in the coarser ones. {@code pass}: another number each time the bricks or their blocks may have changed. */
    boolean covered(int pass) {
        if (under) return true; above(pass); if (!overAny) return false;
        for (int k = 0; k < 256; k++) if (over[k] && goesOn[k]) return true;
        return false;
    }
    /** Each brick asks only the one on it, or its parent where its level ends, and does so once a pass: in the open that is one look. */
    private void above(int pass) {
        if (seen == pass) return; seen = pass; overAny = false; Brick on = near[16], from = on != null ? on : parent;
        if (from != null) from.above(pass); if (from == null || !from.lidded && !from.overAny) return;      // what over says counts only with overAny
        int top = on != null ? 0 : MatterGrid.ratioUp(level) == 2 ? 8 + 8 * (octant >> 1 & 1) : 16;      // of the cells it asks
        for (int k = 0; k < 256; k++) {
            int c = on != null ? k : ((k & 15) >> 1) + 8 * (octant & 1) + 16 * ((k >> 5) + 8 * (octant >> 2));
            over[k] = from.lids[c] > top || from.overAny && from.over[c]; overAny |= over[k];
        }
    }
    /** Soon after a violent source, when blocks in it changed and it was not told yet ({@link MatterBlocks#heard}). Its pressure is that of the ground of before, and finer cells begin from the level over it. */
    boolean unheard;
    /** A moving body is drawn into it ({@link Bodies}). */
    boolean body;
    /** Height, engine metres, over which every cell and face of it and its apron is wholly open air. */
    float clear = Float.POSITIVE_INFINITY;
    /** Height, engine metres, over which no face of it and its apron is wholly shut: lower than {@link #clear}, for a wide cell that the ground cuts is not open, yet nothing in it stops a look. */
    float shut = Float.POSITIVE_INFINITY;
    /** Air of its cells by eighths, x first, then y and z, m³; as its blocks were told last. */
    private final float[] air = new float[8];
    /** Counts it: {@code of} as {@link MatterBlocks#fill} writes it, the brick's cells with an apron of one. */
    void air(java.nio.ByteBuffer of) {
        float cell = MatterGrid.ACROSS[level] * MatterGrid.ACROSS[level] * MatterGrid.UP[level] / 255; int[] sum = new int[8];
        for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) sum[(x >> 3) + 2 * (y >> 3) + 4 * (z >> 3)] += of.get(4 * (x + 1 + 18 * (y + 1 + 18 * (z + 1))) + 3) & 255;
        for (int i = 0; i < 8; i++) air[i] = sum[i] * cell;
    }
    /** Air of the cells that no finer brick holds, m³. */
    float airy() { float all = 0; for (int i = 0; i < 8; i++) if (child[i] == null) all += air[i]; return all; }
    /** Its blocks were read ({@link MatterGrid#read}) and leave no air in it, nor in a finer brick there: it need not be kept. */
    boolean full;
    /** Coarser cells are asked for where it is. */
    boolean fine;
    /** Its matter gives way to all other ({@link Givers}). */
    boolean aside;
    /** And that for being old and far ({@link Givers#far}). */
    boolean far;
    int way() { return far ? 2 : aside ? 1 : 0; }
    /** Made for what is to come ({@link MatterEngine#ahead}): no step has asked for it yet, and no matter has come. */
    boolean ahead;

    Brick(int slot, int level, int x, int y, int z, int born) {
        this.slot = slot; this.level = level; this.x = x; this.y = y; this.z = z; this.born = born;
        near[13] = this;
    }

    /** Whether it is dropped after a reading: full of blocks, empty, or seen as its parent, without detail over it for {@code patience} steps and no neighbour's matter about to enter. */
    boolean leaves(int patience) { return full || idle > 5 || !claimed && smooth > patience && grain == PARENT && parent != null && parent.grain == 0; }

    /**
     * Clear air kept before matter that comes says more than the parent, whose wide cells spread that matter over it: seen as the parent it held a dark
     * blurred scrap apart from the cloud. So it does not count as even; once nobody keeps it, it has the readings to turn to its parent before it goes.
     */
    void kept() { if (empty && claimed) smooth = Math.min(smooth, 0); }

    /**
     * {@link #grain} after a reading. Cells grow for all clouds together ({@link MatterEngine#tight}), so hundreds of bricks turn to their parents at once: within four readings, a fourth
     * of a second, a cloud's outline and lumps were exchanged before the eye. It takes about a second, a sixteenth at a reading: by fourths each of them was a leap of its own. {@code hurried} (slots
     * are short) or empty it goes sooner. One with finer bricks in it is itself: they go over to its own look, and one half its parent took their place with lumps of another size.
     */
    int turned(boolean hurried) { return Math.clamp(grain + (smooth <= 0 || kids > 0 ? -4 : hurried || idle > 0 ? 4 : 1), 0, PARENT); }

    int flags() { return (walls ? 1 : 0) | (body ? 2 : 0) | (roofed ? 4 : 0) | (unheard ? 8 : 0); }

    void write(int[] out, int at, int bx, int by, int bz) {
        Arrays.fill(out, at, at + MatterGrid.WORDS, 0);
        out[at] = x; out[at + 1] = y; out[at + 2] = z; out[at + 3] = level;
        out[at + 4] = bx; out[at + 5] = by; out[at + 6] = bz; out[at + 7] = flags();
        out[at + 8] = parent == null ? -1 : parent.slot;
        out[at + 9] = octant; out[at + 10] = kids; out[at + 11] = grain;
        for (int i = 0; i < 8; i++) out[at + 12 + i] = child[i] == null ? -1 : child[i].slot;
        for (int i = 0; i < 27; i++) out[at + 20 + i] = near[i] == null ? -1 : near[i].slot;
        out[at + THIN] = thin;
    }
    /** Where {@link #thin} stands in the record. */
    static final int THIN = 47;
}
