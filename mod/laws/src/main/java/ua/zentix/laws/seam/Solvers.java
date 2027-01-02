package ua.zentix.laws.seam;

/** The one place where it is said who answers what. {@code solvers.front(mine)} is the same with that one exchanged. */
public record Solvers(Facts facts, Front front, Air air, Heat heat, Solid solid, Motion motion, Struck struck) {
    public Solvers front(Front f) { return new Solvers(facts, f, air, heat, solid, motion, struck); }
    public Solvers air(Air a) { return new Solvers(facts, front, a, heat, solid, motion, struck); }
    public Solvers heat(Heat h) { return new Solvers(facts, front, air, h, solid, motion, struck); }
    public Solvers solid(Solid s) { return new Solvers(facts, front, air, heat, s, motion, struck); }
    public Solvers motion(Motion m) { return new Solvers(facts, front, air, heat, solid, m, struck); }
    public Solvers struck(Struck s) { return new Solvers(facts, front, air, heat, solid, motion, s); }
}
