package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CostsTest {
    /** The grains' works come long after the others were measured: a guess in no unit beside ms made them nearly free on a slow card, and all four windows fell into one frame. */
    @Test
    void aGuessAmongMeasuredWorksIsInTheirUnit() {
        double grains = new Costs().of(Costs.GRAINS); Costs slow = new Costs(), guessed = new Costs();
        for (int k = 0; k < Costs.KINDS; k++) if (k != Costs.GRAINS) { double as = guessed.of(k); slow.sample(k, 40 * as); }
        assertEquals(40 * grains, slow.of(Costs.GRAINS), 1e-9); slow.sample(Costs.GRAINS, 7); assertEquals(7, slow.of(Costs.GRAINS), 1e-9);
    }
}
