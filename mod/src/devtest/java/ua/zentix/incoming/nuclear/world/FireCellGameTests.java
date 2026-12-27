package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;

/** Light that reaches one place by several ways: it catches if any of them does; the wave blows it out or not once ({@link NukeFires#stays}). */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FireCellGameTests {
    private FireCellGameTests() {}

    @GameTest(template = "pad", batch = "nuke_flash_kindling", manualOnly = true)
    public static void waysToOnePlaceCombine(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(1, 2, 1));
        for (boolean flash : new boolean[]{true, false}) {
            RuinPlanner.Sections s = new RuinPlanner.Sections(ChunkShot.take(h.getLevel().getChunkAt(at), null, null), Blast.SERVER);
            s.fire(at.getX(), at.getY(), at.getZ(), 0.6, flash);
            s.fire(at.getX(), at.getY(), at.getZ(), 0.6, flash);
            h.assertTrue(s.fires.size() == 1, "one candidate a place: " + s.fires.size());
            h.assertTrue(Math.abs(s.fireChance.getDouble(0) - 0.84) < 1e-9, "two ways of 0.6 catch " + s.fireChance.getDouble(0) + " (want 0.84)");
        }
        h.succeed();
    }
}
