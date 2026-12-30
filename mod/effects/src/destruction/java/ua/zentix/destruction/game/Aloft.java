package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
 * crashed or was killed in the middle of a fall finds them when the chunk is read again, and they lie down below where they stood. So are the places a fall
 * that still goes on has emptied: what was held by them and hangs comes down then.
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
    /** By fall: places it has changed here, and what stood there before it, air where only its rubble lies. Whoever was held by them may still stand when the server goes down, and comes down after it is up again. */
    private final Int2ObjectOpenHashMap<Long2ObjectOpenHashMap<BlockState>> holes = new Int2ObjectOpenHashMap<>();
    /** Those of a fall that an earlier run did not end. */
    private Long2ObjectOpenHashMap<BlockState> cut = new Long2ObjectOpenHashMap<>();
    /** What the world allowed the last fall here. */
    private WorldRules rules = WorldRules.ALL;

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

    static void hole(ServerLevel level, long run, int fall, long at, BlockState was, WorldRules rules) {
        LevelChunk c = level.getChunkSource().getChunkNow(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4);
        if (c == null) return;
        Aloft a = c.getData(TYPE);
        a.run = run;
        a.rules = rules;
        // rubble that leaves it later is not what stood there
        a.holes.computeIfAbsent(fall, k -> new Long2ObjectOpenHashMap<>()).putIfAbsent(at, was);
        c.setUnsaved(true);
    }

    /** The fall has ended. */
    static void over(ServerLevel level, int fall, long chunk) {
        LevelChunk c = level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
        if (c == null || !c.hasData(TYPE)) return;
        Aloft a = c.getData(TYPE);
        if (a.holes.remove(fall) == null) return;
        a.tidy(c);
    }

    private boolean waits() {
        return !left.isEmpty() || !cut.isEmpty();
    }

    private void tidy(LevelChunk c) {
        if (now.isEmpty() && holes.isEmpty() && !waits()) c.removeData(TYPE);
        c.setUnsaved(true);
    }

    /** Whether blocks of an earlier run wait to lie down here. */
    static boolean flies(LevelChunk c) {
        return c.hasData(TYPE) && !c.getData(TYPE).left.isEmpty();
    }

    static WorldRules rules(LevelChunk c) {
        return c.hasData(TYPE) ? c.getData(TYPE).rules : WorldRules.ALL;
    }

    /** Places an earlier run emptied and did not see to the end, and what stood there; asked once. */
    static Long2ObjectOpenHashMap<BlockState> cut(LevelChunk c) {
        if (!c.hasData(TYPE)) return new Long2ObjectOpenHashMap<>();
        Aloft a = c.getData(TYPE);
        Long2ObjectOpenHashMap<BlockState> at = a.cut;
        a.cut = new Long2ObjectOpenHashMap<>();
        a.tidy(c);
        return at;
    }

    static void lies(ServerLevel level, int fall, int block, long at) {
        LevelChunk c = level.getChunkSource().getChunkNow(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4);
        if (c == null || !c.hasData(TYPE)) return;
        Aloft a = c.getData(TYPE);
        if (a.now.remove((long) fall << 32 | block) == null) return;
        a.tidy(c);
    }

    /** Whether a chunk just read has blocks that a fall of an earlier run of the server left in the air. What flies in this run its fall lays itself. */
    static boolean waits(LevelChunk c, long run) {
        if (!c.hasData(TYPE)) return false;
        Aloft a = c.getData(TYPE);
        if (a.waits() && a.from == run) {
            a.left = List.of();
            a.cut = new Long2ObjectOpenHashMap<>();
            a.tidy(c);
        }
        return a.waits();
    }

    /** They lie down, lowest first; what may not or finds no room becomes an item. */
    static int lay(ServerLevel level, LevelChunk c) {
        Aloft a = c.getData(TYPE);
        List<One> all = new ArrayList<>(a.left);
        a.left = List.of();
        a.tidy(c);
        all.sort(Comparator.comparingInt(o -> o.at.getY()));
        BlockWriter writer = BlockWriter.of(level, Cause.of(Base.id("fall"), null, null, WorldRules.ALL));
        List<BlockPos> done = new ArrayList<>();
        for (One o : all) {
            BlockPos p = room(level, o.at);
            List<BlockPos> set = p == null ? List.of() : writer.set(new BlockWriter.Portion().add(p, level.getBlockState(p), o.is));
            if (set.isEmpty()) Block.popResource(level, o.at, new ItemStack(o.is.getBlock()));
            done.addAll(set);
            // rubble of that fall, no part of what is left of the building
            if (!a.cut.isEmpty()) for (BlockPos q : set) a.cut.putIfAbsent(q.asLong(), Blocks.AIR.defaultBlockState());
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
            long[] holes = tag.getLongArray("holes");
            int[] were = tag.getIntArray("were");
            for (int i = 0; i < holes.length; i++) a.cut.put(holes[i], i < were.length && were[i] >= 0 && were[i] < looks.size() ? looks.get(were[i]) : Blocks.AIR.defaultBlockState());
            if (tag.contains("rules")) a.rules = WorldRules.of(tag.getInt("rules"));
            // a block of a mod that is gone reads as air
            for (int i = 0; i < at.length && i < is.length; i++)
                if (is[i] >= 0 && is[i] < looks.size() && !looks.get(is[i]).isAir()) a.left.add(new One(BlockPos.of(at[i]), looks.get(is[i])));
            return a;
        }

        @Override
        public @Nullable CompoundTag write(Aloft a, HolderLookup.Provider provider) {
            List<One> all = new ArrayList<>(a.left);
            all.addAll(a.now.values());
            Long2ObjectOpenHashMap<BlockState> holes = new Long2ObjectOpenHashMap<>(a.cut);
            for (var h : a.holes.values()) h.forEach(holes::putIfAbsent);
            if (all.isEmpty() && holes.isEmpty()) return null;
            Map<BlockState, Integer> looks = new LinkedHashMap<>();
            long[] at = new long[all.size()];
            int[] is = new int[at.length];
            for (int i = 0; i < at.length; i++) {
                at[i] = all.get(i).at.asLong();
                is[i] = looks.computeIfAbsent(all.get(i).is, k -> looks.size());
            }
            long[] empty = holes.keySet().toLongArray();
            int[] were = new int[empty.length];
            for (int i = 0; i < empty.length; i++) were[i] = looks.computeIfAbsent(holes.get(empty[i]), k -> looks.size());
            ListTag names = new ListTag();
            looks.keySet().forEach(s -> names.add(NbtUtils.writeBlockState(s)));
            CompoundTag tag = new CompoundTag();
            tag.put("looks", names);
            tag.putLongArray("at", at);
            tag.putIntArray("is", is);
            // what an earlier run left stays its own until it lies: this one lays it at once
            tag.putLong("run", a.waits() ? a.from : a.run);
            if (!holes.isEmpty()) {
                tag.putLongArray("holes", empty);
                tag.putIntArray("were", were);
                tag.putInt("rules", a.rules.bits());
            }
            return tag;
        }
    }
}
