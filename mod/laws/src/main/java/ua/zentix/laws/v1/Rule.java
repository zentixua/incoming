package ua.zentix.laws.v1;

/**
 * "Here this number is another": what holds in a ball is (the world's own + all additions) x all factors, of every rule there. So their order means nothing. Endless unless said. It covers the blocks whose middles lie in the ball, or the one its middle is in, and the creatures there but those its cause spares.
 */
public interface Rule {
    static Rule at(Place middle, double radius, Cause by) { return Values.rule(middle, radius, by); }
    /** "density", "bears" or one of "pull", "crush", "shear"; "bears/iron": of one substance only; "weight"; "air": how dense the open air is, its pressure and oxygen with it; a room that is shut keeps its own. */
    Rule times(String quantity, double factor);
    /** "weight" m/s2, "ground" m/s2, the strongest of its shaking, to and fro, "wind" m/s: the air there is driven to it, presses on what stands in its way and takes along what is loose; where walls shut it in it is still. All along the axes of the place's frame. */
    Rule plus(String quantity, double x, double y, double z);
    /** On the matter that is there when the rule first comes to it, and goes with it (a creature is followed by its frame instead); else it belongs to the place. */
    Rule sticks();
    Rule over(double seconds);
}
