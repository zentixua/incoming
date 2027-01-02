package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.replay.FarLand;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.client.lod.LodRefreshHints;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.compat.HandleFailures;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.LodDiag;
import ua.zentix.incoming.net.S2C;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.BitSet;
import java.util.List;

/**
 * Chunks absent on the client go into Voxy LODs ({@link S2C.VoxyChunk} from {@code compat/VoxyLods}: distant ruins,
 * craters, detonation marks, district lamps). Voxy has no API: sections use its static
 * {@code VoxelIngestService.rawIngest(WorldIdentifier, LevelChunkSection, x, y, z, blockLight, skyLight)}, the same
 * method LOD Server Support ({@code compat/VoxyCompat}, MIT) uses for server chunks and Voxy for its own; via
 * {@link MethodHandle}, without mixins. World is {@code WorldIdentifier.of(Level)}. If unavailable, log one line,
 * tell the server Voxy is absent, and receive no packets. Voxy 0.2.16 (via Roxy) accepts sections from any thread:
 * decoding and ingestion run on the network thread.
 * <p>
 * Remember which chunks the client received from the mod in this world (bounded recovery hints): if LOD Server Support later
 * writes the same chunk from the server's disk to Voxy (its first check; no distant ruins on disk), the client names
 * it to the server ({@link C2S.VoxyStale}, {@link #tick}), which sends the copy again.
 */
public final class VoxyIngest {
    static {
        LeftWorld.session(VoxyIngest::reset);
    }

    @Nullable
    private static MethodHandle worldOf, rawIngest, instanceOf, ingestService, taskCount;
    // Coordinate-only, best-effort recovery: history and a burst of callbacks must both stay bounded.
    private static final LodRefreshHints HINTS = new LodRefreshHints(C2S.VoxyStale.REMEMBERED, 4096);
    private static volatile boolean broken;
    @Nullable
    private static volatile ClientLevel ingested;

    private VoxyIngest() {}

    /** At client startup: whether Voxy is installed and its methods were found. */
    static void init() {
        if (!ModList.get().isLoaded("voxy")) return;
        try {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            ClassLoader loader = VoxyIngest.class.getClassLoader();
            Class<?> id = Class.forName("me.cortex.voxy.commonImpl.WorldIdentifier", false, loader);
            Class<?> ingest = Class.forName("me.cortex.voxy.common.world.service.VoxelIngestService", false, loader);
            worldOf = lookup.findStatic(id, "of", MethodType.methodType(id, Level.class)).asType(MethodType.methodType(Object.class, Level.class));
            rawIngest = lookup.findStatic(ingest, "rawIngest", MethodType.methodType(boolean.class, id, LevelChunkSection.class,
                    int.class, int.class, int.class, DataLayer.class, DataLayer.class)).asType(MethodType.methodType(boolean.class, Object.class,
                    LevelChunkSection.class, int.class, int.class, int.class, DataLayer.class, DataLayer.class));
            Class<?> common = Class.forName("me.cortex.voxy.commonImpl.VoxyCommon", false, loader);
            Class<?> instance = Class.forName("me.cortex.voxy.commonImpl.VoxyInstance", false, loader);
            instanceOf = lookup.findStatic(common, "getInstance", MethodType.methodType(instance)).asType(MethodType.methodType(Object.class));
            ingestService = lookup.findVirtual(instance, "getIngestService", MethodType.methodType(ingest))
                    .asType(MethodType.methodType(Object.class, Object.class));
            taskCount = lookup.findVirtual(ingest, "getTaskCount", MethodType.methodType(int.class))
                    .asType(MethodType.methodType(int.class, Object.class));
            Incoming.LOG.info("Voxy: changed chunks the client has not loaded go into its LODs (VoxelIngestService.rawIngest)");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            worldOf = null;
            rawIngest = null;
            Incoming.LOG.warn("Voxy: its classes differ from Voxy 0.2.16 the mod calls ({}) — strike damage far away shows in Voxy only when you get there", e.toString());
        }
    }

    /** The mod writes chunks to Voxy. */
    public static boolean available() {
        return rawIngest != null && !broken;
    }

    /**
     * Queued (not yet started) Voxy ingest sections at which LOD Server Support halts its own column requests
     * ({@code LodRequestManager.INGEST_BACKLOG_HALT_SECTIONS}, 6144 in 0.19–0.20). LSS calls {@code rawIngest} for every section of every column
     * it receives and paces itself to keep this queue in the thousands while it fills its radius, so the queue is never
     * empty then. Waiting for an empty queue held every acknowledgement for seconds: on Zearth 07.11.2026, with LSS
     * refilling a wiped Voxy database, ruin LODs went out at 73–122 chunks a minute and 48 % were dropped from the full
     * player queue. Above this mark Voxy is behind even by LSS's measure, and the batch waits.
     */
    static final int INGEST_HALT_SECTIONS = 6144;

