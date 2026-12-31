package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorkClock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.work.ChunkLoadPace;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.DiskStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Visits saved, final-block chunks after the wave; the ordinary scar queue and vanilla saving do all writes. */
final class RuinSettle {
    private static final TicketType<UUID> TYPE = TicketType.create("incoming_ruin_settle", Comparator.<UUID>naturalOrder());
    static final int PENDING = 2048, READS = 128;
    private final SettleWindow window = new SettleWindow();
    private CompletableFuture<long[]> layout;
    private long[] order;
    private int loadingLimit;
    private long adaptAt;
    private boolean spare = true;
    private static final int RETRY = 20;
    /**
     * Failures of one chunk (unreadable, not written, not finished under its ticket) before it is given up. The pause after
     * each is four times the last, 85 s in all: a short trouble (a busy file) has passed by then. A disk that fails for longer
     * leaves its chunks to be ruined when something loads them.
     */
    static final int TRIES = 5;
    /** Pause before a pass whose layout failed starts again, ticks. */
    static final int LAYOUT_RETRY = 1200;
    private final HeapWatch.Tracker heap = new HeapWatch.Tracker();
    /**
     * Pending chunks in rotation order. fastutil's mixing hash: {@code Long.hashCode} of a chunk key is {@code x ^ z},
     * so a square of chunks collides into treeified bins, and every rotation boxed the key and allocated a node
     * (54 % of the server's allocation while a 250 kt pass waited, Zearth 07.11.2026).
     */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Entry> entries = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
    /** Entries holding a ticket and entries with a read in flight, kept with each change instead of a scan per tick. */
    private int holding, reading;
    /** Entries visited by the last call (tests). */
    private int visited;
    /**
     * Keys of {@link #entries} by what each waits for, each entry in exactly one: holding a ticket or reading a header,
     * read as final blocks and waiting for a load slot, or waiting for a header read (first, after its ruins, or retry).
     */
    private final it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet active = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet(),
            unread = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
    /**
     * Entries waiting for a load slot, in {@link #SETTLE_ORDER}: a full load from disk also decodes its ring-1 neighbours
     * (light), so loads next to each other share them. In the order entries became ready, 98 % of loads found all eight
     * neighbours on disk, 8.7 decodes a load (1 Mt Zearth r4 run8).
     */
    private final it.unimi.dsi.fastutil.longs.LongAVLTreeSet ready = new it.unimi.dsi.fastutil.longs.LongAVLTreeSet(SETTLE_ORDER);
    /** Side of the square tiles loads go through, chunks; inside a tile and between tiles row by row. */
    static final int SETTLE_TILE = 8;
    /** Settlement load order: by tile of {@link #SETTLE_TILE} chunks, then by row and column inside it. */
    static final it.unimi.dsi.fastutil.longs.LongComparator SETTLE_ORDER = (a, b) -> {
        int az = ChunkPos.getZ(a), ax = ChunkPos.getX(a), bz = ChunkPos.getZ(b), bx = ChunkPos.getX(b);
        int c = Integer.compare(Math.floorDiv(az, SETTLE_TILE), Math.floorDiv(bz, SETTLE_TILE));
        if (c == 0) c = Integer.compare(Math.floorDiv(ax, SETTLE_TILE), Math.floorDiv(bx, SETTLE_TILE));
        if (c == 0) c = Integer.compare(az, bz);
        return c != 0 ? c : Integer.compare(ax, bx);
    };
    private Detonation detonation;
    /** Game tick {@link #detonation}'s ruins were cut at by an operator's clear ({@link NuclearEvents.Cleared}); else none. */
    private long until = Long.MAX_VALUE;
    private RuinProgress.Pass pass;
    private long nextReport, settled, loaded, givenUp, began, checkAt;
    private boolean busy;
    /** Settlement room at the last call, and calls since the last report on which admission waited, by reason. */
    private long lastRoom;
    private int blockedRoom, blockedHeap, blockedPrep;
    /** Region files of the pass's layout ({@link #settledBefore}). */
    private Regions present;
    /** {@link #settledBefore} of this pass, for its detonation's context ({@link RuinContext#settledBefore}). */
    private java.util.function.LongPredicate behind = k -> false;

    private record Header(boolean finalBlocks, int scar) {}

