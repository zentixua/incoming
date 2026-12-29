package ua.zentix.incoming.nuclear.model;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.sound.Exposure;

/**
 * Hearing after blast: temporary threshold shift (TTS), recovery, eardrum rupture.
 * <ul>
 * <li>Ear damage depends on energy in the audible band, not peak pressure. A distant blast's energy is almost entirely
 * infrasound; audible energy comes from the front: a pressure step p (rise in fractions of a millisecond,
 * {@link ua.zentix.base.api.sound.BlastPulse}). A-weighted step energy (IEC 61672) is peak minus {@link #STEP_A} dB, independent of
 * phase duration (above 50 ms): LAE = L_peak − 38.7 dB. Aircraft sonic booms up to 144 lb/ft² (~1 psi) caused no human
 * hearing damage (DTIC AD0680800, NASA reviews); the threshold is there too: daily noise dose 85 dBA for 8 h
 * (ISO 1999, NIOSH), LAE 129.6 dB — a front of ~0.75 psi. The 140 dB peak limit (CHABA, NIOSH) applies to gunshots,
 * whose energy is entirely audible, not to a long blast.</li>
 * <li>One law for any blast: audible energy is the A-energy of the wave at the ear, a Friedlander pulse with peak p and
 * positive phase t₊ ({@link Exposure#of}). For a distant nuclear wave (seconds-long phase), the spectrum
 * above 100 Hz is the step spectrum, exactly “peak − 38.7 dB” ({@link #exposure(double)} — limit as t₊ → ∞; at 0.2 s phase,
 * difference below 0.01 dB). A conventional blast's phase is milliseconds: the whole wave is audible, with less energy
 * than a step of equal peak (50 kg at 100 m — by 0.2 dB; 3 kg at 1 km — by 7 dB). Same threshold: equal energy,
 * 85 dBA for 8 h. The 140 dB peak limit (CHABA, NIOSH) allows a hundred shots daily, rather than defining threshold shift
 * from one blast: Shahed shift onset (LAE 129.6 dB) is at ~75 m, peak ~168 dB.</li>
 * <li>High-frequency shift (4 kHz) after 2 minutes: zero at threshold to {@link #TRAUMA_SHIFT} dB at eardrum rupture
 * threshold (5 psi — acoustic trauma), linear in energy dB between (~3 dB shift per dB). Approximation: little TTS data
 * for one long blast; anchors are threshold and trauma. At low frequencies (up to 1 kHz), impulse causes less shift —
 * {@link #LOW_SHARE} of the high-frequency shift (approximation from the 4 kHz “notch” shape).</li>
 * <li>Recovery is linear in log time from 2 minutes (Ward 1960): shifts up to 40 dB recover in 16 hours; larger ones take
 * longer, doubling per extra 10 dB (approximation: such shifts often leave permanent loss in humans, absent in the game).
 * Before 2 minutes, shift is greater — the same line, from 12 s.</li>
 * <li>Eardrum rupture follows a lognormal law: 1 % at 5 psi, 50 % at 15 psi (DTIC; Glasstone &amp; Dolan, table 12.38),
 * 99 % at 45 psi. Rupture causes conductive loss {@link #RUPTURE_LOW}/{@link #RUPTURE_HIGH} dB at low/high frequencies
 * (medium perforation, Mehta et al. 2006); perforation heals in 4–8 weeks.</li>
 * <li>Less muffling than threshold shift: cochlear threshold shift barely affects loud sounds (recruitment — loudness
 * catches normal by {@link #DISCOMFORT} dB), so game sound (~{@link #LEVEL} dB) is quieter by {@link #loudnessLoss}, not
 * the full shift; conductive loss attenuates everything by its full amount.</li>
 * <li>Ringing (temporary tinnitus) is a faint tone just above the shifted threshold: after intense sound, normal-hearing
 * listeners match it at about {@link #TINNITUS_SL} dB sensation level (transient tinnitus after intense low-frequency
 * sound, 28 of 28 normal-hearing subjects; post-exposure matches correlate with the shift). The match is the loudness
 * to the damaged ear; the player's own ears hear it through the same recruitment as game sound, so it stands
 * {@link #ringing} below game sound: 20 dB under it at most, otherwise heard only in quiet, as any louder world sound
 * masks it. Presentation, not physical: it lasts only the acute phase after a close blast, fading by
 * {@link #RING_FADE_S} seconds per neper ({@link #ringingAfter}); real transient tinnitus lasts minutes to hours, which a
 * steady tone in the player's headphones turns into a torment, not a cue. It rises a second or two after the blast, out of the
 * dullness, and is played up to that ceiling from 5 psi on ({@link #ringPlayed}).</li>
 * <li>What the player hears of the shift: a blocked ear for the first half a minute, then a mild dullness for as long as the
 * shift lasts ({@link BlockedEar}, presentation).</li>
 * </ul>
 */
