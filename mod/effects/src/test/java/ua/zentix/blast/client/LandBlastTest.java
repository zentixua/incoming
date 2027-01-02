package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.run.Shown;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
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

    /**
     * What the crater of a charge on the ground gives is the soil of a bowl as wide as published craters, half as deep as its radius: 0.65·∛W m across and a quarter of that deep.
     * However wide a hole the world gets, for that is a game number.
     */
    @Test
    void dustOfACraterIsThatOfItsLaw() {
        for (double kg : new double[]{19.2, 192, 960, 9600}) {
            double r = .325 * Math.cbrt(kg), soil = Math.PI / 4 * r * r * r;
            assertEquals(soil, crater(kg, .06).volume(), 1e-6 * soil, kg + " kg");
            MatterSource s = LandBlast.of(Shot.bare(kg, Shot.TNT), crater(kg, .06), 3);
            // COMBIC's shares of 1600 kg/m³, 196 m² a kilogram of small dust and 7.8 of coarse
            assertEquals(soil * 1600 * .00987 * 196, s.total().fine(), .01 * s.total().fine(), kg + " kg");
            assertEquals(soil * 1600 * .0185 * 7.8, s.total().coarse(), .01 * s.total().coarse(), kg + " kg");
        }
    }

    /** A charge over the ground gives the dust of what it digs, by the rule the world's hole follows, and none beyond; two of one tick shown as one give what both dug. */
    @Test
    void aChargeOverTheGroundGivesTheDustOfWhatItDigs() {
        double w = Math.cbrt(19.2), whole = crater(19.2, 0).volume();
        assertEquals(whole / 8, crater(19.2, w / 2).volume(), 1e-6 * whole);
        assertEquals(0, crater(19.2, 1.01 * w).volume());
        for (double high : new double[]{1, 2, 4}) {
            Shown.Seen both = seen(19.2, 0).with(seen(192, high), 192 / 211.2);
            assertEquals(whole + crater(192, high).volume(), BlastClient.place(both, Soil.EARTH, false).volume(), 1e-5 * whole, high + " m");
        }
    }

    /** What is hard gives the crater a strike has in it. */
    @Test
    void rockGivesLessThanSoil() {
        assertEquals(.343, BlastClient.place(seen(50, 0), Soil.ROCK, false).volume() / BlastClient.place(seen(50, 0), Soil.EARTH, false).volume(), 1e-6);
    }

    /**
     * The ring of dust along the ground runs no faster than the air behind the wave can drive it, whatever the charge, and pushes the air less than the burst itself does. At half a
     * second for every charge that of 5000 TNT in one block ran at 340 m/s, and all the smoke lay down and went with it.
     */
    @Test
    void theRingOfAGreatChargeIsNoFasterThanItsWind() {
        double before = 0;
        for (double kg : new double[]{.3, 19.2, 300, 700, 2400, 8100, 37_500, 96_000, 1e5}) {
            LandBlast.Place at = crater(kg, 0);
            java.util.List<Emitter> ring = new java.util.ArrayList<>(), gas = new java.util.ArrayList<>();
            LandBlast.skirt(ring, Soil.EARTH, at.volume() * 1600, at.hole(), kg, 0, Double.POSITIVE_INFINITY, 3);
            LandBlast.products(gas, Shot.bare(kg, Shot.TNT), Soil.EARTH, 0, 3);
            Emitter.Key last = ring.getFirst().keys().getLast();
            double pace = (last.shape().radius() - at.hole()) / last.age(), wind = Shock.wind(Shock.peak(last.shape().radius(), Shock.GROUND * kg));
            assertTrue(pace <= .5 * wind + 1e-6, kg + " kg: " + pace + " m/s in a wind of " + wind);
            assertTrue(pace >= before - 1e-6, "a greater charge is not slower: " + kg + " kg");
            assertTrue(ring.getFirst().total().outward() < .3 * gas.getFirst().total().outward(), kg + " kg: the ring drives the smoke");
            if (kg <= 500) assertEquals(.5, last.age(), 1e-9, "as measured on small charges");
            before = pace;
        }
    }

    /** All a charge gives to the air is given while its fire and stem rise: nothing goes on smoking. */
    @Test
    void aChargeStopsGiving() {
        for (double kg : new double[]{19.2, 192, 960, 9600}) {
            double last = LandBlast.of(Shot.bare(kg, Shot.TNT), crater(kg, 0), 3).emitters().stream().mapToDouble(e -> e.keys().getLast().age()).max().orElseThrow();
            assertTrue(last < 3 * Math.pow(kg, .25), kg + " kg gives for " + last + " s");
        }
    }

    private static LandBlast.Place crater(double kg, double high) {
        return BlastClient.place(seen(kg, high), Soil.EARTH, false);
    }

    /** Two that go off as one are shown by no more than the laws count for one. */
    @Test
    void chargesShownTogetherStayWithinTheLaws() {
        assertEquals(Charge.MOST, seen(96_000, 0).with(seen(96_000, 0), .5).kg());
        assertEquals(38.4f, seen(19.2, 0).with(seen(19.2, 0), .5).kg(), 1e-4);
    }

    private static Shown.Seen seen(double kg, double high) {
        return new Shown.Seen((float) kg, (float) high, 0, (float) Blast.dug(kg, high), null, 1, 1);
    }

    /** Far off and in a raid a column in water has fewer jets, but as much water, thrown as wide. */
    @Test
    void fewJetsOfWaterCarryTheSameAsWide() {
        for (double kg : new double[]{8, 50, 500}) {
            Shot shot = new Shot(kg, 0, 0, 0, 0, 0, 0, 0);
            MatterSource all = WaterBlast.of(shot, 2, 50, 1, false, 3), few = WaterBlast.of(shot, 2, 50, 1, true, 3);
            assertEquals(all.total().grains(), few.total().grains(), 1e-9 * all.total().grains());
            assertEquals(all.total().mist(), few.total().mist(), 1e-9 * all.total().mist());
            assertEquals(all.total().coarse(), few.total().coarse(), 1e-9 * all.total().coarse());
            assertEquals(up(all), up(few), .15 * up(all), "the air is driven as hard");
            assertEquals(wide(all), wide(few), .25 * wide(all), kg + " kg");
            assertTrue(few.emitters().size() <= 14, "a raid's step stays small: " + few.emitters().size());
        }
    }

    /** What a low column splashes up is down again soon: mist never settles, so a block of TNT in a pond would hide it for as long as the wind lets it. */
    /** Its drops hide little for their mass, and the air must still feel all of it, or the column hangs. */
    @Test
    void columnWeighsWhatItThrows() {
        double grains = WaterBlast.thrown(50, 10, 1e5, false, 3).stream().mapToDouble(e -> e.total().grains()).sum(), weighs = grains * Dust.WATER.heavy() * new ua.zentix.matter.MatterEngine.Law().load * 1.225;
        assertEquals(1e5, weighs, .3e5);
    }

    @Test
    void lowColumnSplashesMoreThanItClouds() {
        MatterSource pond = WaterBlast.of(new Shot(19, 0, 0, 0, 0, 0, 0, 0), 2, 3, WaterBlast.LOWER, false, 3);
        assertTrue(pond.total().mist() > 0 && pond.total().mist() < .2 * pond.total().coarse());
        MatterSource sea = MatterSource.of(WaterBlast.thrown(600, 200, 1e8, false, 3));
        assertTrue(sea.total().mist() > 0 && sea.total().coarse() == 0, "a high one leaves a cloud");
    }

    private static double up(MatterSource s) {
        return s.emitters().stream().filter(e -> e.total().grains() > 0).mapToDouble(e -> e.total().pushY()).sum();
    }

    /** How far from the middle its jets still go up, m. */
    private static double wide(MatterSource s) {
        return s.emitters().stream().filter(e -> e.total().grains() > 0).map(e -> e.keys().getLast().shape()).mapToDouble(h -> Math.hypot(h.x() + h.ax(), h.z() + h.az()) + h.radius()).max().orElse(0);
    }
}
