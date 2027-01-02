package ua.zentix.world;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import ua.zentix.laws.core.Ground;
import ua.zentix.laws.core.Line;

/**
 * A chunk as it stood when it was handed over, where no save knew it so yet: its blocks and what they kept. The world's thread gives copies, and who first asks for the bytes, the log's thread, makes them.
 */
final class Whole implements Line.Whole {
    private Ground blocks;
    private List<CompoundTag> holds;
    private byte[] bytes;

    Whole(Ground blocks, List<CompoundTag> holds) {
        this.blocks = blocks;
        this.holds = holds;
    }

    @Override
    public synchronized byte[] bytes() {
        if (bytes != null) return bytes;
        var out = new ByteArrayOutputStream();
        try {
            var to = new DataOutputStream(out);
            Ground.write(to, blocks);
            CompoundTag tag = new CompoundTag();
            ListTag list = new ListTag();
            list.addAll(holds);
            tag.put("block_entities", list);
            NbtIo.write(tag, to);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        blocks = null;
        holds = null;
        return bytes = out.toByteArray();
    }

    record Read(Ground blocks, ListTag holds) {}

    static Read read(byte[] whole) {
        var from = new DataInputStream(new ByteArrayInputStream(whole));
        try {
            Ground g = Ground.read(from);
            return new Read(g, NbtIo.read(from).getList("block_entities", Tag.TAG_COMPOUND));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
