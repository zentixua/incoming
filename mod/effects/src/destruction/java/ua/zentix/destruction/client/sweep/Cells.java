package ua.zentix.destruction.client.sweep;

import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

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

    public BlockState state(int i, int j, int k) {
        return states[at(i, j, k)];
    }

    public void take(int i, int j, int k) {
        gone.set(at(i, j, k));
    }

    public boolean empty() {
        return gone.isEmpty();
    }
}
