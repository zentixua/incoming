package ua.zentix.world;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A number for each state of a block that the engine has met in this world, the same for as long as the save lives: the game's own numbers change with the mods installed. 0 is every air.
 * {@link #sure} before anything that names a number is sure itself. Any thread.
 */
final class Names implements AutoCloseable {
    private final Ledger file;
    /** By number; a block whose mod is gone is air, as the game has it. */
    private volatile BlockState[] states;
    private int count;
    /** By the game's number of this run: ours, or -1. */
    private volatile int[] numbers = new int[Block.BLOCK_STATE_REGISTRY.size()];

    Names(Path at, DataFixer fixer) {
        Arrays.fill(numbers, -1);
        file = new Ledger(at);
        int now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        List<BlockState> all = new ArrayList<>(List.of(Blocks.AIR.defaultBlockState()));
        for (CompoundTag tag : file.found()) {
            int version = tag.getInt("DataVersion");
            if (version != now) tag = (CompoundTag) fixer.update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, tag), version, now).getValue();
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
            int game = Block.BLOCK_STATE_REGISTRY.getId(state);
            // two old names may have become one block: the first number stands for both
            if (!state.isAir() && numbers[game] < 0) numbers[game] = all.size();
            all.add(state);
        }
        states = all.toArray(BlockState[]::new);
        count = states.length;
    }

    int of(BlockState state) {
        if (state.isAir()) return 0;
        int n = numbers[Block.BLOCK_STATE_REGISTRY.getId(state)];
        return n >= 0 ? n : add(state);
    }

    BlockState state(int number) {
        return states[number];
    }

    private synchronized int add(BlockState state) {
        int game = Block.BLOCK_STATE_REGISTRY.getId(state);
        if (numbers[game] >= 0) return numbers[game];
        BlockState same = same(state);
        if (same != state) {
            int n = of(same);
            number(game, n);
            return n;
        }
        file.add(NbtUtils.addCurrentDataVersion(NbtUtils.writeBlockState(state)));
        int n = count++;
        BlockState[] all = n == states.length ? Arrays.copyOf(states, n * 2) : states;
        all[n] = state;
        states = all;
        // the state is there before its number is
        number(game, n);
        return n;
    }

    private void number(int game, int n) {
        int[] more = numbers.clone();
        more[game] = n;
        numbers = more;
    }

    /** How far a leaf is from its wood the game works out by itself, over and over as a tree loses blocks: it says nothing of the leaf, and told as a change it would be somebody's doing. */
    private static BlockState same(BlockState state) {
        return state.hasProperty(BlockStateProperties.DISTANCE) ? state.setValue(BlockStateProperties.DISTANCE, BlockStateProperties.MAX_DISTANCE) : state;
    }

    void sure() {
        file.sure();
    }

    @Override
    public void close() {
        file.close();
    }
}
