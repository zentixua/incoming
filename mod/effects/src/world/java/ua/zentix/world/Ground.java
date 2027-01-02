package ua.zentix.world;

import com.mojang.serialization.Codec;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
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

/** The blocks of one chunk as they stood when they were copied, from memory or from the save. Never changes. Any thread. */
final class Ground {
    private static final Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    /** The world's lowest section. */
    final int low;
    /** From the lowest up; null: air. */
    private final Section[] sections;

    private Ground(int low, Section[] sections) {
        this.low = low;
        this.sections = sections;
    }

    /** A chunk in memory. Server thread. */
    static Ground of(Names names, LevelChunk chunk) {
        LevelChunkSection[] all = chunk.getSections();
        Section[] s = new Section[all.length];
        for (int i = 0; i < s.length; i++) if (!all[i].hasOnlyAir()) s[i] = Section.of(names, all[i].getStates().copy());
        return new Ground(chunk.getMinSection(), s);
    }

    /**
     * A chunk as it was saved, already brought to the game's version. A block whose mod is gone is air, as the game would have it.
     *
     * @return null: it cannot be read, and is not known
     */
    static @Nullable Ground of(Names names, int low, int count, CompoundTag saved) {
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
        return new Ground(low, s);
    }

    /** The number of what stands there, 0 for air and for what is outside the world. */
    int at(int x, int y, int z) {
        int i = (y >> 4) - low;
        Section s = i < 0 || i >= sections.length ? null : sections[i];
        return s == null ? 0 : s.at(x & 15 | (z & 15) << 4 | (y & 15) << 8);
    }

    /** Whether that section of the world is air for sure. */
    boolean empty(int section) {
        int i = section - low;
        return i < 0 || i >= sections.length || sections[i] == null;
    }

    int count() {
        return sections.length;
    }

    void write(DataOutput to) throws IOException {
        to.writeByte(low);
        to.writeByte(sections.length);
        for (Section s : sections) {
            to.writeBoolean(s != null);
            if (s != null) s.write(to);
        }
    }

    static Ground read(Names names, DataInput from) throws IOException {
        int low = from.readByte();
        Section[] s = new Section[from.readUnsignedByte()];
        for (int i = 0; i < s.length; i++) if (from.readBoolean()) s[i] = Section.read(names, from);
        return new Ground(low, s);
    }
}
