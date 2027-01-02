package ua.zentix.blast.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stream;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

/** What comes to a body behind a corner, in a room, before a cave, and what it loses by it. */
class HarmTest {
    private static final double TNT = 19.2;

    private static Cells rock(Cells open) {
        return (x, y, z) -> open.at(x, y, z).solid() ? Stuff.AIR : Stuffs.ROCK;
    }

    private static Stuff in(boolean b) {
        return b ? Stuffs.ROCK : Stuff.AIR;
    }

    /** A hall with a mouth on either side and a pocket off it. */
    private static final Cells HALL = rock((x, y, z) -> in(Math.abs(x) <= 7 && y >= 0 && y <= 7 && Math.abs(z) <= 7 || Math.abs(x) > 7 && Math.abs(x) <= 34 && y >= 0 && y <= 2 && Math.abs(z) <= 1 || Math.abs(x) > 34 && y >= 0 || x == 0 && z >= 8 && z <= 16 && y >= 0 && y <= 1));

    private static Harm.Felt front(Cells c, double[] charge, double kg, double... body) {
        List<double[]> l = new ArrayList<>();
        l.add(body);
        Reach.Comes f = Reach.of(c, charge[0], charge[1], charge[2], Charge.working(c, charge[0], charge[1], charge[2], kg), l).at(body[0], new double[]{body[1]}, body[2], .6);
        return f == null ? Harm.Felt.NOTHING : f.felt();
    }

    private static Harm.Felt gas(Cells c, double[] charge, double kg, double... body) {
        Stream.Felt[] f = Stream.of((x, y, z) -> c.at(x, y, z).solid(), List.of(new Stream.Charge(Charge.floor(charge[0]), Charge.floor(charge[1]), Charge.floor(charge[2]), kg, 0)), List.of(),
                List.of(new Stream.Who(Charge.floor(body[0]), Charge.floor(body[1]), Charge.floor(body[2]), Harm.drag(.6))));
        if (f == null) return Harm.Felt.NOTHING;
        return new Harm.Felt(Chest.speed(f[0].seconds(), f[0].over(), f[0].seconds().length), Math.sqrt(f[0].v()[0] * f[0].v()[0] + f[0].v()[1] * f[0].v()[1] + f[0].v()[2] * f[0].v()[2]), false, f[0].heat());
    }

    private static double lost(String what, Harm.Felt f) {
        double lost = 20 * Harm.share(f, .5);
        System.out.printf("%s: chest %.1f m/s, thrown %.1f m/s, heat %.0f kJ/m2: %.1f of 20%n", what, f.chest(), f.thrown(), f.heat() / 1000, lost);
        return lost;
    }

    @Test
    void oneFrontIsLookedUpAsItIsWorked() {
        double worst = 0;
        for (double kg : new double[]{1, 8, 35, 800, 1e5}) for (double r = .5; r < 40; r *= 1.37) {
            double peak = Shock.peak(r, kg), lasts = Harm.lasts(peak, Shock.impulse(r, kg));
            double[] t = new double[2001], p = new double[2001];
            for (int i = 0; i <= 2000; i++) p[i] = Chest.falls(peak, lasts, t[i] = Math.min(lasts, .03) * i / 2000);
            double v = Chest.speed(t, p, 2001);
            if (v > 2) worst = Math.max(worst, Math.abs(Chest.speed(peak, lasts) / v - 1));
        }
        System.out.printf("looked up: %.1f %% off at most%n", 100 * worst);
        assertTrue(worst < .05, "" + worst);
    }

    /** Over bare land it is the open's to the last digit, and the front would say the same. */
    @Test
    void bareLandIsOpen() {
        Cells bare = (x, y, z) -> in(y < 0), stone = (x, y, z) -> in(y < 0 || x == -9 && y == 0 && z == -9);
        double[] c = {.5, .1, .5};
        for (double r = 2; r < 11; r += 1.5) assertEquals(front(bare, c, TNT, r, 1, .5).chest(), front(stone, c, TNT, r, 1, .5).chest(), .02);
    }

    @Test
    void wallsKeepAndThrowBack() {
        double[] c = {.5, .1, .5};
        Cells field = (x, y, z) -> in(y < 0), before = (x, y, z) -> in(y < 0 || x == 3 && Math.abs(z) <= 4 && y <= 2), behind = (x, y, z) -> in(y < 0 || x == 7 && Math.abs(z) <= 4 && y <= 4);
        double free = lost("6 off in a field", front(field, c, TNT, 6.5, 1, .5));
        assertTrue(lost("6 off behind a wall of rock", front(before, c, TNT, 6.5, 1, .5)) < .1 * free + .5);
        assertTrue(lost("6 off before a wall of rock", front(behind, c, TNT, 6.5, 1, .5)) > 1.5 * free);
        double[] t = {4.5, .1, .5};
        Cells mine = rock((x, y, z) -> in((Math.abs(z) <= 1 && x >= -20 && x <= 11 || Math.abs(x - 10) <= 1 && z >= 0 && z <= 16) && y >= 0 && y <= 2 || x >= 4 && x <= 4 && z == 5 && y >= 0 && y <= 1));
        assertTrue(lost("creeper in a tunnel, 4 off", front(mine, t, 8, .5, 1, .5)) > 4);
        assertTrue(lost("behind rock, 4 off", front(mine, t, 8, 4.5, 1, 5.5)) < 1);
    }

    /** A charge in a cave is not felt on the ground over it, nor one in a house beside the house. */
    @Test
    void roofKeepsItOff() {
        Cells cave = (x, y, z) -> in(y < 0 && !(Math.abs(x) <= 3 && Math.abs(z) <= 3 && y >= -9 && y <= -7)), house = (x, y, z) -> in(y < 0 || Math.max(Math.abs(x), Math.abs(z)) <= 4 && y <= 4 && !(Math.max(Math.abs(x), Math.abs(z)) <= 3 && y <= 3));
        assertTrue(lost("on the ground over a cave", front(cave, new double[]{.5, -8.9, .5}, 64, 2.5, .1, .5)) == 0);
        assertTrue(lost("beside a house of rock", front(house, new double[]{.5, .1, .5}, TNT, 5.5, 1, .5)) == 0);
        assertTrue(lost("on its roof", front(house, new double[]{.5, .1, .5}, TNT, .5, 5.1, .5)) == 0);
    }

    @Test
    void gasOfAShutPlace() {
        double[] c = {.5, .1, .5};
        for (double[] b : new double[][]{{-5.5, 1, 5.5}, {.5, 1, -6.7}, {.5, 1, 15.5}}) lost("in the hall at " + b[0] + " " + b[2], front(HALL, c, TNT, b).and(gas(HALL, c, TNT, b)));
        Harm.Felt mouth = gas(HALL, c, TNT, 30.5, 1, .5);
        lost("in the mouth, 30 off", mouth);
        assertTrue(mouth.thrown() > 5, "" + mouth);
        // on a field there is no gas to speak of
        assertEquals(Harm.Felt.NOTHING, gas((x, y, z) -> in(y < 0), c, TNT, 5.5, 1, .5));
        Cells vault = (x, y, z) -> in(!(Math.abs(x) <= 3 && Math.abs(z) <= 3 && y >= 0 && y <= 4));
        assertEquals(20, lost("in a shut vault", front(vault, c, TNT, 2.5, 1, 2.5).and(gas(vault, c, TNT, 2.5, 1, 2.5))));
        assertEquals(20, lost("in a shut vault, by the gas alone", gas(vault, c, TNT, 2.5, 1, 2.5)));
    }
}
