package ua.zentix.scene.sound;

import net.minecraft.util.RandomSource;

import java.util.Arrays;

/**
 * Sum of incoherent sources of one sound into {@link #N} loops around the ear (without Minecraft, covered by a unit
 * test): real powers at the ear add and map to game volume once ({@link PowerMix}), direction is cos²/sin² between neighbouring loops (weights sum to 1, like {@link Rumble} and
 * a field of fires), highs are power-weighted means. For a sound many places make at once (pools of burning fuel): a raid has hundreds,
 * engine has 247 channels for everything; one loop per fire exhausted them (a raid of 300: ~150 fire channels and
 * engine refusals every half-second as loops tried restarting).
 * <ul>
 * <li>Loop powers sum at the ear only if their sounds are incoherent for every start difference: each quarter has
 * its own {@code blast.fire} variant — a separate piece of a long fire recording ({@code fire()} in
 * {@code build_sounds.py}), not a shifted copy. One recording in two loops started in the same tick summed by
 * amplitude: a fire between them was 2 dB louder (review R8).</li>
 * <li>Audibility is decided by the sum ({@link #heard}), not each loop: an independently audible fire
 * splits in half between two loops, so a threshold per loop would remove it entirely
 * depending on azimuth (review R9). All loops with a share of the audible sum play ({@link #plays}). The fire's
 * own audibility is at the ear, in the calibrated measure, not file volume (review R11).</li>
 * </ul>
 */
public final class Quarters {
    /** Quarters around the ear (budget: direction precision vs channels; power preserved). */
    public static final int N = 4;

    /** All sources: their real power sums and maps once ({@link PowerMix}); quarters take power shares of it. */
    private final PowerMix mix = new PowerMix();
    /** Quarter weights (power × post-mapping factor², {@link PowerMix#add}) and the same × high fraction. */
    private final double[] power = new double[N], highs = new double[N];

    public void clear() {
        mix.clear();
        Arrays.fill(power, 0);
        Arrays.fill(highs, 0);
    }

    /**
     * Source at {@code azimuth} from ear (atan2(dz, dx)) with A-level {@code level} at the ear over the open path, dBA,
     * post-mapping factor {@code factor} (partial masking {@link Loudness#fade} × a barrier's gain) and high fraction
     * {@code highs}.
     */
    public void add(double azimuth, double level, double factor, double highs) {
        double p = mix.add(level, factor);
        if (!(p > 0)) return;
        double u = (azimuth < 0 ? azimuth + 2 * Math.PI : azimuth) / (2 * Math.PI / N);
        int q0 = (int) Math.floor(u) % N, q1 = (q0 + 1) % N;
        double frac = u - Math.floor(u), c = Math.cos(frac * Math.PI / 2), s = Math.sin(frac * Math.PI / 2);
        put(q0, p * c * c, highs);
        put(q1, p * s * s, highs);
    }

    private void put(int q, double p, double h) {
        power[q] += p;
        highs[q] += p * h;
    }

    /**
     * Loop {@code q} volume (0..1) for a {@code fileLufs} recording under {@code law}: the summed level maps once and the
     * quarter plays its power share. The ceiling holds for all quarters' sum, like the blast mix: a per-loop ceiling
     * would make a fire field between two loops 3 dB louder than on one loop's axis.
     */
    public float volume(int q, Loudness.Law law, double fileLufs) {
        return Loudness.volume(mix.gain(law, power[q]), fileLufs);
    }

    /** High fraction of loop {@code q}: power-weighted mean. */
    public float highs(int q) {
        return power[q] > 0 ? (float) (highs[q] / power[q]) : 1;
    }

    /**
     * Whether sum is audible: contains an audible source. Each source's audibility was decided at ear, in the
     * calibrated measure, before the sum; no file-volume threshold here: remixing changes
     * it and would change audible range (review R11).
     */
    public boolean heard() {
        double sum = 0;
        for (double p : power) sum += p;
        return sum > 0;
    }

    /** Play loop {@code q}: sum audible and quarter has a share, even below threshold. */
    public boolean plays(int q) {
        return power[q] > 0 && heard();
    }

    /**
     * Sound seed with which quarter {@code q}'s loop selects recording variant {@code q} among {@code variants}
     * equally weighted variants (Minecraft selects by sound {@code RandomSource}'s first weighted {@code nextInt}):
     * quarters use different variants while enough exist. Seeds scattered across all {@code long}:
     * {@code LegacyRandomSource}'s first value is nearly identical for small seeds, and among seeds 0–4095,
     * {@code nextInt(4)} gives neither 0 nor 1 — three of four loops played one file.
     */
    public static long seed(int variants, int q) {
        int n = Math.max(1, variants);
        for (long i = 0; i < 4096; i++) {
            long seed = i * 0x9E3779B97F4A7C15L;
            if (RandomSource.create(seed).nextInt(n) == q % n) return seed;
        }
        throw new IllegalStateException("no seed picks variant " + q % n + " of " + n);
    }

    /** Loop {@code q} direction from ear: azimuth atan2(dz, dx). */
    public static double azimuth(int q) {
        return 2 * Math.PI * q / N;
    }
}