    private static final class Entry {
        final ChunkPos pos;
        CompletableFuture<Header> read;
        boolean held, applied, finalBlocks;
        /** When {@link #read} started, the applied ruins had been handed to the storage: a read without them means the write was lost. */
        boolean written;
        /** The held chunk was given to the scar queue. */
        boolean offered;
        int failures;
        long retryAt, heldAt;
        Entry(long key) { pos = new ChunkPos(key); }
    }

    boolean busy() { return busy; }

    String TEMPDUMP(ServerLevel level) {
        StringBuilder b = new StringBuilder("TEMPDUMP det=" + detonation + " order=" + (order == null ? null : order.length) + " layout=" + layout + " active=" + active.size() + " ready=" + ready.size() + " unread=" + unread.size() + " reading=" + reading + " holding=" + holding + " limit=" + loadingLimit + " room=" + lastRoom);
        var map = level.getChunkSource().chunkMap;
        for (Entry e : entries.values()) {
            long k = e.pos.toLong();
            var u = map.getUpdatingChunkIfPresent(k);
            var q = map.pendingUnloads.get(k);
            var hold = u != null ? u : q;
            var c = hold == null ? null : hold.getLatestChunk();
            b.append("\n  TEMPDUMP ").append(e.pos).append(" held=").append(e.held).append(" applied=").append(e.applied).append(" final=").append(e.finalBlocks).append(" written=").append(e.written).append(" offered=").append(e.offered)
                    .append(" fail=").append(e.failures).append(" retryIn=").append(e.retryAt - level.getGameTime()).append(" heldFor=").append(level.getGameTime() - e.heldAt).append(" read=").append(e.read)
                    .append(" inMemory=").append(NuclearTickets.inMemory(level, k) != null).append(" updating=").append(u != null).append(" pendingUnload=").append(q != null)
                    .append(" level=").append(hold == null ? -1 : hold.getTicketLevel()).append(" status=").append(c == null ? null : c.getPersistedStatus()).append(" unsaved=").append(c != null && c.isUnsaved())
                    .append(" readyForSaving=").append(hold != null && hold.isReadyForSaving()).append(" sync=").append(hold == null ? null : hold.getSaveSyncFuture())
                    .append(" scarsQueued=").append(NuclearWorld.get(level).scars().queued(k, detonation)).append(" waitsN=").append(NuclearWorld.get(level).scars().waitsNeighbours(k)).append(" tileHoldsLeft=").append(NuclearWorld.get(level).scars().tileHoldsLeft());
        }
        return b.toString();
    }

