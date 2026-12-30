package ua.zentix.incoming.client.matter.source;

import ua.zentix.blast.client.LandBlast;
import ua.zentix.blast.client.Shot;
import ua.zentix.blast.client.WaterBlast;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;
import ua.zentix.scene.Scene;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.blast.law.Thermal;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.plume.Smoke;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.LaunchJet;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.nuclear.model.SmokeParcels;
import ua.zentix.incoming.warhead.BuriedBlast;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

/** Laws of what events put into the air: totals kept over any time steps, growth with yield, wave dust by what lies on the ground. */
class MatterSourceTest {
    private static final double TNT_CARBON = 5 * 0.5 * 12.011 / 227.13;

    /** Every law once, by name. */
    static Map<String, MatterSource> all(long seed) {
        Map<String, MatterSource> m = new LinkedHashMap<>();
        for (Ground g : Ground.values()) {
            m.put("strike " + g, Burst.of(new Charge(150, 0, FuelPool.Fuel.JP10, 275), g, 0, 177, -177, 0, seed));
            m.put("buried " + g, Buried.of(new BuriedBlast(2423, 8), TNT_CARBON, g, 0.5, seed));
            m.put("vented " + g, Buried.of(new BuriedBlast(2423, 16), TNT_CARBON, g, 0.5, seed));
            m.put("collapse " + g, Collapse.of(g, 400, 8, 9, seed));
            m.put("launch " + g, launch(g, seed));
        }
        m.put("air burst", Burst.of(Charge.bare(9, TNT_CARBON), Ground.SOIL, 60, 0, 0, 0, seed));
        m.put("water", Burst.inWater(Charge.bare(50, TNT_CARBON), 0, 20, 0, 0, false, seed));
        m.put("deep water", Burst.inWater(Charge.bare(50, TNT_CARBON), 12, 20, 0, 0, false, seed));
        m.put("pool", Fires.pool(FuelPool.of(FuelPool.Fuel.PETROL, 30, 50), seed));
        m.put("substation", Fires.substation(600, seed));
        m.put("nuclear wave", NuclearHaze.wave(15, 0, true, 20000, 60));
        m.put("breach", Breach.of(Ground.TOWN, 20, 2, 3, 1, 12, 5, 7));
        m.put("nuclear fires", NuclearHaze.fires(new SmokeParcels(15, 2000, 0, 4), 1));
        return m;
    }

    /** A solid motor of 20 kg/s climbing away from the ground. */
    private static MatterSource launch(Ground g, long seed) {
        Motor motor = new Motor("test", 1, 20, 20, 2300, 2800, 1.22, 0.024, 0.055, Smoke.SALTS, 0.02, 0.3, 0.02, 0.1, 4e6, 0.2);
        List<Jets.Nozzle> path = new ArrayList<>();
        for (int i = 0; i <= 20; i++) {
            double t = i * 0.05;
            path.add(new Jets.Nozzle(t, 90 * t * t, 1 + 90 * t * t, 0, -Math.sqrt(0.5), -Math.sqrt(0.5), 0, i < 18 ? 1 : 0.5));
        }
        return Jets.of(motor, path, g, 0, 0.4, seed);
    }

    /** What a standing motor blows lies along the run of its jet, never past the ground, and is as much as laid at the nozzle. */
    @Test
    void aStandingMotorsSmokeLiesAlongItsJet() {
        Motor motor = new Motor("test", 1, 20, 20, 2300, 2800, 1.22, 0.024, 0.055, Smoke.SALTS, 0.02, 0.3, 0.02, 0.1, 4e6, 0.2);
        List<Jets.Nozzle> path = List.of(new Jets.Nozzle(0, 0, 0, 0, 0, -1, 0, 1), new Jets.Nozzle(0.05, 0, 0, 0, 0, -1, 0, 1));
        double[] soot = new double[3], low = new double[3], most = {0, 4, Double.MAX_VALUE};
        for (int i = 0; i < 3; i++) {
            var air = Jets.of(motor, path, Ground.STONE, -1e6, 0.4, 1, most[i]).emitters().stream().filter(e -> e.shape(0).kind() != Shape.Kind.DISC).toList();
            for (var e : air) { soot[i] += e.total().soot(); low[i] = Math.min(low[i], e.shape(0).y() + Math.min(e.shape(0).ay(), 0)); }
        }
        assertEquals(soot[0], soot[1], 1e-9); assertEquals(soot[0], soot[2], 1e-9);
        assertEquals(-4, low[1], 0.01, "down to the ground and not past it");
        assertTrue(low[2] < -4, "free, it runs further: " + low[2]);
    }

