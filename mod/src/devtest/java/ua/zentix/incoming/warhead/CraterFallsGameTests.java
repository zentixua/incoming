package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;

import java.util.UUID;

/** Areas of {@link CraterFalls} themselves; what falls in them: {@code CollapseGameTests}. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CraterFallsGameTests {
    private CraterFallsGameTests() {}

    @GameTest(template = "pad", batch = "crater_falls_areas", timeoutTicks = CraterFalls.GRACE + 40, manualOnly = true)
    public static void areasOfPastBlastsGoWithoutAFall(GameTestHelper h) {
        CraterFalls falls = new CraterFalls();
        Vec3 at = Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO));
        for (int i = 0; i < 50; i++) {
            UUID key = UUID.randomUUID();
            falls.open(h.getLevel(), key, at, 8);
            falls.close(h.getLevel(), key);
        }
        h.runAfterDelay(CraterFalls.GRACE + 5, () -> {
            falls.open(h.getLevel(), UUID.randomUUID(), at, 8);
            h.assertTrue(falls.areas() == 1, falls.areas() + " areas are kept for one blast");
            h.succeed();
        });
    }
}
