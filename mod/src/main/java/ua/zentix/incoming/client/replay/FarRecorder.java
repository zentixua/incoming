package ua.zentix.incoming.client.replay;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import me.cortex.voxy.common.voxelization.VoxelizedSection;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Keeps in a Flashback recording what Voxy's far land was. Flashback records near chunks, but of Voxy only where its database lies, and a replay opens that same database: the ruins
 * of a strike stood there before the strike. Whoever changes the far land (this mod, LOD Server Support, Voxy itself), all of it passes one method of Voxy, where a section still
 * holds what it was ({@link #changing}). A change goes into the recording at the tick it was made ({@link FarPast}). Without a recording the cost is one field read a section.
 */
public final class FarRecorder {
    /** Bytes waiting for the next tick, of a paused recording too; what is above it is not kept and shows as it is now. */
    private static final long MOST = 192L << 20;
    /** Client ticks in which a chunk Voxy never saw arrives whole: its empty sections are not air that was there. */
    private static final int ARRIVES = 100;
    private static final int KNOWN = -1;

    private static final class Scratch {
        final long[] before = new long[FarPast.VOXELS], after = new long[FarPast.VOXELS];
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);
    @Nullable
    private static volatile FarRecorder now;
    private static boolean broken;

    private final Object recorder;
    private final WorldEngine engine;
    private final String dimension;
    private final int bottom, top;
    private final long journal;
    /** Numbers whose meaning the recording has. */
    private final IntOpenHashSet blocks, biomes;
    /** What the recording last says of a section, as a hash. */
    private final Long2LongOpenHashMap last = new Long2LongOpenHashMap();
    private final Long2IntOpenHashMap seen = new Long2IntOpenHashMap();
    private List<FarPast.Change> waiting = new ArrayList<>();
    private long bytes;
    private int ticks;
    private boolean lost;

    private FarRecorder(Object recorder, WorldEngine engine, ClientLevel level, @Nullable FarRecorder before) {
        this.recorder = recorder;
        this.engine = engine;
        dimension = level.dimension().location().toString();
        bottom = level.getMinSection();
        top = level.getMaxSection();
        // the numbers of another database mean something else: a journal of its own
        boolean same = before != null && before.recorder == recorder && before.engine == engine;
        journal = same ? before.journal : UUID.randomUUID().getMostSignificantBits();
        blocks = same ? before.blocks : new IntOpenHashSet();
        biomes = same ? before.biomes : new IntOpenHashSet();
        blocks.add(0);
    }

    /** Client tick, before Flashback ends its own. */
    public static void tick(@Nullable ClientLevel level) {
        if (broken) return;
        FarRecorder r = now;
        try {
            Object recorder = level == null ? null : FlashbackReplay.recorder();
            if (recorder == null) {
                if (r != null) now = null;
                return;
            }
            WorldEngine engine = VoxyWorld.of(level);
            if (r != null && r.recorder == recorder) r.flush();
            if (engine == null) now = null;
            else if (r == null || r.recorder != recorder || r.engine != engine) now = new FarRecorder(recorder, engine, level, r);
        } catch (LinkageError | RuntimeException e) {
            off(e);
        }
    }

    public static void reset() {
        now = null;
    }

    private static void off(Throwable e) {
        broken = true;
        now = null;
        Incoming.LOG.warn("Voxy or Flashback differ from the ones the mod knows ({}): a recording shows far land as it is now, not as it was", e.toString());
    }

    /** {@code WorldUpdater.insertUpdate} is about to write this section; any thread ({@code mixin/voxy/WorldUpdaterMixin}). */
    public static void changing(Object into, Object section) {
        FarRecorder r = now;
        if (r == null || r.engine != into) return;
        try {
            r.changing((VoxelizedSection) section);
        } catch (LinkageError | RuntimeException e) {
            off(e);
        }
    }

    private void changing(VoxelizedSection s) {
        boolean known = known(s.x, s.z);
        Scratch scratch = SCRATCH.get();
        long[] before = scratch.before;
        WorldSection held = engine.acquireIfExists(0, s.x >> 1, s.y >> 1, s.z >> 1);
        if (held == null) {
            if (!known) return;
            // Voxy's own filling of what it does not have: air in daylight
            Arrays.fill(before, 15L << 56);
        } else {
            try {
                long[] all = held._unsafeGetRawDataArray();
                int from = (s.y & 1) << 14 | (s.z & 1) << 9 | (s.x & 1) << 4;
                for (int row = 0; row < 256; row++) System.arraycopy(all, from + ((row >> 4) << 10 | (row & 15) << 5), before, row << 4, 16);
            } finally {
                held.release();
            }
        }
        if (Arrays.equals(before, 0, FarPast.VOXELS, s.section, 0, FarPast.VOXELS) || !known && air(before)) return;
        long[] after = scratch.after;
        System.arraycopy(s.section, 0, after, 0, FarPast.VOXELS);
        long key = FarPast.key(s.x, s.y, s.z), was = hash(before);
        byte[] packed = FarPast.pack(after);
        synchronized (this) {
            if (bytes > MOST) {
                if (!lost) Incoming.LOG.warn("Far land changes faster than the recording takes it: some of it will show as it is now");
                lost = true;
                return;
            }
            byte[] old = last.containsKey(key) && last.get(key) == was ? null : FarPast.pack(before);
            last.put(key, hash(after));
            waiting.add(new FarPast.Change(s.x, s.y, s.z, old, packed));
            bytes += packed.length + (old == null ? 0 : old.length);
        }
    }

    /** Whether Voxy had this chunk before it began to be written just now. Its coarsest level has a voxel for each section. */
    private synchronized boolean known(int x, int z) {
        long chunk = ChunkPos.asLong(x, z);
        int since = seen.getOrDefault(chunk, Integer.MIN_VALUE);
        if (since == Integer.MIN_VALUE) {
            since = ticks;
            for (int y = bottom >> 5; y <= top - 1 >> 5 && since != KNOWN; y++) {
                WorldSection coarse = engine.acquireIfExists(WorldEngine.MAX_LOD_LAYER, x >> 5, y, z >> 5);
                if (coarse == null) continue;
                try {
                    long[] all = coarse._unsafeGetRawDataArray();
                    for (int row = 0; row < 32 && since != KNOWN; row++) if (!Mapper.isAir(all[row << 10 | (z & 31) << 5 | x & 31])) since = KNOWN;
                } finally {
                    coarse.release();
                }
            }
            seen.put(chunk, since);
        }
        return since == KNOWN || ticks - since > ARRIVES;
    }

    private static boolean air(long[] voxels) {
        for (long v : voxels) if (!Mapper.isAir(v)) return false;
        return true;
    }

    private static long hash(long[] voxels) {
        long h = 0;
        for (long v : voxels) h = (Long.rotateLeft(h, 23) ^ v) * 0x9E3779B97F4A7C15L;
        return h;
    }

    private void flush() {
        List<FarPast.Change> all;
        synchronized (this) {
            ticks++;
            if (waiting.isEmpty() || !FlashbackReplay.writes(recorder)) return;
            all = waiting;
            waiting = new ArrayList<>();
            bytes = 0;
        }
        // packed on Flashback's own writing thread, in the order given here
        FlashbackReplay.record(recorder, FarPast.ACTION, () -> {
            List<byte[]> actions = new ArrayList<>();
            for (int i = 0; i < all.size(); i += FarPast.TOGETHER) {
                List<FarPast.Change> some = all.subList(i, Math.min(all.size(), i + FarPast.TOGETHER));
                actions.add(FarPast.write(journal, dimension, names(some), some));
            }
            return actions;
        });
    }

    /** The meanings the recording does not have yet. */
    private FarPast.Names names(List<FarPast.Change> changes) {
        FarPast.Names names = new FarPast.Names();
        Mapper mapper = engine.getMapper();
        Mapper.BiomeEntry[] all = null;
        for (FarPast.Change c : changes) {
            for (byte[] state : new byte[][]{c.before(), c.after()}) {
                if (state == null) continue;
                ByteBuffer b = ByteBuffer.wrap(state);
                for (int n = b.getShort() & 0xFFFF; n > 0; n--) {
                    long voxel = b.getLong();
                    int block = Mapper.getBlockId(voxel), biome = Mapper.getBiomeId(voxel);
                    if (blocks.add(block)) names.blocks().put(block, BlockStateParser.serialize(VoxyWorld.state(mapper, block)));
                    if (block == 0 || !biomes.add(biome)) continue;
                    if (all == null) all = mapper.getBiomeEntries();
                    names.biomes().put(biome, all[biome].biome);
                }
            }
        }
        return names;
    }
}
