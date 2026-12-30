package ua.zentix.incoming.warhead;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import ua.zentix.incoming.Vanilla;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.ImpactWork;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

/** A blast area whose setup fails leaves no round counted with nothing to release it (A2 review). */
@ExtendWith(Vanilla.class)
class ImpactRegistrationTest {
    @Test
    void failedBlastAreaSetupDoesNotLeaveAnUnfinishableRound() {
        ServerLevel level = mock(ServerLevel.class);
        StrikeWorld world = spy(new StrikeWorld());
        doReturn(mock(AreaLoader.class)).when(world).areas();
        Vec3 point = new Vec3(0.5, 64.5, 0.5);
        var impact = new ImpactWork.Impact(RoundRef.of(UUID.randomUUID(), 0, "failedImpact"), null, WeaponType.DRONE);

        try (var worlds = mockStatic(StrikeWorld.class); var falls = mockStatic(CraterFalls.class)) {
            CraterFalls zones = mock(CraterFalls.class);
            worlds.when(() -> StrikeWorld.get(level)).thenReturn(world);
            falls.when(() -> CraterFalls.get(level)).thenReturn(zones);
            doThrow(new IllegalStateException("impact setup failed")).when(zones).open(eq(level), any(UUID.class), eq(point), eq(16.0));
            assertThrows(IllegalStateException.class, () -> BlastArea.hold(level, point, 16, impact));
            assertTrue(world.idle(), "the setup failure occurred before the timeline could be queued");
            assertEquals(0, world.impactWork().running().size(), "no work can release the registered impact");
        }
    }
}
