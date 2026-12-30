package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A video export, a jump of a replay and a joining player find the ash falling already (#823); the {@code export} scenario sees it in the game. */
class NukeAshTest {
    /** What has been falling for minutes is all there; what begins now is not made up. */
    @Test
    void theAshOfTheTimeBeforeIsThere() {
        assertEquals((NukeAsh.LASTS - 1) * NukeAsh.MAX_PER_TICK, Arrays.stream(NukeAsh.fallen(back -> 1, 1)).sum());
        assertEquals(0, Arrays.stream(NukeAsh.fallen(back -> 0, 1)).sum());
        int[] young = NukeAsh.fallen(back -> back < 60 ? .5 : 0, 1);
        assertTrue(young[59] > 0 && young[61] == 0, "ash that began three seconds ago is three seconds old");
        assertEquals(0, NukeAsh.fallen(back -> 1, 1)[0], "this tick's own are not born twice");
    }

    /** The speed an aged flake is given is the one it comes to by the particle's own tick. */
    @Test
    void anOldFlakeFallsAsOneThatWasWatched() {
        for (double[] kind : new double[][]{{0.004, 0.9}, {0.0025, 0.88}, {0.012, 0.94}}) {
            double v = -0.02, down = 0;
            for (int i = 0; i < 200; i++) {
                v -= kind[0];
                down -= v;
                v *= kind[1];
            }
            assertEquals(1, 200 * NukeAsh.falls(kind[0], kind[1]) / down, 0.1, kind[0] + "");
        }
    }

    @Test
    void onlyAnEyePutElsewhereLeavesItsAsh() {
        Vec3 at = new Vec3(10, 80, 10);
        assertFalse(NukeAsh.leaves(null, at, 1), "the first eye of a world has left nothing");
        assertTrue(NukeAsh.leaves(at, at.add(700, 0, 0), 10));
        assertTrue(NukeAsh.leaves(at, at.add(0, 0, 25), 0), "a paused replay's camera flown off");
        assertTrue(NukeAsh.leaves(at, at.add(0, 0, 25), 1), "a warhead's camera, every tick");
        assertFalse(NukeAsh.leaves(at, at.add(25, 0, 0), 10), "a rocket elytra in a frame of half a second");
    }
}
