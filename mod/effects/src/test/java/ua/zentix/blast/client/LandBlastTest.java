package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.scene.Scene;

class LandBlastTest {
    /** From what is hard the wave takes what lies there and no more; far off, where it lifts less than that from loose soil, no more than from soil. */
    @Test
    void pavingGivesTheLittleThatLiesOnIt() {
        for (double kg : new double[]{8, 50, 500}) {
            Front f = LandBlast.wave(Map.of(Dust.EARTH, Scene.Lies.LOOSE, Dust.GREY, Scene.Lies.SETTLED), kg, 0, .5);
            double[] soil = f.fine()[f.kinds().indexOf(Dust.EARTH)], hard = f.fine()[f.kinds().indexOf(Dust.GREY)];
            assertTrue(hard[0] > 0 && soil[0] > 10 * hard[0], soil[0] + " " + hard[0]);
            for (int i = 0; i < hard.length; i++) assertTrue(hard[i] <= hard[0] && hard[i] <= soil[i]);
            assertEquals(0, f.fine()[0][hard.length - 1]);
        }
    }
}
