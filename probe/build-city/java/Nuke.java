package ua.zentix.destruction.law;

import swift.Sweep;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.HobBlast;

/** A nuclear charge's own curve by metres along the ground: today's own model ({@link HobBlast}), the push as {@code WaveLoad} has it, half the peak for the whole phase. The wave runs along the ground (Mach), so its place is on it. */
record Nuke(double kt, double high) implements Sweep.Wave {
    public double peak(double r) { return 1000 * BlastModel.KPA_PER_PSI * HobBlast.psi(r, high, kt); }
    public double impulse(double r) { return peak(r) * HobBlast.positivePhaseSeconds(r, high, kt) / 2; }
    double arrives(double r) { return HobBlast.arrivalSeconds(r, high, kt); }
    static double range(double psi, double high, double kt) { return HobBlast.rangeFor(psi, high, kt); }
}
