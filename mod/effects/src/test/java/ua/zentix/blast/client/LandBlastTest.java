package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

class LandBlastTest {
    /** Rain binds loose soil and what lies on paving; snow is powder in any weather. */
    @Test
    void soakedGroundGivesNothing() {
        Front dry = LandBlast.wave(Map.of(Dust.EARTH, Scene.Lies.LOOSE, Dust.GREY, Scene.Lies.SETTLED, Dust.SNOW, Scene.Lies.SNOW), 50, 0, .5), wet = dry.soaked();
        for (Dust d : java.util.List.of(Dust.EARTH, Dust.GREY)) {
            assertTrue(dry.total(d).fine() > 0);
            assertEquals(0, wet.total(d).fine() + wet.total(d).coarse());
        }
        assertEquals(dry.total(Dust.SNOW).mist(), wet.total(Dust.SNOW).mist());
    }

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

    /** Far off and in a raid a column in water has fewer jets, but as much water, thrown as wide. */
    @Test
    void fewJetsOfWaterCarryTheSameAsWide() {
        for (double kg : new double[]{8, 50, 500}) {
            Shot shot = new Shot(kg, 0, 0, 0, 0, 0, 0, 0);
            MatterSource all = WaterBlast.of(shot, 2, 50, 1, false, 3), few = WaterBlast.of(shot, 2, 50, 1, true, 3);
            assertEquals(all.total().grains(), few.total().grains(), 1e-9 * all.total().grains());
            assertEquals(all.total().mist(), few.total().mist(), 1e-9 * all.total().mist());
            assertEquals(up(all), up(few), .15 * up(all), "the air is driven as hard");
            assertEquals(wide(all), wide(few), .25 * wide(all), kg + " kg");
            assertTrue(few.emitters().size() <= 14, "a raid's step stays small: " + few.emitters().size());
        }
    }

    private static double up(MatterSource s) {
        return s.emitters().stream().filter(e -> e.total().grains() > 0).mapToDouble(e -> e.total().pushY()).sum();
    }

    /** How far from the middle its jets still go up, m. */
    private static double wide(MatterSource s) {
        return s.emitters().stream().filter(e -> e.total().grains() > 0).map(e -> e.keys().getLast().shape()).mapToDouble(h -> Math.hypot(h.x() + h.ax(), h.z() + h.az()) + h.radius()).max().orElse(0);
    }
}