public final class HearingModel {
    /** A-weighted step energy relative to peak, dB: 10·lg(2∫A²(f)/(2πf)² df), s. */
    public static final double STEP_A = -38.74;
    /** Audible front energy at threshold-shift onset, dB·s (85 dBA for 8 hours). */
    public static final double ONSET_EXPOSURE = 85 + 10 * Math.log10(8 * 3600);
    /** High-frequency shift at 5 psi, dB. */
    static final double TRAUMA_SHIFT = 50;
    /** Eardrum rupture threshold pressure, kPa (5 psi). */
    public static final double RUPTURE_ONSET_KPA = BlastModel.kpa(5);
    /** Low-frequency fraction of high-frequency shift. */
    static final double LOW_SHARE = 1 / 3.0;
    /** Hour when the recovery line starts (2 minutes); blasts within this many hours form one dose ({@link Ear}). */
    public static final double FIRST_HOURS = 2 / 60.0;
    /** Recovery: hours for a shift up to {@code SLOW_FROM} dB to resolve. */
    static final double FULL_HOURS = 16, SLOW_FROM = 40;
    /** Eardrums: median, psi; 1 % at 5 psi (z = −2.326). */
    static final double RUPTURE_MEDIAN_PSI = 15, RUPTURE_SIGMA = Math.log(3) / 2.326;
    /** Conductive rupture loss, dB: lows and highs. */
    static final double RUPTURE_LOW = 25, RUPTURE_HIGH = 15;
    /** Perforation healing: day when loss starts fading and day when it is gone. */
    static final double HEAL_FROM_DAYS = 28, HEAL_DAYS = 56;
    /** Game sound loudness and discomfort threshold, dB: recruitment between them. */
    static final double LEVEL = 70, DISCOMFORT = 100;
    /** Ringing sensation level above the shifted threshold, dB (matched temporary tinnitus, normal hearing). */
    static final double TINNITUS_SL = 15;
    /**
     * presentation: ringing fades by e every this many seconds of client ticks (20 a second, so real time while the game runs) after the last close blast (not physical): a cap-level
     * ring is gone in about half a minute, a Shahed's at 30 blocks in a few seconds.
     */
    public static final double RING_FADE_S = 10;
    /** presentation: the ring rises out of the dullness between these seconds after the blast, not with its bang. */
    static final double RING_FROM_S = 0.6, RING_FULL_S = 2.8;
    /** Loudest the ring is played, dB to game sound: where the law of {@link #ringing} is capped. */
    static final double RING_TOP_DB = -20;
    /**
     * Ringing below this amplitude ratio to game sound is not played (est.): 10 dB under a quiet rural night
     * ({@link Exposure#QUIET_NIGHT_A}), so −50 dB under game sound at {@link #LEVEL}; any game background masks a tone that faint.
     */
    public static final double RING_QUIET = Math.pow(10, (Exposure.QUIET_NIGHT_A - 10 - LEVEL) / 20);

    private HearingModel() {
    }

    /** How far a charge of {@code tntKg} kg on the ground is heard on a quiet night, m ({@link Exposure#audible}). */
    public static double audibleRangeM(double tntKg) {
        return Exposure.audible(Shock.GROUND * tntKg);
    }

    /** Audible energy of a charge on the ground {@code metres} away, dB·s ({@link Exposure#ofCharge}). */
    public static double blastExposureAt(double tntKg, double metres) {
        return Exposure.ofCharge(Shock.GROUND * tntKg, metres);
    }

    /**
     * Audible front energy of a long wave with peak {@code pa} Pa, dB·s (LAE): {@link Exposure#of} limit
     * when positive phase is much longer than audible timescales (t₊ → ∞) — a step.
     */
    public static double exposure(double pa) {
        return 20 * Math.log10(Math.max(pa, 1e-9) / Exposure.REFERENCE_PA) + STEP_A;
    }

    /** High-frequency threshold shift after 2 minutes, dB, by audible front energy {@code exposure}, dB·s. */
    public static double shift(double exposure) {
        double trauma = exposure(1000 * RUPTURE_ONSET_KPA);
        return Math.max(0, TRAUMA_SHIFT * (exposure - ONSET_EXPOSURE) / (trauma - ONSET_EXPOSURE));
    }

    /** Low-frequency shift for high-frequency shift {@code high}, dB. */
    public static double low(double high) {
        return LOW_SHARE * high;
    }

    /** Hours for shift {@code first} (at 2 minutes), dB, to resolve. */
    public static double recoveryHours(double first) {
        return FULL_HOURS * Math.pow(2, Math.max(0, first - SLOW_FROM) / 10);
    }

