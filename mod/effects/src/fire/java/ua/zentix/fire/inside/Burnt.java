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
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.fire.law.Cell;
import ua.zentix.fire.law.Stuff;

/** What fire left in a chunk and what burns in it, saved with it. Only blocks the fire touched: twelve bytes each. */
public final class Burnt {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    static final Supplier<AttachmentType<Burnt>> TYPE = ATTACHMENTS.register("burnt", () -> AttachmentType.builder(() -> new Burnt()).serialize(new Nbt()).build());

    /** One that was read: its cells, and the cause each number of theirs names. */
    record Read(List<Cell.Saved> cells, List<Cause> causes) {}

    /** The law's own cells, as they are when the chunk is saved. */
    final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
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
            for (int i = 0; i + 2 < a.length; i += 3) {
                int p = a[i], q = a[i + 1], r = a[i + 2], stuff = p >>> 20 & 15;
                if (stuff >= stuffs.length) continue;
                cells.add(new Cell.Saved(p & 15, (p >> 8 & 4095) - 2048, p >> 4 & 15, stuffs[stuff], (p >> 24 & 1) != 0, stages[p >> 25 & 3],
                        part(q), part(q >> 8), part(q >> 16), part(q >> 24), part(r), part(r >> 8), r >>> 16));
            }
            Burnt b = new Burnt();
            b.read = new Read(cells, causes);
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
            if (cells.isEmpty()) return null;
            List<Cause> from = b.read != null ? b.read.causes : b.causes, causes = new ArrayList<>();
            int[] a = new int[cells.size() * 3];
            int i = 0;
            for (Cell.Saved c : cells) {
                Cause cause = c.by() < from.size() ? from.get(c.by()) : null;
                int by = causes.indexOf(cause);
                if (by < 0) {
                    by = causes.size();
                    causes.add(cause);
                }
                a[i++] = c.x() & 15 | (c.z() & 15) << 4 | (c.y() + 2048 & 4095) << 8 | c.stuff().ordinal() << 20 | (c.alive() ? 1 << 24 : 0) | c.stage().ordinal() << 25;
                a[i++] = part(c.heat()) | part(c.fuel()) << 8 | part(c.charred()) << 16 | part(c.soot()) << 24;
                a[i++] = part(c.wet()) | part(c.ember()) << 8 | Math.min(by, 0xFFFF) << 16;
            }
            ListTag list = new ListTag();
            for (Cause c : causes) list.add(c == null ? new CompoundTag() : Cause.CODEC.encodeStart(ops, c).getOrThrow());
            CompoundTag tag = new CompoundTag();
            tag.putIntArray("cells", a);
            tag.put("causes", list);
            return tag;
        }

        private static int part(float v) {
            return Math.round(Math.clamp(v, 0, 1) * 255);
        }

        private static float part(int v) {
            return (v & 255) / 255f;
        }
    }
}
