package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.RegionFiles;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every player's far picture is told once of every piece of struck land: with the wave if they are there, else when they next come within its reach. A far picture is the client's own and knows
 * only what it was sent, so to one who was out of the game, in another world or too far away a city would stand whole until they walk up to it. Land by squares; whom it was told is saved with
 * the player. Only the zone where houses fall. Distant Horizons keeps its picture on the server and needs none of this.
 */
public final class FarTold {
    /** Squares of 2^this chunks. */
    static final int SQUARE = 5;
    private static final int SIDE = 1 << SQUARE;
    private static final int EVERY = 20;
    /** Played less than this, ticks: they have no far picture of this world that could be out of date, unless the server gives them one ({@link VoxyLods#givenLand}). */
    private static final int NEW = 1200;

    /** By burst ({@link #key}): squares a player's far picture has as they are now. */
    public static final class Told {
        private final Map<String, LongOpenHashSet> squares = new HashMap<>();

        LongOpenHashSet of(String burst) {
            return squares.computeIfAbsent(burst, k -> new LongOpenHashSet());
        }
    }

    static final class Saved implements IAttachmentSerializer<CompoundTag, Told> {
        @Override
        public Told read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            Told told = new Told();
            for (String key : tag.getAllKeys()) told.of(key).addAll(LongArrayList.wrap(tag.getLongArray(key)));
            return told;
        }

