package ua.zentix.fire.inside;

import com.mojang.serialization.DynamicOps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.fire.law.Cell;
import ua.zentix.fire.law.Halls;
import ua.zentix.fire.law.Stuff;

/** What fire left in a chunk and what burns in it, saved with it. Only blocks the fire touched: twelve bytes each, and forty more for one that is warm. */
public final class Burnt {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    static final Supplier<AttachmentType<Burnt>> TYPE = ATTACHMENTS.register("burnt", () -> AttachmentType.builder(() -> new Burnt()).serialize(new Nbt()).build());

    /** One that was read: its cells, and the cause each number of theirs names. */
    record Read(List<Cell.Saved> cells, List<Cause> causes, List<Halls.Air> airs) {}

    /** The law's own cells, as they are when the chunk is saved. */
    final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    /** The air of rooms whose first place is in this chunk, as of the last step; {@code by} is the field's number. */
    List<Halls.Air> airs = List.of();
    /** Who is behind them: the numbers of the field. */
    List<Cause> causes = List.of();
    /** Read from the save and not yet given to the law. */
    @Nullable Read read;

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
    }

    private static final class Nbt implements IAttachmentSerializer<CompoundTag, Burnt> {
        @Override
        public Burnt read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            DynamicOps<Tag> ops = provider.createSerializationContext(NbtOps.INSTANCE);
            List<Cause> causes = new ArrayList<>();
            // one that does not read any more is nobody's fire: numbers behind it must not move
            for (Tag c : tag.getList("causes", Tag.TAG_COMPOUND)) causes.add(Cause.CODEC.parse(ops, c).result().orElse(null));
            int[] a = tag.getIntArray("cells");
            List<Cell.Saved> cells = new ArrayList<>(a.length / 3);
            Stuff[] stuffs = Stuff.values();
            Cell.Stage[] stages = Cell.Stage.values();
            // of a cell what does not fit into twelve bytes: one that is warm or burns has ten numbers, in the order of the cells
            long[] warm = tag.getLongArray("warm");
            int next = 0;
            for (int i = 0; i + 2 < a.length; i += 3) {
                int p = a[i], q = a[i + 1], r = a[i + 2], stuff = p >>> 20 & 15, at = (p & 1 << 27) != 0 ? next : -1;
                if (at >= 0) next += WARM;
                if (stuff >= stuffs.length) continue;
                if (at >= 0 && next <= warm.length && sound(warm, at)) {
                    cells.add(new Cell.Saved(p & 15, (p >> 8 & 4095) - 2048, p >> 4 & 15, stuffs[stuff], (p >> 24 & 1) != 0, stages[p >> 25 & 3], two(warm[at], 0), two(warm[at], 1),
                            two(warm[at + 1], 0), two(warm[at + 1], 1), two(warm[at + 2], 0), two(warm[at + 2], 1), r >>> 16, two(warm[at + 3], 0), two(warm[at + 3], 1), two(warm[at + 4], 0), two(warm[at + 4], 1)));
                    continue;
                }
                cells.add(new Cell.Saved(p & 15, (p >> 8 & 4095) - 2048, p >> 4 & 15, stuffs[stuff], (p >> 24 & 1) != 0, stages[p >> 25 & 3],
                        part(q), part(q >> 8), part(q >> 16), part(q >> 24), part(r), part(r >> 8), r >>> 16));
            }
            Burnt b = new Burnt();
            List<Halls.Air> airs = new ArrayList<>();
            for (Tag t : tag.getList("airs", Tag.TAG_COMPOUND)) {
                CompoundTag air = (CompoundTag) t;
                long[] l = air.getLongArray("holds");
                double[] holds = new double[l.length];
                for (int i = 0; i < l.length; i++) holds[i] = Double.longBitsToDouble(l[i]);
                Halls.Air was = new Halls.Air(air.getLong("first"), air.getInt("size"), holds);
                if (was.sound()) airs.add(was);
            }
            b.read = new Read(cells, causes, airs);
            return b;
        }

        @Override
        public @Nullable CompoundTag write(Burnt b, HolderLookup.Provider provider) {
            // the law may be at work on them (Beside): each number is then of before or after its step, and what else the step did is told of soon and saved again. One that leaves for good is
            // taken back first (Field.unloaded, finishOut). Waiting for it here would stop a large fire at every chunk that is saved
            DynamicOps<Tag> ops = provider.createSerializationContext(NbtOps.INSTANCE);
            List<Cell.Saved> cells = b.read != null ? b.read.cells : b.cells.values().stream()
                    // fuel put out where the chunk could not be changed just then
                    .filter(c -> c.stuff != Stuff.POOL || c.stage() == Cell.Stage.BURNS).map(Cell::saved).toList();
            List<Halls.Air> airs = b.read != null ? b.read.airs : b.airs;
            if (cells.isEmpty() && airs.isEmpty()) return null;
            List<Cause> from = b.read != null ? b.read.causes : b.causes, causes = new ArrayList<>();
            int[] a = new int[cells.size() * 3];
            LongArrayList warm = new LongArrayList();
            int i = 0;
            for (Cell.Saved c : cells) {
                boolean all = c.stage() == Cell.Stage.BURNS || c.heat() > .05 || c.deep() > 5 || c.coals() != 0;
                Cause cause = c.by() < from.size() ? from.get(c.by()) : null;
                int by = causes.indexOf(cause);
                if (by < 0) {
                    by = causes.size();
                    causes.add(cause);
                }
                a[i++] = c.x() & 15 | (c.z() & 15) << 4 | (c.y() + 2048 & 4095) << 8 | c.stuff().ordinal() << 20 | (c.alive() ? 1 << 24 : 0) | c.stage().ordinal() << 25 | (all ? 1 << 27 : 0);
                if (all) {
                    warm.add(two(c.heat(), c.fuel()));
                    warm.add(two(c.charred(), c.soot()));
                    warm.add(two(c.wet(), c.ember()));
                    warm.add(two(c.cover(), c.outer()));
                    warm.add(two(c.deep(), c.coals()));
                }
                a[i++] = part(c.heat()) | part(c.fuel()) << 8 | part(c.charred()) << 16 | part(c.soot()) << 24;
                a[i++] = part(c.wet()) | part(c.ember()) << 8 | Math.min(by, 0xFFFF) << 16;
            }
            List<Halls.Air> named = new ArrayList<>();
            for (Halls.Air air : airs) {
                int by = air.by();
                if (b.read == null && by >= 0) {
                    Cause cause = by < from.size() ? from.get(by) : null;
                    by = causes.indexOf(cause);
                    if (by < 0) {
                        by = causes.size();
                        causes.add(cause);
                    }
                }
                named.add(air.by(by));
            }
            airs = named;
            ListTag list = new ListTag();
            for (Cause c : causes) list.add(c == null ? new CompoundTag() : Cause.CODEC.encodeStart(ops, c).getOrThrow());
            CompoundTag tag = new CompoundTag();
            tag.putIntArray("cells", a);
            tag.put("causes", list);
            if (!warm.isEmpty()) tag.putLongArray("warm", warm.toLongArray());
            if (!airs.isEmpty()) {
                ListTag l = new ListTag();
                for (Halls.Air air : airs) {
                    CompoundTag t = new CompoundTag();
                    t.putLong("first", air.first());
                    t.putInt("size", air.size());
                    long[] holds = new long[air.holds().length];
                    for (int k = 0; k < holds.length; k++) holds[k] = Double.doubleToRawLongBits(air.holds()[k]);
                    t.putLongArray("holds", holds);
                    l.add(t);
                }
                tag.put("airs", l);
            }
            return tag;
        }

        private static final int WARM = 5;

        private static long two(float a, float b) {
            return (long) Float.floatToRawIntBits(a) << 32 | Float.floatToRawIntBits(b) & 0xFFFFFFFFL;
        }

        private static boolean sound(long[] warm, int at) {
        for (int i = at; i < at + WARM; i++) if (!Float.isFinite(two(warm[i], 0)) || !Float.isFinite(two(warm[i], 1))) return false;
        return true;
    }

    private static float two(long l, int which) {
            return Float.intBitsToFloat((int) (which == 0 ? l >> 32 : l));
        }

        private static int part(float v) {
            return Math.round(Math.clamp(v, 0, 1) * 255);
        }

        private static float part(int v) {
            return (v & 255) / 255f;
        }
    }
}
