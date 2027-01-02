package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Front;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Young smoke has short steps where it is seen well, and long ones where it is small on the screen ({@link Matter#calm}). */
class CalmTest {
    /** Cells by the distance alone, .011 of it, as at MEDIUM, for an event so many m off. */
    private static DoubleUnaryOperator cells(double away) { return part -> .011 * part * away; }

    /** A front that runs 340 m/s to {@code to} m. */
    private static Front front(double to) {
        double[] one = {1, 1}, none = {0, 0};
        return new Front(new double[]{1, to}, new double[]{0, to / 340}, one, one, List.of(), new double[0][], new double[0][], new double[0][], none, 0);
    }

    @Test
    void whatIsNearOrHasNoWideCellsIsNot() { assertFalse(Matter.calm(cells(240), 240, null, 1)); assertFalse(Matter.calm(cells(700), 700, null, 1)); assertFalse(Matter.calm(part -> 2, 5000, null, 1)); }

    @Test
    void whatIsFarIs() { assertTrue(Matter.calm(cells(2800), 2800, null, 1)); }

    /** A strike's own front ends long before the eye. */
    @Test
    void aFrontThatNeverComesChangesNothing() { assertTrue(Matter.calm(cells(2800), 2800, front(60), 1)); }

    /** A great burst's dust by the eye lies in fine cells: the steps are short before it is there. */
    @Test
    void aFrontThatComesIsAwaited() {
        Front wave = front(8000); assertTrue(Matter.calm(cells(6000), 6000, wave, 10)); assertFalse(Matter.calm(cells(6000), 6000, wave, .75 * 6000 / 340 + .1)); assertFalse(Matter.calm(cells(6000), 6000, wave, 17));
        assertFalse(Matter.calm(cells(2800), 2800, wave, 1), "a quarter of that way off its dust is in cells under 8 m");
    }

    /** Cells nobody is short of get finer by the second, not by the step: a missile's far smoke, seen through a glass, had its shape 1.2 s late. */
    @Test
    void longStepsGetTheirFineCellsAsSoon() {
        float brief = 1, twice = 1; for (int i = 0; i < 20; i++) brief = MatterEngine.tight(brief, .9f, 0, 24, 90, 1); for (int i = 0; i < 10; i++) twice = MatterEngine.tight(twice, .9f, 0, 24, 90, 2);
        assertTrue(brief < .6f); org.junit.jupiter.api.Assertions.assertEquals(brief, twice, 1e-4f);
        assertTrue(MatterEngine.tight(1, .9f, 0, 24, 90, .5) == MatterEngine.tight(1, .9f, 0, 24, 90, 1), "parts of a step keep their pace");
        assertTrue(MatterEngine.tight(1, .9f, 0, 24, 90, 8) == MatterEngine.tight(1, .9f, 0, 24, 90, 1), "a late client gets no finer cells for it");
    }

    /** A busy card's cells are wider everywhere; a strike 300 m off is near all the same. */
    @Test
    void aBusyCardMakesNothingFar() { assertFalse(Matter.calm(part -> MatterEngine.own(.011f * 2.5f, 2.5f, part * 300), 300, null, 1)); assertTrue(Matter.calm(part -> MatterEngine.own(.011f * 2.5f, 2.5f, part * 2800), 2800, null, 1)); }
}
