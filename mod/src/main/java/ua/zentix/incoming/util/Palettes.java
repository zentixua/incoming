package ua.zentix.incoming.util;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Where a section holds blocks of a kind, by the numbers in its storage: a palette is asked about the kind once, not every
 * block, and one without it answers without a look at the blocks. A palette remembers states that have left the
 * section, and one with over 256 states is the whole registry (common in detailed cities): there only the blocks tell.
 */
public final class Palettes {
    private static final int BLOCKS = 16 * 16 * 16;

    private Palettes() {}

    /** Whether {@code states} holds a block in one of the {@code wanted} states. */
    public static boolean contains(PalettedContainer<BlockState> states, Set<BlockState> wanted) {
        return new Search(states, wanted).next(0) >= 0;
    }

    /** Same for a kind given by a question: a section without a palette of its own counts all its blocks, for a rare question. */
    public static boolean contains(PalettedContainer<BlockState> states, Predicate<BlockState> filter) {
        if (!states.maybeHas(filter)) return false;
        boolean[] found = {false};
        states.count((state, n) -> found[0] |= n > 0 && filter.test(state));
        return found[0];
    }

    /**
     * The blocks of a section in one of the {@code wanted} states, in the order of their places ({@code y << 8 | z << 4 | x}).
     * Places already passed may be written meanwhile, with states new to the section too.
     */
    public static final class Search {
        /** Room for the numbers of a section's own palette; the registry's share it, and are asked about again. */
        private static final int MARKS = 4096;

        private final Palette<BlockState> palette;
        private final Set<BlockState> wanted;
        private final long[] words;
        private final int bits, perWord;
        private final long[] marks = new long[MARKS / 64];
        private final boolean registry, none;

        public Search(PalettedContainer<BlockState> states, Set<BlockState> wanted) {
            var data = states.data;
            this.wanted = wanted;
            palette = data.palette();
            words = data.storage().getRaw();
            bits = data.storage().getBits();
            perWord = bits == 0 ? BLOCKS : 64 / bits;
            registry = palette instanceof GlobalPalette;
            boolean any = registry;
            // the registry's numbers are read anew each time: a client's change when it joins a server
            if (registry) for (BlockState s : wanted) mark(Block.BLOCK_STATE_REGISTRY.getId(s));
            else for (int id = 0; id < palette.getSize(); id++) {
                if (!wanted.contains(palette.valueFor(id))) continue;
                mark(id);
                any = true;
            }
            none = !any;
        }

        private void mark(int id) {
            marks[id % MARKS >> 6] |= 1L << id;
        }

        private boolean wants(int id) {
            return (marks[id % MARKS >> 6] >>> id & 1) != 0 && (!registry || wanted.contains(palette.valueFor(id)));
        }

        /** The first place from {@code from} on; -1: no more. */
        public int next(int from) {
            if (none || from >= BLOCKS) return -1;
            if (bits == 0) return from;
            long mask = (1L << bits) - 1;
            for (int at = from, w = from / perWord; w < words.length; w++) {
                long word = words[w] >>> (at - w * perWord) * bits;
                for (int end = Math.min(BLOCKS, (w + 1) * perWord); at < end; at++, word >>>= bits) if (wants((int) (word & mask))) return at;
            }
            return -1;
        }
    }
}
