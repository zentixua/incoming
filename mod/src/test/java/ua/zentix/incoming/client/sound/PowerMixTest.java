package ua.zentix.incoming.client.sound;

import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.PowerMix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sources summed into one bus ({@link PowerMix}) and the engine bus under the channel budget ({@link VoiceBudget}). */
class PowerMixTest {
    private static final Loudness.Law LAW = Loudness.Law.QUARTER;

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
     * before the budget, 300 layers played 1.8 dB under one alone. Near the edge of hearing too: tested
     * on its unspread share, a raid of 100 layers at 40 dBA behind a wall (factor 0.2) stayed silent while one alone
     * played.
     */
    @Test
    void aBiggerRaidNeverPlaysQuieter() {
        for (double[] at : new double[][]{{80, 1}, {40, 0.2}, {36, 0.2}}) {
            double prev = 0;
            for (int n : new int[]{1, 2, 24, 48, 49, 100, 300}) {
                PowerMix m = new PowerMix();
                double[] w = new double[n];
                float[] gain = new float[n];
                for (int i = 0; i < n; i++) w[i] = m.add(at[0] + 0.01 * i, at[1]);
                for (int i = 0; i < n; i++) gain[i] = (float) m.gain(LAW, w[i]);
                float[] plays = VoiceBudget.spread(gain, w, new boolean[n], VoiceBudget.CAP);
                boolean[] keep = VoiceBudget.select(plays, new boolean[n], new int[n], VoiceBudget.CAP);
                double scale = VoiceBudget.scale(w, keep), played = 0;
                for (int i = 0; i < n; i++) if (keep[i]) played += Math.pow(gain[i] * scale, 2);
                String where = n + " layers at " + at[0] + " dBA × " + at[1];
                if (m.gain(LAW) >= VoiceBudget.AUDIBLE) {
                    assertEquals(Math.pow(m.gain(LAW), 2), played, 1e-6 * played, where + ": the whole bus plays");
                    assertTrue(played >= prev, where + ": " + played + " under " + prev);
                }
                prev = played;
            }
        }
    }

    /** The bus is audible as one layer would be: the floor applies to what the loudest member plays with the whole bus. */
    @Test
    void aRaidIsAudibleOnceItsBusIs() {
        int n = 300;
        PowerMix m = new PowerMix();
        double[] w = new double[n];
        float[] gain = new float[n];
        for (int i = 0; i < n; i++) w[i] = m.add(30, 0.2);
        for (int i = 0; i < n; i++) gain[i] = (float) m.gain(LAW, w[i]);
        assertTrue(m.gain(LAW) >= VoiceBudget.AUDIBLE && gain[0] < VoiceBudget.AUDIBLE, "case: bus audible, shares not");
        float[] plays = VoiceBudget.spread(gain, w, new boolean[n], VoiceBudget.CAP);
        int heard = 0;
        for (float p : plays) if (p >= VoiceBudget.AUDIBLE) heard++;
        assertTrue(heard >= 1 && heard <= VoiceBudget.CAP, heard + " layers over the floor");
    }

    /**
     * Past the channel budget a playing member keeps its channel against a newcomer up to {@link VoiceBudget#KEEP}
     * louder, as any layer does: ranked by weight alone, drones circling at like levels swapped channels 8–16 times a
     * second.
     */
    @Test
    void aPlayingMemberKeepsItsChannelAgainstASlightlyLouderNewcomer() {
        int n = VoiceBudget.CAP + 1;
        PowerMix m = new PowerMix();
        double[] w = new double[n];
        float[] gain = new float[n];
        boolean[] live = new boolean[n];
        for (int i = 0; i < n; i++) {
            w[i] = m.add(i == n - 1 ? 70.5 : 70, 1);
            live[i] = i < n - 1;
        }
        for (int i = 0; i < n; i++) gain[i] = (float) m.gain(LAW, w[i]);
        float[] plays = VoiceBudget.spread(gain, w, live, VoiceBudget.CAP);
        boolean[] keep = VoiceBudget.select(plays, live, new int[n], VoiceBudget.CAP);
        for (int i = 0; i < n - 1; i++) assertTrue(keep[i], "playing member " + i + " keeps its channel");
        assertTrue(!keep[n - 1], "a newcomer 0.5 dB louder waits");
    }
}
