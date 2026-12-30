package ua.zentix.base.api.sound;

/**
 * Unweighted, normalized source octave spectrum (63 Hz–8 kHz, {@link Propagation#OCTAVES}): total power 0 dB.
 * A source of power L<sub>W</sub> emits level L<sub>W</sub> + {@link #z}(b) in octave b.
 * Those of recordings are measured from the files ({@code tools/build_sounds.py}).
 */
public final class Spectrum {
    private final double[] bands = new double[Propagation.BANDS];
    private final double aWeighting;

    private Spectrum(double[] relative) {
        if (relative.length != Propagation.BANDS) throw new IllegalArgumentException("octaves " + relative.length);
        double sum = 0, a = 0;
        for (double b : relative) sum += Math.pow(10, b / 10);
        double norm = 10 * Math.log10(sum);
        for (int b = 0; b < bands.length; b++) {
            bands[b] = relative[b] - norm;
            a += Math.pow(10, (bands[b] + Propagation.A_WEIGHT[b]) / 10);
        }
        aWeighting = 10 * Math.log10(a);
    }

    /** Spectrum from octave levels (any common offset): normalizes itself. */
    public static Spectrum of(double... relative) {
        return new Spectrum(relative);
    }

    /** Octave b level relative to total, dB. */
    public double z(int b) {
        return bands[b];
    }

    /** A-weighted power level relative to unweighted level, dB (negative for low-frequency spectra). */
    public double aWeighting() {
        return aWeighting;
    }
}
