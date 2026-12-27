package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;

@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReplayIdGameTests {
    private ReplayIdGameTests() {}

    /** A Flashback snapshot keeps one packet per UUID ({@link S2C.NukeDetonation}): two detonations must not share one. */
    @GameTest(template = "range", batch = "nuke_replay_id", timeoutTicks = 100, manualOnly = true)
    public static void eachDetonationReachesAViewerUnderItsOwnReplayId(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(24, 20, 24));
        var viewer = HiddenLaunchGameTests.Watcher.at(h, "replay_id", Vec3.atCenterOf(pos).add(32, 1, 0));
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        var first = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(pos), 1, false, null, .01f);
        var second = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(pos), 1, false, null, .01f);
        var ids = viewer.got.stream().filter(S2C.NukeDetonation.class::isInstance).map(S2C.NukeDetonation.class::cast)
                .filter(p -> p.detonation().id() == first.id() || p.detonation().id() == second.id())
                .map(S2C.NukeDetonation::id).toList();
        h.assertTrue(ids.size() == 2 && ids.get(0) != null && ids.get(1) != null && !ids.get(0).equals(ids.get(1)),
                "replay ids " + ids);
        h.succeed();
    }
}
