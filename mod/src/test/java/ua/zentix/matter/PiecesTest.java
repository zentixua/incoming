package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What goes on for long and is told of piece by piece ({@link ua.zentix.matter.source.MatterSource#AHEAD}), as the steps of a live game ask for it. */
class PiecesTest {
    /** The most and the least that a step gives of an even fire told of in pieces of {@code piece} s, each {@code ahead} s before it begins, in frames of {@code frame} s: 1 is as much as it should. */
    private static double[] given(double piece, double ahead, double frame, double step) {
        double pace = frame, end = 0, least = 9, most = 0; double[] upTo = new double[64];       // of each piece, what was given
        for (double t = 0; t < 12; t += frame) {
            int told = (int) Math.floor((Math.floor(t * 20 + 1e-6) / 20 + 1e-6) / piece);          // in the tick that has come
            for (double lead = Pairs.lead(true, pace, step); Pairs.begins(t, end, lead); end += step) {
                double sum = 0;
                for (int k = 0; k <= told; k++) { double age = end + step - (k * piece + ahead); if (age <= upTo[k]) continue; double to = Math.min(age, piece); sum += Math.max(to - upTo[k], 0); upTo[k] = Math.max(to, upTo[k]); }
                if (end > 1) { least = Math.min(least, sum / step); most = Math.max(most, sum / step); }
            }
        }
        return new double[]{least, most};
    }

    /** A fire told of piece by piece gives as much in the step over the seam as in any other, though the solver is there before the moment shown. Told of as it begins, a piece leaves a hole and a puff, once a second. */
    @Test
    void aFireInPiecesBurnsEvenly() {
        for (double fps : new double[]{21, 30, 60, 144}) for (double step : new double[]{.05, .1}) for (double piece : new double[]{.5, 1}) {
            String of = fps + " fps, step " + step + ", pieces of " + piece + " s"; double[] all = given(piece, ua.zentix.matter.source.MatterSource.AHEAD, 1 / fps, step);
            assertEquals(1, all[0], 1e-6, of); assertEquals(1, all[1], 1e-6, of); assertTrue(given(piece, 0, 1 / fps, step)[0] < .6, of + ": the test sees no hole where there is one");
        }
    }
}
