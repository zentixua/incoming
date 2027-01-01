package ua.zentix.incoming.client.sound;

import ua.zentix.blast.client.BlastMix;
import ua.zentix.scene.sound.BlastEchoes;
import ua.zentix.scene.sound.EchoMix;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Envelope;
import ua.zentix.scene.sound.Envelopes;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.Mix;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mixture of explosions ({@link Mix}): the volume in the game is half the decibels of the total level, the ceiling is the sum, the share of each
 *  explosion is its share of power in life (Q_b = L·p_b²/(Σp²)^½, one window gain L). The "Grad" salvo in 30 blocks (look gate scene grad-day/grad-night)
 *  from real recordings is not higher than the ceiling (in 3.5.x - at 4–5 dB higher and cuts at full scale); near over a hundred distant
 *  sounds like one.
 */
class MixTest {
    /** Envelope, flat {@code ticks} tick, power {@code power} against the ceiling at volume 1. */
    static float[] flat(double power, int ticks) {
        float[] e = new float[ticks];
        java.util.Arrays.fill(e, (float) (power * Mix.CEILING));
        return e;
    }

    private static double db(double ratio) {
        return 10 * Math.log10(ratio);
    }

    @Test
    void oneBlastUnderTheCeilingIsUntouched() {
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.3, 40), 1, 1));
        mix.at(5);
        assertEquals(1, b.factor(), 1e-12);
        assertEquals(0.3, mix.heard(5), 1e-6);
    }

    @Test
    void layersOfOneBlastAddUpToTheCeiling() {
        // angles of one recording - by amplitude: two at half volume - one entire recording
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.5, 40), 1, Math.sqrt(0.5)));
        b.add(new Mix.Layer(flat(0.5, 40), 1, Math.sqrt(0.5)));
        assertEquals(0.5 * (0.5 + 0.5 + 2 * 0.5), mix.heard(3), 1e-6);
        // blow to the chest - your own record: from an angle - according to power; explosion from 1 psi (angle on the ceiling) - on the ceiling, and not at
        // 3 dB lower, as would be the case in amplitude (review F4)
        Mix one = new Mix();
        Mix.Blast c = one.blast(0);
        c.add(new Mix.Layer(flat(1, 40), 1, 1));
        c.add(new Mix.Layer(flat(0.8, 40), 1, 1, true));
        assertEquals(1, one.heard(3), 1e-6);
        assertEquals(1 / 1.8, c.factor() * c.factor(), 1e-6, "by power: 1 + 0,8, not (1 + √0,8)²");
    }

    @Test
    void equalBlastsAtOnceAddInHalfDecibels() {
        for (int n = 1; n <= 40; n++) {
            Mix mix = new Mix();
            double p = 0.05;
            List<Mix.Blast> all = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Mix.Blast b = mix.blast(0);
                b.add(new Mix.Layer(flat(p, 40), 1, 1));
                all.add(b);
            }
            // in life the level of n is equal - +10·lg n, in the game - half: power × √n, not higher than the ceiling
            assertEquals(Math.min(1, p * Math.sqrt(n)), mix.heard(3), 1e-6, n + " explosions");
            // each has a multiplier 1/√n, above the ceiling - 1/(n·p)
            double k2 = Math.min(1 / Math.sqrt(n), 1 / (n * p));
            for (Mix.Blast b : all) assertEquals(k2, b.factor() * b.factor(), 1e-9, n + " explosions");
        }
    }

    /**
     * A near explosion on the ceiling and a hundred distant ones at 0,01 (power in the game): the near one is 0,5 dB from itself alone in silence (−0,04),
     *  each distant one is 40 dB below it, all the distant ones together are at 20 dB (in life their sum is 1% of its power); with a common
     *  multiplier 3.6, the near one lost 3 dB, and the distant ones together sounded on par with it. The near verse - the distant ones return to
     *  their level, like one hundred equals.
     */
    @Test
    void nearStaysOverAHundredFar() {
        Mix mix = new Mix();
        Mix.Blast near = mix.blast(0);
        near.add(new Mix.Layer(flat(1, 20), 1, 1));
        List<Mix.Blast> far = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            Mix.Blast b = mix.blast(0);
            b.add(new Mix.Layer(flat(0.01, 200), 1, 1));
            far.add(b);
        }
        mix.at(5);
        double alone = 1, nearHeard = near.heard(), farOne = far.get(0).heard(), farAll = 0;
        for (Mix.Blast b : far) farAll += b.heard();
        System.out.printf("near over 100 far: near %.3f dB vs alone, each far %.1f dB, all far %.1f dB below the near%n", db(nearHeard / alone),
                db(nearHeard / farOne), db(nearHeard / farAll));
        assertEquals(0, db(nearHeard / alone), 0.5, "neighbor - as one in silence");
        assertEquals(-0.043, db(nearHeard / alone), 0.01);
        assertEquals(40, db(nearHeard / farOne), 0.1, "each distant one - for a life difference (0,01/1)²");
        assertEquals(20, db(nearHeard / farAll), 0.1, "all distant ones together - 1% of the power of the near one");
        assertEquals(1, mix.heard(), 1e-6, "amount - ceiling");
        // near verse: a hundred distant ones are like a hundred equals, each with 1/√100, after the window's release
        for (int t = 6; t <= 22; t++) mix.at(t);
        assertEquals(0.1, mix.heard(), 1e-6);
        assertEquals(0.1, far.get(0).factor() * far.get(0).factor(), 1e-6);
    }

    /**
     * Inside a barrage at the ceiling a nearer arrival stands out (Artem 07.12: Grad rockets at 13–50 m, "13 m sounds
     * like 50 m"): ten Grad bursts 50 m away fill the ceiling, then one lands 13 m away. Its share is its pressure
     * share by the same half-decibel law above 1 psi as below; with each blast's weight capped at 1 psi, the 13 m
     * burst would stand only 4.7 dB over a 50 m one.
     */
    @Test
    void nearerArrivalStandsOutOfABarrage() {
        BlastSource rocket = BlastSource.of(WeaponType.ROCKET, false);
        float[] e = flat(1, 40);
        Mix mix = new Mix();
        Mix.Blast far = null;
        for (int i = 0; i < 10; i++) far = blast(mix, 0, BlastMix.at(BlastSounds.charge(rocket), 50), e);
        Mix.Blast near = blast(mix, 0, BlastMix.at(BlastSounds.charge(rocket), 13), e);
        mix.at(1);
        double pressures = 20 * Math.log10(BlastMix.pressure(BlastSounds.charge(rocket), 13) / BlastMix.pressure(BlastSounds.charge(rocket), 50));
        assertEquals(1, mix.heard(), 1e-6, "the barrage fills the ceiling");
        // perspective shares differ by distance (air, crack): within a decibel of the pressure share
        assertEquals(pressures, db(near.heard() / far.heard()), 1, "13 m over 50 m by its pressure share");
        assertTrue(db(near.heard() / far.heard()) > 10, "13 m over 50 m: " + db(near.heard() / far.heard()) + " dB");
    }

    private static Mix.Blast blast(Mix mix, double tick, BlastMix.Layers l, float[] e) {
        Mix.Blast b = mix.blast(tick);
        b.add(new Mix.Layer(e, 1, l.near()));
        b.add(new Mix.Layer(e, 1, l.mid()));
        b.add(new Mix.Layer(e, 1, l.far()));
        b.add(new Mix.Layer(e, 1, l.sub(), true));
        return b;
    }

    /**
     * A blast alone above 1 psi (a Grad at 13 m, the B-2 charge) plays at the ceiling at its peak and then follows its
     * recording's decay: the window holds its peak for its life (a window following the current power would hold a
     * blast 12 dB over the ceiling flat for its first 12 dB of decay).
     */
    @Test
    void aBlastAloneFollowsItsDecay() {
        float[] decay = new float[40];
        for (int i = 0; i < decay.length; i++) decay[i] = (float) (Mix.CEILING * Math.pow(10, -i / 10.0));
        for (double over : new double[]{0, 12, 20}) {
            Mix mix = new Mix();
            Mix.Blast b = mix.blast(0);
            b.add(new Mix.Layer(decay, 1, Math.pow(10, over / 20)));
            for (int t = 0; t < 30; t++) {
                mix.at(t);
                assertEquals(-t, db(b.heard()), 0.01, over + " dB over 1 psi, tick " + t + ": its recording's decay from the ceiling");
            }
        }
    }

    /** Envelope decaying {@code dbPerTick} from {@code peak} (power against the ceiling at volume 1). */
    private static float[] decay(double peak, double dbPerTick, int ticks) {
        float[] e = new float[ticks];
        for (int i = 0; i < ticks; i++) e[i] = (float) (Mix.CEILING * peak * Math.pow(10, -dbPerTick * i / 10));
        return e;
    }

    /**
     * A blast added later never raises one already in the mix, at any tick of its life: random barrages of decaying
     * blasts above and below 1 psi, each heard with and without the ones that start after it; the first case is a
     * blast 12 dB over the ceiling, 9 dB into its tail, then one at 0.5.
     */
    @Tag("manual")
    @Test
    void aLaterBlastNeverRaisesAnEarlierOne() {
        Random r = new Random(10_12_2026L);
        for (int trial = 0; trial < 300; trial++) {
            int n = trial == 0 ? 2 : 2 + r.nextInt(12);
            double[] at = new double[n], peak = new double[n], fall = new double[n];
            for (int i = 0; i < n; i++) {
                at[i] = trial == 0 ? 9 * i : (i == 0 ? 0 : at[i - 1] + r.nextInt(30));
                peak[i] = trial == 0 ? (i == 0 ? 16 : 0.5) : Math.pow(10, 3 * r.nextDouble() - 2);
                fall[i] = trial == 0 ? 1 : 0.2 + 2 * r.nextDouble();
            }
            for (int first = 0; first < n - 1; first++) {
                // the mix up to and including blast `first`, and the full mix, both run tick by tick as in game
                Mix alone = new Mix(), all = new Mix();
                Mix.Blast a = null, b = null;
                int next = 0, last = (int) at[n - 1] + 60;
                for (int t = 0; t <= last; t++) {
                    alone.at(t);
                    all.at(t);
                    for (; next < n && at[next] <= t; next++) {
                        float[] e = decay(peak[next], fall[next], 60);
                        if (next <= first) {
                            Mix.Blast x = alone.blast(t);
                            x.add(new Mix.Layer(e, 1, 1));
                            if (next == first) a = x;
                        }
                        Mix.Blast y = all.blast(t);
                        y.add(new Mix.Layer(e, 1, 1));
                        if (next == first) b = y;
                    }
                    if (a == null) continue;
                    double without = a.heard(), with = b.heard();
                    assertTrue(with <= without * (1 + 1e-9) + 1e-15, "trial " + trial + ", blast " + first + ", tick " + t + ": "
                            + db(with / without) + " dB louder with later blasts");
                }
            }
        }
    }

    /**
     * The window holds the loudest blast's peak while its recording plays, then rises at {@link Mix#RELEASE} dB a
     * tick, never at once; the ceiling holds at every tick.
     */
    @Test
    void windowReleasesAtTheDuckRate() {
        Mix mix = new Mix();
        Mix.Blast loud = mix.blast(0), quiet = mix.blast(0);
        loud.add(new Mix.Layer(flat(16, 20), 1, 1));
        quiet.add(new Mix.Layer(flat(0.5, 200), 1, 1));
        mix.at(5);
        assertEquals(1, mix.heard(), 1e-9);
        double top = Math.sqrt(16 * 16 + 0.5 * 0.5);
        for (int t = 6; t < 20; t++) mix.at(t);
        assertEquals(0.5 * 0.5 / (top * top), quiet.heard(), 1e-6, "the window holds the loud blast's peak while it plays");
        mix.at(20);
        assertEquals(0.5 / top * Math.pow(10, Mix.RELEASE / 10), quiet.heard(), 1e-6, "its recording ended: the window rises from this tick");
        double last = quiet.heard();
        int t = 21;
        for (; quiet.heard() < 0.5 * (1 - 1e-6) && t < 200; t++) {
            mix.at(t);
            assertTrue(mix.heard() <= 1 + 1e-9);
            double step = db(quiet.heard() / last);
            assertTrue(step >= -1e-9 && step <= Mix.RELEASE + 1e-6, "tick " + t + ": " + step + " dB");
            last = quiet.heard();
        }
        assertEquals(20 + Math.ceil(db(top) / Mix.RELEASE), t - 1, 1, "12 dB at the release rate");
        assertEquals(0.5, quiet.heard(), 1e-6, "alone it plays as is");
    }

    /**
     * A loud blast whose recording goes on under the background ({@link Mix#FLOOR}) no longer holds the window: a
     * blast after it plays as alone once the release is over (a Grad at 13 m held a 50 m one 7.8 dB down 5 s later,
     * a cruise missile at 5 m a Grad 9.7 dB down 10 s later, with tails 38–89 dB under their peaks).
     */
    @Test
    void aQuietTailHoldsNothing() {
        float[] e = new float[400];
        java.util.Arrays.fill(e, (float) (0.001 * Mix.CEILING));
        java.util.Arrays.fill(e, 0, 10, (float) (10 * Mix.CEILING));
        Mix mix = new Mix();
        mix.blast(0).add(new Mix.Layer(e, 1, 1));
        for (int t = 1; t <= 9; t++) mix.at(t);
        assertEquals(0.1, mix.gain(), 1e-6, "held at the loud part's peak");
        Mix.Blast later = mix.blast(80);
        later.add(new Mix.Layer(flat(0.5, 100), 1, 1));
        for (int t = 81; t < 120; t++) mix.at(t);
        assertEquals(0, db(later.heard() / 0.5), 0.01, "the quiet tail no longer holds the window");
        assertTrue(mix.heard() <= 1 + 1e-9);
    }

    /**
     * The floor is judged on the recording that plays, not the loudest variant: a short variant at pitch 0.5 under a
     * long loudest one (bomb or cruise missile mid perspective: 13.9 s variant) stops holding when it goes quiet
     * (a Grad at 50 m 12–16 s after a bomb at 50 m played 9.2 dB down).
     */
    @Test
    void theChosenVariantEndsTheHold() {
        float[] longest = new float[300], chosen = new float[300];
        java.util.Arrays.fill(longest, 0, 10, (float) (10 * Mix.CEILING));
        java.util.Arrays.fill(longest, 10, 300, (float) (0.1 * Mix.CEILING));
        java.util.Arrays.fill(chosen, 0, 10, (float) (10 * Mix.CEILING));
        java.util.Arrays.fill(chosen, 10, 300, (float) (1e-5 * Mix.CEILING));
        Mix mix = new Mix();
        mix.blast(0).add(new Mix.Layer(longest, chosen, 0.5f, 1, Mix.Kind.VIEW, 0));
        for (int t = 1; t < 100; t++) mix.at(t);
        Mix.Blast later = mix.blast(100);
        later.add(new Mix.Layer(flat(0.5, 60), 1, 1));
        mix.at(101);
        assertEquals(0, db(later.heard() / 0.5), 0.2, "the quiet chosen recording holds nothing");
    }

    /**
     * A blast alone is never lifted while it can be heard: a rumble plateau 10 dB under a peak 10 dB over the ceiling
     * (a cruise missile at 5 m, a 2.4 t bomb at 3 m) plays 10 dB under the hit for as long as it lasts, then drops
     * under the background; the window rises only there.
     */
    @Test
    void aLoneTailIsNeverLifted() {
        float[] e = new float[200];
        java.util.Arrays.fill(e, 0, 5, (float) (10 * Mix.CEILING));
        java.util.Arrays.fill(e, 5, 150, (float) (1 * Mix.CEILING));
        java.util.Arrays.fill(e, 150, 200, (float) (0.5 * Mix.FLOOR * Mix.CEILING));
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(e, 1, 1));
        mix.at(2);
        assertEquals(1, b.heard(), 1e-6, "the hit at the ceiling");
        for (int t = 6; t < 150; t++) {
            mix.at(t);
            assertEquals(0.1, b.heard(), 1e-6, "tick " + t + ": the plateau stays 10 dB under the hit");
        }
        for (int t = 150; t < 200; t++) {
            mix.at(t);
            assertTrue(b.heard() <= Mix.FLOOR, "tick " + t + ": lifted only under the background");
        }
    }

    /**
     * Loud blasts ending one per tick (the end of a barrage): each lowers the window top, and the window keeps rising
     * at its rate from where it is, not restarting.
     */
    @Test
    void staggeredEndsKeepTheReleaseGoing() {
        Mix mix = new Mix();
        mix.at(0);
        for (int i = 0; i < 20; i++) mix.blast(0).add(new Mix.Layer(flat(4, 20 + i), 1, 1));
        Mix.Blast quiet = mix.blast(0);
        quiet.add(new Mix.Layer(flat(0.5, 200), 1, 1));
        double last = 0;
        for (int t = 1; t < 120; t++) {
            mix.at(t);
            double gain = mix.gain(), step = last > 0 ? db(gain / last) : 0;
            assertTrue(mix.heard() <= 1 + 1e-9, "tick " + t);
            if (t > 20) assertTrue(step >= -1e-9 && step <= Mix.RELEASE + 1e-9, "tick " + t + ": " + step + " dB");
            if (t > 20 && t < 60) assertTrue(step > 0.05, "tick " + t + ": the release goes on, " + step + " dB");
            last = gain;
        }
        assertEquals(0.5, quiet.heard(), 1e-6);
    }

    /** An echo joining its blast after the direct sound ended holds only what it plays, not the past peak. */
    @Test
    void rejoiningEchoDoesNotHoldItsPastPeak() {
        Mix mix = new Mix();
        Mix.Blast a = mix.blast(0), b = mix.blast(0);
        a.add(new Mix.Layer(flat(4, 20), 1, 1));
        b.add(new Mix.Layer(flat(0.5, 200), 1, 1));
        for (int t = 1; t <= 80; t++) mix.at(t);
        double before = b.heard();
        assertEquals(0.5, before, 1e-6);
        a.add(Mix.Layer.own(flat(0.05, 20), flat(0.05, 20), 1, 80));
        mix.at(81);
        assertEquals(0, db(b.heard() / before), 0.05, "only the echo's own share");
    }

    /** The sum of shares is L·(Σp²)^½ and not higher than the ceiling, the ratio of shares is the square of the power ratio (vital difference). */
    @Test
    void shareKeepsLifeRatiosAndTheSumUnderTheCeiling() {
        Random r = new Random(25_10_2026L);
        for (int trial = 0; trial < 200; trial++) {
            Mix mix = new Mix();
            int n = 1 + r.nextInt(60);
            List<Mix.Blast> all = new ArrayList<>();
            double sq = 0;
            for (int i = 0; i < n; i++) {
                Mix.Blast b = mix.blast(0);
                double p = Math.pow(10, -4 * r.nextDouble()) * (r.nextDouble() < 0.1 ? 3 : 1);
                b.add(new Mix.Layer(flat(p, 40), 1, 1));
                all.add(b);
                sq += p * p;
            }
            mix.at(1);
            double g = Math.min(1, Math.sqrt(sq));
            assertEquals(g, mix.heard(), 1e-6 * g);
            assertTrue(mix.heard() <= 1 + 1e-9);
            Mix.Blast a = all.get(0), b = all.get(all.size() - 1);
            double pa = a.power(1), pb = b.power(1);
            assertEquals(db(pa * pa / (pb * pb)), db(a.heard() / b.heard()), 1e-6);
            for (Mix.Blast x : all) assertTrue(x.factor() <= 1 + 1e-12);
        }
    }

    /**
     * The echo is the layers of its explosion in the mixture: when the direct blow has already subsided, the echo sounds in its own share, and does not go out with it (with the
     *  multiplier from one direct blow from the explosion next to it, it would go to zero); one explosion with an echo in silence - as it is.
     */
    @Test
    void lateEchoKeepsItsOwnShare() {
        Mix mix = new Mix();
        Mix.Blast a = mix.blast(0);
        a.add(new Mix.Layer(flat(0.5, 20), 1, 1));
        a.add(Mix.Layer.own(flat(0.05, 20), flat(0.05, 20), 1, 30));
        mix.at(40);
        assertEquals(1, a.factor(), 1e-12, "one: echo as is");
        assertEquals(0.05, mix.heard(), 1e-6);
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.5, 100), 1, 1));
        mix.at(40);
        // echo 0,05 against neighbor 0,5 - for life difference (0,1)², 20 dB
        assertEquals(20, db(b.heard() / a.heard()), 0.01);
        assertTrue(a.heard() > 0);
        // the delayed layer extends the life of the explosion
        assertEquals(51, a.end - a.start, 1e-9);
    }

    /**
     * Echo tracks that took their sources - layers of their own explosion with their own delay and volume; not taken - no; without the
     *  mixture (the nuke) - nothing.
     */
    @Test
    void echoTracksJoinTheirBlastWhenTheirSourcesTakeThem() {
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.5, 20), 1, 1));
        EchoMix.Track t0 = new EchoMix.Track(0, 30, new short[2205], 0.5f), t1 = new EchoMix.Track(1, 40, new short[2205], 0.5f),
                t2 = new EchoMix.Track(2, 55, new short[2205], 20f);
        EchoMix.Mix done = new EchoMix.Mix(List.of(t0, t1, t2), 2);
        float[][][] env = {{flat(0.1, 20), flat(0.1, 20)}, {flat(0.1, 20), flat(0.1, 20)}, {flat(0.1, 20), flat(0.1, 20)}};
        assertEquals(2, BlastEchoes.queue(done, env, 2, b, (t, gain) -> t != t1));
        List<Mix.Layer> own = b.layers.stream().filter(l -> l.kind() == Mix.Kind.OWN).toList();
        assertEquals(2, own.size());
        assertEquals(30, own.get(0).delay(), 1e-12);
        assertEquals(1, own.get(0).volume(), 1e-6, "direct impact volume × custom");
        assertEquals(55, own.get(1).delay(), 1e-12);
        assertEquals(16, own.get(1).volume(), 1e-6, "no louder than AL_MAX_GAIN its source");
        mix.at(31);
        assertEquals(0.1 * 1 * 1, b.power(31) - 0, 1e-6, "echo sounds through 31 tick");
        assertEquals(3, BlastEchoes.queue(done, env, 2, null, (t, gain) -> true), "no mixture - only voices");
    }

    /** The delay layer is from it; a tick before the beginning - already the first (the voice that leads the frame starts a fraction of a tick earlier). */
    @Test
    void delayedLayerStartsOnTimeAndBlastFollowsTheRealStart() {
        Mix.Layer echo = Mix.Layer.own(flat(0.2, 10), flat(0.2, 10), 1, 30);
        assertEquals(0, echo.power(28.5), 1e-12);
        assertEquals(0.2, echo.power(29.5), 1e-6);
        assertEquals(0.2, echo.power(30), 1e-6);
        assertEquals(0, echo.power(41), 1e-12);
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.3, 10), 1, 1));
        b.late(5);
        // the sound actually started 5 tick later - a mixture from the real beginning
        assertEquals(0, b.power(3), 1e-12);
        assertEquals(0.3, b.power(14), 1e-6);
        assertEquals(0, b.power(16.5), 1e-12);
    }

    /** The energy of the engine voices (the hum along it) is without its own sources and according to the profile of the sounding recording. */
    @Test
    void voicedEnergyIsTheEngineVoicesOnly() {
        Mix mix = new Mix();
        Mix.Blast b = mix.blast(0);
        b.add(new Mix.Layer(flat(0.5, 40), flat(0.2, 10), 1, 1, Mix.Kind.VIEW, 0));
        b.add(new Mix.Layer(flat(0.1, 40), flat(0.1, 40), 1, 1, Mix.Kind.APART, 0));
        b.add(Mix.Layer.own(flat(0.3, 40), flat(0.3, 40), 1, 0));
        assertEquals(0.5 + 0.1 + 0.3, b.power(5), 1e-6);
        assertEquals(0.2 + 0.1, b.voiced(5), 1e-6, "the energy of the angle and the blow to the chest, without the blow to the ear");
        assertEquals(0.1, b.voiced(20), 1e-6, "the recording of the angle ended at 10-th tick - there is no energy, although the ceiling envelope is longer");
    }

    @Test
    void endedBlastLeavesTheMix() {
        Mix mix = new Mix();
        Mix.Blast a = mix.blast(0);
        a.add(new Mix.Layer(flat(2, 20), 1, 1));
        mix.at(10);
        assertTrue(a.factor() < 1);
        // the recording ended: the next explosion sounds as if the first one did not happen
        Mix.Blast b = mix.blast(30);
        b.add(new Mix.Layer(flat(0.5, 20), 1, 1));
        mix.at(31);
        assertEquals(1, b.factor(), 1e-12);
        assertEquals(1, mix.size());
        // tone 2 - recording is half as long
        Mix fast = new Mix();
        Mix.Blast c = fast.blast(0);
        c.add(new Mix.Layer(flat(2, 20), 2, 1));
        Mix.Blast d = fast.blast(11);
        d.add(new Mix.Layer(flat(0.5, 20), 1, 1));
        fast.at(11);
        assertEquals(1, d.factor(), 1e-12);
    }

    /**
     * Scene volley look gate: 40 "Grad" bursts (6,4 kg) with a scatter of 15 blocks around a point in 30 blocks from the viewer,
     *  arrival - for 13 s (as in the run RV1). Recording angles - real files, tone according to Sachs, volume according to pressure
     *  ({@link BlastMix#at}), multiplier of each explosion - once per tick, like the engine. The ceiling is of the bursts' power together: their
     *  K-weighted instantaneous loudness is measured burst by burst and added. Measured on the sum of the waveforms it hung on whether two of them met in phase:
     *  one salvo of six came out over by more than a decibel with the law kept. What the tolerance is for: bursts closer than the window of 400 ms, what has played cannot be taken back.
     */
    @Tag("manual")
    @Test
    void gradSalvoStaysUnderTheCeiling() throws IOException {
        int rate = 44100;
        float[][] near = load("blast_near", 6, rate), mid = load("blast_mid", 6, rate), far = load("blast_far", 6, rate), sub = load("blast_sub", 2, rate);
        float[] eNear = envelope(near, rate), eMid = envelope(mid, rate), eFar = envelope(far, rate), eSub = envelope(sub, rate);
        BlastSource rocket = BlastSource.of(WeaponType.ROCKET, false);
        double pitch = BlastMix.pitch(rocket.chargeKg());
        Random r = new Random(22_10_2026L);
        int blasts = 40, seconds = 18, n = seconds * rate, tickLen = rate / 20;
        double[] at = new double[blasts], dist = new double[blasts];
        for (int i = 0; i < blasts; i++) {
            at[i] = 20 * 13 * r.nextDouble();
            double a = 2 * Math.PI * r.nextDouble(), rr = 15 * Math.sqrt(r.nextDouble());
            dist[i] = Math.hypot(30 + rr * Math.cos(a), rr * Math.sin(a));
        }
        // pairs of bursts in one tick - happen in a salvo
        at[1] = at[0];
        at[3] = at[2] + 0.2;
        java.util.Arrays.sort(at);
        Mix mix = new Mix();
        Mix.Blast[] mb = new Mix.Blast[blasts];
        BlastMix.Layers[] layers = new BlastMix.Layers[blasts];
        double[][] factor = new double[blasts][seconds * 20];
        int next = 0;
        for (int tick = 0; tick < seconds * 20; tick++) {
            while (next < blasts && at[next] <= tick) {
                layers[next] = BlastMix.at(BlastSounds.charge(rocket), dist[next]);
                BlastMix.Layers l = layers[next];
                mb[next] = mix.blast(tick);
                if (l.near() > 0) mb[next].add(new Mix.Layer(eNear, pitch, l.near()));
                if (l.mid() > 0) mb[next].add(new Mix.Layer(eMid, pitch, l.mid()));
                if (l.far() > 0) mb[next].add(new Mix.Layer(eFar, pitch, l.far()));
                if (l.sub() > 0) mb[next].add(new Mix.Layer(eSub, pitch, l.sub(), true));
                next++;
            }
            mix.at(tick);
            for (int i = 0; i < next; i++) factor[i][tick] = mb[i].factor();
        }
        double[] mixed = new double[n], raw = new double[n], mixedPower = new double[n], rawPower = new double[n];
        for (int i = 0; i < blasts; i++) {
            double[] plays = new double[n], alone = new double[n];
            BlastMix.Layers l = layers[i];
            for (int s = (int) Math.round(mb[i].start * tickLen), start = s; s < n; s++) {
                double t = (s - start) * pitch;
                alone[s] = l.near() * sample(near[i % 6], t) + l.mid() * sample(mid[i % 6], t) + l.far() * sample(far[i % 6], t) + l.sub() * sample(sub[i % 2], t);
                plays[s] = factor[i][s / tickLen] * alone[s];
                raw[s] += alone[s];
                mixed[s] += plays[s];
            }
            addPower(rawPower, alone, rate);
            addPower(mixedPower, plays, rate);
        }
        double top = loudest(mixedPower, rate), unmixed = loudest(rawPower, rate);
        System.out.printf("salvo: mixed %.2f LUFS, unmixed %.1f LUFS, peak %.2f, over full scale %d samples (unmixed %d)%n", top, unmixed, peak(mixed),
                over(mixed), over(raw));
        assertTrue(unmixed > Loudness.BLAST_LUFS + 2, "without mixture volley above the ceiling: " + unmixed);
        assertTrue(top <= Loudness.BLAST_LUFS + 1, "volley in the mixture - at the ceiling " + Loudness.BLAST_LUFS + " LUFS: " + top);
        // Two waveforms in phase play over the sum of their powers; not without bound: 1.8 dB over the ceiling is the most of 60 such salvos.
        double waves = momentaryMax(mixed, rate);
        assertTrue(waves <= Loudness.BLAST_LUFS + 2, "the waveforms together: " + waves);
        // At the speakers the louder ear gets a wide source 3.3 dB lower than its file from the front and 2.4 from the side (OpenAL Soft, measured), with the
        // mix's lift: a peak may pass full scale by about a decibel for an instant, which OpenAL Soft's limiter takes. In the game 40 hits in 13 s came to
        // -0.8 and 0 dBFS, two samples of 1.7 million at full scale.
        double ear = peak(mixed) * Loudness.LIFT * Math.pow(10, -2.4 / 20);
        assertTrue(ear < Math.pow(10, 1 / 20.), "peak in the louder ear " + ear);
        assertTrue(over(mixed) * 100 < over(raw), "slices " + over(mixed) + " against " + over(raw) + " without mixture");
    }

    private static double peak(double[] x) {
        double m = 0;
        for (double v : x) m = Math.max(m, Math.abs(v));
        return m;
    }

    private static int over(double[] x) {
        int c = 0;
        for (double v : x) if (Math.abs(v) >= 1) c++;
        return c;
    }

    static double sample(float[] x, double at) {
        if (at < 0) return 0;
        int i = (int) at;
        if (i + 1 >= x.length) return 0;
        double f = at - i;
        return x[i] + (x[i + 1] - x[i]) * f;
    }

    /** Recording options {@code name}_1…_count, all at frequency {@code rate}. */
    static float[][] load(String name, int count, int rate) throws IOException {
        float[][] out = new float[count][];
        for (int i = 0; i < count; i++) {
            // explosions' recordings are the blast library's
            String path = (name.matches("blast_(near|mid|far|sub)") ? "/assets/zentix_effects/sounds/explosion/" + name.substring(6) : "/assets/incoming/sounds/" + name) + "_" + (i + 1) + ".ogg";
            try (InputStream in = MixTest.class.getResourceAsStream(path)) {
                assertNotNull(in, path);
                float[][] pcm = new float[1][];
                assertEquals(rate, Envelope.read(in, pcm), path);
                out[i] = pcm[0];
            }
        }
        return out;
    }

    /** The event envelope is the largest in the options, like {@link Envelopes}. */
    static float[] envelope(float[][] variants, int rate) {
        float[] max = new float[0];
        for (float[] v : variants) max = Envelopes.max(max, Envelope.of(v, rate));
        return max;
    }

    /** Adds the K-weighted square of {@code x}: sounds together by power, as the law of the mix counts them. */
    private static void addPower(double[] sum, double[] x, int rate) {
        double[] y = x.clone();
        Envelope.kWeight(y, rate);
        for (int i = 0; i < y.length; i++) sum[i] += y[i] * y[i];
    }

    private static double momentaryMax(double[] x, int rate) {
        double[] power = new double[x.length];
        addPower(power, x, rate);
        return loudest(power, rate);
    }

    /** Largest instantaneous loudness of a K-weighted square (window 400 ms through 100 ms), LUFS. */
    private static double loudest(double[] power, int rate) {
        double[] c = new double[power.length + 1];
        for (int i = 0; i < power.length; i++) c[i + 1] = c[i] + power[i];
        int w = (int) (0.4 * rate), h = rate / 10;
        double best = 0;
        for (int i = 0; i + w <= power.length; i += h) best = Math.max(best, (c[i + w] - c[i]) / w);
        return Envelope.lufs(best);
    }
}
