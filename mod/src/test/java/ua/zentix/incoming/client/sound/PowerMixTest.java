package ua.zentix.incoming.client.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sources summed into one bus ({@link PowerMix}) and the engine bus under the channel budget ({@link VoiceBudget}). */
class PowerMixTest {
    private static final Loudness.Law LAW = Loudness.Law.STRIKE;

    /** One source alone plays as the law maps it alone; N equal sources as one N times as powerful. */
    @Test
    void oneSourcePlaysAsItsLawAndASumMapsOnce() {
        PowerMix m = new PowerMix();
        double w = m.add(90, 0.7);
        assertEquals(LAW.map(90) * 0.7, m.gain(LAW, w), 1e-12);
        for (int i = 1; i < 10; i++) m.add(90, 0.7);
        assertEquals(LAW.map(100) * 0.7, m.gain(LAW), 1e-9, "ten equal sources: one at +10 dB");
        assertEquals(0, new PowerMix().gain(LAW), 0, "empty bus");
        PowerMix silent = new PowerMix();
        assertEquals(0, silent.add(Double.NEGATIVE_INFINITY, 1), 0);
        assertEquals(0, silent.gain(LAW), 0, "a silent source adds nothing");
    }

    /**
     * A raid of N equal engine layers (Shahed-136s at like distances) plays louder the larger it is, past the channel
     * budget too ({@link VoiceBudget#CAP}): the bus's power stays in the layers that hold a channel. Shared out
     * before the budget, 300 layers played 1.8 dB under one alone (review R2-S1).
     */
    @Test
    void aBiggerRaidNeverPlaysQuieter() {
        double prev = 0;
        for (int n : new int[]{1, 2, 24, 48, 49, 100, 300}) {
            PowerMix m = new PowerMix();
            double[] w = new double[n];
            float[] gain = new float[n];
            for (int i = 0; i < n; i++) w[i] = m.add(80 + 0.01 * i, 1);
            for (int i = 0; i < n; i++) gain[i] = (float) m.gain(LAW, w[i]);
            boolean[] keep = VoiceBudget.select(gain, new boolean[n], new int[n], VoiceBudget.CAP);
            double scale = VoiceBudget.scale(w, keep), played = 0;
            for (int i = 0; i < n; i++) if (keep[i]) played += Math.pow(gain[i] * scale, 2);
            assertEquals(Math.pow(m.gain(LAW), 2), played, 1e-6 * played, n + " layers: the whole bus plays");
            assertTrue(played >= prev, n + " layers: " + played + " under " + prev);
            prev = played;
        }
    }
}