    /** Called after player ruins, preparation and fallout; no independent time allowance. */
    void work(ServerLevel level, NuclearEvents events, WorkClock clock) {
        if (detonation == null && (level.getGameTime() < checkAt
                || events.past().isEmpty() && events.detonations().isEmpty() && events.cleared().isEmpty())) return;
        RuinProgress progress = RuinProgress.get(level);
        if (detonation == null) {
            if (!clock.canStart()) return;
            long unit = clock.begin();
            try { select(level, events, progress); } finally { clock.end(unit); }
            if (detonation == null) { checkAt = level.getGameTime() + 100; return; }
        }
        if (order == null) {
            if (!layout.isDone()) return;
            try {
                order = layout.join();
            } catch (RuntimeException ex) {
                Incoming.LOG.error("Ruin settlement #{}: the list of saved chunks could not be made; trying again in {} s", detonation.id(), LAYOUT_RETRY / 20, ex);
                // the cursor and the unconfirmed chunks stay in RuinProgress
                clear(level);
                checkAt = level.getGameTime() + LAYOUT_RETRY;
                return;
            }
            layout = null;
            if (pass.total != order.length) {
                pass.total = order.length;
                progress.setDirty();
            }
            behind = settledBefore(detonation, until, pass, order, present);
        }
        long now = level.getGameTime();
        NuclearWorld world = NuclearWorld.get(level);
        RuinContext own = world.ruinsIfKept(detonation.id());
        if (own != null) own.settledBefore = behind;
        // Held and reading entries first: they need no memory, and a cache trim over every detonation's snapshots could
        // otherwise spend the lane before them, and held chunks then outstay the 5-minute hold limit while the room is
        // zero. Only entries that can move are visited: a pass keeps PENDING entries, most waiting for a load slot, and
        // visiting all of them every tick took 0.75 ms of server thread and spent the lane, so the window was cut for
        // "mod budget" with the server thread 40–47 % idle (250 kt, Zearth 07.11.2026). Each set rotates, so a short
        // work window does not starve its tail, and a player-held chunk awaiting autosave cannot block other work.
        visited = 0;
        for (int n = active.size(); n > 0 && !active.isEmpty() && clock.canStart(); n--) {
            long key = active.removeFirstLong();
            visited++;
            Entry e = entries.get(key);
            long unit = clock.begin();
            try {
                advance(level, key, e, now, progress);
            } finally {
                refile(key, e);
                clock.end(unit);
            }
        }
        long room = Math.max(0, world.settleMemoryRoom(level) - (long) order.length * Long.BYTES);
        if (room < NuclearPrep.PLANS_CAP / 8) {
            world.trimSettleCache(clock);
            room = Math.max(0, world.settleMemoryRoom(level) - (long) order.length * Long.BYTES);
        }
        boolean preparing = !world.settleCanAdmit(level), tight = heap.tight(), admit = !preparing && !tight && room > 0;
        lastRoom = room;
        if (!admit) {
            if (preparing) blockedPrep++;
            else if (tight) blockedHeap++;
            else blockedRoom++;
        }
        if (now >= adaptAt) {
            window.adapt(externalMillis(level), IncomingConfig.SERVER.workBudgetMs.get(), spare, admit);
            adaptAt = now + 20;
        }
        loadingLimit = admit ? window.limit(room, level.getHeight()) : 0;
        // A disk load decodes on the server thread after this tick: start loads only as fast as they decode before the
        // next tick (ChunkLoadPace); in bursts they started 20 % of ticks 18–32 ms late after 1 Mt (Zearth r4 run6).
        ChunkLoadPace pace = ChunkLoadPace.of(level.getServer());
        while (admit && holding < loadingLimit && !ready.isEmpty() && clock.canStart()
                && (NuclearTickets.inMemory(level, ready.firstLong()) != null
                    || pace.tryStart(level, ChunkPos.getX(ready.firstLong()), ChunkPos.getZ(ready.firstLong())))) {
            long key = ready.firstLong();
            ready.remove(key);
            visited++;
            Entry e = entries.get(key);
            long unit = clock.begin();
            try {
                StrikeWorld.get(level).areas().hold(level, area(e));
                e.held = true;
                e.heldAt = now;
                holding++;
                loaded++;
            } finally {
                refile(key, e);
                clock.end(unit);
            }
        }
        for (int n = unread.size(); n > 0 && reading < READS && clock.canStart(); n--) {
            long key = unread.removeFirstLong();
            visited++;
            Entry e = entries.get(key);
            if (now < e.retryAt) {
                unread.add(key);
                continue;
            }
            long unit = clock.begin();
            try {
                e.written = e.applied && written(level, key);
                e.read = read(level, e.pos);
                reading++;
            } finally {
                refile(key, e);
                clock.end(unit);
            }
        }
        while (admit && entries.size() < PENDING && pass.cursor < total() && clock.canStart()) {
            long unit = clock.begin();
            try {
                ChunkPos pos = new ChunkPos(order[(int) pass.cursor++]);
                if (pass.pending.add(pos.toLong())) add(pos.toLong());
                progress.setDirty();
            } finally { clock.end(unit); }
        }
        spare = !clock.overdue();
        if (pass.cursor >= total() && entries.isEmpty()) {
            report(level, now, true);
            pass.complete = true;
            progress.setDirty();
            ua.zentix.incoming.strike.Orders.queue(level, new ua.zentix.incoming.api.NuclearRuinsSettledEvent(level.dimension(), detonation.id(), order.length));
            over();
        } else if (now >= nextReport) {
            report(level, now, false);
            nextReport = now + 1200;
        }
    }

