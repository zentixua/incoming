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
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.BurntAhead;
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
    /** A thread builds a section in about this, ns (est.); sections in the builder's hands at most: the world's own wait behind them. */
    private static final long A_SECTION = 10_000_000L;
    private static final int MOST_AT_ONCE = 64;
    private static final DataLayer DARK = new DataLayer(0), BRIGHT = new DataLayer(15);

    /** A task of ours is being made: its blocks come from {@link #copies}. */
    public boolean building;
    /** By section: for the ruins, and for the time between the blow and the front ({@code RuinsAhead.Source#bare}). */
    private final Long2ObjectOpenHashMap<Held> held = new Long2ObjectOpenHashMap<>(), bare = new Long2ObjectOpenHashMap<>();
    /** And as the flash will leave it ({@code BurntAhead}); {@link #burntBytes} of {@link #bytes} are theirs. */
    private final Long2ObjectOpenHashMap<Held> burnt = new Long2ObjectOpenHashMap<>();
    private final ConcurrentLinkedQueue<Done> done = new ConcurrentLinkedQueue<>();
    private final AtomicInteger running = new AtomicInteger();
    /** Grows when all is dropped; read where a result comes in. */
    private volatile int generation;
    private long bytes, burntBytes, burntMost, made, shown;
    @Nullable
    private Copies copies;

    @Nullable
    private static LodLight reading;

    private record Done(@Nullable RuinsAhead.Picture of, ChunkJobResult<ChunkBuildOutput> result) {}

    private record Held(ChunkBuildOutput out, RuinsAhead.Picture of) {}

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
            LevelChunk ruined = RuinsAhead.blocks(x, z);
            int i = y - level.getMinSection();
            if (ruined == null || i < 0 || i >= ruined.getSectionsCount()) return world.acquire(x, y, z);
            if (RuinsAhead.litAsNow(x, z)) return new ClonedChunkSection(level, ruined, ruined.getSection(i), SectionPos.of(x, y, z));
            var s = RuinsAhead.light(x, z, i);
            reading = s == null ? new LodLight(null, BRIGHT) : new LodLight(s.blockLight(), s.skyLight());
            try {
                return new ClonedChunkSection(level, ruined, ruined.getSection(i), SectionPos.of(x, y, z));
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

    /** @param threads of the builder that may work on this */
    public boolean room(int threads) {
        // as many in its hands as they build in a frame: on a slow picture a pair a frame would leave them idle
        return running.get() < Math.min(MOST_AT_ONCE, (int) (threads * Math.max(1, RuinsAhead.frameTime() / A_SECTION))) && bytes < MOST;
    }

    /** Takes what a task just made from {@code source} gives. */
    public Consumer<ChunkJobResult<ChunkBuildOutput>> start(RuinsAhead.Picture source) {
        running.incrementAndGet();
        int of = generation;
        return result -> {
            running.decrementAndGet();
            done.add(new Done(of == generation ? source : null, result));
        };
    }

    public void collect() {
        for (Done d; (d = done.poll()) != null; ) {
            ChunkBuildOutput out = output(d.result);
            if (out == null) continue;
            // glass and water are sorted by the eye that sees them: built when they come
            boolean seeThrough = out.translucentData != null && !(out.translucentData instanceof NoData);
            if (seeThrough || d.of == null || !d.of.current()) {
                free(out);
                continue;
            }
            keep(out.render.getPosition().asLong(), out, d.of);
        }
    }

    /** Of two builds of one section the one begun later is kept, whichever ends first. */
    void keep(long section, ChunkBuildOutput out, RuinsAhead.Picture of) {
        var all = of(of);
        Held old = all.get(section);
        if (old != null && old.of.order() > of.order()) {
            free(out);
            return;
        }
        bytes += out.getResultSize();
        if (all == burnt) burntMost = Math.max(burntMost, burntBytes += out.getResultSize());
        made++;
        all.put(section, new Held(out, of));
        if (old != null) {
            if (all == burnt) burntBytes -= old.out.getResultSize();
            forget(old.out);
        }
    }

    private Long2ObjectOpenHashMap<Held> of(RuinsAhead.Picture of) {
        return switch (of) {
            case RuinsAhead.Source s -> s.bare() ? bare : held;
            case BurntAhead.Source s -> burnt;
        };
    }

    /** A model that fails on the copy (its block entity is not there) only costs the section: it is built when it comes. */
    @Nullable
    private static ChunkBuildOutput output(ChunkJobResult<ChunkBuildOutput> result) {
        try {
            return result.unwrap();
        } catch (RuntimeException e) {
            Incoming.LOG.debug("A section could not be built ahead", e);
            return null;
        }
    }

    public boolean holds(long section) {
        return held.containsKey(section) || bare.containsKey(section);
    }

    public void forget(long section) {
        Held whole = held.remove(section), before = bare.remove(section);
        if (whole != null) forget(whole.out);
        if (before != null) forget(before.out);
    }

    public boolean holdsBurnt(long section) {
        return burnt.containsKey(section);
    }

    public void forgetBurnt(long section) {
        Held old = burnt.remove(section);
        if (old == null) return;
        burntBytes -= old.out.getResultSize();
        forget(old.out);
    }

    /** What was taken since the last frame, bytes and sections: it goes to the card in this one. */
    private static long taken, count;
    /** For the log: the most of it in one frame. */
    private static long most, mostCount;

    public static long taken() {
        return taken;
    }

    public static void frame() {
        if (taken > most) {
            most = taken;
            mostCount = count;
        }
        taken = count = 0;
    }

    /** The finished section, if its time has come. */
    @Nullable
    public ChunkBuildOutput take(ClientLevel level, RenderSection section, int frame) {
        long key = section.getPosition().asLong();
        if (!burnt.isEmpty() && burnt.containsKey(key) && BurntAhead.due(key)) {
            Held flash = burnt.remove(key);
            long size = flash.out.getResultSize();
            bytes -= size;
            burntBytes -= size;
            if (flash.out.render != section) {
                free(flash.out);
                return null;
            }
            BurntAhead.shown(key);
            return now(level, section, flash.out, frame);
        }
        if (held.isEmpty() && bare.isEmpty()) return null;
        boolean early = bare.containsKey(key) && RuinsAhead.due(section.getChunkX(), section.getChunkY(), section.getChunkZ(), true);
        if (!early && !(held.containsKey(key) && RuinsAhead.due(section.getChunkX(), section.getChunkY(), section.getChunkZ(), false))) return null;
        Held ready = (early ? bare : held).remove(key), past = early ? null : bare.remove(key);
        if (past != null) forget(past.out);
        ChunkBuildOutput out = ready.out;
        bytes -= out.getResultSize();
        // the renderer made the section anew since, or the ground got other colours than foreseen
        if (out.render != section || RuinsAhead.repainted(level, section.getChunkX(), section.getChunkY(), section.getChunkZ(), early)) {
            free(out);
            return null;
        }
        RuinsAhead.shown(key, (RuinsAhead.Source) ready.of);
        return now(level, section, out, frame);
    }

    private ChunkBuildOutput now(ClientLevel level, RenderSection section, ChunkBuildOutput out, int frame) {
        blockEntities(level, section, out);
        taken += out.getResultSize();
        count++;
        shown++;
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
        for (Held h : held.values()) free(h.out);
        for (Held h : bare.values()) free(h.out);
        for (Held h : burnt.values()) free(h.out);
        held.clear();
        bare.clear();
        burnt.clear();
        for (Done d; (d = done.poll()) != null; ) free(output(d.result));
        bytes = burntBytes = burntMost = made = shown = 0;
    }

    /** The renderer ends: what its threads finish while they stop comes in after a drop, and nobody collects it any more. */
    public void end(Runnable stopThreads) {
        stopThreads.run();
        drop();
    }

    @Override
    public String toString() {
        return made + " sections built, " + shown + " shown, " + (bytes >> 20) + " MB kept, of the burnt land at most " + (burntMost >> 20) + "; the most shown in one frame " + mostCount + " sections, " + (most >> 10) + " KB";
    }
}