    /** Voxy's queue (sections waiting, {@code getTaskCount}) is deeper than LSS lets its own requests go. */
    static boolean backlogged(int queued) {
        return queued > INGEST_HALT_SECTIONS;
    }

    /** Public Voxy service counter: never acknowledge another batch while its background queue is backed up. */
    static boolean backlogged() {
        int queued = taskCount();
        return queued >= 0 && backlogged(queued);
    }

    /** Voxy's queued ingest sections ({@code getTaskCount}); -1 without Voxy or its instance. */
    static int taskCount() {
        if (!available()) return -1;
        try {
            Object instance = instanceOf.invoke();
            if (instance == null) return -1;
            Object service = ingestService.invoke(instance);
            return service == null ? -1 : (int) taskCount.invoke(service);
        } catch (LinkageError | Exception error) {
            broken = true;
            Incoming.LOG.warn("Voxy: cannot measure ingest backlog; stopping Incoming LOD delivery ({})", error.toString());
            return -1;
        } catch (Throwable error) {
            throw HandleFailures.propagate(error);
        }
    }

    /** {@link LodDiag}: bytes and {@code rawIngest} time of the current batch (network thread). */
    private static long diagBytes, diagIngestNanos;

    static void diagReset() {
        diagBytes = 0;
        diagIngestNanos = 0;
    }

    static long diagBytes() {
        return diagBytes;
    }

    static long diagIngestNanos() {
        return diagIngestNanos;
    }

    /** World login: tell the server whether to send chunks. */
    static void login() {
        reset();
        if (available()) PacketDistributor.sendToServer(new C2S.LodMods(true));
    }

    /** Server chunk into Voxy; network thread. */
    static void accept(S2C.VoxyChunk p) {
        MethodHandle of = worldOf, raw = rawIngest;
        ClientLevel level = Minecraft.getInstance().level;
        // Flashback replay: its far land follows the recording by itself (client/replay/FarReplay).
        if (of == null || raw == null || broken || level == null || Replay.active() || !level.dimension().location().equals(p.dimension())) return;
        if (ingested != level) {
            ingested = level;
            HINTS.begin(level);
        }
        long diagStart = LodDiag.ON ? System.nanoTime() : 0;
        try {
            Object world = of.invoke((Level) level);
            if (world == null) return;
            List<LodSections.Section> sections = LodSections.read(p.sections(), level.registryAccess().registryOrThrow(Registries.BIOME));
            TerrainTiles.farChanged(level, p.x(), p.z(), sections);
            FarLand.struck(p.x(), p.z());
            for (LodSections.Section s : sections) {
                boolean ok = (boolean) raw.invoke(world, s.blocks(), p.x(), s.y(), p.z(), s.blockLight(), s.skyLight());
                if (!ok) return;
            }
            HINTS.remember(level, ChunkPos.asLong(p.x(), p.z()));
            if (LodDiag.ON) {
                diagBytes += p.sections().length;
                diagIngestNanos += System.nanoTime() - diagStart;
            }
        } catch (LinkageError e) {
            broken = true;
            Incoming.LOG.warn("Voxy: rawIngest no longer matches ({}) — strike damage far away shows in Voxy only when you get there", e.toString());
        } catch (Exception e) {
            Incoming.LOG.warn("Voxy: changed chunk {} {} not put into its LODs", p.x(), p.z(), e);
        } catch (Throwable e) {
            throw HandleFailures.propagate(e);
        }
    }

    /**
     * LOD Server Support wrote a chunk of world {@code level} to Voxy (LSS thread): if sent by the mod, notify the server
     * to resend it (LSS sends an unloaded chunk from disk, without ruins).
     */
    static void overwritten(ClientLevel level, int x, int z) {
        if (level != ingested) return;
        HINTS.overwritten(level, ChunkPos.asLong(x, z));
    }

    /** Chunks the client holds and Voxy is to be told of, the longest waiting first. */
    private static final Long2ObjectLinkedOpenHashMap<Held> HELD = new Long2ObjectLinkedOpenHashMap<>();
    /** Sections of them handed over a tick, none while Voxy has this many waiting: it meshes each again, on cores a wave needs. */
    private static final int HELD_A_TICK = 48, HELD_HALT = 256;
    /** Ticks a chunk waits after it came last: sent twice in a row (lamps out, then ruins) it goes once. Its light is in by then, or is waited for up to so long. */
    private static final int HELD_WAIT = 20, HELD_WAIT_LIGHT = 200;

    @Nullable
    private static ClientLevel heldIn;