    /**
     * Held or reading entry ({@link #active}): checks the hold and the header read. Returns false when the chunk is
     * settled and the entry removed.
     */
    private boolean advance(ServerLevel level, long key, Entry e, long now, RuinProgress progress) {
        if (e.held && now - e.heldAt > FarZone.HOLD_LIMIT) {
            release(level, e);
            return failed(level, key, e, now, progress, "its ruins did not finish in time", null);
        }
        if (e.held) {
            LevelChunk chunk = NuclearTickets.inMemory(level, e.pos.toLong());
            if (chunk != null) {
                ScarQueue scars = NuclearWorld.get(level).scars();
                if (!e.offered) scars.offer(chunk, detonation);
                if (chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= detonation.id()) {
                    e.applied = true;
                    release(level, e);
                } else if (e.offered && !scars.queued(key, detonation)) {
                    // the queue logged why; offered again at once it would throw and log every tick
                    release(level, e);
                    return failed(level, key, e, now, progress, "its ruins could not be made", null);
                } else if (scars.waitsNeighbours(e.pos.toLong()) && scars.tileHoldsLeft() > 0) {
                    // A job loaded under another scar's neighbor ticket cannot acquire its own by default.
                    // Give it the normal bounded handoff, otherwise every settlement slot can wait forever.
                    scars.holdForTile(level, e.pos.toLong());
                }
            }
            e.offered = chunk != null;
        }
        if (e.read != null && e.read.isDone()) {
            Header h;
            try { h = e.read.join(); }
            catch (RuntimeException ex) {
                e.read = null;
                reading--;
                return failed(level, key, e, now, progress, "its saved data cannot be read", ex);
            }
            e.read = null;
            reading--;
            if (!h.finalBlocks || h.scar >= detonation.id()) {
                leave(level, key, e, progress);
                if (h.scar >= detonation.id()) settled++;
                return false;
            }
            if (e.written) {
                // still in memory: the game saves it only if asked again; else it is loaded and ruined anew
                LevelChunk chunk = NuclearTickets.inMemory(level, key);
                if (chunk != null) chunk.setUnsaved(true);
                return failed(level, key, e, now, progress, "its ruins were not saved", null);
            }
            e.finalBlocks = true;
            e.retryAt = now + RETRY;
        }
        return true;
    }

    /** The pass is done with the chunk. */
    private void leave(ServerLevel level, long key, Entry e, RuinProgress progress) {
        release(level, e);
        entries.remove(key);
        pass.pending.remove(key);
        progress.setDirty();
        // not visited again: neighbors stop keeping old blocks for its windows
        RuinContext ctx = NuclearWorld.get(level).ruinsIfKept(detonation.id());
        if (ctx != null) ctx.neverPlanned(e.pos);
    }

    /**
     * One more failure of the chunk: it starts over after a pause, or is given up after {@link #TRIES}, so that a broken
     * chunk does not keep the pass from its end. A given-up chunk is not looked for after a restart either; if the game ever
     * loads it or makes it anew, it gets its ruins then, as any chunk without the mark. Returns false when given up.
     */
    private boolean failed(ServerLevel level, long key, Entry e, long now, RuinProgress progress, String why, @org.jetbrains.annotations.Nullable Throwable ex) {
        e.applied = e.finalBlocks = e.offered = false;
        if (++e.failures < TRIES) {
            e.retryAt = now + ((long) RETRY << 2 * (e.failures - 1));
            return true;
        }
        Incoming.LOG.warn("Ruin settlement #{}: chunk {} left as it is after {} tries: {}", detonation.id(), e.pos, TRIES, why, ex);
        leave(level, key, e, progress);
        givenUp++;
        return false;
    }

    /** The game handed the chunk's last state to the storage: saved in memory, or out of memory. */
    private static boolean written(ServerLevel level, long key) {
        LevelChunk chunk = NuclearTickets.inMemory(level, key);
        return chunk == null || !chunk.isUnsaved();
    }

    private void add(long key) {
        Entry e = new Entry(key);
        if (entries.put(key, e) != null) active.remove(key);
        ready.remove(key);
        unread.remove(key);
        place(key, e);
    }

    /** Files a visited entry again unless it was settled; also after a throw, so the entry is retried, not lost. */
    private void refile(long key, Entry e) {
        if (entries.get(key) == e) place(key, e);
    }

    /** Files an entry under what it waits for: its ticket or read, a load slot, or a header read. */
    private void place(long key, Entry e) {
        if (e.held || e.read != null) active.add(key);
        else if (e.finalBlocks && !e.applied) ready.add(key);
        else unread.add(key);
    }

    /** A detonation whose saved ruin zone may need settling, to {@code until} ({@link NuclearEvents.Cleared}; none: whole). */
    private record Candidate(Detonation d, long until) {}

