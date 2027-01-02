package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Solid;
import ua.zentix.laws.seam.Solvers;

/** All stand-ins at once; whoever has a real one says {@code Plain.with(facts).front(it)}. */
public final class Plain {
    private Plain() {}
    public static Solvers with(Facts facts) { Solid s = new PlainSolid(); return new Solvers(facts, new PlainFront(), new PlainAir(), new PlainHeat(), s, new PlainMotion(), new PlainStruck(s)); }
}