        @Override
        public @Nullable CompoundTag write(Told told, HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            told.squares.forEach((key, s) -> {
                if (!s.isEmpty()) tag.putLongArray(key, s.toLongArray());
            });
            return tag.isEmpty() ? null : tag;
        }
    }

    public static IAttachmentSerializer<CompoundTag, Told> serializer() {
        return new Saved();
    }

    /** A burst and the tick its wave was called off at, by an operator's clear: what it had reached by then is ruined all the same. */
    private record Burst(Detonation d, long until) {}

    /** What one player is still to be told: a chunk of a square at a time. */
    private static final class Telling {
        final Burst burst;
        final long square;
        final boolean saved;
        int next;

        Telling(Burst burst, long square, boolean saved) {
            this.burst = burst;
            this.square = square;
            this.saved = saved;
        }
    }

    /** A chunk in memory whose ruins are still to be written there, or that came there before it was read: asked about again. */
    private record Later(Telling of, long chunk) {}

    /** A player since they are here with a far picture: since when each square is within its reach, and what they were sent afterwards, by burst. */
    private static final class Here {
        final Long2LongOpenHashMap since = new Long2LongOpenHashMap();
        final Map<Integer, Long2ObjectOpenHashMap<Telling>> sent = new HashMap<>();
        /** The nearest first, by where they were at the last look. */
        final List<Telling> todo = new ArrayList<>();
        final ArrayDeque<Later> later = new ArrayDeque<>();
        /** By burst: squares with a chunk whose ruins wait for land nobody loads. It is told when it is written, and that may be long after. */
        final Map<Integer, LongOpenHashSet> owed = new HashMap<>();
        /** Nothing was on its way to them at the last look either: a copy in the making is in no queue. */
        boolean calm;
    }

    /** Chunks told a tick, to all players: at least while the tick is full, at most; of those the world holds, whose bytes are made on the server thread; of one player at a stretch. */
    private static final int LEAST = 16, MOST = 256, LOADED = 4, TURN = 8;
    /** So many chunks wait to be read for these players at most: the rest waits here, where it costs nothing. */
    private static final int WAITING = 1024;

    private final LinkedHashMap<UUID, Here> here = new LinkedHashMap<>();
    private final Map<Integer, long[]> zones = new HashMap<>();
    private int newest;

    void tick(ServerLevel level, NuclearEvents events, long now, WorkClock clock) {
        // a new burst is looked at in its own tick: who is there was there before its wave
        if (now % EVERY == 0 || events.lastId() != newest) look(level, events, now);
        newest = events.lastId();
        tell(level, clock);
    }

    private void look(ServerLevel level, NuclearEvents events, long now) {
        List<ServerPlayer> eyes = level.players().stream().filter(VoxyLods::shows).toList();
        here.keySet().removeIf(id -> eyes.stream().noneMatch(p -> p.getUUID().equals(id)));
        if (eyes.isEmpty()) return;
        List<Burst> all = new ArrayList<>();
        for (List<Detonation> of : List.of(events.past(), events.detonations())) for (Detonation d : of) all.add(new Burst(d, Long.MAX_VALUE));
        for (NuclearEvents.Cleared c : events.cleared()) all.add(new Burst(c.detonation(), c.until()));
        all.removeIf(b -> b.d.id() < events.tellFrom());
        zones.keySet().removeIf(id -> all.stream().noneMatch(b -> b.d.id() == id));
        if (all.isEmpty()) return;
        NuclearWorld world = NuclearWorld.get(level);
        IntOpenHashSet unsettled = new IntOpenHashSet();
        for (NuclearWorld.Settling s : world.settling(level)) unsettled.add(s.detonation());
        for (ServerPlayer p : eyes) {
            Told told = p.getData(ModAttachments.FAR_TOLD);
            boolean fresh = !here.containsKey(p.getUUID()) && p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < NEW && !VoxyLods.givenLand(p);
            Here h = here.computeIfAbsent(p.getUUID(), k -> new Here());
            // what is on its way to them may still be lost if they leave now
            boolean calm = h.todo.isEmpty() && h.later.isEmpty() && VoxyLods.hasAll(p) && FarLods.get(level).owesNothing(p.getUUID()), still = calm && h.calm;
            h.calm = calm;
            for (Burst b : all) {
                Detonation d = b.d;
                long[] zone = zones.computeIfAbsent(d.id(), k -> zone(d));
                LongOpenHashSet has = told.of(key(level, d));
                if (has.size() >= zone.length) continue;
                if (fresh && d.gameTime() < now) {
                    for (long s : zone) has.add(s);
                    continue;
                }
                boolean done = world.prep().zonePlanned(d.id()) || !unsettled.contains(d.id());
                Long2ObjectOpenHashMap<Telling> sent = h.sent.computeIfAbsent(d.id(), k -> new Long2ObjectOpenHashMap<>());
                for (long s : zone) {
                    if (has.contains(s)) continue;
                    if (!reaches(p.chunkPosition(), s)) {
                        h.since.remove(s);
                        if (sent.remove(s) != null) {
                            h.todo.removeIf(t -> t.square == s && t.burst.d.id() == d.id());
                            h.later.removeIf(l -> l.of.square == s && l.of.burst.d.id() == d.id());
                        }
                        continue;
                    }
                    long since = h.since.computeIfAbsent(s, k -> now), wave = arrives(d, s, false);
                    if (wave > now) continue;
                    if (wave > b.until) {
                        has.add(s);
                        continue;
                    }
                    if (since > wave + 2 && !sent.containsKey(s)) {
                        // a square is one region file: most of a zone may never have been saved
                        Telling t = new Telling(b, s, RegionFiles.present(RegionFiles.folder(level), ChunkPos.getX(s) << SQUARE, ChunkPos.getZ(s) << SQUARE));
                        sent.put(s, t);
                        h.todo.add(t);
                        still = h.calm = false;
                    }
                    LongOpenHashSet owed = h.owed.get(d.id());
                    if (still && done && arrives(d, s, true) < now - EVERY && (owed == null || !owed.contains(s) || !unsettled.contains(d.id()))) has.add(s);
                }
            }
            ChunkPos at = p.chunkPosition();
            h.todo.sort(Comparator.comparingDouble(t -> away(at, t.square)));
        }
    }

    /** The queues are gone through a little a tick, player by player: a zone has up to half a million chunks. */
    private void tell(ServerLevel level, WorkClock clock) {
        if (here.isEmpty()) return;
        // another begins each tick
        Map.Entry<UUID, Here> first = here.pollFirstEntry();
        here.putLast(first.getKey(), first.getValue());
        int left = MOST, loaded = LOADED;
        FarLods lods = FarLods.get(level);
        for (Map.Entry<UUID, Here> e : here.entrySet()) {
            Here h = e.getValue();
            for (int n = Math.min(LOADED, h.later.size()); n > 0 && loaded > 0; n--) {
                Later l = h.later.poll();
                Way way = tell(level, l.of, l.chunk, e.getKey(), h);
                if (way == Way.LATER) h.later.add(l);
                else if (way == Way.LIVE) loaded--;
            }
        }
        // in turn, a few chunks each: the places to wait in are everybody's
        for (boolean any = true; any; ) {
            any = false;
            for (Map.Entry<UUID, Here> e : here.entrySet()) {
                Here h = e.getValue();
                for (int n = TURN; n > 0 && !h.todo.isEmpty(); n--, left--) {
                    if (left <= 0 || loaded <= 0 || lods.toldWaiting() >= WAITING || left <= MOST - LEAST && !clock.canStart()) return;
                    any = true;
                    Telling t = h.todo.getFirst();
                    int i = t.next++;
                    if (t.next == SIDE * SIDE) h.todo.removeFirst();
                    long chunk = ChunkPos.asLong((ChunkPos.getX(t.square) << SQUARE) + (i & SIDE - 1), (ChunkPos.getZ(t.square) << SQUARE) + (i >> SQUARE));
                    Way way = tell(level, t, chunk, e.getKey(), h);
                    if (way == Way.LATER) h.later.add(new Later(t, chunk));
                    else if (way == Way.LIVE) loaded--;
                }
            }
        }
    }

    /**
     * A chunk was not read for these players, or for anybody ({@code null}), since it came into the world meanwhile: it is told from there, in its turn and once its ruins are written. The world itself tells only of
     * what changes, and ruins written long ago change no more: that piece of a city stood whole from afar for good.
     */
    void again(long chunk, @Nullable Set<UUID> players) {
        ChunkPos at = new ChunkPos(chunk);
        long square = ChunkPos.asLong(at.x >> SQUARE, at.z >> SQUARE);
        here.forEach((id, h) -> {
            if (players != null && !players.contains(id)) return;
            for (Long2ObjectOpenHashMap<Telling> of : h.sent.values()) {
                Telling t = of.get(square);
                if (t == null || NuclearPrep.horizontal(at, t.burst.d) > radius(t.burst.d)) continue;
                // of several bursts each for itself: one may have been called off before it got here, another's ruins may still be owed
                h.later.add(new Later(t, chunk));
                h.calm = false;
            }
        });
    }

    private enum Way { NONE, READ, LIVE, LATER }

    private static double away(ChunkPos at, long square) {
        return Math.hypot((ChunkPos.getX(square) + .5) * SIDE - at.x, (ChunkPos.getZ(square) + .5) * SIDE - at.z);
    }

    private static Way tell(ServerLevel level, Telling t, long chunk, UUID player, Here h) {
        Detonation d = t.burst.d;
        ChunkPos at = new ChunkPos(chunk);
        boolean here = FarLods.inWorld(level, chunk);
        if (!t.saved && !here || NuclearPrep.horizontal(at, d) > radius(d) || t.burst.until != Long.MAX_VALUE && !ScarQueue.reached(at, d, t.burst.until)) return Way.NONE;
        NuclearWorld world = NuclearWorld.get(level);
        if (here) {
            // its houses still stand in the world: it goes as it is once the ruins are written
            if (world.ruinsComing(chunk)) return Way.LATER;
            if (world.scars().queued(chunk)) {
                // and that may be long after: till then as its plan leaves it
                h.owed.computeIfAbsent(d.id(), k -> new LongOpenHashSet()).add(t.square);
            }
            FarLods.refresh(level, chunk, player);
            return Way.LIVE;
        }
        if (world.prep().hasRuins(d.id(), chunk, world.scars())) {
            FarLods.tell(level, chunk, player);
            return Way.READ;
        }
        // asked for when the wave came, but perhaps nobody was there to ask for: it waits for its plan as if they had been
        world.prep().askedAgain(level, chunk, world.scars());
        if (world.prep().expects(chunk)) FarLods.request(level, chunk, true);
        return Way.NONE;
    }

    private static String key(ServerLevel level, Detonation d) {
        return level.dimension().location() + "#" + d.id();
    }

    private static double radius(Detonation d) {
        return NuclearPrep.heavyRadius(d) + 16;
    }

    /** The squares with a chunk in the zone. */
    static long[] zone(Detonation d) {
        double radius = radius(d);
        int x = Mth.floor(d.burst().x) >> 4 + SQUARE, z = Mth.floor(d.burst().z) >> 4 + SQUARE, r = Mth.ceil(radius / (16 * SIDE)) + 1;
        LongArrayList in = new LongArrayList();
        for (int i = x - r; i <= x + r; i++) for (int j = z - r; j <= z + r; j++) if (distance(d, ChunkPos.asLong(i, j), false) <= radius) in.add(ChunkPos.asLong(i, j));
        return in.toLongArray();
    }

    /** From the burst to the nearest or the farthest point of a square, along the ground. */
    private static double distance(Detonation d, long square, boolean farthest) {
        double side = 16 * SIDE, x = ChunkPos.getX(square) * side - d.burst().x, z = ChunkPos.getZ(square) * side - d.burst().z;
        if (farthest) return Math.hypot(Math.max(Math.abs(x), Math.abs(x + side)), Math.max(Math.abs(z), Math.abs(z + side)));
        return Math.hypot(Math.max(0, Math.max(x, -x - side)), Math.max(0, Math.max(z, -z - side)));
    }

    /** The tick the wave comes to the square, or has passed all of it. */
    private static long arrives(Detonation d, long square, boolean farthest) {
        return d.gameTime() + (long) d.arrivalTicks(Math.hypot(distance(d, square, farthest), d.burst().y - d.groundY()));
    }

    /** All of the square is where changes are told to a player standing here. */
    static boolean reaches(ChunkPos at, long square) {
        int x = ChunkPos.getX(square) << SQUARE, z = ChunkPos.getZ(square) << SQUARE;
        return Math.max(Math.max(Math.abs(x - at.x), Math.abs(x + SIDE - 1 - at.x)), Math.max(Math.abs(z - at.z), Math.abs(z + SIDE - 1 - at.z))) <= FarLods.FAR_CHUNKS;
    }

    void clear() {
        here.clear();
        zones.clear();
    }
}