    /** Detonations whose saved ruin zone may need settling, by number: active, past and cleared. */
    private static ArrayList<Candidate> candidates(NuclearEvents events) {
        // Retained pre-upgrade detonations have no progress entry and start at zero.
        ArrayList<Candidate> all = new ArrayList<>();
        for (Detonation d : events.past()) all.add(new Candidate(d, Long.MAX_VALUE));
        for (Detonation d : events.detonations()) all.add(new Candidate(d, Long.MAX_VALUE));
        for (NuclearEvents.Cleared c : events.cleared()) all.add(new Candidate(c.detonation(), c.until()));
        all.sort(Comparator.comparingInt(c -> c.d().id()));
        return all;
    }

    /** First tick {@code c}'s pass may start: its wave has crossed the whole ruin zone, or the clear cut it. */
    private static long start(Candidate c) {
        Detonation d = c.d();
        long crossed = d.gameTime() + (long) d.arrivalTicks(Math.hypot(d.ruinRadius() + 32, d.burst().y - d.groundY()));
        return Math.min(crossed, c.until());
    }

    private void select(ServerLevel level, NuclearEvents events, RuinProgress progress) {
        busy = false;
        for (Candidate c : candidates(events)) {
            Detonation d = c.d();
            RuinProgress.Pass p = progress.pass(d.id());
            if (p.complete && p.pending.isEmpty()) continue;
            busy = true;
            if (level.getGameTime() < start(c)) continue;
            detonation = d;
            until = c.until();
            pass = p;
            java.nio.file.Path folder = ua.zentix.incoming.util.RegionFiles.folder(level);
            // a region file with data (an empty one is what a read of a never-saved region leaves)
            Regions on = regions != null ? regions : (rx, rz) -> ua.zentix.incoming.util.RegionFiles.present(folder, rx << 5, rz << 5);
            // chunks still queued for writing count: their region file exists once the queue drains
            CompletableFuture<Void> written = level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io
                    ? io.synchronize(false) : CompletableFuture.completedFuture(null);
            // A pass starts only once its wave has crossed the whole zone or a clear cut it, so a clear after the start
            // cuts nothing from its layout (every chunk's wave arrived by then): a saved cursor stays valid.
            long cut = c.until();
            present = on;
            // a write that failed is the game's loss of that chunk alone (reported by it): the rest are on disk by now
            layout = written.handleAsync((v, ex) -> {
                if (ex != null) Incoming.LOG.warn("Ruin settlement #{}: some chunk was not written to disk; going on without it", d.id(), ex);
                return layout(d, on, cut);
            }, net.minecraft.Util.backgroundExecutor());
            for (long key : p.pending) add(key);
            began = level.getGameTime();
            nextReport = began + 1200;
            settled = loaded = givenUp = 0;
            return;
        }
    }

    /**
     * Unfinished passes by detonation number ({@link NuclearWorld#settling}). Settled positions: those scanned and
     * confirmed ({@link RuinProgress.Pass}); total {@code -1} until the pass's layout is first built.
     */
    java.util.List<NuclearWorld.Settling> progress(ServerLevel level, NuclearEvents events) {
        RuinProgress saved = RuinProgress.get(level);
        java.util.List<NuclearWorld.Settling> out = new ArrayList<>();
        for (Candidate c : candidates(events)) {
            RuinProgress.Pass p = saved.passIfPresent(c.d().id());
            if (p != null && p.complete && p.pending.isEmpty()) continue;
            boolean current = detonation != null && detonation.id() == c.d().id();
            NuclearWorld.Settling.State state = current ? NuclearWorld.Settling.State.SETTLING
                    : level.getGameTime() < start(c) ? NuclearWorld.Settling.State.WAVE : NuclearWorld.Settling.State.QUEUED;
            long total = current && order != null ? order.length : p == null ? -1 : p.total;
            long settled = p == null ? 0 : Math.max(0, Math.min(p.cursor, total < 0 ? p.cursor : total) - p.pending.size());
            out.add(new NuclearWorld.Settling(c.d().id(), c.d().yieldKt(), c.until() != Long.MAX_VALUE, state, settled, total));
        }
        return out;
    }

    /** For tests: wait until the pass layout building in the background is done, at most {@code millis}; whether it is. */
    boolean awaitLayoutForTest(long millis) {
        CompletableFuture<long[]> pending = layout;
        if (pending == null) return true;
        try {
            pending.get(millis, java.util.concurrent.TimeUnit.MILLISECONDS);
            return true;
        } catch (java.util.concurrent.TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException e) {
            return true; // the pass handles a failed or cancelled layout on its tick
        }
    }

