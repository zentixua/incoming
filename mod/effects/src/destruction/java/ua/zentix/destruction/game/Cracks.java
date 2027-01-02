package ua.zentix.destruction.game;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import ua.zentix.base.Base;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * Blocks that bent and held. They are saved with their chunk, wear the game's own cracks for players near by, and the next blast finds
 * them the weaker for it.
 */
public final class Cracks {
    /** Strain below it is not seen and not kept. */
    public static final float SEEN = .2f;
    /** How near a player sees them, blocks; how many at once; ticks between two looks; ticks after which the game would forget a crack. */
    private static final int NEAR = 40, MOST = 512, EVERY = 10, AGAIN = 300;

    private record Crack(float strain, BlockState of) {}

    private record Saved(long at, float strain, BlockState of) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Saved::at), Codec.floatRange(0, 1).fieldOf("strain").forGetter(Saved::strain),
                BlockState.CODEC.fieldOf("of").forGetter(Saved::of)).apply(i, Saved::new));
    }

    /** Of one chunk, by {@link BlockPos#asLong}. */
    private static final class Here {
        static final Codec<Here> CODEC = Saved.CODEC.listOf().promotePartial(why -> {}).xmap(l -> {
            Here h = new Here();
            for (Saved s : l) h.all.put(s.at, new Crack(s.strain, s.of));
            return h;
        }, h -> {
            List<Saved> l = new ArrayList<>();
            h.all.forEach((at, c) -> l.add(new Saved(at, c.strain, c.of)));
            return l;
        });
        final Long2ObjectOpenHashMap<Crack> all = new Long2ObjectOpenHashMap<>();
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Here>> HERE = ATTACHMENTS.register("cracks", () -> AttachmentType.builder(() -> new Here()).serialize(Here.CODEC, h -> !h.all.isEmpty()).build());

    /** Chunks of a world in memory with something cracked in them; a few that have no more may stand among them till they are looked at. Not saved. */
    private static final Supplier<AttachmentType<LongOpenHashSet>> WHERE = ATTACHMENTS.register("cracked_chunks", () -> AttachmentType.builder(() -> new LongOpenHashSet()).build());

    private record Seen(long at, int stage, double far) {}

    /** What a player was told: stage in the low four bits, the tick over them. */
    private final Map<UUID, Long2LongOpenHashMap> told = new HashMap<>();
    private final Map<UUID, ServerLevel> where = new HashMap<>();

    public static void register(IEventBus mod) {
        ATTACHMENTS.register(mod);
    }

    private static LevelChunk chunk(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x, z);
    }

    /** The block has bent this far by now ({@link ua.zentix.destruction.law.Break#strain}). */
    public static void set(ServerLevel level, BlockPos at, float strain) {
        LevelChunk c = strain < SEEN ? null : chunk(level, at.getX() >> 4, at.getZ() >> 4);
        if (c == null) return;
        BlockState s = c.getBlockState(at);
        Stuff.Form form = Materials.of(s).form();
        if (form != Stuff.Form.PLATE && form != Stuff.Form.PANE) return;
        Here here = c.getData(HERE);
        Crack old = here.all.get(at.asLong());
        if (old != null && old.of == s && old.strain >= strain) return;
        here.all.put(at.asLong(), new Crack(Math.min(1, strain), s));
        level.getData(WHERE).add(c.getPos().toLong());
        c.setUnsaved(true);
    }

    /** A chunk comes with the cracks it was saved with. */
    public static void onLoad(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk c && c.hasData(HERE)) level.getData(WHERE).add(c.getPos().toLong());
    }

    /** Somebody put a block there: it is a new one. */
    public static void forget(ServerLevel level, BlockPos at) {
        LevelChunk c = chunk(level, at.getX() >> 4, at.getZ() >> 4);
        if (c != null && c.hasData(HERE) && c.getData(HERE).all.remove(at.asLong()) != null) c.setUnsaved(true);
    }

    /** The cells with the cracks of the box as they are now, for the laws on any thread; the same cells if there are none. */
    public static Cells with(ServerLevel level, BoundingBox box, Cells cells) {
        Long2FloatOpenHashMap found = in(level, box);
        if (found.isEmpty()) return cells;
        return new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                return cells.at(x, y, z);
            }

            @Override
            public boolean loosened(int x, int y, int z) {
                return cells.loosened(x, y, z);
            }

            @Override
            public double strain(int x, int y, int z) {
                return found.get(BlockPos.asLong(x, y, z));
            }
        };
    }

    /** What is cracked in the box, by {@link BlockPos#asLong}, and how far it has bent. Server thread. */
    public static Long2FloatOpenHashMap in(ServerLevel level, BoundingBox box) {
        Long2FloatOpenHashMap found = new Long2FloatOpenHashMap();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
            LevelChunk c = chunk(level, x, z);
            if (c == null || !c.hasData(HERE)) continue;
            for (var e : c.getData(HERE).all.long2ObjectEntrySet()) {
                BlockPos p = BlockPos.of(e.getLongKey());
                if (box.isInside(p) && c.getBlockState(p) == e.getValue().of) found.put(e.getLongKey(), e.getValue().strain);
            }
        }
        return found;
    }

    /** Shows the players what is cracked near them. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) return;
        told.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        where.keySet().retainAll(told.keySet());
        Map<ServerLevel, Long2ObjectOpenHashMap<List<Seen>>> cracked = new HashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) show(p, server.getTickCount(), cracked.computeIfAbsent(p.serverLevel(), l -> new Long2ObjectOpenHashMap<>()));
    }

    /** What is cracked in a chunk; a block that is another by now is forgotten. */
    private static List<Seen> cracked(ServerLevel level, long chunk) {
        LongOpenHashSet where = level.getData(WHERE);
        if (!where.contains(chunk)) return List.of();
        LevelChunk c = chunk(level, ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
        // one at the edge of a view comes back without a word: it stays noted
        if (c == null) return List.of();
        if (!c.hasData(HERE) || c.getData(HERE).all.isEmpty()) {
            where.remove(chunk);
            return List.of();
        }
        List<Seen> found = new ArrayList<>();
        boolean gone = false;
        for (var it = c.getData(HERE).all.long2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (c.getBlockState(BlockPos.of(e.getLongKey())) != e.getValue().of) {
                it.remove();
                gone = true;
            } else found.add(new Seen(e.getLongKey(), Math.min(9, (int) (e.getValue().strain * 10)), 0));
        }
        if (gone) c.setUnsaved(true);
        return found.isEmpty() ? List.of() : found;
    }

    /** @param cracked of this look, by chunk: players who stand together share it, forty bots of a team went through the same 81 chunks each */
    private void show(ServerPlayer p, int now, Long2ObjectOpenHashMap<List<Seen>> cracked) {
        ServerLevel level = p.serverLevel();
        Long2LongOpenHashMap was = told.get(p.getUUID());
        // a client keeps the cracks of a place through a change of worlds
        if (was != null && where.get(p.getUUID()) != level) for (long at : was.keySet()) tell(p, at, -1);
        if (where.put(p.getUUID(), level) != level || was == null) was = new Long2LongOpenHashMap();
        List<Seen> near = new ArrayList<>();
        Long2LongOpenHashMap is = new Long2LongOpenHashMap();
        BlockPos eye = p.blockPosition();
        int cx = SectionPos.blockToSectionCoord(eye.getX()), cz = SectionPos.blockToSectionCoord(eye.getZ()), r = (NEAR >> 4) + 1;
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            long key = ChunkPos.asLong(x, z);
            List<Seen> here = cracked.get(key);
            if (here == null) cracked.put(key, here = cracked(level, key));
            for (Seen s : here) {
                BlockPos at = BlockPos.of(s.at);
                if (at.closerThan(eye, NEAR)) near.add(new Seen(s.at, s.stage, at.distSqr(eye)));
            }
        }
        if (near.size() > MOST) near.sort(Comparator.comparingDouble(Seen::far));
        for (int i = 0; i < Math.min(MOST, near.size()); i++) {
            Seen s = near.get(i);
            long old = was.getOrDefault(s.at, -1);
            boolean fresh = old < 0 || (old & 15) != s.stage || now - (old >> 4) >= AGAIN;
            if (fresh) tell(p, s.at, s.stage);
            is.put(s.at, fresh ? (long) now << 4 | s.stage : old);
        }
        for (long at : was.keySet()) if (!is.containsKey(at)) tell(p, at, -1);
        told.put(p.getUUID(), is);
    }

    private static void tell(ServerPlayer p, long at, int stage) {
        // the game keeps one crack for each breaker, and breakers are entities, whose numbers are positive
        p.connection.send(new ClientboundBlockDestructionPacket(Long.hashCode(at * 0x9E3779B97F4A7C15L) | Integer.MIN_VALUE, BlockPos.of(at), stage));
    }
}
