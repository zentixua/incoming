package ua.zentix.world;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jetbrains.annotations.Nullable;

/**
 * Brings a saved chunk to a later state before the game reads it: no block is placed, so nothing beside it reacts, and no other chunk is asked. Heights and light are worked out again by the game, as for any
 * chunk saved without them. Any thread; the data of the game's present version.
 */
final class Forward {
    private static final Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    private Forward() {}

    /**
     * @param whole all its blocks as they once stood, later than this save; null: the save is the beginning
     * @param puts  what was done since, in order
     * @return the same if there is nothing to do, else another: the one given is left as it is
     */
    static CompoundTag of(CompoundTag saved, Names names, Whole.@Nullable Read whole, List<Put> puts) {
        if (whole == null && puts.isEmpty()) return saved;
        CompoundTag chunk = saved.copy();
        if (whole != null) all(chunk, names, whole);
        Map<BlockPos, Put> last = new HashMap<>();
        for (Put p : puts) last.put(new BlockPos(p.x(), p.y(), p.z()), p);
        blocks(chunk, names, last);
        holds(chunk, last);
        chunk.remove("Heightmaps");
        chunk.putBoolean("isLightOn", false);
        return chunk;
    }

    private static void all(CompoundTag chunk, Names names, Whole.Read whole) {
        ListTag list = chunk.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag s = list.getCompound(i);
            int y = s.getByte("Y");
            if (y < whole.blocks().low() || y >= whole.blocks().high()) continue;
            var states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            if (!whole.blocks().empty(y)) for (int k = 0; k < 4096; k++) states.getAndSetUnchecked(k & 15, k >> 8, k >> 4 & 15, names.state(whole.blocks().at(k & 15, (y << 4) + (k >> 8), k >> 4 & 15)));
            s.put("block_states", STATES.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
        }
        chunk.put("block_entities", whole.holds().copy());
    }

    private static void blocks(CompoundTag chunk, Names names, Map<BlockPos, Put> puts) {
        ListTag list = chunk.getList("sections", Tag.TAG_COMPOUND);
        Map<Integer, CompoundTag> sections = new HashMap<>();
        for (int i = 0; i < list.size(); i++) sections.put((int) list.getCompound(i).getByte("Y"), list.getCompound(i));
        Map<Integer, PalettedContainer<BlockState>> changed = new HashMap<>();
        puts.forEach((at, p) -> changed.computeIfAbsent(at.getY() >> 4, y -> {
            CompoundTag s = sections.get(y);
            return s != null && s.contains("block_states", Tag.TAG_COMPOUND) ? STATES.parse(NbtOps.INSTANCE, s.getCompound("block_states")).getOrThrow()
                    : new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        }).getAndSetUnchecked(at.getX() & 15, at.getY() & 15, at.getZ() & 15, names.state(p.number())));
        changed.forEach((y, states) -> {
            CompoundTag s = sections.get(y);
            if (s == null) {
                s = new CompoundTag();
                s.putByte("Y", y.byteValue());
                list.add(s);
            }
            s.put("block_states", STATES.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
        });
        chunk.put("sections", list);
    }

    private static void holds(CompoundTag chunk, Map<BlockPos, Put> puts) {
        ListTag old = chunk.getList("block_entities", Tag.TAG_COMPOUND), now = new ListTag();
        Set<BlockPos> put = new HashSet<>(puts.keySet());
        for (int i = 0; i < old.size(); i++) {
            CompoundTag one = old.getCompound(i);
            if (!put.contains(new BlockPos(one.getInt("x"), one.getInt("y"), one.getInt("z")))) now.add(one);
        }
        puts.forEach((at, p) -> {
            if (p.holds() == null) return;
            CompoundTag one = p.holds().copy();
            one.putInt("x", at.getX());
            one.putInt("y", at.getY());
            one.putInt("z", at.getZ());
            one.putBoolean("keepPacked", false);
            now.add(one);
        });
        chunk.put("block_entities", now);
    }
}
