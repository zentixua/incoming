package ua.zentix.incoming.nuclear.world;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforgespi.language.IModFileInfo;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.ArrayList;
import java.util.List;

/**
 * What the first nuclear flash of a session asks of Java, asked while the world loads and thrown away. The land must be burnt within some ten ticks, while the picture
 * is white; the first burst after a start spent them on loading a hundred classes, one unit of 20 to 50 ms after another, and its land burnt half a second late: the first
 * chunk was begun on tick 8, that of a second burst on tick 1.
 */
public final class FlashRehearsal {
    /** Packages whose classes a burst uses, of this mod and of the library that burns. */
    private static final List<String> USED = List.of("ua.zentix.incoming.nuclear.", "ua.zentix.incoming.work.", "ua.zentix.incoming.claim.", "ua.zentix.incoming.grid.",
            "ua.zentix.incoming.strike.", "ua.zentix.incoming.progress.", "ua.zentix.fire.law.", "ua.zentix.fire.inside.");
    /** And of the game's library of collections: each was read from its jar in the middle of a tick, up to 10 ms. Those a client's first burst still loaded; an absent one is passed over. */
    private static final List<String> COLLECTIONS = List.of("ints.Int2LongOpenHashMap$KeySet", "ints.Int2LongOpenHashMap$KeyIterator", "ints.Int2ObjectLinkedOpenHashMap$MapEntrySet",
            "ints.Int2ObjectLinkedOpenHashMap$EntryIterator", "ints.Int2ObjectLinkedOpenHashMap$MapEntry", "longs.Long2ByteMap$Entry", "longs.Long2ObjectLinkedOpenHashMap$KeySet",
            "longs.Long2ObjectLinkedOpenHashMap$KeyIterator", "longs.Long2ObjectOpenHashMap$KeySet", "longs.Long2ObjectOpenHashMap$KeyIterator", "longs.LongHeapPriorityQueue",
            "longs.LongHeaps", "longs.LongOpenHashSet$1", "objects.Object2IntOpenHashMap$1", "objects.Object2IntOpenHashMap$ValueIterator", "objects.ObjectOpenHashSet$1",
            "shorts.ShortOpenHashSet");
    /**
     * The server thread's part, behind the loading screen, snapshots and then writes, and the pool's, ns (est.). A write cost .6 ms instead of .09 until Java had
     * compiled it, some hundreds of chunks later.
     */
    private static final long SNAPSHOT_NANOS = 60_000_000, WRITE_NANOS = 240_000_000, POOL_NANOS = 400_000_000;
    /** Height of the turf written ({@link #ground}), inside a section: no section becomes empty or stops being so. */
    private static final int GROUND = 68;
    /** The burst is this far away, blocks: the light burns turf there, and the wave breaks what stands. */
    private static final int AWAY = 700;

    private FlashRehearsal() {}

    /** The classes, on a thread of the game's own pool; read and not begun, so that nothing of theirs runs out of its turn. */
    public static void onServerAboutToStart(ServerAboutToStartEvent e) {
        Util.backgroundExecutor().execute(() -> {
            long from = System.nanoTime();
            List<String> names = new ArrayList<>();
            for (String c : COLLECTIONS) names.add("it.unimi.dsi.fastutil." + c);
            for (String mod : List.of(Incoming.MOD_ID, "zentix_effects")) {
                IModFileInfo file = ModList.get().getModFileById(mod);
                if (file == null) continue;
                for (var c : file.getFile().getScanResult().getClasses()) {
                    String name = c.clazz().getClassName();
                    if (USED.stream().anyMatch(name::startsWith)) names.add(name);
                }
            }
            for (String name : names) {
                try {
                    Class.forName(name, false, FlashRehearsal.class.getClassLoader());
                } catch (ClassNotFoundException | LinkageError | RuntimeException x) {
                    // a class for another mod that is not here
                    Incoming.LOG.debug("Not loaded ahead: {}", name, x);
                }
            }
            Incoming.LOG.debug("Classes of a nuclear burst: {} in {} ms", names.size(), (System.nanoTime() - from) / 1_000_000);
        });
    }

