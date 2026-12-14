package ua.zentix.incoming.client.fx.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The probe's noise cell is a puff's sigma over eight: octaves at 4, 2, 1/2 and 1/8 sigma, the young cloud's 4-sigma tile. */
class ProbeNoiseScaleTest {
    @Test
    void noiseCellIsAnEighthOfTheSigma() {
        // sigma 16 m: cell 2 m, log2 of 2 over 0.5 m
        assertEquals(2, ProbePass.scale(16, 16), 1e-6);
        // a tall puff takes its narrower sigma
        assertEquals(1, ProbePass.scale(8, 40), 1e-6);
    }

    @Test
    void flatPuffsTakeTheirFlattenedSigma() {
        // flat (sv at most half of sh): min(sh, FLAT * sv) = min(64, 4 * 4) = 16 m, cell 2 m
        assertEquals(2, ProbePass.scale(64, 4), 1e-6);
    }

    @Test
    void theFinestCellIsHeld() {
        assertEquals(Math.log(ProbePass.NOISE_CELL_MIN / 0.5) / Math.log(2), ProbePass.scale(0.01, 0.01), 1e-6);
    }
}