    /** Region files to scan; null: those on disk. Tests set it to scan a world they did not save. */
    @org.jetbrains.annotations.Nullable
    Regions regions;

    /** Region file present on disk, by region coordinates. */
    interface Regions {
        boolean present(int rx, int rz);
    }

    static long[] layout(Detonation d) {
        return layout(d, (rx, rz) -> true);
    }

    static long[] layout(Detonation d, Regions regions) {
        return layout(d, regions, Long.MAX_VALUE);
    }

    /**
     * Same compact distance sort as distant LOD rings, built off-thread. Quantization: 1/16 block. Only chunks of region
     * files on disk: the rest of the circle was never generated (open maps fill a fraction of a megaton's 0.5 psi circle;
     * 15 kt: 1.1 million positions), and a chunk generated later gets its ruins when it loads. A region file created
     * after the layout only adds positions, so a restored cursor can repeat chunks, never skip them. A detonation cleared
     * at game tick {@code until} takes only the chunks its wave had reached by then
     * ({@link ScarQueue#reached(ChunkPos, Detonation, long)}).
     */
    static long[] layout(Detonation d, Regions regions, long until) {
        int cx = (int) Math.floor(d.burst().x / 16), cz = (int) Math.floor(d.burst().z / 16);
        int radius = (int) Math.ceil(d.ruinRadius() / 16) + 1;
        var keyed = new it.unimi.dsi.fastutil.longs.LongArrayList();
        it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap present = new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap();
        for (int x = cx - radius; x <= cx + radius; x++) for (int z = cz - radius; z <= cz + radius; z++) {
            int rx = x >> 5, rz = z >> 5;
            if (!present.computeIfAbsent(ChunkPos.asLong(rx, rz), k -> regions.present(rx, rz))) {
                z |= 31;
                continue;
            }
            ChunkPos pos = new ChunkPos(x, z);
            if (inLayout(pos, d, until)) keyed.add(layoutKey(d, cx, cz, pos));
        }
        long[] result = keyed.toLongArray();
        java.util.Arrays.sort(result);
        for (int i = 0; i < result.length; i++) result[i] = ChunkPos.asLong(
                cx + (int) (result[i] >> 16 & 0xffff) - 0x8000, cz + (int) (result[i] & 0xffff) - 0x8000);
        return result;
    }

    /** Chunk in the ruin zone, cut to the wave's reach at {@code until} after a clear. */
    private static boolean inLayout(ChunkPos pos, Detonation d, long until) {
        return until == Long.MAX_VALUE ? ScarQueue.inRange(pos, d) : ScarQueue.reached(pos, d, until);
    }

    /** Layout sort key: distance in 1/16 block, then offsets from the burst's chunk ({@code cx}, {@code cz}). */
    private static long layoutKey(Detonation d, int cx, int cz, ChunkPos pos) {
        long distance = (long) (NuclearPrep.horizontal(pos, d) * 16);
        return distance << 32 | (long) (pos.x - cx + 0x8000) << 16 | (pos.z - cz + 0x8000);
    }

