package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/**
 * Blocks of a chunk that are in the air: gone from the world, not come to lie yet. Saved with the chunk, so with the holes they left: a server that
 * crashed or was killed in the middle of a fall finds them when the chunk is read again, and they lie down below where they stood.
 */
public final class Aloft {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    static final Supplier<AttachmentType<Aloft>> TYPE = ATTACHMENTS.register("aloft", () -> AttachmentType.builder(() -> new Aloft()).serialize(new Nbt()).build());
    /** As high over its place a block looks for room if others lie there by now. */
    private static final int UP = 32;

    private record One(BlockPos at, BlockState is) {}

    /** By fall and number in it. */
    private final Long2ObjectLinkedOpenHashMap<One> now = new Long2ObjectLinkedOpenHashMap<>();
    /** Which run of the server they fly in. */
    private long run;
    /** Read from the save. */
    private List<One> left = List.of();
    /** And the run they flew in. */
    private long from;

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
    }

    static void leaves(ServerLevel level, long run, int fall, int block, BlockPos at, BlockState is) {
        LevelChunk c = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
        if (c == null) return;
        Aloft a = c.getData(TYPE);
        a.run = run;
        a.now.put((long) fall << 32 | block, new One(at.immutable(), is));
        c.setUnsaved(true);
    }

    static void lies(ServerLevel level, int fall, int block, long at) {
        LevelChunk c = level.getChunkSource().getChunkNow(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4);
        if (c == null || !c.hasData(TYPE)) return;
        Aloft a = c.getData(TYPE);
        if (a.now.remove((long) fall << 32 | block) == null) return;
        if (a.now.isEmpty() && a.left.isEmpty()) c.removeData(TYPE);
        c.setUnsaved(true);
    }

    /** Whether a chunk just read has blocks that a fall of an earlier run of the server left in the air. What flies in this run its fall lays itself. */
    static boolean waits(LevelChunk c, long run) {
        if (!c.hasData(TYPE)) return false;
        Aloft a = c.getData(TYPE);
        if (!a.left.isEmpty() && a.from == run) {
            a.left = List.of();
            if (a.now.isEmpty()) c.removeData(TYPE);
            c.setUnsaved(true);
        }
        return !a.left.isEmpty();
    }

    /** They lie down, lowest first; what may not or finds no room becomes an item. */
    static int lay(ServerLevel level, LevelChunk c) {
        Aloft a = c.getData(TYPE);
        List<One> all = new ArrayList<>(a.left);
        a.left = List.of();
        if (a.now.isEmpty()) c.removeData(TYPE);
        c.setUnsaved(true);
        all.sort(Comparator.comparingInt(o -> o.at.getY()));
        BlockWriter writer = BlockWriter.of(level, Cause.of(Base.id("fall"), null, null, WorldRules.ALL));
        List<BlockPos> done = new ArrayList<>();
        for (One o : all) {
            BlockPos p = room(level, o.at);
            List<BlockPos> set = p == null ? List.of() : writer.set(new BlockWriter.Portion().add(p, level.getBlockState(p), o.is));
            if (set.isEmpty()) Block.popResource(level, o.at, new ItemStack(o.is.getBlock()));
            done.addAll(set);
        }
        writer.wake(done);
        return all.size();
    }

    /** For tests: as the chunk would be after it was saved and read by another run. */
    static int again(ServerLevel level, LevelChunk c) {
        if (!c.hasData(TYPE)) return 0;
        Nbt nbt = new Nbt();
        CompoundTag tag = nbt.write(c.getData(TYPE), level.registryAccess());
        if (tag == null) return 0;
        tag.putLong("run", 0);
        Aloft a = nbt.read(c, tag, level.registryAccess());
        c.setData(TYPE, a);
        return a.left.size();
    }

    private static @Nullable BlockPos room(ServerLevel level, BlockPos at) {
        BlockPos.MutableBlockPos p = at.mutable();
        for (int i = 0; i < UP && !level.getBlockState(p).canBeReplaced(); i++) p.move(0, 1, 0);
        if (level.isOutsideBuildHeight(p) || !level.getBlockState(p).canBeReplaced()) return null;
        while (p.getY() > level.getMinBuildHeight() && level.getBlockState(p.below()).canBeReplaced()) p.move(0, -1, 0);
        return p.immutable();
    }

    private static final class Nbt implements IAttachmentSerializer<CompoundTag, Aloft> {
        @Override
        public Aloft read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            List<BlockState> looks = new ArrayList<>();
            var blocks = provider.lookupOrThrow(Registries.BLOCK);
            for (Tag t : tag.getList("looks", Tag.TAG_COMPOUND)) looks.add(NbtUtils.readBlockState(blocks, (CompoundTag) t));
            long[] at = tag.getLongArray("at");
            int[] is = tag.getIntArray("is");
            Aloft a = new Aloft();
            a.from = tag.getLong("run");
            a.left = new ArrayList<>();
            // a block of a mod that is gone reads as air
            for (int i = 0; i < at.length && i < is.length; i++)
                if (is[i] >= 0 && is[i] < looks.size() && !looks.get(is[i]).isAir()) a.left.add(new One(BlockPos.of(at[i]), looks.get(is[i])));
            return a;
        }

        @Override
        public @Nullable CompoundTag write(Aloft a, HolderLookup.Provider provider) {
            List<One> all = new ArrayList<>(a.left);
            all.addAll(a.now.values());
            if (all.isEmpty()) return null;
            Map<BlockState, Integer> looks = new LinkedHashMap<>();
            long[] at = new long[all.size()];
            int[] is = new int[at.length];
            for (int i = 0; i < at.length; i++) {
                at[i] = all.get(i).at.asLong();
                is[i] = looks.computeIfAbsent(all.get(i).is, k -> looks.size());
            }
            ListTag names = new ListTag();
            looks.keySet().forEach(s -> names.add(NbtUtils.writeBlockState(s)));
            CompoundTag tag = new CompoundTag();
            tag.put("looks", names);
            tag.putLongArray("at", at);
            tag.putIntArray("is", is);
            // what an earlier run left stays its own until it lies: this one lays it at once
            tag.putLong("run", a.left.isEmpty() ? a.run : a.from);
            return tag;
        }
    }
}
