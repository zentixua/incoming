package ua.zentix.incoming.client.matter;

import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OurLandTest {
    /** A bomb's hole and its crater are bare: the field round them still is grass, and a bare field with a tuft in it still is bare. */
    @Test
    void theLandRoundAStrikeTellsWhatItIs() {
        assertTrue(OurLand.grown((x, z) -> Math.hypot(x, z) > 1), "a bore in grass");
        assertTrue(OurLand.grown((x, z) -> Math.hypot(x, z) > 14), "a crater in grass");
        assertFalse(OurLand.grown((x, z) -> Math.hypot(x, z) < 2), "a tuft on bare earth");
    }

    /** A bomb in an old crater laid a white ring over the grass above it. */
    @Test
    void wallsOfABowlStopWhatRunsAlongTheGround() {
        double sphere = 16.25;      // a bowl 10 m deep, 15 m in radius
        assertEquals(14, OurLand.open((x, z) -> Math.min(10, sphere - Math.sqrt(Math.max(0, sphere * sphere - x * x - z * z)))), 1.5);
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 0));
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 0.3 * Math.hypot(x, z)), "a gentle hollow");
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> x > 5 ? 10 : 0), "one wall");
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 8), "under a roof");
    }

    /** A roof of white concrete has snow's colour on the map: the wave blew a white cloud off it. */
    @Test
    void aWhiteRoofFarOffIsNoSnow() {
        int snow = MapColor.SNOW.id, grass = MapColor.GRASS.id;
        assertEquals(Ground.TOWN, OurLand.far((x, z) -> Math.hypot(x, z) < 25 ? snow : MapColor.STONE.id, 0, 0));
        assertEquals(Ground.TOWN, OurLand.far((x, z) -> Math.hypot(x, z) < 55 ? snow : grass, 0, 0), "a cap of snow on a hill");
        assertEquals(Ground.SNOW, OurLand.far((x, z) -> x % 11 == 5 ? MapColor.PLANT.id : snow, 0, 0), "a snowy wood");
        assertEquals(Ground.TURF, OurLand.far((x, z) -> x == 0 && z == 0 ? grass : snow, 0, 0));
    }

    /** A tower the game does not draw stood in the dust as a hole with the sky in it. */
    @Test
    void whatStandsOnLandNobodyDrawsIsNoGround() {
        assertEquals(70, OurLand.low((x, z) -> Math.abs(x) < 20 && Math.abs(z) < 20 ? 104 : 64, 0, 0), "a tower");
        assertEquals(64, OurLand.low((x, z) -> Math.abs(x) < 20 && Math.abs(z) < 20 ? 104 : 64, 30, 0), "the street beside it");
        assertEquals(70, OurLand.low((x, z) -> Math.abs(x) < 15 ? 104 : 64, 0, 0), "a long house");
        assertEquals(80, OurLand.low((x, z) -> 80 + .3 * x, 0, 0), 1, "a slope");
        assertEquals(104, OurLand.low((x, z) -> x == 0 && z == 0 ? 104 : Double.NaN, 0, 0), "nothing known round it");
    }
}