    /**
     * Chunks the pass will not visit again: layout position behind the durable cursor and not unconfirmed (confirmed
     * from disk or read as absent or unfinished, here or before a restart), a region never saved, or beyond the wave's
     * reach at an operator's clear ({@code until}). The context checks the ruin radius itself
     * ({@link RuinContext#settledBefore}). Holds after the pass ends: the cursor stays at the end.
     */
    private static java.util.function.LongPredicate settledBefore(Detonation d, long until, RuinProgress.Pass pass, long[] order, Regions regions) {
        int cx = (int) Math.floor(d.burst().x / 16), cz = (int) Math.floor(d.burst().z / 16);
        it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap present = new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap();
        long[] at = {-1, 0}; // cursor and its layout key
        return chunk -> {
            int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk), rx = x >> 5, rz = z >> 5;
            if (until != Long.MAX_VALUE && !ScarQueue.reached(new ChunkPos(x, z), d, until)) return true;
            if (!present.computeIfAbsent(ChunkPos.asLong(rx, rz), k -> regions.present(rx, rz))) return true;
            if (pass.pending.contains(chunk)) return false;
            if (pass.cursor >= order.length) return true;
            if (at[0] != pass.cursor) {
                at[0] = pass.cursor;
                at[1] = layoutKey(d, cx, cz, new ChunkPos(order[(int) pass.cursor]));
            }
            return layoutKey(d, cx, cz, new ChunkPos(x, z)) < at[1];
        };
    }

    private long total() { return order.length; }

    private static double externalMillis(ServerLevel level) {
        var server = level.getServer();
        int tick = server.getTickCount();
        long[] times = server.getTickTimesNanos();
        long sum = 0;
        for (int i = 1; i <= 20; i++) sum += Math.max(0,
                times[Math.floorMod(tick - i, times.length)] - WorkBudget.ownNanos(tick - i));
        return sum / 20e6;
    }

    private static CompletableFuture<Header> read(ServerLevel level, ChunkPos pos) {
        // ChunkStorage reads on its I/O thread and observes pending vanilla saves. No join until complete.
        return ua.zentix.incoming.util.RegionFiles.read(level, pos).thenApply(tag -> {
            CompoundTag data = tag.orElseGet(CompoundTag::new);
            return new Header(DiskStatus.of(data).blocksFinal(), data.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar"));
        });
    }

    private AreaLoader.Area area(Entry e) {
        return new AreaLoader.Area(TYPE, e.pos, 0, new UUID(detonation.id(), e.pos.toLong()), false);
    }

    private void release(ServerLevel level, Entry e) {
        if (!e.held) return;
        StrikeWorld.get(level).areas().release(level, area(e));
        e.held = false;
        holding--;
    }

    void clear(ServerLevel level) {
        for (Entry e : entries.values()) release(level, e);
        entries.clear();
        active.clear();
        ready.clear();
        unread.clear();
        holding = reading = 0;
        over();
        if (layout != null) layout.cancel(false);
        layout = null;
        checkAt = 0;
    }

    /** No pass any more, and nothing of it kept: its layout is a long for each saved chunk of the zone, held by {@link #behind} too. */
    private void over() {
        detonation = null;
        until = Long.MAX_VALUE;
        pass = null;
        order = null;
        present = null;
        behind = k -> false;
        busy = false;
    }

    int held() { return holding; }
    /** For tests: entries visited last call, and entries read as final blocks waiting for a load slot. */
    int visited() { return visited; }
    int waiting() { return ready.size(); }
    int loadingLimit() { return loadingLimit; }
    int reads() { return reading; }
    /** For tests: the detonation in settlement (-1 none), layout size, pending entries, confirmed, loads. */
    int detonationForTest() { return detonation == null ? -1 : detonation.id(); }
    long totalForTest() { return order == null ? 0 : order.length; }
    int pendingForTest() { return entries.size(); }
    long settledForTest() { return settled; }
    long loadedForTest() { return loaded; }
    long givenUpForTest() { return givenUp; }

    private void report(ServerLevel level, long now, boolean done) {
        NuclearWorld world = NuclearWorld.get(level);
        RuinContext ctx = world.ruinsIfKept(detonation.id());
        RuinContext.Memory m = ctx == null ? null : ctx.memory();
        Incoming.LOG.info("Ruin settlement #{}{}: {} of {} positions scanned, {} saved chunks confirmed, {} given up, {} loads, {} pending ({} held, admission {}, {} reads), {}, {} ticks; memory room {} MB, old blocks kept {} MB of {} MB ({} chunks here, {} dropped early), snapshots here {} MB ({}); working memory: {}; admission waited for memory {}, heap {}, a strike's preparation {} times{}",
                detonation.id(), until == Long.MAX_VALUE ? "" : " (cleared, to the wave's reach at tick " + until + ")",
                pass.cursor, total(), settled, givenUp, loaded, entries.size(), held(), loadingLimit, reads(),
                window.report(), now - began, lastRoom >> 20, world.keptRuinBytes() >> 20, NuclearWorld.KEPT_CAP >> 20,
                m == null ? 0 : m.plansKept(), ctx == null ? 0 : ctx.evictedKept(), m == null ? 0 : m.shots() >> 20, m == null ? 0 : m.shotCount(), world.workingReport(),
                blockedRoom, blockedHeap, blockedPrep, done ? "; complete" : "");
        blockedRoom = blockedHeap = blockedPrep = 0;
    }
}
