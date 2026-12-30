package ua.zentix.incoming.client.replay;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import me.cortex.voxy.common.voxelization.VoxelizedSection;
import me.cortex.voxy.common.voxelization.WorldVoxilizedSectionMipper;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldUpdater;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * A replay's far land follows its position: what the recording says a section held ({@link FarPast}) is given to Voxy by its own way, forwards and backwards. Only into the copy a
 * replay has ({@link FarCopy}), never into the player's database. A recording without such a story is left as Voxy shows it.
 */
public final class FarReplay {
    private static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 4);
    /** An export waits for its far land, but not for ever, seconds; and Voxy for a frame's meshes, between two ticks of a slow motion too. */
    private static final int PATIENCE = 120, FRAME_PATIENCE = 600;
    private static final int THROWN = 3;
    private static final ExecutorService WORK = Executors.newFixedThreadPool(THREADS, r -> {
        Thread t = new Thread(r, "Incoming replay far land");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    /** Made at its first use: this class is asked at the end of every world, and must load beside a Voxy that has no such section. */
    private static final ThreadLocal<VoxelizedSection> SECTION = new ThreadLocal<>();

    @Nullable
    private static FarReplay now;
    private static boolean broken;

    private final WorldEngine engine;
    private final Registry<Biome> biomes;
    private final FarPast past;
    private final FarPast.Land land;
    /** The state each section was given last. */
    private final Long2LongOpenHashMap given = new Long2LongOpenHashMap();
    private volatile boolean left;
    private int place = Integer.MIN_VALUE, jumped = Integer.MIN_VALUE;
    @Nullable
    private CompletableFuture<Void> working;

    private FarReplay(WorldEngine engine, ClientLevel level, FarPast past, FarPast.Land land) {
        this.engine = engine;
        this.past = past;
        this.land = land;
        biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
    }

    /** Client tick of a replay. */
    public static void tick(ClientLevel level) {
        if (broken) return;
        try {
            boolean exporting = FlashbackReplay.exporting();
            FarPast past = Replay.farPast(exporting ? PATIENCE : 0);
            FarPast.Land land = past == null ? null : past.land(level.dimension().location().toString());
            WorldEngine engine = land == null ? null : VoxyWorld.of(level);
            if (engine == null || !(engine.storage instanceof FarCopy)) {
                replace(null);
                FinishedFrames.want(false, FRAME_PATIENCE);
                return;
            }
            FarReplay r = now;
            if (r == null || r.engine != engine || r.past != past) replace(r = new FarReplay(engine, level, past, land));
            FinishedFrames.want(exporting, FRAME_PATIENCE);
            int place = (int) Replay.position();
            if (exporting) r.jump(place);
            r.go(place);
            // a video's frames are not in real time: none is drawn with the land of another moment
            while (exporting && r.working != null) {
                r.working.get(PATIENCE, TimeUnit.SECONDS);
                r.go(place);
            }
        } catch (LinkageError | RuntimeException | java.util.concurrent.ExecutionException | TimeoutException e) {
            off(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The replay is left: what is being given ends first, or Voxy, closing, would wait for a section saved too late. */
    public static void reset() {
        FarReplay r = now;
        now = null;
        if (r == null) return;
        FinishedFrames.want(false, FRAME_PATIENCE);
        r.left = true;
        if (r.working == null) return;
        try {
            r.working.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | TimeoutException e) {
            Incoming.LOG.warn("Replay: far land was left half given", e);
        }
    }

    private static void replace(@Nullable FarReplay next) {
        if (now != null) now.left = true;
        now = next;
    }

    private static void off(Throwable e) {
        broken = true;
        FinishedFrames.want(false, FRAME_PATIENCE);
        replace(null);
        Incoming.LOG.warn("Replay: far land stays as it is, Voxy cannot be given the recorded one", e);
    }

    /** Voxy draws a frame with the meshes of the one before it: after a jump, till the video goes on from there, some frames are drawn for nothing. */
    private void jump(int to) {
        boolean far = place == Integer.MIN_VALUE || Math.abs(to - place) > Replay.Markers.STEP;
        if (far) FlashbackReplay.throwAway(THROWN);
        else if (jumped != Integer.MIN_VALUE && to != jumped) FlashbackReplay.throwAway(0);
        else return;
        jumped = far ? to : Integer.MIN_VALUE;
    }

    /** One passage at a time, to where the replay stands when it begins. */
    private void go(int to) {
        if (working != null) {
            if (!working.isDone()) return;
            working.join();
            working = null;
        }
        if (to == place) return;
        int from = place;
        place = to;
        // Voxy closes a world only when nobody holds it
        engine.acquireRef();
        working = CompletableFuture.supplyAsync(() -> plan(from, to), WORK).thenCompose(this::give).whenComplete((v, t) -> engine.releaseRef());
    }

    /** What is to be given on the way between two ticks: by frame of the recording, sections and their states. */
    private Int2ObjectOpenHashMap<LongArrayList> plan(int from, int to) {
        Int2ObjectOpenHashMap<LongArrayList> frames = new Int2ObjectOpenHashMap<>();
        LongIterator sections = (from == Integer.MIN_VALUE ? land.sections() : land.between(from, to)).iterator();
        int count = 0;
        while (sections.hasNext()) {
            long at = sections.nextLong(), state = land.at(at, to);
            if (given.containsKey(at) && given.get(at) == state) continue;
            given.put(at, state);
            LongArrayList of = frames.computeIfAbsent(FarPast.frame(state), k -> new LongArrayList());
            of.add(at);
            of.add(state);
            count++;
        }
        if (from == Integer.MIN_VALUE) Incoming.LOG.info("Replay: far land as it was at tick {}: {} sections of {}", to, count, past);
        return frames;
    }

    private CompletableFuture<Void> give(Int2ObjectOpenHashMap<LongArrayList> frames) {
        List<CompletableFuture<Void>> parts = new ArrayList<>();
        frames.int2ObjectEntrySet().forEach(e -> {
            int frame = e.getIntKey();
            LongArrayList of = e.getValue();
            parts.add(CompletableFuture.runAsync(() -> give(frame, of), WORK));
        });
        return CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new));
    }

    private void give(int frame, LongArrayList of) {
        if (closing()) return;
        long[][] states = past.read(frame);
        Mapper mapper = engine.getMapper();
        Names names = new Names(mapper, biomes, past.names(frame));
        VoxelizedSection empty = SECTION.get();
        if (empty == null) SECTION.set(empty = VoxelizedSection.createEmpty());
        for (int i = 0; i < of.size() && !closing(); i += 2) {
            long at = of.getLong(i);
            long[] from = states[FarPast.number(of.getLong(i + 1))];
            VoxelizedSection to = empty.setPosition(SectionPos.x(at), SectionPos.y(at), SectionPos.z(at));
            int full = 0;
            for (int v = 0; v < FarPast.VOXELS; v++) if (!Mapper.isAir(to.section[v] = names.here(from[v]))) full++;
            to.lvl0NonAirCount = full;
            WorldVoxilizedSectionMipper.mipSection(to, mapper);
            WorldUpdater.insertUpdate(engine, to);
        }
    }

    private boolean closing() {
        return left || engine.instanceIn != null && !engine.instanceIn.isRunning();
    }

    /** The recording's numbers in this database. */
    private static final class Names {
        private final Mapper mapper;
        private final Registry<Biome> biomes;
        private final FarPast.Names recorded;
        private final Int2IntOpenHashMap block = new Int2IntOpenHashMap(), biome = new Int2IntOpenHashMap();
        private long last, lastHere;

        Names(Mapper mapper, Registry<Biome> biomes, FarPast.Names recorded) {
            this.mapper = mapper;
            this.biomes = biomes;
            this.recorded = recorded;
        }

        long here(long voxel) {
            if (voxel == last) return lastHere;
            last = voxel;
            int b = Mapper.getBlockId(voxel);
            return lastHere = b == 0 ? voxel : Mapper.withBlockBiome(voxel, block.computeIfAbsent(b, this::block), biome.computeIfAbsent(Mapper.getBiomeId(voxel), this::biome));
        }

        private int block(int recorded) {
            String name = this.recorded.blocks().get(recorded);
            try {
                return name == null ? 0 : VoxyWorld.block(mapper, BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false).blockState());
            } catch (CommandSyntaxException e) {
                return 0; // of a mod no longer here, as everywhere in the game
            }
        }

        private int biome(int recorded) {
            String name = this.recorded.biomes().get(recorded);
            var holder = name == null ? null : biomes.getHolder(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(name))).orElse(null);
            return holder == null ? 0 : VoxyWorld.biome(mapper, holder);
        }
    }
}
