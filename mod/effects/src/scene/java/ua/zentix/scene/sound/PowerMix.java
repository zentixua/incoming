package ua.zentix.scene.sound;

/**
 * Several incoherent sources played as one bus (without Minecraft, covered by a unit test): their real power at the
 * ear sums first, the sum maps to game gain once ({@link Loudness.Law#map}), and each source takes its power share of
 * it, as the blast mix does ({@code Mix}). Mapped one by one, the game powers would add instead: N equal sources
 * 10·lg N dB louder, though the law hears only its fraction ({@link Loudness.Law#slope}) of that rise.
 * <p>
 * A source enters with its A-level at the ear over the open path and a factor applied after the mapping
 * ({@code factor}: partial masking {@link Loudness#fade}, a barrier's gain, a recording's share of its part). The sum
 * weighs the factors by power: one source plays exactly as the law maps it alone, {@code map(L)·factor}.
 */
public final class PowerMix {
    /** Σ open-path power (relative units, 10<sup>L/10</sup>) and Σ the same × factor². */
    private double power, weighted;

    public void clear() {
        power = 0;
        weighted = 0;
    }

    /**
     * Source with ear A-level {@code level}, dBA, and post-mapping factor {@code factor}: returns its weight (power ×
     * factor²) to read its share with ({@link #gain(Loudness.Law, double)}).
     */
    public double add(double level, double factor) {
        if (!(level > Double.NEGATIVE_INFINITY)) return 0;
        double p = Math.pow(10, level / 10);
        power += p;
        double w = p * factor * factor;
        weighted += w;
        return w;
    }

    /** Summed open-path A-level, dBA ({@link Double#NEGATIVE_INFINITY} — empty). */
    public double level() {
        return power > 0 ? 10 * Math.log10(power) : Double.NEGATIVE_INFINITY;
    }

    /** Game gain of the whole bus under {@code law}, relative to {@link Loudness#ENGINE_LUFS}: at most its ceiling. */
    public double gain(Loudness.Law law) {
        return gain(law, weighted);
    }

    /** Game gain of a member of weight {@code w} ({@link #add}) under {@code law}: its power share of the bus. */
    public double gain(Loudness.Law law, double w) {
        return power > 0 && w > 0 ? law.map(level()) * Math.sqrt(w / power) : 0;
    }
}
