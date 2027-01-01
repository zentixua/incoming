package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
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
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.RegionFiles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    /** Played less than this, ticks: they have no far picture of this world that could be out of date. */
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

    /** A player since they are here with a far picture: since when each square is within its reach, and what they were sent afterwards, by burst. */
    private static final class Here {
        final Long2LongOpenHashMap since = new Long2LongOpenHashMap();
        final Map<Integer, LongOpenHashSet> sent = new HashMap<>();
    }

    private final Map<UUID, Here> here = new HashMap<>();
    private final Map<Integer, long[]> zones = new HashMap<>();

    void tick(ServerLevel level, NuclearEvents events, long now) {
        if (now % EVERY != 0) return;
        List<ServerPlayer> eyes = level.players().stream().filter(VoxyLods::shows).toList();
        here.keySet().removeIf(id -> eyes.stream().noneMatch(p -> p.getUUID().equals(id)));
        if (eyes.isEmpty()) return;
        List<Detonation> all = new ArrayList<>();
        for (List<Detonation> of : List.of(events.past(), events.detonations())) for (Detonation d : of) if (d.id() >= events.tellFrom()) all.add(d);
        zones.keySet().removeIf(id -> all.stream().noneMatch(d -> d.id() == id));
        if (all.isEmpty()) return;
        NuclearWorld world = NuclearWorld.get(level);
        for (ServerPlayer p : eyes) {
            Told told = p.getData(ModAttachments.FAR_TOLD);
            boolean first = !here.containsKey(p.getUUID()), fresh = first && p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < NEW;
            Here h = here.computeIfAbsent(p.getUUID(), k -> new Here());
            for (Detonation d : all) {
                long[] zone = zones.computeIfAbsent(d.id(), k -> zone(d));
                LongOpenHashSet has = told.of(key(level, d));
                if (has.size() >= zone.length) continue;
                if (fresh && d.gameTime() < now) {
                    for (long s : zone) has.add(s);
                    continue;
                }
                LongOpenHashSet sent = h.sent.computeIfAbsent(d.id(), k -> new LongOpenHashSet());
                // what is on its way to them may still be lost if they leave now
                boolean still = world.farDone(level, d) && FarLods.get(level).owesNothing(p.getUUID()) && VoxyLods.hasAll(p);
                for (long s : zone) {
                    if (has.contains(s)) continue;
                    if (!reaches(p.chunkPosition(), s)) {
                        h.since.remove(s);
                        sent.remove(s);
                        continue;
                    }
                    long since = h.since.computeIfAbsent(s, k -> now), wave = arrives(d, s, false);
                    if (wave > now) continue;
                    if (since > wave && sent.add(s)) {
                        send(level, d, s, p.getUUID());
                        still = false;
                    }
                    if (still && arrives(d, s, true) < now - EVERY) has.add(s);
                }
            }
        }
    }

    private static void send(ServerLevel level, Detonation d, long square, UUID player) {
        double radius = radius(d);
        NuclearWorld world = NuclearWorld.get(level);
        // a square is one region file: most of a zone may never have been saved
        boolean saved = RegionFiles.present(RegionFiles.folder(level), ChunkPos.getX(square) << SQUARE, ChunkPos.getZ(square) << SQUARE);
        for (int i = 0; i < SIDE * SIDE; i++) {
            ChunkPos c = new ChunkPos((ChunkPos.getX(square) << SQUARE) + (i & SIDE - 1), (ChunkPos.getZ(square) << SQUARE) + (i >> SQUARE));
            // the others' come to all who are here, as they are made
            if ((saved || FarLods.inWorld(level, c.toLong())) && NuclearPrep.horizontal(c, d) <= radius && world.prep().hasRuins(d.id(), c.toLong(), world.scars())) FarLods.tell(level, c.toLong(), player);
        }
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
