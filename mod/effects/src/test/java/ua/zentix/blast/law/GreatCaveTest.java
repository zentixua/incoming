package ua.zentix.blast.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.Locale;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

/** The gases of a charge in caves of every size: a cave has no size at which it stops being a room. */
class GreatCaveTest {
    /** Shut in walls nothing breaks, 10 high, but for a mouth of 3 x 3. */
    static Cells cave(int wide, int deep) {
        return (x, y, z) -> x >= 0 && x < wide && z >= 0 && z < deep && y >= 0 && y < 10 || x < 0 && y >= 0 && y < 3 && z >= 1 && z < 4 || x < -2 ? Stuff.AIR : Stuffs.FIRM;
    }

    private static Room gas(Cells cave, int wide, int deep, double kg) {
        Room r = new Room();
        r.run(cave, wide / 2 + .5, 1.5, deep / 2 + .5, kg, new Removals(), new Long2DoubleOpenHashMap(), (a, b, c, d, e, f, g) -> {});
        return r;
    }

    /** The heat of the charge over the volume, however large the cave: 200 kg in 9000 m³ make 133 kPa, not none. */
    @Test
    void aGreatCaveIsARoom() {
        for (double kg : new double[]{50, 200, 1000}) for (int deep : new int[]{19, 20, 21, 30, 32}) {
            Room r = gas(cave(30, deep), 30, deep, kg);
            assertEquals(1, r.pressure / Room.pressure(kg, 300 * deep), .02, kg + " kg in " + 300 * deep + " m3: " + r.pressure);
            assertTrue(r.seconds > 1, "gone in " + r.seconds);
        }
    }

    /** From a room to the open air a cave a little larger holds a little less, never at once nothing. A cave far over what is counted is the open. */
    @Test
    void noStepAtAnySize() {
        for (double kg : new double[]{19.2, 50}) sweep(kg);
    }

    @Tag("manual")
    @Test
    void noStepForAGreatCharge() {
        for (double kg : new double[]{13, 200, 1000, 96_000}) sweep(kg);
    }

    private static void sweep(double kg) {
        double last = 0, first = 0;
        int before = 0;
        StringBuilder told = new StringBuilder(String.format(Locale.ROOT, "%.1f kg, kPa:", kg));
        for (int side = 22; side < 130; side += side < 60 ? 1 : 2) {
            int size = side * side * 10;
            double now = gas(cave(side, side), side, side, kg).pressure;
            told.append(String.format(Locale.ROOT, " %d=%.1f", size, now / 1000));
            if (last > 0) {
                assertTrue(now <= last, told.toString());
                // of what a room of 5000 m³ holds, for each hundredth it is larger
                assertTrue((last - now) / first < .06 * 100 * (size - before) / before, told.toString());
            } else if (first == 0) first = now;
            last = now;
            before = size;
        }
        System.out.println(told);
        assertEquals(0, last, told.toString());
    }

    /** The window of the laws ends in the middle of a great cave: there it is open, or a cave of a kilometre would hold what fills the part that is seen. */
    @Test
    void whereTheWindowEndsAGreatCaveIsOpen() {
        Cells hall = (x, y, z) -> y < 0 || y >= 10 ? Stuffs.FIRM : Stuff.AIR;
        Cells seen = (x, y, z) -> Math.abs(x) > 20 || Math.abs(z) > 20 ? Stuff.UNKNOWN : hall.at(x, y, z);
        assertEquals(0, gas(seen, 0, 0, 1000).pressure);
        // a small one that is not all in memory stays shut there
        Cells room = (x, y, z) -> x > 5 ? Stuff.UNKNOWN : Math.abs(x) > 5 || Math.abs(z) > 5 || y < 0 || y > 4 ? Stuffs.FIRM : Stuff.AIR;
        assertTrue(gas(room, 0, 0, 20).pressure > 100e3);
    }
}
