package ua.zentix.incoming.client.aim;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the sight rests on far land: the place drawn under the crosshair, not the first hill the map happens to know. */
class FarSightTest {
    private static final Vec3 EYE = new Vec3(445, 232, -670);

    @Test
    void thePictureTellsThePlaceAndTheSky() {
        Vec3 way = new Vec3(0, -0.16, 1);
        SightPass.Seen land = SightPass.place(EYE, way, 1000, true);
        assertEquals(new Vec3(445, 72, 330), land.point());
        assertTrue(land.farLand());
        // SceneDepth writes the sky as a thousand million
        assertNull(SightPass.place(EYE, way, 1e9f, true).point());
        assertNull(SightPass.place(EYE, way, Float.NaN, true).point());
    }

    @Test
    void onlyLandPastTheLoadedBlocksAndWithinSightIsAimedAt() {
        Vec3 wood = new Vec3(445, 72, 330);
        assertTrue(Designator.farSeen(wood, EYE, 400, 10_000));
        assertFalse(Designator.farSeen(wood, EYE, 400, 1000), "a thunderstorm hides it");
        assertFalse(Designator.farSeen(new Vec3(445, 230, -500), EYE, 400, 10_000), "blocks in reach are picked as blocks");
        assertFalse(Designator.farSeen(null, EYE, 400, 10_000), "the sky");
    }
}