    /**
     * What an ICBM's jet leaves in the air over a loose pad is of the cloud it raises there: clean smoke at the column's foot stood in the brown cloud as a grey-blue veil. The dust is raised once, wherever it hangs, and there is less of it the higher the missile is.
     */
    @Test
    void aColumnsFootIsOfTheCloudRoundIt() {
        var stage = ua.zentix.incoming.client.ClientWeaponSpec.of(ua.zentix.incoming.strike.WeaponType.NUKE).airframe(false).far().stage(ua.zentix.incoming.entity.FlightPhase.BOOST); Motor motor = stage.motor();
        double[][] flight = {{20, 25}, {37, 34}, {52, 41}, {85, 52}, {119, 61}, {250, 90}}; double last = Double.MAX_VALUE;       // height, m, and speed there, m/s
        for (double own : new double[]{1, .4}) for (double[] f : flight) {
            double inverse = stage.trail().inverseSpeed(f[1], 5), laid = inverse * f[1], share = LaunchJet.groundShare(motor, f[0], -1), column = LaunchJet.column(motor, f[0], inverse); double way = f[1] / 20;
            Amounts low = Jets.struck(motor, new Jets.Nozzle(0, 0, f[0] - way, 0, 0, -1, 0, 1), new Jets.Nozzle(.05, 0, f[0], 0, 0, -1, 0, 1), Ground.TURF, LaunchJet.lands(column, laid), LaunchJet.lands(column, laid * own)).total(),
                    air = Jets.trail(motor, new Jets.Nozzle(0, 0, -way, 0, 0, -1, 0, 1), new Jets.Nozzle(.05, 0, 0, 0, 0, -1, 0, 1), 5, laid * own * LaunchJet.pointMatter(share, column), f[0], Ground.TURF, LaunchJet.columnDust(motor, share, column, laid * own) / 20, 1).total();
            // the ground's part is taken over the tick, in its middle the missile is half a tick lower
            double raised = Ground.TURF.matter.loose ? Ground.TURF.dust(LaunchJet.DUST_PER_KG * motor.exhaust() * .05 * Grains.MIX_FINE, 0).fine() : 0;
            assertEquals(raised * share, low.fine() + air.fine(), .06 * raised, "dust raised once at " + f[0] + " m");
            // snow is white as the smoke is, and counts with it: neither is lost where the tube has a part of the column
            Amounts white = Jets.struck(motor, new Jets.Nozzle(0, 0, f[0] - way, 0, 0, -1, 0, 1), new Jets.Nozzle(.05, 0, f[0], 0, 0, -1, 0, 1), Ground.SNOW, LaunchJet.lands(column, laid), LaunchJet.lands(column, laid * own)).total();
            double struck = low.mist() / LaunchJet.lands(column, laid), powder = white.mist() - low.mist(), hangs = Ground.SNOW.dust(LaunchJet.columnDust(motor, share, column, laid * own) / 20, 0).mist() / Ground.SNOW.dust(LaunchJet.DUST_PER_KG * motor.exhaust() * .05, 0).mist();
            if (column < 1) assertEquals(struck / (motor.smokeFlow() * .05 * CloudModel.DROP_K), powder / Ground.SNOW.dust(LaunchJet.DUST_PER_KG * motor.exhaust() * .05 * Grains.MIX_FINE, LaunchJet.DUST_PER_KG * motor.exhaust() * .05 * Grains.MIX_COARSE).mist() + hangs, .06, "snow raised once at " + f[0] + " m");
            if (own < 1) continue;
            double mix = air.fine() / air.mist(); if (f[0] < 60) assertEquals(raised / (motor.smokeFlow() * .05 * CloudModel.DROP_K), mix, .15 * mix, "as brown as the cloud at " + f[0] + " m");
            assertTrue(mix <= last * 1.001, "cleaner with height"); last = mix; if (f[0] > 240) assertEquals(0, mix, 1e-9, "clean past the ground's reach");
        }
    }