    /** Shift {@code hours} hours after the blast, dB; {@code first} is the shift at 2 minutes. */
    public static double shiftAfter(double first, double hours) {
        if (first <= 0) return 0;
        double end = recoveryHours(first), t = Math.max(hours, 0.1 * FIRST_HOURS);
        if (t >= end) return 0;
        return first * (1 - Math.log10(t / FIRST_HOURS) / Math.log10(end / FIRST_HOURS));
    }

    /** Eardrum rupture probability at pressure {@code kpa} kPa. */
    public static double ruptureProbability(double kpa) {
        double psi = BlastModel.psi(kpa);
        if (psi <= 0) return 0;
        return normal(Math.log(psi / RUPTURE_MEDIAN_PSI) / RUPTURE_SIGMA);
    }

    /** Conductive loss from ruptured eardrums after {@code days} days, dB: highs or lows. */
    public static double rupturedLoss(boolean high, double days) {
        double t = Math.max(0, Math.min(1, (days - HEAL_FROM_DAYS) / (HEAL_DAYS - HEAL_FROM_DAYS)));
        return (high ? RUPTURE_HIGH : RUPTURE_LOW) * (1 - t * t * (3 - 2 * t));
    }

    /**
     * How much quieter game sound is with cochlear threshold shift {@code shift}, dB: loudness rises from the shifted
     * threshold, catching normal at {@link #DISCOMFORT} dB (recruitment, linear in dB — approximation).
     */
    public static double loudnessLoss(double shift) {
        double s = Math.max(0, Math.min(shift, LEVEL));
        return (DISCOMFORT - LEVEL) * s / (DISCOMFORT - s);
    }

    /**
     * Ringing loudness relative to game sound ({@link #LEVEL} dB), amplitude ratio: the tone stands {@link #TINNITUS_SL} dB
     * above the high-frequency threshold shifted by {@code shift} dB, heard through the recruitment of
     * {@link #loudnessLoss} (loudness from the shifted threshold catches normal at {@link #DISCOMFORT} dB, shift capped at
     * {@link #LEVEL} as there); 0 — no shift. A 30 dB shift rings at −49 dB under game sound, 50 dB at −40 dB, from 70 dB
     * at −20 dB.
     */
    public static double ringing(double shift) {
        if (!(shift > 0)) return 0;
        double s = Math.min(shift, LEVEL);
        return Math.pow(10, (DISCOMFORT * TINNITUS_SL / (DISCOMFORT - s) - LEVEL) / 20);
    }

    /**
     * The ring as played: rings exactly where {@link #ringing} does, but reaches its ceiling at the trauma threshold already.
     * presentation: by the law it stood 40 dB under game sound there, 70 dB under full scale, and nobody heard it; now the world
     * round it is dulled for these seconds ({@link BlockedEar}), and a tone at the ceiling is still under a quiet day's ambience.
     */
    public static double ringPlayed(double shift) {
        double law = ringing(shift);
        if (law < RING_QUIET) return 0;
        double quiet = 20 * Math.log10(RING_QUIET);
        // where the law starts to ring: 100 * 15 / (100 - s) = 70 + quiet
        double from = DISCOMFORT - DISCOMFORT * TINNITUS_SL / (LEVEL + quiet);
        double db = Math.min(RING_TOP_DB, quiet + (RING_TOP_DB - quiet) * (shift - from) / (TRAUMA_SHIFT - from));
        return Math.max(law, Math.pow(10, db / 20));
    }

    /**
     * Ringing {@code seconds} seconds (client ticks / 20) after the last close blast with shift {@code shift} dB, amplitude ratio to game
     * sound ({@link #ringPlayed} rising over {@link #RING_FULL_S} s and fading by {@link #RING_FADE_S}); 0 before it starts and once below {@link #RING_QUIET}.
     */
    public static double ringingAfter(double shift, double seconds) {
        return ringingAfter(shift, seconds, seconds);
    }

    /** As above for an ear that began to ring {@code risen} seconds ago, before this blast. */
    private static double ringingAfter(double shift, double seconds, double risen) {
        double r = ringPlayed(shift) * Math.exp(-Math.max(0, seconds) / RING_FADE_S);
        if (r < RING_QUIET) return 0;
        double up = Math.max(0, Math.min(1, (risen - RING_FROM_S) / (RING_FULL_S - RING_FROM_S)));
        return r * up * up * (3 - 2 * up);
    }

    /** Whether a blast that alone gives shift {@code shift} dB is close enough to make the ears ring. */
    public static boolean rings(double shift) {
        return ringing(shift) >= RING_QUIET;
    }

