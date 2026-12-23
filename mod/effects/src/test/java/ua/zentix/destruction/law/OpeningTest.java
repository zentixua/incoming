package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OpeningTest {
    static Removals hit(Town t, double x, double y, double z, double ax, double ay, double az, double deep, double kg) {
        return Opening.contact(t, x, y, z, ax, ay, az, deep, kg, 1, new Removals());
    }

    static String show(Removals r) {
        double sx = 0, m = 0;
        for (int i = 0; i < r.size; i++) {
            double v = Math.sqrt(r.vx[i] * r.vx[i] + r.vy[i] * r.vy[i] + r.vz[i] * r.vz[i]);
            sx += v;
            m = Math.max(m, v);
        }
        return "%d blocks, through %.2f, crater r %.1f, speed mean %.1f max %.1f".formatted(r.size, r.through, r.radius, sx / Math.max(1, r.size), m);
    }

    @Test
    void wallsOpenAndGroundCraters() {
        for (double kg : new double[]{3, 20, 50, 150, 450}) {
            for (Stuff s : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.CONCRETE}) {
                Town t = new Town().house(0, 0, 21, 9, 14, s, s);
                System.out.printf("%4.0f kg on %-8s wall: %s%n", kg, s.name(), show(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, kg)));
            }
            System.out.printf("%4.0f kg on soil: %s; 2 m deep: %s%n", kg, show(hit(new Town(), .5, 0, .5, 0, -1, 0, 0, kg)), show(hit(new Town(), .5, 0, .5, 0, -1, 0, 2, kg)));
        }
        Removals r = hit(new Town().house(0, 0, 21, 9, 14, Stuffs.BRICK, Stuffs.CONCRETE), 10.5, 7.5, 0, 0, 0, 1, 0, 50);
        assertTrue(r.size >= 9 && r.through > .5);
        for (int i = 0; i < r.size; i++) assertTrue(r.vz[i] > 0 && r.z[i] == 0);
        assertEquals(0, hit(new Town(), .5, 0, .5, 0, -1, 0, 0, 50).through);
    }

    @Test
    void aThickMassKeepsTheBlastOut() {
        Town t = new Town().box(-10, 0, 0, 10, 20, 11, Stuffs.CONCRETE);
        Removals r = hit(t, .5, 10.5, 0, 0, 0, 1, 0, 50);
        assertEquals(0, r.through);
        assertTrue(r.size > 0);
        for (int i = 0; i < r.size; i++) assertTrue(r.vz[i] < 0, "crater of a wall flies back out");
    }

    @Test
    void theSoilThrownMatchesTheBowl() {
        Removals r = hit(new Town(), .5, 0, .5, 0, -1, 0, 0, 1000);
        assertEquals(r.volume, r.size, r.volume * .25);
    }

    @Test
    void aTouchFromInsideTheBlockOrJustBeforeItIsTheSame() {
        Town t = new Town().house(0, 0, 21, 9, 14, Stuffs.BRICK, Stuffs.CONCRETE);
        assertEquals(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, 50).size, hit(t, 10.5, 7.5, .5, 0, 0, 1, 0, 50).size);
        assertEquals(hit(t, 10.5, 7.5, 0, 0, 0, 1, 0, 50).size, hit(t, 10.5, 7.5, -.1, 0, 0, 1, 0, 50).size);
        assertEquals(0, hit(t, 10.5, 7.5, -3, 0, 0, 1, 0, 50).size);
    }

    @Test
    void aBuriedChargeOpensTheCaveBelow() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        t.box(-5, -9, -5, 5, -5, 5, Stuff.AIR);
        assertTrue(hit(t, .5, 0, .5, 0, -1, 0, 3, 100).through > 0);
        assertEquals(0, hit(t, .5, 0, .5, 0, -1, 0, 0, 20).through);
    }

    /** A charge on a roof takes the roof: the walls below and the ground under the floor are across a room from it. */
    @Test
    void acrossARoomNothingIsCut() {
        for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuffs.CONCRETE}) for (double kg : new double[]{3, 50, 150, 450}) {
            Removals r = hit(new Town().house(0, 0, 9, 9, 4, s, s), 4.5, 5, 4.5, 0, -1, 0, 0, kg);
            int roof = 0, below = 0;
            // the course the roof lies on is reached through the roof itself
            for (int i = 0; i < r.size; i++) if (r.y[i] == 4) roof++;
            else if (r.y[i] < 3) below++;
            System.out.printf("%4.0f kg on a roof of %s: %d of the roof, %d below%n", kg, s.name(), roof, below);
            assertTrue(roof > 0 && below == 0, "cut across the room");
        }
    }

    /** A thin paving is broken as wide as the crater is, not as many times wider as it is thinner than a metre. */
    @Test
    void aCraterInPavingIsNoWider() {
        Town t = new Town().box(-10, -1, -10, 10, -1, 10, Stuffs.CONCRETE);
        Removals r = hit(t, .5, 0, .5, 0, -1, 0, 0, 150);
        double wide = 0;
        for (int i = 0; i < r.size; i++) if (r.y[i] == -1) wide = Math.max(wide, Math.hypot(r.x[i], r.z[i]));
        System.out.printf("150 kg on paving: %d blocks, %.1f from the middle at most, crater r %.1f%n", r.size, wide, r.radius);
        assertTrue(wide <= r.radius + .7);
    }
}
