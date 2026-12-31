package ua.zentix.laws.v1;

/** "Here this number is another": weight, wind, the ground's shaking, the density or strength of matter. Many rules over one place: factors multiply, additions add, so their order means nothing. */
public interface Rule {
    static Rule at(Place middle, double radius, Cause by) { return Values.rule(middle, radius, by); }
    Rule times(String quantity, double factor);
    Rule plus(String quantity, double x, double y, double z);
    /** Stays on the matter that is there now and goes with it. */
    Rule sticks();
    Rule over(double seconds);
}
