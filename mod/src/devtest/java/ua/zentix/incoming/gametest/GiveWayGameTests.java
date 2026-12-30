package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.GiveWay;

import java.util.Comparator;
import java.util.UUID;

/**
 * The server's thread waits for a chunk while an area of ours is being made: ours gives way for that long, and is made whole after it. How much shorter
 * the wait gets is measured by {@code tools/portal.py}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GiveWayGameTests {
    private static final TicketType<UUID> OURS = TicketType.create("incoming_test_give_way", Comparator.<UUID>naturalOrder());
    private static final int ASIDE = -30_000;
    private static int sites;

    private GiveWayGameTests() {}

    /** The wait is in the world of the area: the order by level alone puts it behind ours. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "give_way_same", manualOnly = true)
    public static void oursGivesWayInItsOwnWorld(GameTestHelper h) {
        givesWay(h, h.getLevel().getServer().getLevel(Level.NETHER));
    }

    /** The wait is in another world, as a player's in a portal. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "give_way_other", manualOnly = true)
    public static void oursGivesWayToAnotherWorld(GameTestHelper h) {
        givesWay(h, h.getLevel().getServer().getLevel(Level.END));
    }

    private static void givesWay(GameTestHelper h, ServerLevel waited) {
        StrikeGameTests.gameSpeed(h);
        // made slowly enough to be still in the making when the wait begins
        ServerLevel level = h.getLevel().getServer().getLevel(Level.NETHER);
        int place = sites++;
        ChunkPos at = new ChunkPos(ASIDE / 16 - 400 * place, 0);
        AreaLoader areas = StrikeWorld.get(level).areas();
        AreaLoader.Area area = new AreaLoader.Area(OURS, at, 6, UUID.randomUUID(), false);
        StrikeGameTests.afterTest(h, () -> areas.release(level, area));
        areas.hold(level, area);
        level.getChunkSource().runDistanceManagerUpdates();
        // Until its read from disk is over, which ends on the server's thread, a chunk has no step to hold back: how many ticks that takes is the disk's matter
        h.startSequence().thenWaitUntil(() -> h.assertTrue(inTheMaking(level, at), "nothing of the area is read yet")).thenExecute(() -> {
            h.assertFalse(Terrain.ready(level, at.x, at.z), "the area is made already: the test checks nothing");
            h.assertFalse(GiveWay.waiting(level), "nobody waits yet");
            GiveWay way = GiveWay.of(level);
            h.assertTrue(way != null, "the chunk map holds nothing back: its mixin is not there");
            int before = way.steps();
            // one chunk of the End is made too fast for a step of ours to end meanwhile
            for (int k = 0; k < 40 && way.steps() == before; k++) waited.getChunk(at.x + 200 + 20 * k, 200 + 100 * place);
            h.assertTrue(way.steps() > before, "no step of ours was held back while the server waited");
            h.assertFalse(GiveWay.waiting(level), "the wait is over");
        }).thenWaitUntil(() -> {
            for (int x = at.x - 6; x <= at.x + 6; x++) for (int z = at.z - 6; z <= at.z + 6; z++) h.assertTrue(Terrain.ready(level, x, z), "chunk " + x + " " + z + " is not made");
        }).thenSucceed();
    }

    /** Whether a chunk of the area is past its read from disk: its steps are under way. */
    private static boolean inTheMaking(ServerLevel level, ChunkPos at) {
        for (int x = at.x - 6; x <= at.x + 6; x++) {
            for (int z = at.z - 6; z <= at.z + 6; z++) {
                ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
                ChunkStatus made = holder == null ? null : holder.getPersistedStatus();
                if (made != null && made.isAfter(ChunkStatus.EMPTY)) return true;
            }
        }
        return false;
    }
}
