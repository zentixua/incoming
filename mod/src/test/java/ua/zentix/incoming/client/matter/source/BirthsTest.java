package ua.zentix.incoming.client.matter.source;

import org.junit.jupiter.api.Test;
import ua.zentix.blast.client.LandBlast;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.plume.Smoke;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.warhead.BunkerImpact;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.MatterSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The account of births: smoke and dust are what their causes make, counted here by hand from the kilograms, joules and square metres of each, and
 * nothing comes once the cause has ended. Falls are held where they fall ({@code CollapseTest}), swept streets in {@code LandBlastTest}.
 */
class BirthsTest {
    /** Extinction of a kilogram, m²: soot; dust of a real mixture, its small grains alone, the coarse. */
    private static final double SOOT = 1e4, MIXED = 107, SMALL = 196, COARSE = 7.8;

    /** @param until the end of the cause itself, s: a charge's hot stem, a wave that runs, a fire that burns */
    private record Born(String cause, MatterSource of, double soot, double fine, double coarse, double until) {}

    private static List<Born> standard() {
        double kg = 50, carbon = .185, fuel = 30, wide = CraterModel.chargeRadius(kg, CraterModel.Soil.DRY), hole = CraterModel.chargeRadius(kg, CraterModel.Soil.ROCK);
        Charge shahed = new Charge(kg, carbon, FuelPool.Fuel.PETROL, fuel);
        double soot = kg * carbon * .03 * SOOT + FuelBall.ballKg(fuel) * FuelPool.Fuel.PETROL.sootYield * .1 * SOOT, stem = 12;
        double soil = Math.PI / 4 * wide * wide * wide * Ground.TURF.matter.density, rock = Math.PI / 4 * hole * hole * hole * Ground.STONE.matter.density;
        double fell = 400 * Ground.STONE.matter.density, entry = BunkerImpact.entryVolume(.8) * Ground.TURF.matter.density, joules = 3.6e6 * 60;
        return List.of(
                new Born("charge, fuel and crater in soil", Burst.of(shahed, Ground.TURF, 0, 0, 0, 0, 1), soot, soil * .00987 * SMALL, soil * .0185 * COARSE, stem),
                new Born("the same in rock", Burst.of(shahed, Ground.STONE, 0, 0, 0, 0, 1), soot, rock * Ground.STONE.matter.fines * MIXED, rock * Ground.STONE.matter.fines * 1.56, stem),
                new Born("a charge in the air", Burst.of(shahed, Ground.TURF, 60, 0, 0, 0, 1), soot, 0, 0, stem),
                new Born("a body's hole", Burst.thrown(Ground.TURF, BunkerImpact.entryVolume(.8), 1.6, 1), 0, entry * .00734 * SMALL, 0, 2.1),
                // Rittinger: .032 m² a kilogram after 8 m, .4 of it fine
                new Born("a fall", Collapse.of(Ground.STONE, 400, 8, 9, 1), 0, fell * .032 * .4, fell * .032 * .6, 2.4),
                new Born("a fall no higher than breaks", Collapse.of(Ground.STONE, 400, 80, 9, 1), 0, fell * .032 * .4 * 240 / 78.48, fell * .032 * .6 * 240 / 78.48, 7.3),
                new Born("shaken ground", Buried.jolt(new BuriedBlast(1000, 19), Ground.SAND, 1), 0, Math.PI * (sq(new BuriedBlast(1000, 19).fracture()) - 361) * .15 * MIXED / 108.6,
                        Math.PI * (sq(new BuriedBlast(1000, 19).fracture()) - 361) * .15 * 1.56 / 108.6, 1),
                new Born("a minute of a fire", Fires.burning(3.6e6, .06 / 46e6, .8, 60, 1), joules * .06 / 46e6 * SOOT, 0, 0, 60));
    }

    private static double sq(double v) { return v * v; }

    @Test
    void whatIsBornIsWhatItsCauseMakes() {
        for (Born b : standard()) {
            Amounts a = b.of.total();
            assertEquals(b.soot, a.soot(), .01 * b.soot + 1e-9, b.cause + ": soot");
            assertEquals(b.fine, a.fine(), .02 * b.fine + 1e-9, b.cause + ": fine dust");
            assertEquals(b.coarse, a.coarse(), .02 * b.coarse + 1e-9, b.cause + ": coarse dust");
            assertEquals(0, a.mist(), b.cause);
        }
    }

    @Test
    void nothingIsBornOnceTheCauseHasEnded() {
        for (Born b : standard()) {
            assertTrue(b.of.released(b.until, 1e9).isNone(), b.cause + " gives after " + b.until + " s, to " + b.of.end());
            // a wave lifts while it runs: its last ring is reached at the speed of sound and more
            if (b.of.wave() != null) assertTrue(b.of.wave().end() < b.of.wave().outer() / 340 + 1, b.cause);
        }
    }

