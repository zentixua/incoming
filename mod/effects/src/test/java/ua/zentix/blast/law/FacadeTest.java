package ua.zentix.blast.law;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/** The street front of a two-storey house, 9 × 9, walls held by floors and cross walls as in life. */
class FacadeTest {
    /** Blocks gone of the 27 of the front's ground floor. */
    private static int front(Stuff wall, double kg, double away) {
        Town t = new Town();
        for (int y : new int[]{0, 4}) t.box(0, y, 0, 8, y + 2, 8, wall).box(1, y, 1, 7, y + 2, 7, Stuff.AIR).box(0, y + 3, 0, 8, y + 3, 8, Stuffs.CONCRETE);
        Blast b = new Blast();
        b.run(t, 4.5, .5, -away, kg, 0, 0, 0, 1);
        int n = 0;
        for (int i = 0; i < b.size; i++) if (Room.z(b.place[i]) == 0 && Room.y(b.place[i]) >= 0 && Room.y(b.place[i]) < 3) n++;
        return n;
    }

    /**
     * Jarrett 1968, brick houses, R = k·W^(1/3) / (1 + (3175/W)²)^(1/6): at k = 5.6 half to three quarters of the outer walls are gone or unsafe, at 3.8 the
     * house is demolished, past 9.6 the walls stand. What is gone here is less than what is gone or unsafe.
     */
    @Tag("manual")
    @Test
    void brickFrontsMatchTheHousesOfJarrett() {
        for (double kg : new double[]{50, 150, 450}) {
            double unit = Math.cbrt(kg) / Math.pow(1 + Math.pow(3175 / kg, 2), 1 / 6.0);
            int a = front(Stuffs.BRICK, kg, 3.8 * unit), b = front(Stuffs.BRICK, kg, 5.6 * unit), c = front(Stuffs.BRICK, kg, 9.6 * unit);
            System.out.printf("%.0f kg: of 27 gone at A %.1f m %d, at B %.1f m %d, at C %.1f m %d; stone %d, %d, concrete %d, %d%n", kg, 3.8 * unit, a, 5.6 * unit, b, 9.6 * unit, c,
                    front(Stuffs.MASONRY, kg, 3.8 * unit), front(Stuffs.MASONRY, kg, 5.6 * unit), front(Stuffs.CONCRETE, kg, 3.8 * unit), front(Stuffs.CONCRETE, kg, 5.6 * unit));
            assertTrue(a >= 7, "demolished, and " + a + " of 27 are gone");
            assertTrue(b >= 2 && b <= 20, "half the walls are gone or unsafe, and " + b + " of 27 are gone");
            assertTrue(c <= 5, "the walls stand, and " + c + " of 27 are gone");
        }
    }
}