    /** Walls a nuclear wave breaks give dust of the wave's own colour: pale as a crater's it stood over the houses as white cotton. */
    @Test
    void brokenWallsDustIsOfTheWavesColour() {
        for (Ground g : List.of(Ground.TOWN, Ground.STONE, Ground.BRICK, Ground.WOOD))
            for (Emitter e : Breach.of(g, 20, 2, 3, 1, 12, 5, 7).emitters()) assertEquals(GroundWave.dust(g), e.dust());
    }

    private static final List<ToDoubleFunction<Amounts>> PARTS = List.of(Amounts::soot, Amounts::fine, Amounts::coarse, Amounts::mist, Amounts::grains,
            Amounts::heat, Amounts::gas, Amounts::pushX, Amounts::pushY, Amounts::pushZ, Amounts::outward);

    private static void same(Amounts want, Amounts got, String what) {
        for (var part : PARTS) {
            double w = part.applyAsDouble(want);
            assertEquals(w, part.applyAsDouble(got), 1e-9 * Math.abs(w) + 1e-9, what);
        }
    }

    @Test
    void anyStepsReleaseTheTotals() {
        all(7).forEach((name, s) -> {
            for (double dt : new double[] {0.013, 0.05, 1.7}) {
                double step = Math.max(dt, s.end() / 3000), from = 0;
                Amounts sum = Amounts.NONE;
                while (from < s.end() + step) {
                    sum = sum.plus(s.released(from, from + step));
                    from += step;
                }
                same(s.total(), sum, name + " at " + step + " s");
            }
        });
    }

    /** The engine asks every live source for its end each time one is added: it is kept, not counted then, and is what counting gives. */
    @Test
    void theEndIsCountedOnce() {
        Map<String, MatterSource> m = all(7);
        m.put("mushroom", Mushroom.of(15, 0, true, 1, 1, 3, 1, Ground.SOIL));
        m.put("thrown earth", Burst.thrown(Ground.SOIL, 40, 3, 7));
        m.put("jolt", Buried.jolt(new BuriedBlast(2423, 16), Ground.SOIL, 7));
        m.put("land", LandBlast.of(new Shot(50, 0, 0, 0, 0, 0, 0, 0), new LandBlast.Place(Ground.SOIL.dug, 0, 2, 8, 100, false, Map.of(Dust.EARTH, Scene.Lies.LOOSE)), 7));
        m.put("sea", WaterBlast.of(new Shot(50, 0, 0, 0, 0, 0, 0, 0), 2, 50, 1, false, 7));
        m.put("nothing", MatterSource.NONE);
        Map.copyOf(m).forEach((name, s) -> m.put(name + " in rain", s.soaked()));
        m.forEach((name, s) -> assertEquals(counted(s), s.end(), name));

        // kept: what is done to the front's own numbers afterwards, which nothing in the mod does, is not seen
        MatterSource wave = m.get("nuclear wave");
        double end = wave.end();
        wave.wave().arrival()[0] = 2 * end;
        assertTrue(counted(wave) > end);
        assertEquals(end, wave.end());
    }

    private static double counted(MatterSource s) {
        double end = 0;
        Front w = s.wave();
        if (w != null) for (int i = 0; i < w.r().length; i++) end = Math.max(end, w.arrival()[i] + (w.heat()[i] > 0 ? Math.max(w.duration()[i], w.warm()) : w.duration()[i]));
        for (Emitter e : s.emitters()) for (Emitter.Key k : e.keys()) end = Math.max(end, k.age());
        return end;
    }

    @Test
    void rateIsTheReleaseOfAShortStep() {
        for (Emitter e : all(7).get("strike SOIL").emitters()) {
            double t = e.start() + 0.37 * (e.end() - e.start()), dt = 1e-6 * (e.end() - e.start());
            same(e.released(t, t + dt).times(1 / dt), e.rate(t + 0.5 * dt), "rate");
        }
    }

