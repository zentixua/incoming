package ua.zentix.incoming.nuclear.world;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.gametest.RuinBackgroundGameTests;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Chunks that leave memory while a strike in flight works out its ruins: a player walks away, an earlier strike's settlement lets its chunks go. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PrepUnloadGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_prep_unload", Comparator.comparingLong(ChunkPos::toLong));

    private PrepUnloadGameTests() {}

    /** One chunk in memory when the read-ahead passed it and gone before the plans around it: it stopped every later plan of the zone for good. */
    @GameTest(template = "range", timeoutTicks = 2200, batch = "nuke_prep_unload_one", skyAccess = true, manualOnly = true)
    public static void unloadedNeighbourIsReadFromDisk(GameTestHelper h) {
        run(h, 9000, false);
    }

    /** Chunks left to the near preparation while they were in memory, then gone before it reached them: planned from disk. */
    @GameTest(template = "range", timeoutTicks = 2200, batch = "nuke_prep_unload_all", skyAccess = true, manualOnly = true)
    public static void unloadedChunksArePlannedFromDisk(GameTestHelper h) {
        run(h, 11000, true);
    }

    private static int sites;

    /** Ground of its own for each run: platforms stand 69 blocks apart, and a repeat would find the chunks an earlier run saved. */
    static ChunkPos site(GameTestHelper h, int away) {
        return new ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO).offset(-away, 0, 9000 + 1000 * sites++));
    }

    private static void run(GameTestHelper h, int away, boolean all) {
        ServerLevel level = h.getLevel();
        var chunks = level.getChunkSource();
        ChunkPos t = site(h, away);
        List<ChunkPos> whole = new ArrayList<>(), far = new ArrayList<>();
        for (int dx = -4; dx <= 8; dx++) for (int dz = -4; dz <= 4; dz++) if (dx <= 4 || Math.abs(dz) <= 3) whole.add(new ChunkPos(t.x + dx, t.z + dz));
        // past the square the launch keeps at the target, their windows whole on disk
        for (int dx = 5; dx <= 6; dx++) for (int dz = -1; dz <= 1; dz++) far.add(new ChunkPos(t.x + dx, t.z + dz));
        List<ChunkPos> held = all ? whole : List.of(new ChunkPos(t.x + 6, t.z));
        for (ChunkPos c : whole) level.getChunk(c.x, c.z);
        Vec3 target = new Vec3(t.getMiddleBlockX() + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, t.getMiddleBlockX(), t.getMiddleBlockZ()), t.getMiddleBlockZ() + 0.5);
        double scale = IncomingConfig.SERVER.nukeEffectsScale.get();
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.nukeEffectsScale.set(scale);
            for (ChunkPos c : held) chunks.removeRegionTicket(HELD, c, 0, c);
            NuclearStrikes.resetForTest(level);
        });
        NuclearEvents events = NuclearEvents.get(level);
        int[] stage = {0}, id = {0}, ticks = {0};
        long[] tickAt = {0};
        h.onEachTick(() -> {
            try {
                // reads and plans run in wall time; chunks leave memory only in a tick's spare time
                if (stage[0] == 2 || stage[0] == 3 || stage[0] == 5) RuinBackgroundGameTests.gamePace(tickAt);
                if (++ticks[0] == 2000) {
                    Object p = preparation(NuclearWorld.get(level).prep(), id[0]);
                    h.fail("stands at stage " + stage[0] + (p == null ? "" : ": read " + field(p, "nextRead") + ", submitted " + field(p, "nextFar") + " of "
                            + ((long[]) field(p, "order")).length + ", plans " + ((RetainedPlans) field(p, "plans")).size()));
                }
                if (stage[0] == 0) {
                    var map = chunks.chunkMap;
                    for (ChunkPos c : whole) if (map.getVisibleChunkIfPresent(c.toLong()) != null || map.pendingUnloads.containsKey(c.toLong())) return;
                    for (ChunkPos c : held) chunks.addRegionTicket(HELD, c, 0, c);
                    stage[0] = 1;
                } else if (stage[0] == 1) {
                    for (ChunkPos c : held) if (chunks.getChunkNow(c.x, c.z) == null) return;
                    IncomingConfig.SERVER.nukeEffectsScale.set(0.25);
                    long now = level.getGameTime();
                    id[0] = events.nextId();
                    events.schedule(new NuclearEvents.ScheduledStrike(id[0], target, 1, false, now, now + 2900, target, Optional.empty(), true));
                    stage[0] = 2;
                } else {
                    Object prep = preparation(NuclearWorld.get(level).prep(), id[0]);
                    if (prep == null) return;
                    RuinContext ruins = (RuinContext) field(prep, "ruins");
                    if (ruins == null) return;
                    if (stage[0] == 2) {
                        // busy threads: reads go on, no plan is taken
                        ruins.jamForTest(2 * RuinWorkers.capacity());
                        stage[0] = 3;
                    } else if (stage[0] == 3) {
                        int zone = ((long[]) field(prep, "order")).length;
                        if (zone == 0 || (int) field(prep, all ? "nextFar" : "nextRead") < zone) return;
                        for (ChunkPos c : held) chunks.removeRegionTicket(HELD, c, 0, c);
                        stage[0] = 4;
                    } else if (stage[0] == 4) {
                        for (ChunkPos c : far) if (chunks.getChunkNow(c.x, c.z) != null) return;
                        ruins.cancelTasks();
                        stage[0] = 5;
                    } else {
                        var plans = (RetainedPlans) field(prep, "plans");
                        for (ChunkPos c : far) if (!plans.containsKey(c.toLong())) return;
                        h.succeed();
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Object preparation(NuclearPrep prep, int id) throws ReflectiveOperationException {
        for (Object p : (List<Object>) field(prep, "preps")) if ((int) field(p, "strike") == id) return p;
        return null;
    }

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        var field = value.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(value);
    }
}
