package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/** A fall of any size runs to its end, and one whose motion meets an error leaves nothing in the air. */
class GreatFallTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    /**
     * Fronts forty storeys high that come down whole over rock. By the ball round each of them the physics held 16 440 sections of standing blocks beside 752 pieces,
     * and the fall broke off for want of bodies; what they can touch is some hundred.
     */
    @Test
    void standingBlocksAreThoseThePiecesCanTouch() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int i = -4; i <= 4; i++) t.box(i * 10, 0, 0, i * 10, 159, 14, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 9);
        c.open();
        for (int i = -4; i <= 4; i++) for (int y = 0; y < 4; y++) for (int z = 0; z < 10; z++) c.remove(i * 10, y, z, 0, 0, 0, true);
        c.close();
        CollapseTest.World w = CollapseTest.run("nine fronts", c);
        assertTrue(w.gone.size() > 20_000, w.gone.size() + " fell");
        Matcher m = Pattern.compile("standing blocks \\d+, at most (\\d+)").matcher(c.waits());
        assertTrue(m.find(), c.waits());
        assertTrue(Integer.parseInt(m.group(1)) < 1500, c.waits());
        c.free();
    }

    /** Nine towers wall to wall, 300,000 blocks, with nothing left of their ground floor: the end of a look inside them held them all, whatever had gone. */
    @Test
    void towersWallToWallFallWithoutTheirFoot() {
        Town one = Buildings.core(33, 33, 20, 11, 6, 3, false), t = new Town();
        int all = 0;
        for (int x = 0; x < 99; x++) for (int y = 0; y < 80; y++) for (int z = 0; z < 99; z++) {
            Stuff s = one.at(x % 33, y, z % 33);
            if (s.form() == Stuff.Form.VOID) continue;
            t.set(x, y, z, s);
            all++;
        }
        Collapse c = new Collapse(t, 49, 0, 49, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 99; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 99; z++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        for (int i = 0; i < 40 && c.count < all * .9; i++) {
            c.step();
            c.taken();
        }
        assertTrue(c.count >= all * .9, "of " + all + " fell " + c.count);
        c.free();
    }

    /** The physics gives way while a house is let go: the step ends with the error, and the end without motion finds every block that left. */
    @Test
    void aFallWithoutBodiesIsLaidDown() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 37; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        c.spoil();
        assertThrows(IllegalStateException.class, () -> {
            for (int k = 0; k < 600; k++) c.step();
        });
        IntOpenHashSet air = new IntOpenHashSet();
        // twice: the step that failed, and the end
        for (int k = 0; k < 2; k++) {
            air.addAll(c.left);
            for (Collapse.Rest r : c.rests) assertTrue(air.remove(r.block()));
            for (Collapse.Crumb b : c.crumbs) assertTrue(air.remove(b.block()));
            if (k == 0) assertTrue(air.size() > 2000, air.size() + " in the air");
            c.taken();
            if (k == 0) c.finish();
        }
        assertEquals(0, air.size(), "blocks nobody has");
        assertFalse(c.active());
        assertStands(c);
        c.free();
    }

    /** The very look at what stood on the foot meets an error: the end looks once more, and the house does not stand on nothing. */
    @Test
    void anErrorInTheLookLeavesNoHouseInTheAir() {
        Town t = Buildings.flats();
        boolean[] fails = new boolean[1];
        Collapse c = new Collapse((x, y, z) -> {
            if (fails[0] && y == 20) throw new IllegalStateException("for a test");
            return t.at(x, y, z);
        }, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 37; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        fails[0] = true;
        assertThrows(IllegalStateException.class, c::step);
        fails[0] = false;
        c.taken();
        c.finish();
        assertStands(c);
        c.free();
    }

    private static void assertStands(Collapse c) {
        for (int x = -10; x < 47; x++) for (int z = -10; z < 22; z++) for (int y = 1; y < 36; y++)
            if (c.at(x, y, z).solid()) assertTrue(c.at(x, y - 1, z).solid(), "hangs at " + x + " " + y + " " + z);
    }
}
