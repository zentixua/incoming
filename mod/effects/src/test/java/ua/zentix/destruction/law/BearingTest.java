package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What is said to bear nothing takes nothing with it by the whole law of support either; what bears is always asked about. */
class BearingTest {
    /** A room upstairs, 8 by 8: brick walls, a floor of boards over the room below, furniture in it. */
    private static Town room() {
        Town t = new Town().house(0, 0, 8, 8, 4, Stuffs.BRICK, Stuffs.BOARDS).house(0, 0, 8, 8, 9, Stuffs.BRICK, Stuffs.BOARDS).box(1, 4, 1, 6, 4, 6, Stuffs.BOARDS);
        // against the wall one on another, one in the middle, one on the wall, a table under a lamp's pot
        return t.box(1, 5, 1, 1, 6, 3, Stuffs.GOODS).set(4, 5, 4, Stuffs.GOODS).set(6, 7, 3, Stuffs.GOODS).set(5, 5, 6, Stuffs.BOARDS).set(5, 6, 6, Stuffs.TRIFLE);
    }

    @Test
    void furnitureBearsNothing() {
        Town t = room();
        assertTrue(!Bearing.bears(t, 1, 6, 2), "the upper shelf");
        assertTrue(Bearing.bears(t, 1, 5, 2), "a shelf under a shelf");
        assertTrue(!Bearing.bears(t, 4, 5, 4), "a crate in the middle of a room");
        assertTrue(!Bearing.bears(t, 6, 7, 3), "a shelf on a wall");
        assertTrue(!Bearing.bears(t, 5, 5, 6), "a table with a pot");
        assertTrue(Bearing.bears(t, 4, 4, 4), "a board of the floor");
        assertTrue(Bearing.bears(t, 0, 8, 4), "a wall under a roof");
    }

    @Test
    void whatHoldsIsAskedAbout() {
        Town post = new Town().box(0, 6, 0, 8, 6, 8, Stuffs.BOARDS).box(4, 0, 4, 4, 5, 4, Stuffs.LOG);
        for (int y = 0; y < 6; y++) assertTrue(Bearing.bears(post, 4, y, 4), "a post, " + y);
        // a floor two boards deep reaches where one does not
        Town deep = new Town().house(0, 0, 14, 14, 4, Stuffs.BRICK, Stuffs.BOARDS).box(1, 5, 1, 12, 5, 12, Stuffs.BOARDS);
        assertTrue(Bearing.bears(deep, 7, 5, 7), "the upper of two boards far from the walls");
        // held from beside: a floor between two rows of posts that end at its own height
        Town hung = new Town().box(0, 0, 0, 0, 4, 5, Stuffs.LOG).box(4, 0, 0, 4, 4, 5, Stuffs.LOG).box(1, 4, 0, 3, 4, 5, Stuffs.BOARDS);
        assertTrue(Bearing.bears(hung, 0, 4, 2), "the head of a post with a floor beside it");
    }

    @Test
    void whatHangsOnItAloneIsAskedAbout() {
        Town two = new Town().set(0, 5, 0, Stuffs.GOODS).set(1, 5, 0, Stuffs.GOODS);
        assertTrue(Bearing.bears(two, 0, 5, 0), "one of two in the air");
    }

    /** Every block of the reference houses that is said to bear nothing, taken alone out of the whole. */
    @Test
    void theWholeLawSaysTheSame() {
        for (Town t : new Town[]{room(), Buildings.cottage(), Buildings.tower(), Buildings.hills()}) {
            int none = 0, all = 0;
            for (int x = -2; x < 12; x++) for (int y = 0; y < 40; y++) for (int z = -2; z < 10; z++) {
                Stuff s = t.at(x, y, z);
                if (s.form() != Stuff.Form.PLATE || s.natural()) continue;
                all++;
                if (Bearing.bears(t, x, y, z)) continue;
                none++;
                Frame f = Frame.around(t, new int[]{x}, new int[]{y}, new int[]{z}, 1, 48);
                f.remove(x, y, z);
                for (int i = 0; i < 600 && f.step(.05); i++) {}
                assertEquals(0, f.loose.size() + f.crushed.size(), "with the block at " + x + " " + y + " " + z);
            }
            System.out.println("bearing: " + none + " of " + all + " bear nothing");
        }
    }
}
