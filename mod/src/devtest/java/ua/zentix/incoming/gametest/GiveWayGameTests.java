package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
        h.runAfterDelay(2, () -> {
            h.assertFalse(Terrain.ready(level, at.x, at.z), "the area is made already: the test checks nothing");
            h.assertFalse(GiveWay.waiting(level), "nobody waits yet");
            boolean[] seen = {false, false};
            Thread watch = new Thread(() -> {
                while (!seen[1]) {
                    seen[0] |= GiveWay.waiting(level);
                    Thread.onSpinWait();
                }
            });
            watch.start();
            waited.getChunk(at.x + 200, 200 + 100 * place);
            seen[1] = true;
            try {
                watch.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            h.assertTrue(seen[0], "ours did not give way while the server waited");
            h.assertFalse(GiveWay.waiting(level), "the wait is over");
        });
        h.runAfterDelay(3, () -> h.succeedWhen(() -> {
            for (int x = at.x - 6; x <= at.x + 6; x++) for (int z = at.z - 6; z <= at.z + 6; z++) h.assertTrue(Terrain.ready(level, x, z), "chunk " + x + " " + z + " is not made");
        }));
    }
}
