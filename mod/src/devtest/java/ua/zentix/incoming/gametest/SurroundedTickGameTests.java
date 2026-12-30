package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.rig.SyncWait;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.ArrivalTickets;
import ua.zentix.incoming.strike.SalvoData;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.VirtualFlights;
import ua.zentix.incoming.util.Terrain;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Block entities of a chunk the mod loads tick only once the chunks around it are ready, though a player's ticket would tick them sooner: a trial vault
 * reads the chunk beside it, and the server's thread waits for one still being made. The state is checked every tick, not the wait: that one is chance
 * ({@code SYNC WAIT} in the log of tools/soak.py).
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurroundedTickGameTests {
    private static final TicketType<ChunkPos> PLAIN = TicketType.create("incoming_test_surrounded_plain", Comparator.comparingLong(ChunkPos::toLong));
    private static final TicketType<UUID> OURS = TicketType.create("incoming_test_surrounded_area", Comparator.<UUID>naturalOrder());
    private static final int ASIDE = 20_000;
    private static int sites;

    private SurroundedTickGameTests() {}

    /** The Nether: its ground is made slowly enough to be waited for, the flat ground of the tests' own world is not. */
    private static ServerLevel nether(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Level.NETHER);
    }

    /** Ground of the test's own, never generated. */
    private static BlockPos site() {
        return new BlockPos(ASIDE + 6000 * sites++, 0, 0);
    }

    /** Full chunks of the square whose neighbours are not all ready: each must hold its block entities back. */
    private static int edges(GameTestHelper h, ServerLevel level, ChunkPos at, int within) {
        int edges = 0;
        for (int x = at.x - within; x <= at.x + within; x++) for (int z = at.z - within; z <= at.z + within; z++) {
            LevelChunk c = level.getChunkSource().getChunkNow(x, z);
            if (c == null || Terrain.neighbourhoodReady(level, x, z)) continue;
            edges++;
            h.assertFalse(c.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING), "block entities of " + c.getPos() + " tick beside a chunk still being made");
        }
        return edges;
    }

    /** Ground the mod loads round a player: blocks tick there by the player's own ticket, the chunks are there by ours. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "surrounded_arrival", manualOnly = true)
    public static void loadedGroundTicksWhenSurrounded(GameTestHelper h) {
        waits(h, false);
    }

    /** The same, a chunk of it full before the mod's ticket came. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "surrounded_raised", manualOnly = true)
    public static void raisedChunkTicksWhenSurrounded(GameTestHelper h) {
        waits(h, true);
    }

    private static void waits(GameTestHelper h, boolean fullBefore) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = nether(h);
        ChunkPos at = new ChunkPos(site());
        AreaLoader areas = StrikeWorld.get(level).areas();
        AreaLoader.Area area = new AreaLoader.Area(OURS, at, ArrivalTickets.DISTANCE, UUID.randomUUID(), false);
        SyncWait.simulate(level, at, 8, true);
        StrikeGameTests.afterTest(h, () -> {
            areas.release(level, area);
            SyncWait.simulate(level, at, 8, false);
            level.getChunkSource().removeRegionTicket(PLAIN, at, 0, at);
        });
        if (fullBefore) level.getChunkSource().addRegionTicket(PLAIN, at, 0, at);
        else areas.hold(level, area);
        int[] edges = {0};
        h.onEachTick(() -> {
            if (!areas.holds(area) && Terrain.ready(level, at.x, at.z)) {
                h.assertFalse(Terrain.neighbourhoodReady(level, at.x, at.z), "the chunk's neighbours are ready: the test checks nothing");
                areas.hold(level, area);
            }
            if (areas.holds(area)) edges[0] += edges(h, level, at, area.distance() - 1);
        });
        h.succeedWhen(() -> {
            h.assertTrue(areas.holds(area), "the first chunk is not ready yet");
            for (int x = at.x - 6; x <= at.x + 6; x++) for (int z = at.z - 6; z <= at.z + 6; z++) {
                LevelChunk c = level.getChunkSource().getChunkNow(x, z);
                h.assertTrue(c != null && c.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING), "chunk " + x + " " + z + " does not tick yet");
            }
            checkedSomething(h, edges[0]);
        });
    }

    /** Fails at once and for good: {@code succeedWhen} would try an assertion again, any other exception stops the whole server. */
    private static void checkedSomething(GameTestHelper h, int edges) {
        if (edges == 0) h.testInfo.fail(new GameTestAssertException("no chunk was full before its neighbours: the test checked nothing"));
    }

    /** Every weapon at ground never generated, blocks ticking there as near a player: all the tickets a strike takes. */
    @GameTest(template = "range", timeoutTicks = 3600, batch = "surrounded_strikes", manualOnly = true)
    public static void strikesTickWhenSurrounded(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = nether(h);
        BlockPos at = site();
        MinecraftServer server = level.getServer();
        List<String> weapons = List.of("drone 12 40", "loiter 6 30", "missile 8 40", "rocket 30 60", "bunker 3 40");
        for (int i = 0; i < weapons.size(); i++) {
            BlockPos target = at.offset(0, 60, 1200 * i);
            ChunkPos c = new ChunkPos(target);
            SyncWait.simulate(level, c, 8, true);
            StrikeGameTests.afterTest(h, () -> SyncWait.simulate(level, c, 8, false));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "incoming salvo " + weapons.get(i) + " at " + target.getX() + " " + target.getY() + " " + target.getZ());
        }
        int[] edges = {0};
        h.onEachTick(() -> {
            for (int i = 0; i < weapons.size(); i++) edges[0] += edges(h, level, new ChunkPos(at.offset(0, 0, 1200 * i)), 8);
        });
        h.runAfterDelay(900, () -> h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle() && SalvoData.get(level).size() == 0 && VirtualFlights.get(level).size() == 0
                    && level.getEntities(EntityTypeTest.forClass(StrikeProjectile.class), p -> !p.isRemoved()).isEmpty(), "the strikes go on");
            checkedSomething(h, edges[0]);
        }));
    }
}
