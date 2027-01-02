package ua.zentix.air;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldAirTest {
    private static final long SEED = 7;
    /** Noon of a dry day. */
    private static Moment noon(double seconds) {
        return new Moment(seconds, .25, 0);
    }

    /** Whoever has the seed and the clock has the same air, whatever they asked before, at the end of the world and after years too. */
    @Test
    void sameForEveryoneWithoutAPacket() {
        WorldAir server = new WorldAir(SEED), client = new WorldAir(SEED);
        for (int i = 0; i < 200; i++) server.at(i * 700, 50, -i * 300, noon(i * 40));
        for (double[] p : new double[][]{{0, 0, 0}, {-812.5, 9_999, 77_000}, {29_999_984, 4_000_000, -29_999_984}}) {
            Moment m = Moment.of((long) (p[1] * 20), 13_000, .3);
            assertEquals(server.at(p[0], 40, p[2], m), client.at(p[0], 40, p[2], m));
        }
        // one moment asked for many points remembers the last masses: a point's answer does not depend on the points before it
        WorldAir.Now now = server.at(noon(0));
        for (int i = 0; i < 100; i++) for (double z : new double[]{0, 20_000}) {
            double x = i % 7 * 9_000;
            assertEquals(client.at(x, 40, z, noon(0)), now.at(x, 40, z));
        }
        assertNotEquals(server.at(0, 40, 0, noon(0)), new WorldAir(SEED + 1).at(0, 40, 0, noon(0)));
    }

    /** Nothing jumps from block to block, from tick to tick or with height, also where the masses asked change and at the ends of the world. */
    @Test
    void nothingJumps() {
        WorldAir air = new WorldAir(SEED);
        for (double far : new double[]{0, 29_900_000}) {
            smooth(x -> air.at(far + x, 100, 500, noon(900)), 0, 20_000, 5, 5);
            smooth(z -> air.at(300, 5_000, far + z, noon(900)), 0, 20_000, 5, 5);
            smooth(t -> air.at(far, 100, 0, noon(t)), 0, 7_200, .5, 5);
        }
        // over a coast with hills, through the edge of another's air
        WorldAir land = new WorldAir(SEED, (x, z) -> new Land.Place(15, 300 * Math.exp(-x * x / 5e6), 1 / (1 + Math.exp((9_000 - x) / 300))),
                List.of((x, h, z, m) -> AirSource.Offer.wind(12, 3, Math.clamp((x - 5_000) / 1_000, 0, 1)), (x, h, z, m) -> new AirSource.Offer(Double.NaN, Double.NaN, 280, .5, Math.clamp((x - 5_500) / 1_000, 0, 1))));
        smooth(x -> land.at(x, 400, 0, noon(0)), -10_000, 20_000, 5, 5);
        smooth(h -> air.at(4_000, h, 9_000, noon(900)), 5, 12_000, 5, 65);
    }

    private interface Along {
        AirAt at(double s);
    }

    private static void smooth(Along along, double from, double to, double step, double pascal) {
        AirAt a = along.at(from);
        for (double s = from + step; s < to; s += step) {
            AirAt b = along.at(s);
            assertEquals(a.kelvin(), b.kelvin(), .1, "temperature at " + s);
            assertEquals(a.humidity(), b.humidity(), .015, "humidity at " + s);
            assertEquals(0, Math.hypot(a.windX() - b.windX(), a.windZ() - b.windZ()), .3, "wind at " + s);
            assertEquals(a.pascal(), b.pascal(), pascal, "pressure at " + s);
            assertEquals(a.stability(), b.stability(), .08, "stability at " + s);
            assertEquals(a.cloud(), b.cloud(), .03, "cloud at " + s);
            // the edge of a band of rain is some 300 m wide
            assertEquals(a.rain(), b.rain(), .03, "rain at " + s);
            a = b;
        }
    }

    /** A front goes with the wind that steers the masses: where it was sharp, it is sharp again that much further on, and gone from its old place. */
    @Test
    void aFrontMoves() {
        AirMasses masses = new AirMasses(SEED);
        AirMasses.Now now = masses.at(0), later = masses.at(1_200);
        double goneX = later.goneX - now.goneX, goneZ = later.goneZ - now.goneZ;
        assertTrue(Math.hypot(goneX, goneZ) > 3_000 && Math.hypot(goneX, goneZ) < 18_000, "in a day of the game it goes kilometres: " + Math.hypot(goneX, goneZ));
        int fronts = 0, gone = 0;
        for (double x = 0; x < 200_000; x += 500) {
            double front = now.blend(now.near(x, 0), x, 0, 0).front();
            if (front < 8) continue;
            fronts++;
            if (later.blend(later.near(x, 0), x, 0, 0).front() < front / 2) gone++;
            // the masses wander a little about their places meanwhile: look within 2 km
            double best = 0;
            for (double dx = -2_000; dx <= 2_000; dx += 200) for (double dz = -2_000; dz <= 2_000; dz += 200) {
                double at = x + goneX + dx, along = goneZ + dz;
                best = Math.max(best, later.blend(later.near(at, along), at, 0, along).front());
            }
            assertTrue(best > .8 * front, "the front of " + front + " K at " + x + " is " + best + " K further on");
        }
        assertTrue(fronts > 5, "fronts met: " + fronts);
        // one that lies along the way of the masses slides along itself and stays
        assertTrue(gone > .5 * fronts, "left their old place: " + gone + " of " + fronts);
    }

    /** What is called a cold front brings cold, a warm one warmth, by as much as it says. */
    @Test
    void aFrontBringsWhatItSays() {
        AirMasses masses = new AirMasses(SEED);
        int cold = 0, warm = 0;
        for (int i = 0; i < 4_000; i++) {
            double x = i * 611.0, t = i * 97.0;
            AirMasses.Now a = masses.at(t), b = masses.at(t + 1);
            double said = a.blend(a.near(x, 0), x, 0, 0).warming(), did = 60 * (b.blend(b.near(x, 0), x, 0, 0).warm() - a.blend(a.near(x, 0), x, 0, 0).warm());
            assertEquals(said, did, .1 + .1 * Math.abs(said), "at " + x);
            if (said < -2) cold++;
            if (said > 2) warm++;
        }
        assertTrue(cold > 20 && warm > 20, "cold " + cold + ", warm " + warm);
    }

    /** Cold air lies under warm: over the cold side of a front it grows warmer against the usual with height, never colder. */
    @Test
    void coldLiesUnderWarm() {
        AirMasses.Now now = new AirMasses(SEED).at(0);
        double most = 0;
        for (double x = 0; x < 100_000; x += 250) {
            AirMasses.Mass[] near = now.near(x, 0);
            double before = now.blend(near, x, 0, 0).warm();
            for (double h = 500; h <= 6_000; h += 500) {
                double warm = now.blend(near, x, h, 0).warm();
                assertTrue(warm >= before - 1e-9, "colder at " + h + " m over " + x);
                before = warm;
            }
            most = Math.max(most, before - now.blend(near, x, 0, 0).warm());
        }
        assertTrue(most > 5, "over some front the warm air lies high: " + most);
    }

    /** Beyond the steering wind that drives all masses alike, the wind keeps the low of the masses on its left (north is −z); near the ground it turns to the left and slackens, most on a clear night. */
    @Test
    void windByPressureAndHeight() {
        AirMasses.Now now = new AirMasses(SEED).at(0);
        WorldAir air = new WorldAir(SEED);
        for (double x = 0; x < 60_000; x += 1_700) for (double h : new double[]{0, 1_500, 5_500}) {
            AirMasses.Mass[] near = now.near(x, 0);
            AirMasses.Blend m = now.blend(near, x, h, 0);
            double px = (now.blend(near, x + 1, h, 0).pascal() - now.blend(near, x - 1, h, 0).pascal()) / 2, pz = (now.blend(near, x, h, 1).pascal() - now.blend(near, x, h, -1).pascal()) / 2;
            double alongX = m.windX() - now.steerX, alongZ = m.windZ() - now.steerZ;
            assertEquals(0, alongX * px + alongZ * pz, 1e-4, "along the isobars");
            assertTrue(alongX * pz - alongZ * px >= 0, "the low on the left");
        }
        for (double x = 0; x < 60_000; x += 1_700) {
            AirMasses.Blend free = now.blend(now.near(x, 0), x, 10, 0);
            AirAt day = air.at(x, 10, 0, noon(0)), night = air.at(x, 10, 0, new Moment(0, .75, 0));
            assertTrue(day.speed() < Math.hypot(free.windX(), free.windZ()) && night.speed() <= day.speed() + 1e-9);
            double turn = Math.toDegrees(Math.atan2(free.windX() * day.windZ() - free.windZ() * day.windX(), free.windX() * day.windX() + free.windZ() * day.windZ()));
            assertTrue(turn < 0 && turn > -45, "turned to the left by " + turn);
        }
    }

    /** The masses give winds the weapons and smoke were made for ({@code Wind}: 5–15 m/s at 1 km), and dry weather most of the time, as the game's own. */
    @Test
    void ordinaryWeather() {
        double sum = 0, most = 0, rain = 0, n = 0, fronts = 0;
        int calm = 0, strong = 0;
        for (long seed = 0; seed < 8; seed++) {
            WorldAir air = new WorldAir(seed);
            for (int i = 0; i < 1_000; i++) {
                AirAt a = air.at(i * 1_370.0, 1_000, i * -811.0, Moment.of(i * 9_001L, i * 9_001L, 0));
                n++;
                sum += a.speed();
                most = Math.max(most, a.speed());
                if (a.speed() < 3) calm++;
                if (a.speed() > 15) strong++;
                if (a.rain() > .2) rain++;
                if (a.front() > 5) fronts++;
                assertTrue(a.humidity() > 0 && a.humidity() <= 1 && a.kelvin() > 250 && a.kelvin() < 310, a.toString());
            }
        }
        System.out.printf("wind at 1 km: mean %.1f, most %.1f m/s, under 3: %.0f %%, over 15: %.0f %%; rain %.0f %%, a front %.0f %% of the time%n",
                sum / n, most, 100 * calm / n, 100 * strong / n, 100 * rain / n, 100 * fronts / n);
        assertTrue(sum / n > 7 && sum / n < 13, "mean " + sum / n);
        assertTrue(most < 40, "most " + most);
        assertTrue(rain / n > .04 && rain / n < .25, "rain " + rain / n);
    }

    /** The warmth of the masses drives the wind hardest under the tropopause; higher it slackens, so that no height a cloud reaches has a wind out of this world. */
    @Test
    void windAloftHasABound() {
        double[] mean = new double[4], most = new double[4], up = {1_000, 7_500, 14_000, 25_000};
        for (long seed = 0; seed < 8; seed++) {
            WorldAir air = new WorldAir(seed);
            for (int i = 0; i < 500; i++) for (int k = 0; k < 4; k++) {
                double speed = air.at(i * 1_370.0, up[k], i * -811.0, noon(i * 450.0)).speed();
                mean[k] += speed / 4_000;
                most[k] = Math.max(most[k], speed);
            }
        }
        System.out.println("wind aloft at 1, 7.5, 14, 25 km: mean " + java.util.Arrays.toString(mean) + ", most " + java.util.Arrays.toString(most));
        assertTrue(mean[1] > mean[0] && mean[1] > mean[2], "strongest under the tropopause");
        for (double m : most) assertTrue(m < 60, "most " + m);
    }

    /** By day the sea's air comes ashore, by night the land's goes out; aloft it returns. A hill the wind blows against gathers cloud on that side. */
    @Test
    void landUnderTheAir() {
        Land coast = (x, z) -> new Land.Place(15, 0, 1 / (1 + Math.exp(-x / 400)));
        WorldAir plain = new WorldAir(SEED), air = new WorldAir(SEED, coast, List.of());
        Moment three = new Moment(0, .375, 0), night = new Moment(0, .875, 0);
        double day = air.at(0, 10, 0, three).windX() - plain.at(0, 10, 0, three).windX();
        double dark = air.at(0, 10, 0, night).windX() - plain.at(0, 10, 0, night).windX();
        double above = air.at(0, 900, 0, three).windX() - plain.at(0, 900, 0, three).windX();
        assertTrue(day < -1, "from the sea in the east: " + day);
        assertTrue(dark > .3 && dark < -day, "from the land: " + dark);
        assertTrue(above > 0, "back aloft: " + above);
        assertTrue(air.at(5_000, 10, 0, three).kelvin() < air.at(-5_000, 10, 0, three).kelvin() - 1, "the sea is cooler by day");

        Land ridge = (x, z) -> new Land.Place(15, 400 * Math.exp(-x * x / (2 * 1_500 * 1_500)), 0);
        WorldAir hills = new WorldAir(SEED, ridge, List.of());
        double windward = 0, lee = 0;
        for (double t = 0; t < 72_000; t += 600) {
            boolean west = plain.at(0, 3_000, 0, noon(t)).windX() > 0;
            windward += hills.at(west ? -1_500 : 1_500, 0, 0, noon(t)).rain();
            lee += hills.at(west ? 1_500 : -1_500, 0, 0, noon(t)).rain();
        }
        assertTrue(windward > 1.3 * lee, "rain " + windward + " against " + lee);
    }

    /** Where the game says it rains, the air is damp and the sky covered, whatever the masses do. */
    @Test
    void theGamesRainIsBelieved() {
        WorldAir air = new WorldAir(SEED);
        for (double x = 0; x < 50_000; x += 5_000) {
            AirAt a = air.at(x, 10, 0, new Moment(0, .25, 1));
            assertEquals(1, a.humidity(), 1e-9);
            assertEquals(1, a.cloud(), 1e-9);
        }
        // and where it says it does not, the masses' own rain is told but wets nothing
        int raining = 0;
        for (double x = 0; x < 400_000; x += 500) {
            AirAt a = air.at(x, 10, 0, noon(0));
            if (a.rain() < .9) continue;
            raining++;
            assertTrue(a.humidity() < .95, "wet under a clear sky at " + x);
        }
        assertTrue(raining > 20, "rains met: " + raining);
    }

    /** Another's air replaces ours where it is sure, mixes at its edge, is not heard beyond; what it does not say stays ours; the first is heard before the next. */
    @Test
    void anothersAir() {
        AirSource storm = (x, h, z, m) -> x < 0 ? null : AirSource.Offer.wind(30, -4, Math.min(1, x / 1_000));
        AirSource second = (x, h, z, m) -> new AirSource.Offer(-9, 0, 280, Double.NaN, 1);
        WorldAir ours = new WorldAir(SEED), air = new WorldAir(SEED, Land.PLAIN, List.of(storm)), both = new WorldAir(SEED, Land.PLAIN, List.of(storm, second));
        assertEquals(ours.at(-1, 10, 0, noon(0)), air.at(-1, 10, 0, noon(0)));
        AirAt mine = ours.at(2_000, 10, 0, noon(0)), theirs = air.at(2_000, 10, 0, noon(0));
        assertEquals(30, theirs.windX(), 1e-9);
        assertEquals(-4, theirs.windZ(), 1e-9);
        assertEquals(mine.kelvin(), theirs.kelvin());
        assertEquals((30 + ours.at(500, 10, 0, noon(0)).windX()) / 2, air.at(500, 10, 0, noon(0)).windX(), 1e-9);
        assertEquals(30, both.at(2_000, 10, 0, noon(0)).windX(), 1e-9);
        assertEquals((30 - 9) / 2.0, both.at(500, 10, 0, noon(0)).windX(), 1e-9);
        assertEquals(280, both.at(-1, 10, 0, noon(0)).kelvin(), 1e-9);
        // one that speaks of the wind alone, however sure, leaves the rest to the next
        assertEquals(280, both.at(2_000, 10, 0, noon(0)).kelvin(), 1e-9);
        // a source with a fault in it spoils nothing
        WorldAir broken = new WorldAir(SEED, Land.PLAIN, List.of((x, h, z, m) -> AirSource.Offer.wind(Double.NaN, 0, 1), (x, h, z, m) -> AirSource.Offer.wind(1, 1, Double.NaN)));
        assertEquals(mine, broken.at(2_000, 10, 0, noon(0)));
    }
}