    /**
     * Snapshots and plans of the ground at the world's spawn, for a burst that is not there, and layers written into a chunk of turf that is not in the world: it stands
     * at the spawn's place, whose own chunk stays as it is, nobody is there yet to be sent anything, and nothing is set burning.
     */
    public static void onServerStarted(ServerStartedEvent e) {
        ServerLevel level = e.getServer().overworld();
        ChunkPos at = new ChunkPos(level.getSharedSpawnPos());
        if (level.getChunkSource().getChunkNow(at.x, at.z) == null) return;
        long from = System.nanoTime();
        try {
            BlockPos mid = at.getMiddleBlockPosition(0);
            int ground = level.getChunkSource().getChunkNow(at.x, at.z).getHeight(Heightmap.Types.MOTION_BLOCKING, 8, 8);
            Detonation d = burst(level, mid, ground);
            FlashScorch.rehearse(level, d);
            NuclearClaims.rehearse(level, d, at.toLong());
            RuinContext ctx = new RuinContext(level, d);
            RuinContext.Grid g = ctx.flashGrid(level, at, true);
            RuinWorkers.submit(() -> {
                long until = System.nanoTime() + POOL_NANOS;
                // once the ruins, whose plans the same burst asks for
                RuinPlanner.finish(g, Collapse.solve(g));
                while (System.nanoTime() < until) {
                    RuinWorkers.checkStop();
                    RuinPlanner.flash(g);
                }
                return null;
            }, RuinWorkers.Priority.FAR);
            while (System.nanoTime() - from < SNAPSHOT_NANOS) ctx.flashGrid(level, at, true);
            int written = 0;
            ColumnScar.Budget nothingBurns = new ColumnScar.Budget(false);
            Detonation over = overTurf(level, at);
            LevelChunkSection turf = turf(level);
            RuinPlan layer = layer(level, turf(level, at, turf), over);
            for (long until = System.nanoTime() + WRITE_NANOS; System.nanoTime() < until; written++) {
                if (layer.applyFlash(level, turf(level, at, turf), over, nothingBurns) < 0) throw new IllegalStateException("the layer is not of this turf");
            }
            if (IncomingConfig.SERVER.nukeFires.get() && fires(level, at) == 0) throw new IllegalStateException("nothing dry would catch");
            Incoming.LOG.debug("Rehearsal of a nuclear flash: {} chunks written in {} ms", written, (System.nanoTime() - from) / 1_000_000);
        } catch (RuntimeException x) {
            Incoming.LOG.warn("The rehearsal of a nuclear flash failed: the first one may burn the land late", x);
        }
    }

    /**
     * What the first fire of a session asks: the fires' field of the world, what burns of the blocks, whose fire it is, where it catches. Asked of dead bushes on the turf that is not in the
     * world; nothing is lit. In a burst it was one piece of up to 11 ms.
     *
     * @return places a burst would light here
     */
    static int fires(ServerLevel level, ChunkPos at) {
        Detonation d = overTurf(level, at);
        LevelChunkSection dry = turf(level);
        for (int x = 1; x < 16; x += 3) for (int z = 1; z < 16; z += 3) dry.setBlockState(x, (GROUND & 15) + 1, z, Blocks.DEAD_BUSH.defaultBlockState(), false);
        LevelChunk chunk = turf(level, at, dry);
        RuinPlan layer = layer(level, chunk, d);
        NukeFires.cause(level, d);
        for (var b : List.of(Blocks.DEAD_BUSH, Blocks.SHORT_GRASS, Blocks.HAY_BLOCK, Blocks.OAK_PLANKS)) ua.zentix.fire.Fires.consumes(b.defaultBlockState());
        int places = 0;
        for (int i = 0; i < 100; i++) places = layer.askFires(level, chunk);
        return places;
    }

    /** A burst on this ground, {@link #AWAY} from {@code mid}. */
    private static Detonation burst(ServerLevel level, BlockPos mid, int ground) {
        return new Detonation(0, new Vec3(mid.getX() + AWAY, ground + 2, mid.getZ()), ground + 1, 15, true, level.getGameTime(), 0, 0, 20_000, 7, 1f, false,
                (float) IncomingConfig.GAME_WAVE_SPEED);
    }

    /** The burst for the turf, on the turf's own height: by the height of the world's spawn its light grazed the turf from far below, or came from over a mountain. */
    private static Detonation overTurf(ServerLevel level, ChunkPos at) {
        return burst(level, at.getMiddleBlockPosition(0), ground(level));
    }

    /** {@link #GROUND}, or the same place in the nearest section of a world that does not reach there. */
    private static int ground(ServerLevel level) {
        return (Mth.clamp(GROUND >> 4, level.getMinSection(), level.getMaxSection() - 1) << 4) + (GROUND & 15);
    }

    /** What the light leaves on a chunk that is not in the world: its own ground throws the shade, not that of the world's chunk in its place, under which the turf lay in the dark. */
    private static RuinPlan layer(ServerLevel level, LevelChunk chunk, Detonation d) {
        RuinContext ctx = new RuinContext(level, d);
        int[] firstAir = new int[256];
        for (int c = 0; c < 256; c++) firstAir[c] = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, c & 15, c >> 4) + 1;
        ctx.putHeights(chunk.getPos().toLong(), firstAir);
        return RuinPlanner.flash(ctx.scorchGrid(level, ChunkShot.take(chunk, null, null), Blast.SERVER));
    }

    /** A section of meadow: a floor of dirt under turf and grass. */
    private static LevelChunkSection turf(ServerLevel level) {
        LevelChunkSection section = new LevelChunkSection(level.registryAccess().registryOrThrow(Registries.BIOME));
        int y = GROUND & 15;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int i = 0; i < y; i++) section.setBlockState(x, i, z, Blocks.DIRT.defaultBlockState(), false);
            section.setBlockState(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState(), false);
            if ((x * 7 + z * 3) % 4 == 0) section.setBlockState(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState(), false);
        }
        return section;
    }

    /** A chunk of its own with this ground in it, not in the world. */
    private static LevelChunk turf(ServerLevel level, ChunkPos at, LevelChunkSection ground) {
        LevelChunk chunk = new LevelChunk(level, at);
        chunk.getSections()[chunk.getSectionIndex(ground(level))] = RuinPlan.copyWhole(ground, level.registryAccess().registryOrThrow(Registries.BIOME));
        Heightmap.primeHeightmaps(chunk, ChunkStatus.FULL.heightmapsAfter());
        return chunk;
    }
}