    @Tag("manual")
    @Test
    void waveOverUniformGroundIsItsTotal() {
        for (MatterSource s : List.of(all(7).get("strike SOIL"), all(7).get("nuclear wave"))) {
            Front w = s.wave();
            assertNotNull(w);
            for (Ground g : Ground.values()) {
                Amounts sum = Amounts.NONE;
                int n = 4000;
                double lo = w.r()[0], k = Math.pow(w.outer() / lo, 1.0 / n);
                for (int i = 0; i < n; i++) {
                    double a = lo * Math.pow(k, i), b = a * k, mid = 0.5 * (a + b), area = Math.PI * (b * b - a * a);
                    for (int j = 0; j < 3; j++) {
                        double cut = w.arrival()[0] + w.end() * 0.2;
                        sum = sum.plus(w.lifted(g.dust, mid, j == 0 ? 0 : j == 1 ? cut : 2 * cut, j == 0 ? cut : j == 1 ? 2 * cut : 2 * w.end()).times(area));
                    }
                }
                for (var part : PARTS) assertEquals(part.applyAsDouble(w.total(g.dust)), part.applyAsDouble(sum), 2e-3 * part.applyAsDouble(w.total(g.dust)) + 1e-9, g.name());
            }
        }
    }

    @Test
    void sandGivesTheMostWaveDustStoneTheLittleOnItAndWaterNone() {
        double last = Double.MAX_VALUE;
        for (Ground g : List.of(Ground.SAND, Ground.SOIL, Ground.TURF)) {
            double dust = wave(150, g).matter();
            assertTrue(dust > 0 && dust < last, g + ": " + dust + " m² under " + last);
            last = dust;
        }
        assertTrue(wave(150, Ground.TURF).matter() < 0.2 * wave(150, Ground.SAND).matter(), "little from grass");
        assertEquals(0, wave(150, Ground.WATER).matter());
        for (Ground g : List.of(Ground.STONE, Ground.BRICK, Ground.WOOD, Ground.TOWN)) {
            double dust = wave(150, g).matter();
            assertTrue(dust > 0 && dust < 0.3 * wave(150, Ground.SOIL).matter(), g + ": " + dust);
        }
        MatterSource nuke = all(1).get("nuclear wave");
        assertEquals(0, nuke.wave().total(Ground.STONE.dust).matter());
        Amounts sea = nuke.wave().total(Ground.WATER.dust);
        assertTrue(sea.fine() > 0 && sea.mist() == 0 && !nuke.wave().dust(Ground.WATER.dust).white(), "dust of the shore over water");
        Front open = NuclearHaze.wave(15, 0, true, 20000, 60, true).wave(); sea = open.total(Ground.WATER.dust);
        assertTrue(sea.fine() + sea.coarse() == 0 && sea.mist() > 0 && open.dust(Ground.WATER.dust).white(), "spray alone off the open sea");
        assertTrue(nuke.wave().total(Ground.TOWN.dust).matter() > 0, "destroyed buildings give dust");
        assertTrue(nuke.wave().outer() > 1500, "dust out to kilometres: " + nuke.wave().outer());
        assertEquals(0, Burst.inWater(Charge.bare(50, TNT_CARBON), 0, 20, 0, 0, false, 1).total().fine());
        assertEquals(MatterSource.NONE, Buried.of(new BuriedBlast(2423, 8), TNT_CARBON, Ground.WATER, 0.5, 1));
    }

    private static Amounts wave(double tnt, Ground g) {
        return Burst.of(Charge.bare(tnt, 0), g, 0, 0, 0, 0, 1).wave().total(g.dust);
    }

    @Test
    void nuclearAirBurstLiftsItsRingOfDust() {
        double last = 0;
        for (double hob : new double[] {0, 100, 200, 240, 300, 450, 592}) {
            Front w = NuclearHaze.wave(15, hob, false, 20000, 1).wave();
            double dust = w.total(Ground.SAND.dust).matter();
            assertTrue(w.outer() > 5000, hob + " m: dust seen out to " + w.outer());
            assertTrue(last == 0 || dust > 0.3 * last && dust < 3 * last, hob + " m: " + dust + " m² after " + last);
            last = dust;
        }
    }

    @Test
    void ventedGroundFallsInAfterTheGasIsOut() {
        List<Emitter> e = all(1).get("vented SOIL").emitters();
        // the jolt's dust, the gas, the fall
        assertEquals(3, e.size());
        assertTrue(e.get(2).start() > e.get(1).end());
    }

