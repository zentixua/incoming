package ua.zentix.incoming.scenario;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.strike.Waypoints;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sandbox effects commands: from chat ({@code /fx …}) and from file - one line, error - before anything played. */
class SandboxCommandTest {
    @Test
    void parsesEffectsFromChatAndFile() {
        SandboxCommand c = SandboxCommand.parse("/fx blast missile 7");
        assertEquals(SandboxCommand.Verb.BLAST, c.verb());
        assertEquals(WeaponType.MISSILE, c.weapon());
        assertEquals(7, c.seed());
        assertTrue(c.effect());
        assertEquals("blast missile 7", c.toString());
        assertEquals(SandboxCommand.Verb.FLIGHT, SandboxCommand.parse("flight drone 400\n").verb());
        assertFalse(SandboxCommand.parse("cam 60 10 90 8").effect());
        assertEquals(16, SandboxCommand.parse("zoom 16").number(0));
        assertFalse(SandboxCommand.parse("stance stand").effect());
        assertEquals(SandboxCommand.Verb.STANCE, SandboxCommand.parse("stance fly").verb());
        assertEquals(SandboxCommand.Verb.WEATHER, SandboxCommand.parse("weather rain").verb());
        assertEquals(SandboxCommand.Verb.AIR, SandboxCommand.parse("air light").verb());
        assertEquals(SandboxCommand.Verb.AIR, SandboxCommand.parse("air 468000").verb());
        assertFalse(SandboxCommand.parse("weather clear").effect());
        assertTrue(SandboxCommand.parse("flight drone 600 own").own());
        assertTrue(SandboxCommand.parse("launch missile own").own());
        assertFalse(SandboxCommand.parse("flight drone 600").own());
        assertTrue(SandboxCommand.parse("lab together").effect());
        assertEquals(SandboxCommand.Verb.LAB, SandboxCommand.parse("lab blast-house cam").verb());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("lab"));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("lab fire far"));
        assertTrue(SandboxCommand.parse("surface 0.01 black").effect());
        assertEquals(0.9, SandboxCommand.parse("surface 0.9 gray").number(0));
        // raid: weapons and pond - optional; into a pond - no wider than a half-pond
        SandboxCommand salvo = SandboxCommand.parse("raid 12 15 1 rocket water");
        assertTrue(salvo.effect());
        assertTrue(salvo.water());
        assertEquals(WeaponType.ROCKET, salvo.raidWeapon());
        assertEquals(WeaponType.DRONE, SandboxCommand.parse("raid 4 60 2").raidWeapon());
        assertFalse(SandboxCommand.parse("raid 4 60 2").water());
        assertTrue(SandboxCommand.parse("raid 4 30 2 water").water());
        assertEquals(WeaponType.DRONE, SandboxCommand.parse("raid 4 30 2 water").raidWeapon());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("raid 4 60 2 rocket water"));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("raid 4 60 2 tank"));
    }

    /** Films: every frame's second, the last one included; the walk, the lit street and the substation. */
    @Test
    void parsesFilms() {
        assertArrayEquals(new double[] {10, 10.5, 11, 11.5, 12}, SandboxCommand.parse("film a 2 10 12").filmed(), 1e-9);
        assertEquals(1801, SandboxCommand.parse("film a 30 0 60").filmed().length);
        assertEquals(-.5, SandboxCommand.parse("film a 30 -0.5 20").filmed()[0]);
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("film a 30 5 5"));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("film ../a 30 0 5"));
        assertFalse(SandboxCommand.parse("walk 5.6 1 12").effect());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("walk 5 3 1"));
        assertTrue(SandboxCommand.parse("real missile street").street());
        assertTrue(SandboxCommand.parse("real drone substation").substation());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("real drone substation 2"));
    }

    /** The game's own state: the server's commands, the window, the pause and a frame of whatever stands. */
    @Test
    void parsesCommandsOfTheGamesState() {
        assertEquals(List.of("tick", "freeze"), SandboxCommand.parse("server tick freeze").args());
        assertFalse(SandboxCommand.parse("size 1200x500").effect());
        assertEquals(SandboxCommand.Verb.PAUSE, SandboxCommand.parse("pause on").verb());
        assertEquals(SandboxCommand.Verb.SNAP, SandboxCommand.parse("snap a_day").verb());
        for (String bad : List.of("server", "size 12", "size 0x500", "pause", "pause maybe", "snap ../x"))
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
    }

    /** A box changed mid-effect, a strike on chosen ground, a rejoin: what the hard smoke scenes are built from. */
    @Test
    void parsesSceneChanges() {
        assertFalse(SandboxCommand.parse("later 20 10 1 -4 10 3 -2 air").effect());
        assertFalse(SandboxCommand.parse("later now 6 -6 -2 11 -1 2 air").effect());
        SandboxCommand.parse("later off");
        SandboxCommand.parse("later 0.5 server incoming grid blackout 0 65 0 16");
        SandboxCommand.parse("later 5 10 1 -1 10 1 -1 oak_door[facing=west,half=lower]");
        for (String bad : List.of("later", "later 5", "later 5 server", "later -1 server say x", "later -1 0 0 0 1 1 1 air", "later 5 3 0 0 1 1 1 air", "later 5 0 0 0 0.5 1 1 air",
                "later 5 -30 0 -30 30 5 30 air", "later 5 0 0 90 1 1 91 air", "later 5 0 0 0 1 1 1 air;stop", "later off 1"))
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        assertEquals("sand", SandboxCommand.parse("real missile on sand").on());
        assertNull(SandboxCommand.parse("real missile").on());
        assertNull(SandboxCommand.parse("real missile deck 3").on());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("real missile on"));
        SandboxCommand.parse("scenery house broken");
        SandboxCommand.parse("scenery sand");
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("scenery sand open"));
        SandboxCommand.parse("rejoin seek 20");
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("rejoin seek"));
        SandboxCommand.parse("air standard real");
        SandboxCommand.parse("raid 300 400 0.1 drone");
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("raid 301 400 0.1 drone"));
    }

    /**
     * The flight goes in a straight line over a point: for a weapon with an operator’s route, the route point is the point itself, on one straight line
     *  between the launch site and the target, and the path is in its range (otherwise the server would reject the order, {@code routeProblem});
     *  has no weapons without a point route (with {@code via} the order would not have gone through). Without a point, Shahed and the rocket flew in a loop and
     *  passed in 200–350 blocks from the point - the sandbox did not wait for them.
     */
    @Test
    void flightPassesOverThePointInAStraightLine() {
        int x = 12, z = -40;
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.LOITER, WeaponType.ROCKET, WeaponType.BUNKER}) {
            for (String args : new String[]{"", " 400", " 5000 own"}) {
                SandboxCommand c = SandboxCommand.parse("flight " + w.getSerializedName() + args);
                int from = c.flightFrom();
                String order = c.order(x, z);
                String path = String.format(Locale.ROOT, "incoming salvo %s 1 0 at %d %d from %d %d", w.getSerializedName(), x, z - from, x, z + from);
                if (w.spec().route().waypoints()) {
                    assertEquals(path + " via " + x + " " + z, order, c.toString());
                    Vec3 site = new Vec3(x, 0, z), start = new Vec3(x, 0, z + from), aim = new Vec3(x, 0, z - from);
                    Waypoints via = new Waypoints(List.of(site));
                    assertEquals(2.0 * from, via.length(start, aim), 1e-6, "in a straight line: " + c);
                    assertTrue(via.within(w, start, aim), "in route distance: " + c);
                } else {
                    assertEquals(path, order, c.toString());
                }
            }
        }
        assertEquals(SandboxCommand.FLIGHT_FROM, SandboxCommand.parse("flight drone own").flightFrom());
        assertEquals("incoming salvo missile 1 0 at 3 -2995 from 3 5", SandboxCommand.parse("launch missile").order(3, 5));
    }

    @Test
    void shotsKeepTimesInOrder() {
        SandboxCommand c = SandboxCommand.parse("shots drone_50 0,0.1,0.5,3 4");
        assertArrayEquals(new double[]{0, 0.1, 0.5, 3}, c.times());
        assertEquals(4, c.number(2, 0));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("shots a 1,0.5"));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("shots ../x 1"));
        // "." and ".." are directory names too: the take would replace fx/out or fx itself
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("shots . none 2"));
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("shots .. none 2"));
        // before the start of the effect - not earlier than −10 s (for nuke ... near the beginning is the arrival of the front to the houses)
        assertArrayEquals(new double[]{-0.5, 0.1, 1}, SandboxCommand.parse("shots wall -0.5,0.1,1 3").times());
        assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("shots wall -11,0 3"));
    }

    @Test
    void nukeNearTakesBurstAndRange() {
        SandboxCommand c = SandboxCommand.parse("nuke 15 ground near");
        assertTrue(c.near());
        assertFalse(c.air());
        assertEquals(SandboxCommand.NEAR_RANGE, c.nearRange());
        c = SandboxCommand.parse("nuke 2 air near 1200");
        assertTrue(c.near() && c.air());
        assertEquals(1200, c.nearRange());
        c = SandboxCommand.parse("nuke 15 near 1500");
        assertTrue(c.near());
        assertEquals(1500, c.nearRange());
        assertFalse(SandboxCommand.parse("nuke 15 ground").near());
        for (String bad : new String[]{"nuke 15 near 50", "nuke 15 near far", "nuke 15 ground near 2000 x", "nuke 15 near ground"}) {
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        }
    }

    /** Several detonations in one shot: {@code also <dx> <dz> <delay s>} groups after the first burst's arguments. */
    @Test
    void nukeAlsoAddsDetonations() {
        SandboxCommand c = SandboxCommand.parse("nuke 1000 ground near 4500 also 6000 0 10 also 0 0 300");
        assertTrue(c.near());
        assertEquals(4500, c.nearRange());
        assertEquals(2, c.also().size());
        assertEquals(6000, c.also().get(0)[0]);
        assertEquals(300, c.also().get(1)[2]);
        assertTrue(SandboxCommand.parse("nuke 15 near dry also 100 100 0").dry());
        var town = SandboxCommand.parse("nuke 15 air near 1500 town");
        assertTrue(town.nearTown() && !town.dry() && town.nearRange() == 1500);
        assertFalse(SandboxCommand.parse("nuke 15 near").nearTown());
        assertTrue(SandboxCommand.parse("nuke 15 ground").also().isEmpty());
        StringBuilder eight = new StringBuilder("nuke 1000 ground near 4500");
        for (int k = 1; k < 8; k++) eight.append(" also ").append(1500 * k).append(" 0 ").append(k);
        assertEquals(7, SandboxCommand.parse(eight.toString()).also().size());
        for (String bad : new String[]{"nuke 15 also 1 2", "nuke 15 also 1 2 x", "nuke 15 also 1 2 -1", "nuke 15 also 30000 0 0",
                "nuke 15 also 0 0 0 extra", "nuke 15 near also 0 0 0 dry"}) {
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        }
    }

    /** A real explosion in the middle of the bridge: stone flooring 1–6 m above the riverbed (breach of the slab). */
    @Test
    void realTakesBridgeDeck() {
        assertEquals(0, SandboxCommand.parse("real missile").deck());
        SandboxCommand c = SandboxCommand.parse("real missile deck 1");
        assertEquals(WeaponType.MISSILE, c.weapon());
        assertEquals(1, c.deck());
        for (String bad : new String[]{"real missile 7", "real missile deck", "real missile deck 9", "real drone deck 2 x", "real drone span 2"}) {
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        }
    }

    @Test
    void flashCameraScenesUseOnlyKnownShelters() {
        for (String shelter : new String[]{"open", "sealed", "window", "torch"}) {
            assertTrue(SandboxCommand.parse("nuke 1000 camera " + shelter).flashCamera());
        }
        for (String bad : new String[]{"nuke 1000 camera", "nuke 1000 camera cave", "nuke 1000 camera open extra"}) {
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        }
    }

    @Test
    void timeTakesDayNightOrTick() {
        for (String ok : new String[]{"time day", "time night", "time 0", "time 13000"}) {
            assertEquals(SandboxCommand.Verb.TIME, SandboxCommand.parse(ok).verb(), ok);
        }
    }

    @Test
    void badCommandsFailBeforeRunning() {
        for (String bad : new String[]{"", "boom", "blast", "blast tank", "blast nuke", "nuke 1001", "nuke 5 high", "cam far",
                "fire 99", "hud maybe", "again now", "time noon", "time -100", "time 3e9", "time 13000.5", "zoom 0.5", "zoom",
                "zoom 1000", "surface 0", "surface 1.1", "surface NaN", "surface 0.5 red", "flight drone own 600", "flight drone 600 mine", "flight drone 0", "flight drone 9000", "flight drone NaN", "track maybe",
                "stance", "stance fly now", "stance maybe", "weather", "weather snow", "weather rain now", "air", "air calm", "air -5", "air light now"}) {
            assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse(bad), bad);
        }
    }

    @Test
    void spentNeedsADroppableBooster() {
        assertEquals(SandboxCommand.Verb.SPENT, SandboxCommand.parse("spent missile 30").verb());
        assertEquals(SandboxCommand.Verb.SPENT, SandboxCommand.parse("spent drone").verb());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("spent rocket"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> SandboxCommand.parse("spent missile 500"));
    }
}