    /** A wave takes no more off paving than lies there, and no more off soil than its wind lifts. */
    @Test
    void aWaveTakesNoMoreThanThereIs() {
        var wave = LandBlast.wave(Ground.LIES, 50, 0, 1);
        double lay = Math.PI * sq(wave.outer()) * .0012 * MIXED;
        for (Ground g : List.of(Ground.STONE, Ground.BRICK, Ground.WOOD, Ground.TOWN)) assertTrue(wave.total(g.dust).fine() > 0 && wave.total(g.dust).fine() < lay, g + "");
        assertEquals(0, wave.total(Ground.WATER.dust).matter());
    }

    /** A motor gives the smoke of the propellant it burns and, on loose ground, a kilogram of dust for a kilogram of gas that strikes it, wherever it hangs. */
    @Test
    void aMotorGivesWhatItBurns() {
        Motor motor = new Motor("test", 1, 20, 20, 2300, 2800, 1.22, .024, .055, Smoke.SOOT, .02, .3, .02, .1, 4e6, .2);
        for (double high : new double[]{1, 20, 1e6}) for (Ground g : List.of(Ground.SOIL, Ground.STONE)) {
            Amounts a = Jets.of(motor, List.of(new Jets.Nozzle(0, 0, high, 0, 0, -1, 0, 1), new Jets.Nozzle(2, 0, high, 0, 0, -1, 0, 1)), g, 0, .4, 1).total();
            assertEquals(motor.smokeFlow() * 2 * SOOT, a.soot(), .01 * a.soot(), high + " m over " + g);
            assertTrue(a.fine() <= (g == Ground.SOIL ? motor.exhaust() * 2 * MIXED : 0) * 1.01, high + " m over " + g + ": " + a.fine());
        }
    }

    // ---- no other door ----

    /** Every file that makes matter, and its cause. */
    private static final Map<String, String> GIVERS = Map.ofEntries(
            Map.entry("LandBlast", "charge, fuel, crater, wave"), Map.entry("Soil", "crater"), Map.entry("WaterBlast", "water thrown"),
            Map.entry("Rubble", "blow of a fall"), Map.entry("client/Struck", "blow of a fall"), Map.entry("GasShown", "gas out of openings"), Map.entry("Hearths", "blocks that burn, water on them"),
            Map.entry("MatterGame", "gas blown out, surface under a flash, trail"), Map.entry("Buried", "charge held in the ground"), Map.entry("Collapse", "fall of a known height"),
            Map.entry("Fires", "oil and fuel that burn"), Map.entry("Ground", "crater"), Map.entry("Jets", "motor"), Map.entry("GroundWave", "nuclear wave"), Map.entry("Breach", "walls a nuclear wave breaks"),
            Map.entry("Mushroom", "nuclear cloud"), Map.entry("NuclearHaze", "nuclear fires"));
    /** Every file that hands a source to the engine. */
    private static final List<String> HANDS = List.of("BlastClient", "GasShown", "Hearths", "MatterGame", "Scene", "client/Struck");
    /** The engine itself: it divides, joins and warms up what it was given. */
    private static final List<String> ENGINE = List.of("Amounts", "Emitter", "Front", "MatterWarm", "Release", "Waves");

    private static final Pattern MAKES = Pattern.compile("\\bAmounts\\s*\\.\\s*(matter|grains)\\s*\\(|\\bnew\\s+(Amounts|Emitter|Front)\\s*\\(|\\bEmitter\\s*\\.\\s*(of|steady)\\s*\\("),
            GIVES = Pattern.compile("\\b(Scene|MATTER|matter\\(\\))\\s*\\.\\s*(add|keep)\\s*\\(\\s*(?!body|new InTheWay)");

    /**
     * A new way to put smoke or dust into the air is seen here: name its cause in the list, count it above by kilograms, joules or square metres, and enter it in
     * {@code docs/design/matter/sources.md}. A factor laid over another's matter is no cause.
     */
    @Test
    void nobodyGivesMatterPastTheAccount() throws IOException {
        assertEquals(new TreeSet<>(GIVERS.keySet()), files(MAKES), "files that make matter");
        assertEquals(new TreeSet<>(HANDS), files(GIVES), "files that hand it to the engine");
    }

    /** Files of the mods and libraries, labs and tests left out, whose code has the pattern. */
    private static TreeSet<String> files(Pattern pattern) throws IOException {
        TreeSet<String> found = new TreeSet<>();
        for (String root : List.of("src/main", "matter/src/main", "effects/src", "explosions/src/main", "fires/src/main")) {
            assertTrue(Files.isDirectory(Path.of(root)), root + " from " + Path.of("").toAbsolutePath());
            Predicate<Path> ours = p -> p.toString().endsWith(".java") && !p.toString().replace('\\', '/').matches(".*/src/(lab|test)/.*");
            try (Stream<Path> all = Files.walk(Path.of(root))) {
                for (Path p : all.filter(ours).toList()) {
                    String name = p.getFileName().toString().replace(".java", "");
                    if (ENGINE.contains(name) && root.startsWith("matter")) continue;
                    String code = Files.readString(p);
                    if (code.contains("ua.zentix.matter") && pattern.matcher(code).find()) found.add(name.equals("Struck") ? p.getParent().getFileName() + "/Struck" : name);
                }
            }
        }
        return found;
    }
}