    @Test
    void fuelBurnsOverWaterAsOverLand() {
        Charge c = new Charge(50, TNT_CARBON, FuelPool.Fuel.PETROL, 30);
        double bare = Burst.inWater(Charge.bare(50, TNT_CARBON), 0, 20, 0, 0, false, 1).total().heat();
        assertEquals(Thermal.buoyancy(22.5 * 43.4e6 * (1 - CloudModel.RADIANT)), Burst.inWater(c, 0, 20, 0, 0, false, 1).total().heat() - bare, 1);
        Amounts none = Burst.of(new Charge(0, 0, FuelPool.Fuel.NONE, 5), Ground.SOIL, 0, 0, 0, 0, 1).total();
        assertEquals(Amounts.NONE, none, "no charge and nothing that burns");
    }

    @Test
    void everythingGrowsWithYield() {
        for (Ground g : Ground.values()) {
            Amounts last = Amounts.NONE;
            double wave = 0;
            for (double tnt : new double[] {3, 6.4, 20, 50, 150, 450, 2400}) {
                MatterSource s = Burst.of(new Charge(tnt, TNT_CARBON, FuelPool.Fuel.PETROL, tnt), g, 0, 0, 0, 0, 3);
                Amounts a = s.total();
                for (var part : List.<ToDoubleFunction<Amounts>>of(Amounts::soot, Amounts::fine, Amounts::coarse, Amounts::mist, Amounts::grains, Amounts::heat, Amounts::gas, Amounts::outward))
                    assertTrue(part.applyAsDouble(a) >= part.applyAsDouble(last), g + " " + tnt);
                assertTrue(a.matter() > last.matter() && a.heat() > last.heat(), g + " " + tnt);
                double w = s.wave().total(g.dust).matter();
                assertTrue(w >= wave, g + " wave " + tnt);
                wave = w;
                last = a;
            }
        }
        double haze = 0;
        for (double kt : new double[] {1, 15, 100, 475}) {
            double m = NuclearHaze.wave(kt, 0, true, 20000, 50).wave().total(Ground.SOIL.dust).matter();
            assertTrue(m > haze, "nuclear wave " + kt);
            haze = m;
        }
    }

    @Test
    void sameEventSameSource() {
        Map<String, MatterSource> a = all(42), b = all(42), other = all(43);
        a.forEach((name, s) -> assertEquals(s.emitters(), b.get(name).emitters(), name));
        assertNotEquals(a.get("strike SOIL").emitters(), other.get("strike SOIL").emitters());
        // the seed moves matter about, never makes it
        a.forEach((name, s) -> {
            Amounts x = s.total(), y = other.get(name).total();
            assertEquals(x.matter(), y.matter(), 1e-9 * x.matter(), name);
            assertEquals(x.heat(), y.heat(), 1e-9 * x.heat(), name);
        });
    }

    @Test
    void heatIsWhatTheLawsOfTheCloudLeaveInTheAir() {
        Amounts a = Burst.of(new Charge(50, TNT_CARBON, FuelPool.Fuel.PETROL, 30), Ground.SOIL, 0, 0, 0, 0, 1).total();
        double joules = 50 * CloudModel.HE_HEAT + 22.5 * 43.4e6 * (1 - CloudModel.RADIANT);
        assertEquals(Thermal.buoyancy(joules), a.heat(), .01 * a.heat(), "the library's cloud and our fireball are of one heat");
        // hot gas is lighter than nothing nowhere: buoyancy over the volume it makes stays under g
        all(5).forEach((name, s) -> {
            for (Emitter e : s.emitters()) if (e.total().heat() > 0) assertTrue(e.total().heat() <= e.total().gas() * Grains.G * (1 + 1e-9), name);
        });
    }

    @Test
    void hangingAndFallingDustAreToldApart() {
        assertTrue(Grains.MIX_FINE > 0.95 * (Grains.MIX_FINE + Grains.MIX_COARSE), "a mixture's extinction hangs");
        assertEquals(0.95, Grains.COARSE_SETTLE, 0.1);
        for (double s = -0.5; s < 1.5; s += 0.01) assertEquals(DustModel.lifted(s), Front.rising(s), "the engine lifts a front's dust as our law does");
        assertEquals(Thermal.buoyancy(1e6), Amounts.heat(1e6).heat(), "the engine's air is ours");
        MatterSource shaft = Buried.of(new BuriedBlast(2423, 16), TNT_CARBON, Ground.STONE, 0.5, 1);
        assertEquals(0, shaft.total().grains(), "held in: nothing thrown");
        assertEquals(MatterSource.NONE, Burst.of(Charge.bare(0, 0), Ground.SOIL, 0, 0, 0, 0, 1));
    }

