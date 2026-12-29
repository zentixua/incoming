package ua.zentix.incoming.client.replay;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import me.cortex.voxy.common.voxelization.VoxelizedSection;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.VoxyHold;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Keeps in a Flashback recording what Voxy's far land was. Flashback records near chunks, but of Voxy only where its database lies, and a replay opens that same database: the ruins
 * of a strike stood there before the strike. Whoever changes the far land (this mod, LOD Server Support, Voxy itself), all of it passes one method of Voxy, where a section still
 * holds what it was ({@link #changing}). A change goes into the recording at the tick it was made ({@link FarPast}). Without a recording the cost is one field read a section.
 */
public final class FarRecorder {
    /** Bytes in memory on the way into the recording, a paused one's too, and packed bytes in it (Flashback holds five minutes of it in memory). Past either it takes no more. */
    private static final long MOST = 192L << 20, MOST_WRITTEN = 256L << 20;
    /** Client ticks in which a chunk Voxy never saw arrives whole: its empty sections are not air that was there. */
    private static final int ARRIVES = 100;
    private static final int KNOWN = -1, RUINS = -2;
    /** What Voxy fills a section with that it does not have: air in daylight. */
    private static final long NOTHING = 15L << 56;

    /** Packed on the way, counted on Voxy's, Flashback's and the game's threads. */
    private final AtomicLong bytes = new AtomicLong(), written = new AtomicLong();
    private volatile boolean full;
    private boolean late;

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
    /** The numbers of another database mean something else: each has a journal of its own. */
    private final long journal = UUID.randomUUID().getMostSignificantBits();
    /** Numbers whose meaning the recording has. */
    private final IntOpenHashSet blocks = new IntOpenHashSet(), biomes = new IntOpenHashSet();
    /** What the recording last says of a section, as a hash. */
    private final Long2LongOpenHashMap last = new Long2LongOpenHashMap();
    private final Long2IntOpenHashMap seen = new Long2IntOpenHashMap();
    private final LongOpenHashSet struck = new LongOpenHashSet();
    private List<FarPast.Change> waiting = new ArrayList<>();
    /**
     * The ruins of a flying missile are given to Voxy ahead of the wave and kept off the screen ({@link VoxyHold}): numbers of such changes by square, chunk and picture. They count from the
     * tick they are let go.
     */
    private final Long2ObjectOpenHashMap<Map<Kept, IntArrayList>> unseen = new Long2ObjectOpenHashMap<>();
    private final IntArrayList shown = new IntArrayList();
    private int numbers;
    private volatile int ticks;

    private record Kept(int x, int z, int picture) {}

    private FarRecorder(Object recorder, WorldEngine engine, ClientLevel level) {
        this.recorder = recorder;
        this.engine = engine;
        dimension = level.dimension().location().toString();
        bottom = level.getMinSection();
        top = level.getMaxSection();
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
            else if (r == null || r.recorder != recorder || r.engine != engine) now = new FarRecorder(recorder, engine, level);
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
        if (r == null || r.engine != into || r.full) return;
        try {
            r.changing((VoxelizedSection) section);
        } catch (LinkageError | RuntimeException e) {
            off(e);
        }
    }

    private void changing(VoxelizedSection s) {
        int known = known(s.x, s.z);
        Scratch scratch = SCRATCH.get();
        long[] before = scratch.before;
        WorldSection held = engine.acquireIfExists(0, s.x >> 1, s.y >> 1, s.z >> 1);
        if (held == null) {
            if (known >= 0) return;
            Arrays.fill(before, NOTHING);
        } else {
            try {
                long[] all = held._unsafeGetRawDataArray();
                int from = (s.y & 1) << 14 | (s.z & 1) << 9 | (s.x & 1) << 4;
                for (int row = 0; row < 256; row++) System.arraycopy(all, from + ((row >> 4) << 10 | (row & 15) << 5), before, row << 4, 16);
            } finally {
                held.release();
            }
        }
        if (Arrays.equals(before, 0, FarPast.VOXELS, s.section, 0, FarPast.VOXELS) || arrives(known, before, s) || sameAir(before, s)) return;
        long[] after = scratch.after;
        System.arraycopy(s.section, 0, after, 0, FarPast.VOXELS);
        long key = FarPast.key(s.x, s.y, s.z), was = hash(before);
        byte[] packed = FarPast.pack(after);
        int picture = VoxyHold.picture(s.x, s.z);
        synchronized (this) {
            if (full) return;
            if (bytes.get() > MOST) {
                if (!late) Incoming.LOG.warn("Far land changes faster than the recording takes it: some of it will show as it is now");
                late = true;
                return;
            }
            if (written.get() > MOST_WRITTEN) {
                full = true;
                Incoming.LOG.warn("The recording holds {} MB of far land and takes no more: what changes from here on shows as it is now", written.get() >> 20);
                return;
            }
            byte[] old = last.containsKey(key) && last.get(key) == was ? null : FarPast.pack(before);
            last.put(key, hash(after));
            int number = ++numbers;
            if (picture != 0) unseen.computeIfAbsent(VoxyHold.square(s.x, s.z), k -> new HashMap<>()).computeIfAbsent(new Kept(s.x, s.z, picture), k -> new IntArrayList()).add(number);
            waiting.add(new FarPast.Change(s.x, s.y, s.z, old, packed, number, picture != 0));
            bytes.addAndGet(size(waiting.getLast()));
        }
    }

    private static long size(FarPast.Change c) {
        return c.after().length + (c.before() == null ? 0 : c.before().length);
    }

    /** The mod is about to give Voxy a chunk struck far away. */
    static void struck(int x, int z) {
        FarRecorder r = now;
        if (r == null) return;
        synchronized (r) {
            r.struck.add(ChunkPos.asLong(x, z));
        }
    }

    /**
     * {@link #KNOWN}: Voxy had this chunk before it began to be written just now (its coarsest level has a voxel for each section). {@link #RUINS}: it did not, and gets it already
     * struck: there was nothing to see before the strike, and nothing is what the replay shows. Else the tick it began to arrive at.
     */
    private int known(int x, int z) {
        long chunk = ChunkPos.asLong(x, z);
        int since;
        boolean ruins;
        synchronized (this) {
            since = seen.getOrDefault(chunk, Integer.MIN_VALUE);
            ruins = struck.contains(chunk);
        }
        if (since == Integer.MIN_VALUE) {
            // read from the disk maybe, so not under the lock the client's tick takes; whoever was first is believed, since the chunk is written only after that
            since = ruins ? RUINS : ticks;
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
            synchronized (this) {
                int first = seen.putIfAbsent(chunk, since);
                if (seen.get(chunk) != since) since = first;
            }
        }
        return since >= 0 && ticks - since > ARRIVES ? KNOWN : since;
    }

    /**
     * Land Voxy did not have, not land that changed: it shows from the recording's beginning. A chunk new to it, and the depths of one it had from the surface down only (a far ruin comes
     * without what lies whole under it). Ruins falling into air fill no section by half.
     */
    private static boolean arrives(int known, long[] before, VoxelizedSection after) {
        if (known == RUINS) return false;
        long first = before[0];
        if (known == KNOWN && first != NOTHING) return false;
        for (long v : before) if (known == KNOWN ? v != first : !Mapper.isAir(v)) return false;
        return known != KNOWN || after.lvl0NonAirCount > FarPast.VOXELS / 2;
    }

    /** Empty before and after, and lit alike by lamps: only what Voxy was told of the sky there differs, and nobody sees it. */
    private static boolean sameAir(long[] before, VoxelizedSection after) {
        if (after.lvl0NonAirCount != 0) return false;
        for (int i = 0; i < FarPast.VOXELS; i++) if (!Mapper.isAir(before[i]) || (before[i] ^ after.section[i]) >>> 60 != 0) return false;
        return true;
    }

    private static long hash(long[] voxels) {
        long h = 0;
        for (long v : voxels) h = (Long.rotateLeft(h, 23) ^ v) * 0x9E3779B97F4A7C15L;
        return h;
    }

    private void flush() {
        List<FarPast.Change> all;
        IntArrayList seen;
        synchronized (this) {
            ticks++;
            for (var squares = unseen.long2ObjectEntrySet().iterator(); squares.hasNext(); ) {
                var square = squares.next();
                if (VoxyHold.hidesAll(square.getLongKey())) continue;
                square.getValue().entrySet().removeIf(e -> !VoxyHold.hides(e.getKey().x, e.getKey().z, e.getKey().picture) && shown.addAll(e.getValue()));
                if (square.getValue().isEmpty()) squares.remove();
            }
            if (waiting.isEmpty() && shown.isEmpty() || !FlashbackReplay.writes(recorder)) return;
            all = waiting;
            waiting = new ArrayList<>();
            seen = new IntArrayList(shown);
            seen.sort(null);
            shown.clear();
        }
        // packed on Flashback's own writing thread, in the order given here
        FlashbackReplay.record(recorder, FarPast.ACTION, () -> {
            try {
                List<byte[]> actions = new ArrayList<>();
                for (int i = 0; i < all.size(); i += FarPast.TOGETHER) {
                    List<FarPast.Change> some = all.subList(i, Math.min(all.size(), i + FarPast.TOGETHER));
                    byte[] action = FarPast.write(journal, dimension, names(some), some);
                    written.addAndGet(action.length);
                    actions.add(action);
                }
                if (!seen.isEmpty()) actions.add(FarPast.shown(journal, seen));
                return actions;
            } catch (RuntimeException | Error e) {
                full = true; // names already counted as written are lost with it
                throw e;
            } finally {
                for (FarPast.Change c : all) bytes.addAndGet(-size(c));
            }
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
