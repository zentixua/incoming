package ua.zentix.destruction.law;
import ua.zentix.incoming.nuclear.model.*;
record Nuke(double kt, double high) { public double peak(double r) { return 1000 * BlastModel.KPA_PER_PSI * HobBlast.psi(r, high, kt); } public double impulse(double r) { return peak(r) * HobBlast.positivePhaseSeconds(r, high, kt) / 2; } static double range(double psi, double high, double kt) { return HobBlast.rangeFor(psi, high, kt); } }
