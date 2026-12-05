package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.function.Function;

/** Server-thread journal of conventional support losses, shared by overlapping impacts in one world. */
public final class StrikeRemovals {
    private final LinkedHashSet<Source> active = new LinkedHashSet<>();
    private Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<>();
    /** Open sources removing each position ({@link #openRemoval}). */
    private final Long2IntOpenHashMap open = new Long2IntOpenHashMap();
    private @Nullable Entry first, last;
    private long sequence;
    /**
     * Loose rubble that came to rest while sources are open (position → the state it rests as, {@link #looseRubble}): thrown
     * pieces, a collapse's direct landings and its live falling blocks where they land. Forgotten when no source is open.
     */
    private final Long2ObjectOpenHashMap<BlockState> rubble = new Long2ObjectOpenHashMap<>();
    /** A collapse's live falling rubble still in flight ({@link #falling}); each leaves on landing or unload. */
    private final it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<net.minecraft.world.entity.item.FallingBlockEntity> falling =
            new it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<>();

    /** The original impact's claim context. Its overlap interval begins at its first structural removal. */
    public final class Source {
        private final Function<ServerLevel, Explosion> attribution;
        private long began;
        private long ended = Long.MAX_VALUE;
        /** Positions this source removed while open. */
        private final LongOpenHashSet mine = new LongOpenHashSet();

        private Source(Function<ServerLevel, Explosion> attribution) {
            this.attribution = attribution;
        }

        public Explosion explosion(ServerLevel level) {
            return attribution.apply(level);
        }

        public void record(long at, BlockState was) {
            long now = ++sequence;
            // what lay there is gone with the block
            rubble.remove(at);
            if (ended == Long.MAX_VALUE && mine.add(at)) open.addTo(at, 1);
            if (began == 0) {
                began = now;
                active.add(this);
            }
            long chunk = ChunkPos.asLong(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4);
            Chunk list = chunks.computeIfAbsent(chunk, key -> new Chunk());
            Entry entry = new Entry(at, was, this, now, chunk);
            if (list.last == null) list.first = entry;
            else list.last.nextInChunk = entry;
            list.last = entry;
            if (last == null) first = entry;
            else last.next = entry;
            last = entry;
            prune(1);
        }

        public void close() {
            ended = ++sequence;
            for (long p : mine) if (open.addTo(p, -1) <= 1) open.remove(p);
            mine.clear();
            if (!active.remove(this)) return;
            if (active.isEmpty()) {
                chunks = new Long2ObjectOpenHashMap<>();
                first = last = null;
                rubble.clear();
            } else {
                prune(StrikeSupport.INDEX_UNIT);
            }
        }

        /** {@link StrikeRemovals#looseRubble} of this source's journal. */
        boolean looseRubble(long at, BlockState now) {
            return StrikeRemovals.this.looseRubble(at, now);
        }

        /** Pin the end of this chunk's journal at the same instant as its block snapshot. */
        Cursor snapshot(long chunk) {
            Chunk journal = chunks.get(chunk);
            return new Cursor(journal == null ? null : journal.first, sequence, began);
        }
    }

    /**
     * Whether {@code at} ({@link BlockPos#asLong}) is a removal of an open source other than {@code except}: a strike whose
     * area is still held (its collapse may still solve that cell), so nothing may be placed there yet.
     */
    public boolean openRemoval(long at, @Nullable Source except) {
        int n = open.get(at);
        if (n > 0 && except != null && except.mine.contains(at)) n--;
        return n > 0;
    }

    /**
     * Strike rubble came to rest at {@code at} ({@link BlockPos#asLong}) as {@code state}. Loose rubble lying in a hole or
     * beside a block that loses its support is no support built back: an open collapse whose plan meets it there keeps
     * its plan ({@link #looseRubble}); else one strike's rubble in a salvo stops another's collapse after its replans.
     * Server thread.
     */
    public void rubble(long at, BlockState state) {
        if (!active.isEmpty()) rubble.put(at, state);
    }

    /**
     * A collapse's live falling rubble: recorded as {@link #rubble} where it lands ({@link #onEntityLeave}), also when the
     * last source closed while it fell and another opened since. Kept until it leaves the level.
     */
    public void falling(net.minecraft.world.entity.item.FallingBlockEntity e) {
        if (e.isAddedToLevel()) falling.add(e);
    }

    /** The recorded rubble at {@code at} moved away ({@link #rubble}). */
    public void forget(long at) {
        rubble.remove(at);
    }

    /** Whether {@code now} at {@code at} is strike rubble that came to rest there ({@link #rubble}). */
    public boolean looseRubble(long at, BlockState now) {
        BlockState rested = rubble.get(at);
        return rested != null && rested == now;
    }

    /** A falling block lands by placing its block and discarding itself: live collapse rubble is recorded where it landed. */
    public static void onEntityLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.item.FallingBlockEntity e) || !(event.getLevel() instanceof ServerLevel level)
                || !level.hasData(ua.zentix.incoming.registry.ModAttachments.STRIKE_WORLD)) return;
        StrikeRemovals removals = ua.zentix.incoming.strike.StrikeWorld.get(level).collapseRemovals();
        if (!removals.falling.remove(e) || e.getRemovalReason() != net.minecraft.world.entity.Entity.RemovalReason.DISCARDED) return;
        BlockPos at = e.blockPosition();
        if (!ua.zentix.incoming.util.Terrain.ready(level, at)) return;
        BlockState now = level.getBlockState(at);
        if (now.is(e.getBlockState().getBlock())) removals.rubble(at.asLong(), now);
    }

    public Source source(Function<ServerLevel, Explosion> attribution) {
        return new Source(attribution);
    }

    private void prune(int limit) {
        long oldest = active.getFirst().began;
        for (int i = 0; i < limit && first != null && first.source.ended < oldest; i++) {
            Entry entry = first;
            Chunk list = chunks.get(entry.chunk);
            if (entry == list.last) chunks.remove(entry.chunk);
            else list.first = entry.nextInChunk;
            first = entry.next;
            entry.next = null;
            if (first == null) last = null;
        }
    }

    private static final class Chunk {
        private @Nullable Entry first, last;
    }

    static final class Entry {
        final long at;
        final BlockState was;
        final Source source;
        private final long sequence, chunk;
        private @Nullable Entry nextInChunk, next;

        Entry(long at, BlockState was, Source source, long sequence, long chunk) {
            this.at = at;
            this.was = was;
            this.source = source;
            this.sequence = sequence;
            this.chunk = chunk;
        }
    }

    static final class Cursor {
        private @Nullable Entry next;
        private final long through, since;

        Cursor(@Nullable Entry next, long through, long since) {
            this.next = next;
            this.through = through;
            this.since = since;
        }

        /** Advance even for an expired entry so the caller charges it to its current slice. */
        @Nullable Entry step() {
            Entry entry = next;
            if (entry == null || entry.sequence > through) return null;
            next = entry.nextInChunk;
            return entry.source.ended >= since ? entry : null;
        }

        boolean hasNext() {
            return next != null && next.sequence <= through;
        }
    }
}