    @Test
    void unevennessKeepsItsRangeAndMean() {
        double sum = 0, lo = 9, hi = 0;
        int n = 20000;
        for (int i = 0; i < n; i++) {
            double y = 1 - 2 * (i + 0.5) / n, r = Math.sqrt(1 - y * y), a = i * Math.PI * (3 - Math.sqrt(5)), w = Unevenness.weight(0.5, i % 40, r * Math.cos(a), y, r * Math.sin(a));
            sum += w;
            lo = Math.min(lo, w);
            hi = Math.max(hi, w);
        }
        assertTrue(lo >= 0.5 && hi <= 2 && hi > 1.4, lo + " " + hi);
        assertEquals(1, sum / n, 0.15);
        double ground = 0;
        for (int x = -200; x < 200; x += 2) for (int z = -200; z < 200; z += 2) {
            double w = Unevenness.ground(1, 5, x + 0.5, z + 0.5);
            assertTrue(w >= 0 && w <= 2);
            ground += w / 40000;
        }
        assertEquals(1, ground, 0.04);
        assertEquals(1, Unevenness.weight(0, 3, 1, 0, 0));
    }

    /** Soot without dust is a black cloud of its own, whatever the whole holds. */
    @Test
    void aChargeOnSoilGivesItsSootAndDustTogether() {
        for (double tnt : new double[] {6.4, 50, 150}) for (Ground g : List.of(Ground.TURF, Ground.SOIL, Ground.SAND)) {
            double dust = Double.NaN;
            for (double fuel : new double[] {0, 0.6 * tnt, 2 * tnt}) {
                MatterSource s = Burst.of(new Charge(tnt, TNT_CARBON, fuel > 0 ? FuelPool.Fuel.PETROL : FuelPool.Fuel.NONE, fuel), g, 0, 0, 0, 0, 3);
                Amounts products = s.emitters().getFirst().total();
                assertTrue(products.fine() > 0.9 * products.soot(), tnt + " kg on " + g + ": soot " + products.soot() + ", dust with it " + products.fine());
                if (fuel == 0) dust = products.fine();
                else assertEquals(dust, products.fine(), 1e-9 * dust, "fuel takes none of the dust the charge raised");
                // COMBIC, table B-9: all of the small dust and no more
                double kg = CraterModel.chargeVolume(tnt, g.soil) * g.matter.density;
                assertEquals(kg * (0.00253 + 0.00734) * Grains.SMALL, s.total().fine(), .01 * s.total().fine(), "the crater's small dust");
            }
        }
    }

    @Test
    void fewStreamsCarryTheSame() {
        for (Ground g : Ground.values()) {
            Charge c = new Charge(150, 0, FuelPool.Fuel.JP10, 275);
            MatterSource all = Burst.of(c, g, 0, 0, 0, 0, false, Double.POSITIVE_INFINITY, 3), few = Burst.of(c, g, 0, 0, 0, 0, true, Double.POSITIVE_INFINITY, 3);
            for (var part : List.<ToDoubleFunction<Amounts>>of(Amounts::soot, Amounts::fine, Amounts::coarse, Amounts::mist, Amounts::grains, Amounts::heat, Amounts::gas))
                assertEquals(part.applyAsDouble(all.total()), part.applyAsDouble(few.total()), 1e-9 * Math.abs(part.applyAsDouble(all.total())), g.name());
            assertTrue(few.emitters().size() <= 8, "a raid's step stays small: " + few.emitters().size());
        }
    }

    @Test
    void aRaidStaysSmall() {
        // 300 missiles in 30 s: emitters releasing in any one step
        MatterSource few = Burst.of(new Charge(150, 0, FuelPool.Fuel.JP10, 275), Ground.SOIL, 0, 0, 0, 0, true, Double.POSITIVE_INFINITY, 3);
        int most = 0;
        for (double t = 0; t < 40; t += 0.05) {
            int n = 0;
            for (int i = 0; i < 300; i++) for (Emitter e : few.emitters()) if (!e.released(t - 0.1 * i, t + 0.05 - 0.1 * i).isNone()) n++;
            most = Math.max(most, n);
        }
        assertTrue(most > 0 && most <= 200, "releases a step: " + most);
    }

