package ua.zentix.incoming.warhead;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fuze path over cells as the data map gives them (planks 0.04 m, brick 0.38 m, concrete 0.2 m, glazing 0.008 m,
 * dirt 1 m): which element each warhead's charge meets and where it goes off ({@link ContactPath#plan}).
 */
class ContactPathTest {
    private static final ContactPath.Cell PLANKS = new ContactPath.Cell(1, 0.04, Penetration.Kind.ROCK, 1.5);
    private static final ContactPath.Cell GLASS = new ContactPath.Cell(1, 0.008, Penetration.Kind.ROCK, 1);
    private static final ContactPath.Cell BRICK = new ContactPath.Cell(1, 0.38, Penetration.Kind.CONCRETE, 1);
    private static final ContactPath.Cell CONCRETE = new ContactPath.Cell(1, 0.2, Penetration.Kind.CONCRETE, 0.84);
    private static final ContactPath.Cell DIRT = new ContactPath.Cell(1, 1, Penetration.Kind.SOIL, 12);
    private static final ContactPath.Cell AIR = ContactPath.Cell.air(1);

    private static ContactPath.Plan plan(WeaponSpec spec, ContactPath.Cell... cells) {
        Article a = spec.striker().article();
        Deque<ContactPath.Cell> q = new ArrayDeque<>(List.of(cells));
        ContactPath.Plan p = ContactPath.plan(ContactPath.body(a), a.warhead().tipFuze() ? null : ContactPath.noseBody(a), a.impact().speed(), spec.fuze(), a.warhead().nose(), a.warhead().tipFuze(), q::poll);
        System.out.printf(Locale.ROOT, "%s: burst cell %d share %.3f (%.3f m real), holed %s%n", a.warhead(), p.burst().cell(), p.burst().share(), p.burst().real(), p.holed());
        return p;
    }

    /** House: a plank roof, three cells of room air, a brick floor on dirt. */
    private static final ContactPath.Cell[] HOUSE = {PLANKS, AIR, AIR, AIR, BRICK, DIRT, DIRT};

    /**
     * The Shahed's light fairing crushes on the boards; its charge meets them and crosses them while the fuze functions,
     * going off just under the roof, in the room.
     */
    @Test
    void shahedGoesOffUnderAPlankRoof() {
        ContactPath.Plan p = plan(WeaponSpec.DRONE, HOUSE);
        assertEquals(1, p.burst().cell(), "burst in the room's top cell");
        assertEquals(List.of(0), p.holed());
    }

    /** A window is no obstacle either: the charge crosses the room and goes off at the far wall. */
    @Test
    void shahedPassesAWindow() {
        ContactPath.Plan p = plan(WeaponSpec.DRONE, GLASS, AIR, AIR, AIR, AIR, BRICK);
        assertEquals(5, p.burst().cell());
        assertEquals(List.of(0), p.holed());
    }

    /** Brick stops the Shahed: the fairing crushes on it and the charge goes off in the wall's face. */
    @Test
    void brickWallStopsTheShahed() {
        ContactPath.Plan p = plan(WeaponSpec.DRONE, BRICK, AIR, AIR);
        assertEquals(0, p.burst().cell());
        assertTrue(p.holed().isEmpty());
    }

    /**
     * The missile's guidance section (about 0.2 t ahead of the charge) pierces boards and a 0.2 m concrete wall, so its
     * charge goes off at the next obstacle; it crushes on a 0.38 m brick wall and the charge goes off in it.
     */
    @Test
    void missilePiercesBoardsAndThinConcreteNotBrick() {
        ContactPath.Plan brick = plan(WeaponSpec.MISSILE, BRICK, AIR, AIR, AIR, BRICK, BRICK, BRICK);
        assertEquals(0, brick.burst().cell(), "brick " + brick.burst());
        ContactPath.Plan concrete = plan(WeaponSpec.MISSILE, CONCRETE, AIR, AIR, AIR, BRICK, BRICK, BRICK);
        assertTrue(concrete.burst().cell() >= 4 && concrete.holed().contains(0), "concrete " + concrete.burst() + " holed " + concrete.holed());
        ContactPath.Plan roof = plan(WeaponSpec.MISSILE, HOUSE);
        assertTrue(roof.burst().cell() >= 4 && roof.holed().contains(0), "roof " + roof.burst() + " holed " + roof.holed());
    }

