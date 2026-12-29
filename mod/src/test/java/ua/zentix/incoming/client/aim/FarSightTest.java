package ua.zentix.incoming.client.aim;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the sight rests on far land: the place drawn under the crosshair, not the first hill the map happens to know. */
class FarSightTest {
    private static final Vec3 EYE = new Vec3(445, 232, -670), WOOD = new Vec3(445, 72, 330);

    private static SightPass.Seen at(Vec3 land, Vec3 surface) {
        return new SightPass.Seen(land, surface, true);
    }

    /** Any pixel's distance leads back to the place that was drawn there, at any gaze, zoom and swing of the view. */
    @Test
    void theRayLeadsToThePlaceDrawn() {
        for (float fov : new float[] {70, 17, 3}) {
            Matrix4f projection = new Matrix4f().translation(0.03f, -0.05f, 0).perspective((float) Math.toRadians(fov), 1.6f, 0.05f, 2000);
            Matrix4f view = new Matrix4f().rotateX(0.16f).rotateY((float) Math.PI + 0.02f).rotateZ(0.01f);
            Vector4f seen = view.transform(new Vector4f((float) (WOOD.x - EYE.x), (float) (WOOD.y - EYE.y), (float) (WOOD.z - EYE.z), 1));
            Vector4f clip = projection.transform(new Vector4f(seen));
            Vec3 place = SightPass.ray(projection, view, EYE, clip.x / clip.w, clip.y / clip.w).at(-seen.z);
            assertTrue(place.distanceTo(WOOD) < 0.2, fov + " degrees: " + place);
        }
    }

    @Test
    void theSkyIsNoPlace() {
        SightPass.Ray ray = new SightPass.Ray(EYE, new Vec3(0, -0.16, 1));
        // SceneDepth writes the sky as a thousand million
        assertNull(ray.at(1e9f));
        assertNull(ray.at(Float.NaN));
        assertNull(Designator.farSeen(at(null, null), EYE, 400, 10_000));
    }

    @Test
    void onlyLandPastTheLoadedBlocksAndWithinSightIsAimedAt() {
        assertEquals(WOOD, Designator.farSeen(at(WOOD, WOOD), EYE, 400, 10_000));
        assertNull(Designator.farSeen(at(WOOD, WOOD), EYE, 400, 1000), "a thunderstorm hides it");
        Vec3 near = new Vec3(445, 230, -500);
        assertNull(Designator.farSeen(at(near, near), EYE, 400, 10_000), "blocks in reach are picked as blocks");
    }

    /** The first place looked at past the border of the loaded chunks was 8 blocks behind it: a crown between the two was lost, and the target jumped far ahead. */
    @Test
    void landRightBehindTheBorderOfTheLoadedChunksIsAimedAt() {
        double d = WOOD.distanceTo(EYE);
        assertEquals(WOOD, Designator.farSeen(at(WOOD, WOOD), EYE, d + 7.9, 10_000));
        assertNull(Designator.farSeen(at(WOOD, WOOD), EYE, d + 20, 10_000));
    }

    @Test
    void aLakeIsAimedAtOnItsTopAndAWindowIsLookedThrough() {
        Vec3 bed = new Vec3(445, 62, 390), pane = new Vec3(445, 231, -667);
        assertEquals(WOOD, Designator.farSeen(at(bed, WOOD), EYE, 400, 10_000));
        assertEquals(WOOD, Designator.farSeen(at(WOOD, pane), EYE, 400, 10_000));
    }

    /** Distant Horizons draws its clouds into the picture of the land: an order at one would have struck the ground under it. */
    @Test
    void aCloudIsNoLand() {
        OptionalInt unknown = OptionalInt.empty(), peak = OptionalInt.of(230);
        assertTrue(Designator.cloud(330, unknown, 192, 320));
        assertTrue(Designator.cloud(194, unknown, 192, 320));
        assertTrue(Designator.cloud(194, OptionalInt.of(70), 192, 320));
        assertFalse(Designator.cloud(229, peak, 192, 320), "a mountain in the clouds");
        assertFalse(Designator.cloud(72, unknown, 192, 320));
        assertFalse(Designator.cloud(72, unknown, Float.NaN, 320), "a world without clouds");
    }
}