    @Test
    void aHeldChargeShakesDustOffLooseGroundOnly() {
        // no bore, too deep to fall in, still within the fracture zone
        BuriedBlast near = new BuriedBlast(1000, 19), deep = new BuriedBlast(1000, 21);
        double sand = Buried.of(near, 0, Ground.SAND, 0, 1).total().matter() - Buried.of(near, 0, Ground.TURF, 0, 1).total().matter();
        assertEquals(Math.PI * (near.fracture() * near.fracture() - 19 * 19) * Buried.SHAKEN, sand, 1e-6 * sand);
        assertEquals(sand, Buried.jolt(near, Ground.SAND, 1).total().matter(), 1e-6 * sand, "the game asks for the jolt alone");
        assertEquals(Buried.of(near, 0, Ground.STONE, 0, 1).total().matter() > 0, near.subsides(ua.zentix.destruction.law.Cut.ROCK));
        assertEquals(0, Buried.of(deep, 0, Ground.SAND, 0, 1).total().matter() - Buried.of(deep, 0, Ground.TURF, 0, 1).total().matter(), 1e-6);
    }

    /** A cloud looks more colourful than its grains: given the colour it should show, dust of soil read grey, and violet in the shade. */
    @Test
    void grainsArePalerThanTheCloudTheyMake() {
        for (Ground g : Ground.values()) {
            if (g == Ground.WATER) continue;      // drops, no grains: waterIsAsWhiteAsSpray
            float r = g.matter.r, b = g.matter.b;
            assertTrue(g.dust.red() > 0 && g.dust.red() < 1 && g.dust.blue() > 0 && g.dust.blue() < 1, g + " " + g.dust.red() + " " + g.dust.blue());
            // display ratio to the power 2.2 is the ratio of light, which a thick layer gives by albedo to the power 1.4 to 2
            double top = Math.max(r, Math.max(g.matter.g, b)), green = Dust.albedo(g.matter.g, top);
            assertEquals(green, 0.5 * (g.dust.red() + g.dust.blue()), 0.05, g + ": the engine's green is the mean of red and blue");
            if (r > b) assertTrue(g.dust.blue() / g.dust.red() < b / r, g + ": blue over red " + g.dust.blue() / g.dust.red() + ", shown " + b / r);
        }
        assertEquals(Ground.STONE.dust.blue() / Ground.STONE.dust.red(), 1, 0.12, "stone stays grey");
    }

    @Test
    void packageKnowsNoMinecraft() throws IOException {
        for (String dir : new String[]{"src/main/java/ua/zentix/incoming/client/matter/source", "matter/src/main/java/ua/zentix/matter/source"}) {
            try (var files = Files.list(Path.of(dir))) {
                for (Path p : files.toList()) assertFalse(Files.readString(p).contains("net.minecraft"), p.toString());
            }
        }
    }

    /** Drops take next to no light: with an albedo of dust the column of a burst in water stood slate-grey beside its own white spray. */
    @Test
    void waterIsAsWhiteAsSpray() {
        assertTrue(Ground.WATER.dust.red() >= 0.93 && Ground.WATER.dust.blue() >= Ground.WATER.dust.red(), Ground.WATER.dust.toString());
    }

    /** In a bowl the ring along the ground keeps its dust and ends at the walls. */
    @Test
    void aBowlHoldsTheRing() {
        List<Emitter> open = new ArrayList<>(), bowl = new ArrayList<>();
        LandBlast.skirt(open, Ground.SOIL.dug, 1e5, 4, 2400, 0, Double.POSITIVE_INFINITY, 1);
        LandBlast.skirt(bowl, Ground.SOIL.dug, 1e5, 4, 2400, 0, 14, 1);
        assertEquals(open.get(0).total().coarse(), bowl.get(0).total().coarse(), 1e-6);
        assertTrue(bowl.get(0).total().outward() < open.get(0).total().outward() / 3);
        for (var k : bowl.get(0).keys()) assertTrue(k.shape().radius() <= 14, k.toString());
        LandBlast.skirt(bowl, Ground.SOIL.dug, 1e5, 4, 2400, 0, 3, 1);
        assertEquals(open.get(0).total(), bowl.get(1).total(), "a hole narrower than the crater goes with it");
    }
}
