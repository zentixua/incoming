package ua.zentix.destruction.client.sweep;

import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A box of the world in cells of {@code size} blocks as it stands, with a margin of one cell, and which of its cells the wave takes. */
public final class Cells {
    public final int x, y, z, nx, ny, nz, size;
    final BlockState[] states;
    /** Sky light in the high four bits, light of blocks in the low. */
    final byte[] light;
    final BitSet gone = new BitSet();
    /** World height on which what falls in a column comes to rest. */
    public final float[] ground;
    /** The same where a column says nothing of use. */
    public float base;
    /** A far-distance renderer drew these blocks till now, not the game: the pieces look as it drew them ({@link FarSides}). */
    public boolean far;
    /** A block is so small on the screen that a side has one colour; of what the game drew, only solid blocks: leaves and panes keep their holes. */
    public boolean flat;
    /** Of a far renderer's: the biome of each cell, which gives leaves and grass their colour there; none: the world's own. */
    private Biome @Nullable [] biomes;

    /** {@code x, y, z}: the lowest corner in blocks; {@code n}: cells inside the margin. */
    public Cells(int x, int y, int z, int nx, int ny, int nz, int size) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.size = size;
        states = new BlockState[(nx + 2) * (ny + 2) * (nz + 2)];
        Arrays.fill(states, Blocks.AIR.defaultBlockState());
        light = new byte[states.length];
        ground = new float[nx * nz];
        Arrays.fill(ground, y);
        base = y;
    }

    int at(int i, int j, int k) {
        return ((j + 1) * (nz + 2) + k + 1) * (nx + 2) + i + 1;
    }

    /** Cells from −1 to n inclusive. */
    public void set(int i, int j, int k, BlockState s, int block, int sky) {
        int a = at(i, j, k);
        states[a] = s;
        light[a] = (byte) (sky << 4 | block);
    }

    public void biome(int i, int j, int k, @Nullable Biome b) {
        if (biomes == null) biomes = new Biome[states.length];
        biomes[at(i, j, k)] = b;
    }

    @Nullable Biome biome(int a) {
        return biomes == null ? null : biomes[a];
    }

    public BlockState state(int i, int j, int k) {
        return states[at(i, j, k)];
    }

    public void take(int i, int j, int k) {
        gone.set(at(i, j, k));
    }

    public boolean empty() {
        return gone.isEmpty();
    }

    /** By side and cell, where these cells are larger than what they looked like was read in: the colour of what was seen of them from there; 0: nothing. */
    int @Nullable [][] mean;

    /** {@link #coarser}, and each side keeps the mean colour of what it stands for: one block of eight told a whole wall's, and brick houses with white floors were white. Needs the game's textures. */
    public Cells coarserAlike() {
        Cells c = coarser();
        c.mean = Cut.means(this, c);
        return c;
    }

    /** These cells of one block in cells of 2^{@code look}: of two blocks a window is still told from its wall, larger ones have the mean. */
    public Cells at(int look) {
        Cells c = this;
        for (int i = 0; i < look; i++) c = i == 0 ? c.coarser() : c.coarserAlike();
        return c;
    }

    /** The same in cells twice as large, for what is seen from afar: a cell goes where most of what fills it does. */
    public Cells coarser() {
        Cells c = new Cells(x, y, z, nx + 1 >> 1, ny + 1 >> 1, nz + 1 >> 1, size * 2);
        c.base = base;
        c.far = far;
        for (int j = -1; j <= c.ny; j++) for (int k = -1; k <= c.nz; k++) for (int i = -1; i <= c.nx; i++) {
            int went = 0, full = 0, block = 0, sky = 0;
            BlockState shown = null;
            boolean shownGone = false, known = false;
            // from the top: a roof shows its tiles
            for (int m = 7; m >= 0; m--) {
                int a = i * 2 + (m & 1), b = j * 2 + (m >> 2), d = k * 2 + (m >> 1 & 1);
                if (a < -1 || b < -1 || d < -1 || a > nx || b > ny || d > nz) continue;
                int at = at(a, b, d);
                known = true;
                block = Math.max(block, light[at] & 15);
                sky = Math.max(sky, light[at] >> 4 & 15);
                if (states[at].isAir()) continue;
                full++;
                boolean goes = gone.get(at);
                if (goes) went++;
                if (shown == null || goes && !shownGone) {
                    shown = states[at];
                    shownGone = goes;
                }
            }
            if (!known) {
                // past the rim, as over a box with an odd number of layers: as light as the last cell before it, or its roof is black
                int at = at(Math.clamp(i * 2, -1, nx), Math.clamp(j * 2, -1, ny), Math.clamp(k * 2, -1, nz));
                block = light[at] & 15;
                sky = light[at] >> 4 & 15;
            }
            c.set(i, j, k, shown == null ? Blocks.AIR.defaultBlockState() : shown, block, sky);
            if (went * 2 >= full && went > 0 && i >= 0 && j >= 0 && k >= 0 && i < c.nx && j < c.ny && k < c.nz) c.take(i, j, k);
        }
        for (int k = 0; k < c.nz; k++) for (int i = 0; i < c.nx; i++) {
            float h = -Float.MAX_VALUE;
            for (int m = 0; m < 4; m++) h = Math.max(h, ground[Math.min(nz - 1, k * 2 + (m >> 1)) * nx + Math.min(nx - 1, i * 2 + (m & 1))]);
            c.ground[k * c.nx + i] = h;
        }
        return c;
    }
}