    private record Held(LevelChunk chunk, BitSet sections, long since) {}

    /**
     * A chunk the client holds came again whole with other blocks (render thread): Voxy looks at a held chunk only when it is added or unloaded and where Sodium's section
     * turns empty, so a fallen house would go on hanging in its far picture.
     *
     * @param masks what changed, section by section ({@link SectionMarks})
     */
    public static void changed(LevelChunk chunk, int[] masks) {
        if (!available() || Replay.active()) return;
        BitSet sections = new BitSet(masks.length);
        // the light over and under what fell is another too
        for (int i = 0; i < masks.length; i++) if ((masks[i] & ~SectionMarks.COLOURS) != 0) sections.set(Math.max(0, i - 1), Math.min(masks.length, i + 2));
        if (sections.isEmpty()) return;
        Held had = HELD.remove(chunk.getPos().toLong());
        if (had != null) sections.or(had.sections);
        HELD.put(chunk.getPos().toLong(), new Held(chunk, sections, chunk.getLevel().getGameTime()));
    }

    /**
     * The server takes a chunk back (render thread, its light still there): if it waits, it goes now, Voxy itself takes a leaving chunk only beside Bobby.
     * Not NeoForge's unload event: after a jump the old chunks are out of the client's range, and it is not posted for them.
     */
    public static void leaving(ClientLevel level, ChunkPos pos) {
        Held held = level == heldIn ? HELD.remove(pos.toLong()) : null;
        if (held != null && !WaveFalls.foretold(pos.toLong())) handOver(level, held.chunk, held.sections);
    }

    private static void held(ClientLevel level) {
        for (int sent = 0; sent < HELD_A_TICK && !HELD.isEmpty(); ) {
            long key = HELD.firstLongKey(), waited = level.getGameTime() - HELD.get(key).since;
            if (waited < HELD_WAIT || waited < HELD_WAIT_LIGHT && !level.isLightUpdateQueueEmpty() || taskCount() > HELD_HALT) return;
            Held held = HELD.removeFirst();
            if (WaveFalls.foretold(key)) {
                HELD.put(key, new Held(held.chunk, held.sections, level.getGameTime()));
                continue;
            }
            handOver(level, held.chunk, held.sections);
            sent += held.sections.cardinality();
        }
    }

    private static void handOver(ClientLevel level, LevelChunk chunk, BitSet sections) {
        MethodHandle of = worldOf, raw = rawIngest;
        if (of == null || raw == null || broken) return;
        try {
            Object world = of.invoke((Level) level);
            if (world == null) return;
            int top = chunk.getHighestFilledSectionIndex();
            for (int s = sections.nextSetBit(0); s >= 0; s = sections.nextSetBit(s + 1)) {
                LevelChunkSection live = chunk.getSection(s);
                SectionPos at = SectionPos.of(chunk.getPos(), chunk.getMinSection() + s);
                DataLayer sky = light(level, LightLayer.SKY, at);
                // over the ground the engine keeps no layer: full daylight
                if (sky == null && s > top && level.dimensionType().hasSkyLight()) sky = new DataLayer(15);
                raw.invoke(world, new LevelChunkSection(SectionMarks.copy(live.getStates()), live.getBiomes()), at.x(), at.y(), at.z(), light(level, LightLayer.BLOCK, at), sky);
            }
        } catch (LinkageError e) {
            broken = true;
            Incoming.LOG.warn("Voxy: rawIngest no longer matches ({}) — ruins show in its far picture only after a rejoin", e.toString());
        } catch (Exception e) {
            Incoming.LOG.warn("Voxy: changed chunk {} not put into its LODs", chunk.getPos(), e);
        } catch (Throwable e) {
            throw HandleFailures.propagate(e);
        }
    }

    /** A copy: Voxy reads it later, on its own threads. */
    @Nullable
    private static DataLayer light(ClientLevel level, LightLayer type, SectionPos at) {
        DataLayer layer = level.getLightEngine().getLayerListener(type).getDataLayerData(at);
        return layer == null ? null : layer.copy();
    }

    /** Release the previous world immediately on logout/reset, even if the next session has no LOD packets. */
    static void reset() {
        ingested = null;
        HINTS.reset();
        HELD.clear();
        heldIn = null;
    }

    /** Client tick: report overwritten chunks at the server's bounded request rate. */
    static void tick() {
        var minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.getConnection() == null) return;
        if (heldIn != level) {
            HELD.clear();
            heldIn = level;
        }
        if (!HELD.isEmpty()) held(level);
        long[] batch = HINTS.take(level, C2S.VoxyStale.PER_TICK);
        if (batch.length > 0) PacketDistributor.sendToServer(new C2S.VoxyStale(batch));
    }
}
