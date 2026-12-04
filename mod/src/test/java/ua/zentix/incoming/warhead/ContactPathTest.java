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
        ContactPath.Plan p = ContactPath.plan(ContactPath.body(a), a.impact().speed(), spec.fuze(), a.warhead().nose(), a.warhead().tipFuze(), q::poll);
        System.out.printf(Locale.ROOT, "%s: burst cell %d share %.3f (%.3f m real), holed %s%n", a.warhead(), p.burst().cell(), p.burst().share(), p.burst().real(), p.holed());
        return p;
    }

    /** House: a plank roof, three cells of room air, a brick floor on dirt. */
    private static final ContactPath.Cell[] HOUSE = {PLANKS, AIR, AIR, AIR, BRICK, DIRT, DIRT};

    /** The Shahed's fairing pierces the boards; its charge passes into the room and goes off on the floor. */
    @Test
    void shahedPassesAPlankRoofAndGoesOffOnTheFloor() {
        ContactPath.Plan p = plan(WeaponSpec.DRONE, HOUSE);
        assertEquals(4, p.burst().cell(), "burst in the floor cell");
        assertTrue(p.burst().share() < 0.5, "burst near the floor's face: " + p.burst().share());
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

    /** The 0.9 t missile at 250 m/s pierces one brick or concrete wall and goes off at the next obstacle. */
    @Test
    void missilePiercesOneWall() {
        for (ContactPath.Cell wall : new ContactPath.Cell[] {BRICK, CONCRETE}) {
            ContactPath.Plan p = plan(WeaponSpec.MISSILE, wall, AIR, AIR, AIR, BRICK, BRICK, BRICK);
            assertTrue(p.burst().cell() >= 4, "missile went off before the second wall: " + p.burst());
            assertTrue(p.holed().contains(0), "first wall not holed: " + p.holed());
        }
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
