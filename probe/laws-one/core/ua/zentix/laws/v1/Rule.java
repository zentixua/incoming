package ua.zentix.laws.v1;

/**
 * "Here this number is another": what holds in a ball is (the world's own + all additions) x all factors, of every rule there. So their order means nothing. Endless unless said. It covers the blocks whose middles lie in the ball, or the one its middle is in, and the creatures there but those its cause spares.
 */
public interface Rule {
    static Rule at(Place middle, double radius, Cause by) { return Values.rule(middle, radius, by); }
    /** "density", "bears" or one of "pull", "crush", "shear"; "bears/iron": of one substance only; "weight"; "air": how dense the open air is, its pressure and oxygen with it. */
    Rule times(String quantity, double factor);
    /** "weight" m/s2, "ground" m/s2 of its shaking now, "wind" m/s, along the axes of the place's frame. */
    Rule plus(String quantity, double x, double y, double z);
    /** On the matter that is there when the rule first comes to it, and goes with it (a creature is followed by its frame instead); else it belongs to the place. */
    Rule sticks();
    Rule over(double seconds);
}
