package ua.zentix.world;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * 16 x 16 x 16 blocks as they stood when they were copied. The copy itself is the game's own and costs the world's thread microseconds; whoever reads it first turns it into the numbers of {@link Names}.
 * Never changes. Any thread.
 */
final class Section {
    private final Names names;
    private PalettedContainer<BlockState> copied;
    private volatile Packed packed;

    /** @param bits null: all of it is the first of {@code kinds} */
    private record Packed(int[] kinds, SimpleBitStorage bits) {
        int at(int i) {
            return kinds[bits == null ? 0 : bits.get(i)];
        }
    }

    private Section(Names names, PalettedContainer<BlockState> copied, Packed packed) {
        this.names = names;
        this.copied = copied;
        this.packed = packed;
    }

    /** @param own a copy that nobody else changes */
    static Section of(Names names, PalettedContainer<BlockState> own) {
        return new Section(names, own, null);
    }

    /** By {@code x + 16 z + 256 y}, as the game orders them. */
    int at(int i) {
        return packed().at(i);
    }

    private Packed packed() {
        Packed p = packed;
        return p != null ? p : pack();
    }

    private synchronized Packed pack() {
        if (packed != null) return packed;
        int[] kinds = new int[16], of = new int[4096];
        int n = 0, last = -1;
        BlockState before = null;
        for (int i = 0; i < 4096; i++) {
            BlockState s = copied.get(i & 15, i >> 8, i >> 4 & 15);
            if (s != before) {
                before = s;
                int number = names.of(s);
                for (last = 0; last < n && kinds[last] != number; ) last++;
                if (last == n) {
                    if (n == kinds.length) kinds = Arrays.copyOf(kinds, n * 2);
                    kinds[n++] = number;
                }
            }
            of[i] = last;
        }
        copied = null;
        return packed = new Packed(Arrays.copyOf(kinds, n), n == 1 ? null : new SimpleBitStorage(Mth.ceillog2(n), 4096, of));
    }
}
