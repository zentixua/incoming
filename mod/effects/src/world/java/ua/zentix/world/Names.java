package ua.zentix.world;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A number for each state of a block that the engine has met in this world, the same for as long as the save lives: the game's own numbers change with the mods installed. 0 is every air.
 * Kept in a file that is only added to; {@link #sure} before anything that names a number is sure itself. Any thread.
 */
final class Names implements AutoCloseable {
    private final FileChannel file;
    /** By number; a block whose mod is gone is air, as the game has it. */
    private volatile BlockState[] states = {Blocks.AIR.defaultBlockState()};
    private volatile int count = 1;
    /** By the game's number of this run: ours, or -1. */
    private volatile int[] numbers;
    private boolean unsure;

    Names(Path at, DataFixer fixer) {
        numbers = new int[Block.BLOCK_STATE_REGISTRY.size()];
        Arrays.fill(numbers, -1);
        try {
            Files.createDirectories(at.getParent());
            byte[] all = Files.exists(at) ? Files.readAllBytes(at) : new byte[0];
            int whole = read(all, fixer);
            file = FileChannel.open(at, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            // what a cut left half written was never named by anything that is sure
            if (whole < all.length) file.truncate(whole);
            file.position(whole);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @return bytes of whole entries */
    private int read(byte[] all, DataFixer fixer) throws IOException {
        int at = 0, now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        List<BlockState> found = new ArrayList<>(List.of(states[0]));
        while (at + 8 <= all.length) {
            ByteBuffer head = ByteBuffer.wrap(all, at, 8);
            int length = head.getInt(), sum = head.getInt();
            if (length <= 0 || length > all.length - at - 8 || sum(all, at + 8, length) != sum) break;
            CompoundTag tag = NbtIo.read(new DataInputStream(new ByteArrayInputStream(all, at + 8, length)));
            int version = tag.getInt("DataVersion");
            if (version != now) tag = (CompoundTag) fixer.update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, tag), version, now).getValue();
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
            int game = Block.BLOCK_STATE_REGISTRY.getId(state);
            // two old names may have become one block: the first number stands for both
            if (!state.isAir() && numbers[game] < 0) numbers[game] = found.size();
            found.add(state);
            at += 8 + length;
        }
        states = found.toArray(BlockState[]::new);
        count = states.length;
        return at;
    }

    private static int sum(byte[] b, int from, int length) {
        CRC32 c = new CRC32();
        c.update(b, from, length);
        return (int) c.getValue();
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
        CompoundTag tag = NbtUtils.writeBlockState(state);
        NbtUtils.addCurrentDataVersion(tag);
        var out = new ByteArrayOutputStream();
        try {
            NbtIo.write(tag, new DataOutputStream(out));
            byte[] b = out.toByteArray();
            ByteBuffer entry = ByteBuffer.allocate(8 + b.length).putInt(b.length).putInt(sum(b, 0, b.length)).put(b).flip();
            while (entry.hasRemaining()) file.write(entry);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        unsure = true;
        int n = count;
        if (n == states.length) states = Arrays.copyOf(states, n * 2);
        states[n] = state;
        count = n + 1;
        // the state is there before its number is
        int[] more = numbers.clone();
        more[game] = n;
        numbers = more;
        return n;
    }

    /** All numbers given so far are on the disk when this returns. */
    synchronized void sure() {
        if (!unsure) return;
        try {
            file.force(false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        unsure = false;
    }

    @Override
    public synchronized void close() {
        sure();
        try {
            file.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
