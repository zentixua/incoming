package ua.zentix.incoming.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.ServerActions;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.target.Target;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponType;

/** What a Java recording tells of a strike ({@link ua.zentix.base.api.Trace}). */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TraceGameTests {
    private TraceGameTests() {}

    /** A Shahed ordered onto a brick house: order, launch, flight, blast and fall stand in the recording in that order. */
    @GameTest(template = "range", timeoutTicks = 12000, batch = "trace", skyAccess = true, manualOnly = true)
    public static void aStrikeIsToldFromOrderToTheLastBlock(GameTestHelper h) {
        for (BlockPos r : house()) if (brick(r)) h.getLevel().setBlock(h.absolutePos(r), Blocks.BRICKS.defaultBlockState(), Block.UPDATE_ALL);
        Recording recording = new Recording();
        recording.enable("zentix.Event");
        recording.start();
        StrikeGameTests.afterTest(h, recording::close);
        Vec3 roof = h.absoluteVec(new Vec3(32, 21, 32));
        h.assertTrue(ServerActions.dispatch(h.getLevel(), "trace test", 0, WeaponType.DRONE, 1, 0, new ServerActions.Aim(new Target.Point(roof), roof, null), Loadout.Nuke.DEFAULT, Waypoints.NONE, null),
                "the order is refused");
        h.startSequence().thenIdle(20).thenWaitUntil(() -> h.assertTrue(broken(h) && StrikeWorld.get(h.getLevel()).idle(), "strike unfinished")).thenExecute(() -> {
            List<String> all = told(recording);
            Incoming.LOG.info("TRACE {}", all);
            int last = -1;
            for (String what : List.of("strike.ordered", "strike.launched", "strike.at", "strike.impact", "blast", "fall", "fall.end")) {
                int at = all.indexOf(what);
                h.assertTrue(at > last, what + " is missing or out of order: " + all);
                last = at;
            }
        }).thenSucceed();
    }

    /** Wide enough for the Shahed's miss, some metres either way: it hits the roof or a wall. */
    private static Iterable<BlockPos> house() {
        return BlockPos.betweenClosed(20, 12, 20, 43, 20, 43);
    }

    private static boolean brick(BlockPos r) {
        return r.getX() == 20 || r.getX() == 43 || r.getZ() == 20 || r.getZ() == 43 || r.getY() % 4 == 0;
    }

    /** The Shahed has been there. */
    private static boolean broken(GameTestHelper h) {
        for (BlockPos r : house()) if (brick(r) && !h.getBlockState(r).is(Blocks.BRICKS)) return true;
        return false;
    }

    /** What was told so far, oldest first. */
    private static List<String> told(Recording recording) {
        try {
            Path file = Files.createTempFile("trace", ".jfr");
            try {
                recording.dump(file);
                return RecordingFile.readAllEvents(file).stream().filter(e -> e.getEventType().getName().equals("zentix.Event")).sorted(java.util.Comparator.comparing(RecordedEvent::getStartTime)).map(e -> e.getString("what")).toList();
            } finally {
                Files.delete(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
