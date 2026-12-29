package ua.zentix.incoming.client.replay;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.network.FriendlyByteBuf;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

/**
 * What the far land of a recording was at each of its ticks. While Flashback records, every 16×16×16 section Voxy overwrites is written into the recording beside its packets, as it
 * was and as it became ({@link FarRecorder}); here they are read back and answer what a section held at a tick. The action's name ends in {@code optional}: Flashback itself passes
 * over such an action where nobody knows it, so the recording opens without the mod too.
 * <p>
 * Voxels are Voxy's own numbers (light, biome, block); what its block and biome numbers mean goes into the recording at their first use, since a database made anew counts otherwise.
 */
final class FarPast {
    static final String ACTION = "incoming:far_land_optional";
    static final int VOXELS = 4096;
    /** Changes, and which of the hidden ones came to be seen. */
    private static final int CHANGES = 2, SHOWN = 3;
    /** Sections of one action: they are packed and unpacked together. */
    static final int TOGETHER = 48;

    /** A section overwritten: {@code before} is null where the recording already holds it; {@code number}: in the order made; {@code hidden}: the player does not see it
     * yet ({@link #shown}). Both as {@link #pack} made them. */
    record Change(int x, int y, int z, byte[] before, byte[] after, int number, boolean hidden) {}

    /** Meanings of the numbers first used in an action. */
    record Names(Int2ObjectMap<String> blocks, Int2ObjectMap<String> biomes) {
        Names() {
            this(new Int2ObjectOpenHashMap<>(), new Int2ObjectOpenHashMap<>());
        }
    }

    // ---- one section

    /** Its different voxels, then one of them for each place; the low bytes of the places apart from the high ones. */
    static byte[] pack(long[] voxels) {
        Long2IntOpenHashMap numbers = new Long2IntOpenHashMap();
        numbers.defaultReturnValue(-1);
        LongArrayList palette = new LongArrayList();
        short[] at = new short[VOXELS];
        long last = 0;
        int number = -1;
        for (int i = 0; i < VOXELS; i++) {
            if (number < 0 || voxels[i] != last) {
                last = voxels[i];
                number = numbers.get(last);
                if (number < 0) {
                    numbers.put(last, number = palette.size());
                    palette.add(last);
                }
            }
            at[i] = (short) number;
        }
        int n = palette.size(), planes = n == 1 ? 0 : n <= 256 ? 1 : 2;
        byte[] out = new byte[2 + n * Long.BYTES + planes * VOXELS];
        ByteBuf b = Unpooled.wrappedBuffer(out).writerIndex(0);
        b.writeShort(n);
        for (int i = 0; i < n; i++) b.writeLong(palette.getLong(i));
        for (int p = 0; p < planes; p++) for (int i = 0; i < VOXELS; i++) b.writeByte(at[i] >> 8 * p);
        return out;
    }

    /** Reads one section where {@code b} stands. */
    static long[] unpack(ByteBuf b) {
        int n = b.readUnsignedShort();
        if (n == 0 || n > VOXELS) throw new IllegalArgumentException("far section of " + n + " voxel kinds");
        long[] palette = new long[n], out = new long[VOXELS];
        for (int i = 0; i < n; i++) palette[i] = b.readLong();
        int from = b.readerIndex(), planes = n == 1 ? 0 : n <= 256 ? 1 : 2;
        for (int i = 0; i < VOXELS; i++) {
            int number = planes == 0 ? 0 : b.getUnsignedByte(from + i);
            if (planes == 2) number |= b.getUnsignedByte(from + VOXELS + i) << 8;
            out[i] = palette[number];
        }
        b.skipBytes(planes * VOXELS);
        return out;
    }

    // ---- an action

    /** @param journal one recording session of one player: numbers mean the same within it */
    static byte[] write(long journal, String dimension, Names names, List<Change> changes) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeByte(CHANGES);
        b.writeLong(journal);
        b.writeUtf(dimension);
        write(b, names.blocks);
        write(b, names.biomes);
        b.writeVarInt(changes.size());
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        int length = 0;
        try (DeflaterOutputStream out = new DeflaterOutputStream(packed, deflater)) {
            for (Change c : changes) {
                b.writeVarInt(c.x);
                b.writeVarInt(c.y);
                b.writeVarInt(c.z);
                b.writeBoolean(c.before != null);
                b.writeVarInt(c.number);
                b.writeBoolean(c.hidden);
                if (c.before != null) {
                    out.write(c.before);
                    length += c.before.length;
                }
                out.write(c.after);
                length += c.after.length;
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            deflater.end();
        }
        b.writeVarInt(length);
        b.writeBytes(packed.toByteArray());
        byte[] bytes = new byte[b.readableBytes()];
        b.readBytes(bytes);
        return bytes;
    }

