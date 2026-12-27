package ua.zentix.incoming.client.sodium;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.caffeinemc.mods.sodium.client.render.chunk.ExtendedBlockEntityType;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobResult;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.NoData;
import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSectionCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.RuinsAhead;
import ua.zentix.incoming.mixin.sodium.BuiltSectionInfoAccess;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Sodium's finished sections of the second version of the world, kept until the wave shows them. Render thread, but for the results coming in. */
public final class SectionsAhead {
    /** Memory the kept sections may take. */
    private static final long MOST = 320L << 20;
    private static final DataLayer DARK = new DataLayer(0), BRIGHT = new DataLayer(15);

    /** A task of ours is being made: its blocks come from {@link #copies}. */
    public boolean building;
    private final Long2ObjectOpenHashMap<ChunkBuildOutput> held = new Long2ObjectOpenHashMap<>();
    private final ConcurrentLinkedQueue<ChunkJobResult<ChunkBuildOutput>> done = new ConcurrentLinkedQueue<>();
    private final AtomicInteger running = new AtomicInteger();
    private int generation;
    private long asked, early, other;
    private long bytes, made, shown, seeThrough, failed;
    @Nullable
    private Copies copies;

    @Nullable
    private static LodLight reading;

    private record LodLight(@Nullable DataLayer block, @Nullable DataLayer sky) {}

    /** The light of the section being copied from the second version; null: the world's. */
    @Nullable
    public static DataLayer light(LightLayer type) {
        LodLight l = reading;
        if (l == null) return null;
        DataLayer layer = type == LightLayer.BLOCK ? l.block : l.sky;
        return layer != null ? layer : DARK;
    }

    /** Copies of the ruined chunks, and of the world where there is none. */
    private static final class Copies extends ClonedChunkSectionCache {
        private final ClientLevel level;
        private final ClonedChunkSectionCache world;

        Copies(ClientLevel level, ClonedChunkSectionCache world) {
            super(level);
            this.level = level;
            this.world = world;
        }

        @Override
        public ClonedChunkSection acquire(int x, int y, int z) {
            RuinsAhead.Twin twin = RuinsAhead.twin(x, z);
            int i = y - level.getMinSection();
            if (twin == null || i < 0 || i >= twin.sections.length) return world.acquire(x, y, z);
            var s = twin.sections[i];
            reading = s == null ? new LodLight(null, BRIGHT) : new LodLight(s.blockLight(), s.skyLight());
            try {
                return new ClonedChunkSection(level, twin.chunk, twin.chunk.getSection(i), SectionPos.of(x, y, z));
            } finally {
                reading = null;
            }
        }
    }

    public ClonedChunkSectionCache copies(ClientLevel level, ClonedChunkSectionCache world) {
        if (copies == null || copies.level != level || copies.world != world) copies = new Copies(level, world);
        return copies;
    }

    /** Blocks drawn by data of their block entity (pipes, covers): the ruined copy has no block entities, so such a section is built when it comes. */
    public static boolean modelData(ClientLevel level, int x, int y, int z) {
        LevelChunk chunk = level.getChunk(x, z);
        for (BlockEntity e : chunk.getBlockEntities().values()) {
            if (e.getBlockPos().getY() >> 4 == y && e.getModelData() != ModelData.EMPTY) return true;
        }
        return false;
    }

    /** @param atOnce sections in Sodium's hands at once */
    public boolean room(int atOnce) {
        return running.get() < atOnce && bytes < MOST;
    }

    public Consumer<ChunkJobResult<ChunkBuildOutput>> start() {
        running.incrementAndGet();
        int of = generation;
        return result -> {
            running.decrementAndGet();
            if (of == generation) done.add(result);
            else free(result.unwrap());
        };
    }

    public void collect() {
        for (ChunkJobResult<ChunkBuildOutput> r; (r = done.poll()) != null; ) {
            ChunkBuildOutput out = r.unwrap();
            if (out == null) {
                failed++;
                continue;
            }
            // glass and water are sorted by the eye that sees them: built when they come
            if (out.translucentData != null && !(out.translucentData instanceof NoData)) {
                seeThrough++;
                free(out);
                continue;
            }
            long key = out.render.getPosition().asLong();
            if (RuinsAhead.twin(out.render.getChunkX(), out.render.getChunkZ()) == null) {
                free(out);
                continue;
            }
            bytes += out.getResultSize();
            made++;
            ChunkBuildOutput old = held.put(key, out);
            if (old != null) forget(old);
        }
    }

    public boolean holds(long section) {
        return held.containsKey(section);
    }

    public void forget(long section) {
        ChunkBuildOutput out = held.remove(section);
        if (out != null) forget(out);
    }

    /** The finished section, if its time has come. */
    @Nullable
    public ChunkBuildOutput take(ClientLevel level, RenderSection section, int frame) {
        if (held.isEmpty()) return null;
        long key = section.getPosition().asLong();
        ChunkBuildOutput out = held.get(key);
        asked++;
        if (out == null) return null;
        if (!RuinsAhead.due(section.getChunkX(), section.getChunkY(), section.getChunkZ())) {
            early++;
            return null;
        }
        held.remove(key);
        bytes -= out.getResultSize();
        if (out.render != section) {
            other++;
            free(out);
            return null;
        }
        blockEntities(level, section, out);
        shown++;
        RuinsAhead.shown(key);
        return new ChunkBuildOutput(section, frame, out.translucentData, out.info, out.meshes);
    }

    /** As Sodium's own task lists them. */
    private static void blockEntities(ClientLevel level, RenderSection section, ChunkBuildOutput out) {
        List<BlockEntity> global = new ArrayList<>(), culled = new ArrayList<>();
        for (BlockEntity e : level.getChunk(section.getChunkX(), section.getChunkZ()).getBlockEntities().values()) {
            if (e.getBlockPos().getY() >> 4 == section.getChunkY()) list(level, e, global, culled);
        }
        BuiltSectionInfoAccess info = (BuiltSectionInfoAccess) out.info;
        info.incoming$global(global.isEmpty() ? null : global.toArray(BlockEntity[]::new));
        info.incoming$culled(culled.isEmpty() ? null : culled.toArray(BlockEntity[]::new));
        info.incoming$flags(culled.isEmpty() ? out.info.flags & ~2 : out.info.flags | 2);
    }

    private static <E extends BlockEntity> void list(ClientLevel level, E e, List<BlockEntity> global, List<BlockEntity> culled) {
        BlockEntityRenderer<E> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(e);
        if (renderer == null || !ExtendedBlockEntityType.shouldRender(e.getType(), level, e.getBlockPos(), e)) return;
        (renderer.shouldRenderOffScreen(e) ? global : culled).add(e);
    }

    private void forget(ChunkBuildOutput out) {
        bytes -= out.getResultSize();
        free(out);
    }

    private static void free(@Nullable ChunkBuildOutput out) {
        if (out != null) out.destroy();
    }

    public void drop() {
        generation++;
        for (ChunkBuildOutput out : held.values()) free(out);
        held.clear();
        for (ChunkJobResult<ChunkBuildOutput> r; (r = done.poll()) != null; ) free(r.unwrap());
        bytes = made = shown = seeThrough = failed = 0;
    }

    @Override
    public String toString() {
        return "asked " + asked + " early " + early + " other " + other + ", built " + made + ", see-through " + seeThrough + ", failed " + failed + ", kept " + held.size() + " (" + (bytes >> 20) + " MB), shown " + shown;
    }
}
