package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IndoorsTest {
    /** Whatever is worth counting, a room lets go little by little and holds nothing where the count ends. */
    @Test
    void aRoomPassesIntoTheOpenWithoutAStep() {
        for (int most : new int[]{6001, 9600, 25_600, 100_000}) {
            Indoors in = Indoors.of(most);
            assertTrue(in.most >= most && in.sure >= Indoors.WHOLE, in.sure + " of " + in.most);
            assertEquals(0, in.open(in.sure));
            double last = 1;
            for (int n = in.sure + 1; n <= in.most; n++) {
                double now = Indoors.holds(n, in.open(n));
                assertTrue(now <= last && last - now < .01, "from " + last + " to " + now + " at " + n + " of " + most);
                last = now;
            }
            assertEquals(0, last, 1e-9);
        }
    }

    @Test
    void whatIsNotWorthMoreIsCountedWhole() {
        Indoors in = Indoors.of(1500.7);
        assertEquals(1500, in.most);
        assertEquals(0, in.open(5000));
    }

    /** A hall as high as is seen is open by its height alone, a lower one the less the lower, whatever its floor. */
    @Test
    void aHighRoofPassesIntoTheSky() {
        double last = 1;
        for (int high = 1; high <= Indoors.HIGH; high++) {
            double all = 0;
            for (int over = 1; over <= high; over++) all += Indoors.tall(over);
            double now = Indoors.holds(high, Indoors.empty(high) * all / high + 1e-9);
            if (high <= Indoors.LOW) assertEquals(1, now);
            assertTrue(now <= last && last - now < .4, "from " + last + " to " + now + " at " + high);
            last = now;
        }
        assertEquals(0, last);
    }

    /** What it has seen of a column does not change what it says of the next place there, in whatever order they are asked. */
    @Test
    void roofsAreFoundInAnyOrder() {
        java.util.SplittableRandom dice = new java.util.SplittableRandom(3);
        for (int k = 0; k < 400; k++) {
            boolean[] roof = new boolean[400];
            for (int i = dice.nextInt(1, 6); i > 0; i--) roof[dice.nextInt(400)] = true;
            int top = 399;
            while (!roof[top]) top--;
            int highest = k % 2 == 0 ? top - 200 : Integer.MAX_VALUE;
            Roofs roofs = new Roofs(new Roofs.Sky() {
                @Override
                public int at(int x, int y, int z) {
                    return y + 200 < 400 && roof[y + 200] ? 1 : 0;
                }

                @Override
                public int top(int x, int z) {
                    return highest;
                }
            });
            for (int i = 0; i < 300; i++) {
                int y = dice.nextInt(-200, 200), over = 0;
                for (int up = 1; up <= Indoors.HIGH && over == 0; up++) if (y + up < 200 && roof[y + up + 200]) over = up;
                assertEquals(over, roofs.over(-3, y, 7), "at " + y);
            }
        }
    }
}
