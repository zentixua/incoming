package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.rig.SyncWait;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.ArrivalTickets;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.Terrain;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Strikes on ground never generated, every chunk of it with a trial vault at two corners: once a second a vault reads the chunks beside it, and the
 * server's thread waits for one still being made ({@link SyncWait}). Nothing the mod loads may let a vault tick before the chunks beside it are ready.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VaultEdgeGameTests {
    private static final TicketType<ChunkPos> PLAIN = TicketType.create("incoming_test_vault_plain", Comparator.comparingLong(ChunkPos::toLong));
    private static final TicketType<UUID> OURS = TicketType.create("incoming_test_vault_area", Comparator.<UUID>naturalOrder());
    private static final int ASIDE = 20_000;
    private static int sites;

    private VaultEdgeGameTests() {}

    /** The Nether: its ground is made slowly enough to be waited for, the flat ground of the tests' own world is not. */
    private static ServerLevel nether(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Level.NETHER);
    }

    /** Plants the vaults in each new chunk of the test's own ground until the test ends. */
    private static BlockPos site(GameTestHelper h) {
        ServerLevel level = nether(h);
        BlockPos at = new BlockPos(ASIDE + 6000 * sites++, 0, 0);
        int[] planted = {0};
        Consumer<ChunkEvent.Load> plant = e -> {
            if (e.getLevel() != level || !(e.getChunk() instanceof LevelChunk c) || Math.abs(c.getPos().getMinBlockX() - at.getX()) > 2900) return;
            // straight into the section: Sable reads the neighbours of a block set the ordinary way, and this event may not wait for them
            BlockState vault = Blocks.VAULT.defaultBlockState();
            for (int i : new int[]{0, 15}) {
                BlockPos p = new BlockPos(c.getPos().getMinBlockX() + i, level.getMinBuildHeight() + 1, c.getPos().getMinBlockZ() + i);
                c.getSection(c.getSectionIndex(p.getY())).setBlockState(i, p.getY() & 15, i, vault);
                c.addAndRegisterBlockEntity(((EntityBlock) Blocks.VAULT).newBlockEntity(p, vault));
            }
            planted[0]++;
        };
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, plant);
        StrikeGameTests.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(plant);
            Incoming.LOG.info("VAULT EDGE {}: {} chunks planted", h.testInfo.getTestName(), planted[0]);
        });
        // a level with no players stops its block entities after 300 ticks
        h.onEachTick(level::resetEmptyTime);
        SyncWait.take();
        return at;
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
    @GameTest(template = "range", timeoutTicks = 2400, batch = "vault_edge_arrival", manualOnly = true)
    public static void loadedGroundTicksWhenSurrounded(GameTestHelper h) {
        waits(h, false);
    }

    /** The same, a chunk of it full before the mod's ticket came. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "vault_edge_raised", manualOnly = true)
    public static void raisedChunkTicksWhenSurrounded(GameTestHelper h) {
        waits(h, true);
    }

    private static void waits(GameTestHelper h, boolean fullBefore) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = nether(h);
        ChunkPos at = new ChunkPos(site(h));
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
            if (edges[0] == 0) throw new IllegalStateException("no chunk was full before its neighbours: the test checked nothing");
            noWaits();
        });
    }

    private static void noWaits() {
        List<SyncWait.Wait> waits = SyncWait.take();
        if (!waits.isEmpty()) throw new IllegalStateException(waits.size() + " waits, the first: " + waits.getFirst());
    }

    /** Every weapon at ground never generated, blocks ticking there as near a player: all the tickets a strike takes. */
    @GameTest(template = "range", timeoutTicks = 3600, batch = "vault_edge_strikes", manualOnly = true)
    public static void strikesLetNoVaultWait(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = nether(h);
        BlockPos at = site(h);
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
            h.assertTrue(StrikeWorld.get(level).idle(), "the strikes go on");
            if (edges[0] == 0) throw new IllegalStateException("no chunk was full before its neighbours: the test checked nothing");
            noWaits();
        }));
    }
}