    /**
     * Young's layer law runs over the whole element: the guidance section crosses one 0.2 m concrete block but not two,
     * so a two-block concrete wall stops the missile and its charge goes off in the wall.
     */
    @Test
    void missileStopsInATwoBlockConcreteWall() {
        ContactPath.Plan p = plan(WeaponSpec.MISSILE, CONCRETE, CONCRETE, AIR, AIR, AIR, BRICK);
        assertTrue(p.burst().cell() <= 1, "burst " + p.burst());
        assertTrue(p.holed().stream().allMatch(i -> i <= 1), "holed " + p.holed());
    }

    /** A pane with only air behind it as far as the path is read: the charge goes off at the pane, not in mid-air. */
    @Test
    void paneOverOpenAirBurstsAtThePane() {
        ContactPath.Cell[] path = new ContactPath.Cell[ContactPath.MAX_CELLS + 4];
        java.util.Arrays.fill(path, AIR);
        path[0] = GLASS;
        ContactPath.Plan p = plan(WeaponSpec.MISSILE, path);
        assertTrue(p.burst().real() > -0.1 && p.burst().real() < 2, "burst " + p.burst());
    }

    /**
     * A deck over a river: the nose pierces the boards and the path ends at the water four cells down; the charge goes
     * off there, not at the deck.
     */
    @Test
    void deckOverWaterBurstsAtTheWater() {
        ContactPath.Plan p = plan(WeaponSpec.MISSILE, PLANKS, AIR, AIR, AIR, AIR);
        assertTrue(p.burst().cell() >= 4, "burst " + p.burst());
    }

    /** The missile on open ground goes off just under the surface, as at contact: craters keep their law. */
    @Test
    void groundBurstsStayAtTheSurface() {
        for (WeaponSpec spec : new WeaponSpec[] {WeaponSpec.DRONE, WeaponSpec.MISSILE, WeaponSpec.ROCKET, WeaponSpec.LOITER}) {
            ContactPath.Plan p = plan(spec, DIRT, DIRT, DIRT, DIRT);
            assertTrue(p.burst().real() > -0.2 && p.burst().real() < 0.2, spec.striker().article().warhead() + " ground burst at " + p.burst().real());
        }
    }

    /** Grad's nose fuze bursts it just past the boards it touched; the Lancet stops in them. */
    @Test
    void gradBurstsAtTheRoofAndLancetInIt() {
        ContactPath.Plan grad = plan(WeaponSpec.ROCKET, HOUSE);
        assertTrue(grad.burst().real() > 0.04 && grad.burst().real() < 0.2, "grad " + grad.burst());
        ContactPath.Plan lancet = plan(WeaponSpec.LOITER, HOUSE);
        assertEquals(0, lancet.burst().cell(), "lancet " + lancet.burst());
    }

    /** Grad and Lancet stop in brick and concrete walls and go off in them, never before their face. */
    @Test
    void lightBodiesGoOffInWalls() {
        for (WeaponSpec spec : new WeaponSpec[] {WeaponSpec.ROCKET, WeaponSpec.LOITER, WeaponSpec.DRONE})
            for (ContactPath.Cell wall : new ContactPath.Cell[] {BRICK, CONCRETE}) {
                ContactPath.Plan p = plan(spec, wall, AIR, AIR);
                assertEquals(0, p.burst().cell(), spec.striker().article().warhead() + " " + p.burst());
            }
    }
}