    /** From this tick on the hidden changes of these numbers are seen. One of which it is never said was not seen in the recording. */
    static byte[] shown(long journal, IntArrayList hidden) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeByte(SHOWN);
        b.writeLong(journal);
        b.writeVarInt(hidden.size());
        for (int i = 0; i < hidden.size(); i++) b.writeVarInt(hidden.getInt(i));
        byte[] bytes = new byte[b.readableBytes()];
        b.readBytes(bytes);
        return bytes;
    }

    private static void write(FriendlyByteBuf b, Int2ObjectMap<String> names) {
        b.writeVarInt(names.size());
        names.int2ObjectEntrySet().forEach(e -> {
            b.writeVarInt(e.getIntKey());
            b.writeUtf(e.getValue());
        });
    }

    private static void read(FriendlyByteBuf b, Int2ObjectMap<String> into) {
        for (int n = b.readVarInt(); n > 0; n--) into.put(b.readVarInt(), b.readUtf());
    }

    /** One action read: the sections stay packed, in the file, until they are wanted. */
    private record Frame(Names names, FarFile.Piece packed, int length) {
        long[][] states(byte[] bytes) {
            Inflater inflater = new Inflater();
            try {
                inflater.setInput(bytes);
                byte[] raw = new byte[length];
                for (int n = 0; n < length; ) {
                    int got = inflater.inflate(raw, n, length - n);
                    if (got == 0) throw new IllegalArgumentException("far land cut short");
                    n += got;
                }
                List<long[]> all = new ArrayList<>();
                for (ByteBuf b = Unpooled.wrappedBuffer(raw); b.isReadable(); ) all.add(unpack(b));
                return all.toArray(long[][]::new);
            } catch (DataFormatException e) {
                throw new IllegalArgumentException(e);
            } finally {
                inflater.end();
            }
        }
    }

    // ---- the recording

    /** Names by the journal they belong to: two recordings may be joined into one. */
    private final Map<Long, Names> journals = new HashMap<>();
    private final Map<Long, Int2ObjectMap<Hidden>> hidden = new HashMap<>();
    private final Map<Long, Integer> began = new HashMap<>();
    private final List<Frame> frames = new ArrayList<>();
    private final Map<String, Land> lands = new HashMap<>();
    private final FarFile file;
    private long bytes;

    FarPast(FarFile file) {
        this.file = file;
    }

    /** A change not seen yet, and where its state lies. */
    private record Hidden(Land land, long section, int frame, int number, int order) {}

    /** The land of one dimension. */
    final class Land {
        /** By section, its states in order of time: tick, frame and number in the frame ({@link #state}). The first holds from the beginning. */
        private final Long2ObjectOpenHashMap<LongArrayList> states = new Long2ObjectOpenHashMap<>();
        /** The number of the last change shown of a section, within its journal. */
        private final Long2IntOpenHashMap newest = new Long2IntOpenHashMap();
        private final Long2ObjectOpenHashMap<Long> journal = new Long2ObjectOpenHashMap<>();
        /** Every change in order of time. */
        private final IntArrayList ticks = new IntArrayList();
        private final LongArrayList changed = new LongArrayList();

        /** Shown later than a newer one, a change is no longer to be seen. */
        private void change(int tick, long section, int frame, int number, int order) {
            if (newest.get(section) > order) return;
            newest.put(section, order);
            states.computeIfAbsent(section, k -> new LongArrayList()).add(state(tick, frame, number));
            ticks.add(tick);
            changed.add(section);
        }

        /** What the section held at {@code tick}: a number for {@link #tick} and {@link #read}. */
        long at(long section, int tick) {
            LongArrayList all = states.get(section);
            int low = 0, high = all.size() - 1;
            while (low < high) {
                int mid = low + high + 1 >>> 1;
                if (tickOf(all.getLong(mid)) <= tick) low = mid;
                else high = mid - 1;
            }
            return all.getLong(low);
        }

        LongOpenHashSet sections() {
            return new LongOpenHashSet(states.keySet());
        }

        /** Sections changed after one of these ticks and not after the other. */
        LongOpenHashSet between(int a, int b) {
            LongOpenHashSet out = new LongOpenHashSet();
            for (int i = after(Math.min(a, b)), to = after(Math.max(a, b)); i < to; i++) out.add(changed.getLong(i));
            return out;
        }

        private int after(int tick) {
            int low = 0, high = ticks.size();
            while (low < high) {
                int mid = low + high >>> 1;
                if (ticks.getInt(mid) <= tick) low = mid + 1;
                else high = mid;
            }
            return low;
        }
    }

    private static long state(int tick, int frame, int number) {
        return (long) tick << 32 | (long) frame << 8 | number;
    }

    private static int tickOf(long state) {
        return (int) (state >> 32);
    }

    static int frame(long state) {
        return (int) state >>> 8;
    }

    static int number(long state) {
        return (int) state & 0xFF;
    }

    /** An action of the recording, in order of time. {@code segment}: the tick its part of the recording begins with. */
    void add(int tick, int segment, byte[] action) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.wrappedBuffer(action));
        int kind = b.readUnsignedByte();
        if (kind != CHANGES && kind != SHOWN || frames.size() >= 1 << 24) return;
        long journal = b.readLong();
        Int2ObjectMap<Hidden> hidden = this.hidden.computeIfAbsent(journal, k -> new Int2ObjectOpenHashMap<>());
        if (kind == SHOWN) {
            for (int n = b.readVarInt(); n > 0; n--) if (hidden.remove(b.readVarInt()) instanceof Hidden h) h.land.change(tick, h.section, h.frame, h.number, h.order);
            return;
        }
        Land land = lands.computeIfAbsent(b.readUtf(), k -> new Land());
        Names names = journals.computeIfAbsent(journal, k -> new Names());
        int start = began.computeIfAbsent(journal, k -> segment);
        read(b, names.blocks);
        read(b, names.biomes);
        int frame = frames.size(), number = 0;
        for (int n = b.readVarInt(); n > 0; n--) {
            long at = key(b.readVarInt(), b.readVarInt(), b.readVarInt());
            boolean before = b.readBoolean();
            int order = b.readVarInt();
            boolean unseen = b.readBoolean();
            if (!(land.journal.get(at) instanceof Long j && j == journal)) land.newest.remove(at);
            if (before) {
                LongArrayList states = land.states.computeIfAbsent(at, k -> new LongArrayList());
                // the first state of a section is what it always was; of a joined recording, what it was when that one began
                boolean own = land.journal.get(at) instanceof Long j && j == journal;
                int from = states.isEmpty() ? Integer.MIN_VALUE : Math.max(tickOf(states.getLong(states.size() - 1)), own ? tick - 1 : start);
                states.add(state(from, frame, number++));
            }
            land.journal.put(at, (Long) journal);
            if (unseen) hidden.put(order, new Hidden(land, at, frame, number++, order));
            else land.change(tick, at, frame, number++, order);
        }
        int length = b.readVarInt();
        byte[] packed = new byte[b.readableBytes()];
        b.readBytes(packed);
        frames.add(new Frame(names, file.put(packed, null), length));
        bytes += action.length;
    }

    static long key(int x, int y, int z) {
        return net.minecraft.core.SectionPos.asLong(x, y, z);
    }

    Land land(String dimension) {
        return lands.get(dimension);
    }

    /** All sections of a frame, and what their numbers mean. */
    long[][] read(int frame) {
        Frame f = frames.get(frame);
        return f.states(file.read(f.packed));
    }

    Names names(int frame) {
        return frames.get(frame).names;
    }

    boolean isEmpty() {
        return lands.isEmpty();
    }

    void close() {
        file.close();
    }

    @Override
    public String toString() {
        int sections = 0;
        for (Land land : lands.values()) sections += land.states.size();
        return sections + " far sections changed, " + (bytes >> 10) + " KB in the recording";
    }
}