    /**
     * The ear's ringing clock, client ticks since the last close blast ({@link #rings} by that blast's own shift): a far
     * blast adds to the dose, not a ring. Ticks, not the wall clock: a client stall at the blast would spend a wall-clock
     * ring before it is heard.
     */
    public static final class Ring {
        private long ticks = -1;
        /** Ticks since it began to rise: a blast into a ringing ear renews the ring without a gap in it. */
        private long risen;

        /** A blast with audible front energy {@code exposure}, dB·s, reached the ear. */
        public void blast(double exposure) {
            if (!rings(shift(exposure))) return;
            if (ticks < 0) risen = 0;
            ticks = 0;
        }

        /** One client tick with the ear's current shift {@code shift} dB: the ringing now ({@link #ringingAfter}). */
        public double tick(double shift) {
            if (ticks < 0) return 0;
            double up = risen++ / 20.0, r = ringingAfter(shift, ticks++ / 20.0, up);
            if (r <= 0 && up > RING_FROM_S) ticks = -1;
            return r;
        }

        public void clear() {
            ticks = -1;
        }
    }

    /** Standard normal cumulative distribution (Abramowitz–Stegun 26.2.17, error up to 7.5·10⁻⁸). */
    static double normal(double z) {
        double t = 1 / (1 + 0.2316419 * Math.abs(z));
        double poly = t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
        double tail = Math.exp(-z * z / 2) / Math.sqrt(2 * Math.PI) * poly;
        return z >= 0 ? 1 - tail : tail;
    }

    /**
     * Blasts at one ear. Blasts within 2 minutes of event time ({@link #FIRST_HOURS} hours: real time plus jumps nobody was
     * awake for, the motion age M of {@code docs/design/time.md} §8.3 rule 1) form one dose: energies add (equal energy,
     * ISO 1999), shift from the sum and latest blast. Afterward each dose has its own recovery line on the ear's recovery
     * clock, and shift is their maximum: a second dose over an unresolved shift neither shortens nor adds to it
     * (approximation: no data on summing shifts from separate doses).
     */
    public static final class Ear {
        /** Maximum retained doses: discard the one with the smallest current shift. */
        public static final int MOST = 16;
        /** Dose: energy, dB·s, recovery-clock hour and event-time hour of its last blast. */
        private final List<double[]> doses = new ArrayList<>();

        /**
         * Blast with audible front energy {@code exposure}, dB·s, at recovery-clock {@code hour} and event-time {@code event}
         * hours.
         */
        public void blast(double exposure, double hour, double event) {
            double e = exposure;
            for (Iterator<double[]> it = doses.iterator(); it.hasNext(); ) {
                double[] d = it.next();
                if (event - d[2] > FIRST_HOURS) continue;
                e = 10 * Math.log10(Math.pow(10, e / 10) + Math.pow(10, d[0] / 10));
                it.remove();
            }
            doses.add(new double[]{e, hour, event});
            if (doses.size() > MOST) {
                double[] least = doses.get(0);
                for (double[] d : doses) if (shiftAfter(HearingModel.shift(d[0]), hour - d[1]) < shiftAfter(HearingModel.shift(least[0]), hour - least[1])) least = d;
                doses.remove(least);
            }
        }

        /**
         * High-frequency shift at recovery-clock {@code hour}, dB; resolved doses are removed (except those still able to
         * combine with a new blast: event time {@code event} within {@link #FIRST_HOURS} of theirs).
         */
        public double shift(double hour, double event) {
            double most = 0;
            for (Iterator<double[]> it = doses.iterator(); it.hasNext(); ) {
                double[] d = it.next();
                double s = shiftAfter(HearingModel.shift(d[0]), hour - d[1]);
                if (s <= 0 && event - d[2] > FIRST_HOURS) it.remove();
                else most = Math.max(most, s);
            }
            return most;
        }

        /** Whether any doses remain. */
        public boolean any() {
            return !doses.isEmpty();
        }

        public void clear() {
            doses.clear();
        }

        /** The doses as a flat list (energy, hour, event; for saving across a relog). */
        public List<Double> save() {
            List<Double> flat = new ArrayList<>(doses.size() * 3);
            for (double[] d : doses) for (double v : d) flat.add(v);
            return flat;
        }

        /** Doses from {@link #save}: at most {@link #MOST}, finite values only. */
        public void restore(List<Double> flat) {
            doses.clear();
            for (int i = 0; i + 2 < flat.size() && doses.size() < MOST; i += 3) {
                double[] d = {flat.get(i), flat.get(i + 1), flat.get(i + 2)};
                if (Double.isFinite(d[0]) && Double.isFinite(d[1]) && Double.isFinite(d[2])) doses.add(d);
            }
        }
    }
}
