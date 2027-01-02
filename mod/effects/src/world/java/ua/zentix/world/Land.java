package ua.zentix.world;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jetbrains.annotations.Nullable;
import ua.zentix.laws.core.Ground;

/** The blocks of one chunk as they stood when they were copied, from memory or from the save. Never changes. Any thread. */
final class Land implements Ground {
    private static final Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    private final int low;
    /** From the lowest up; null: air. */
    private final Section[] sections;

    private Land(int low, Section[] sections) {
        this.low = low;
        this.sections = sections;
    }

    /** A chunk in memory. Server thread. */
    static Land of(Names names, LevelChunk chunk) {
        LevelChunkSection[] all = chunk.getSections();
        Section[] s = new Section[all.length];
        for (int i = 0; i < s.length; i++) if (!all[i].hasOnlyAir()) s[i] = Section.of(names, all[i].getStates().copy());
        return new Land(chunk.getMinSection(), s);
    }

    /**
     * A chunk as it was saved, already brought to the game's version. A block whose mod is gone is air, as the game would have it.
     *
     * @return null: it cannot be read, and is not known
     */
    static @Nullable Land of(Names names, int low, int count, CompoundTag saved) {
        Section[] s = new Section[count];
        ListTag list = saved.getList("sections", Tag.TAG_COMPOUND);
        for (int k = 0; k < list.size(); k++) {
            CompoundTag one = list.getCompound(k);
            int i = one.getByte("Y") - low;
            if (i < 0 || i >= count || !one.contains("block_states", Tag.TAG_COMPOUND)) continue;
            var states = STATES.parse(NbtOps.INSTANCE, one.getCompound("block_states")).resultOrPartial();
            if (states.isEmpty()) return null;
            if (states.get().maybeHas(b -> !b.isAir())) s[i] = Section.of(names, states.get());
        }
        return new Land(low, s);
    }

    @Override
    public int low() {
        return low;
    }

    @Override
    public int high() {
        return low + sections.length;
    }

    @Override
    public boolean empty(int section) {
        return sections[section - low] == null;
    }

    @Override
    public int at(int x, int y, int z) {
        Section s = sections[(y >> 4) - low];
        return s == null ? 0 : s.at(x & 15 | (z & 15) << 4 | (y & 15) << 8);
    }
}
