package ua.zentix.laws.v1;

/** Amounts, put evenly into the blocks whose middles lie in a ball, or the one its middle is in. All of it lands there, once. Unchangeable: every call returns another. */
public interface Gift {
    static Gift at(Place middle, double radius, Cause by) { return Values.gift(middle, radius, by); }
    /** kg of a substance, loose: gas into the air (where there is none, into the nearest its open faces join, else it waits in the matter until that opens), all else falls and lies. One that bursts goes off as it is put; powder that is to lie there is a substance that becomes it when lit. A lump (iron, stone) stays one thing, starts at the middle and flies as one; dust, gas and what runs is spread. Below 0 takes what is loose there, at most what there is, and counts as nothing put; blocks are never dug by it. */
    Gift put(String substance, double kg);
    /** J, into the air and the matter there; below 0 cools. Said without a time it comes at once and is a blast: to warm a thing, say {@link #over}. A few joules at once are only a sound, for a sound is pressure that arrives. It is spread over whole blocks: a small flame of few watts warms a block of air by next to nothing and lights nothing by this. */
    Gift heat(double joules);
    /** J that go out to all sides by sight and stop at what they meet, which they warm and may light; not below 0. What is seen by it is the game's. */
    Gift light(double joules);
    /** N·s along the axes of the place's frame: on what is put here; with nothing put, on all matter and bodies there, a total that they share by the face they turn to it. What is loose flies and hits what it meets by its weight and speed, what is joined bears it. Given for each second it is a force in N. */
    Gift push(double x, double y, double z);
    /** Amounts are totals over so many seconds; 0, unless said: at once. Of over and steady the last said holds. */
    Gift over(double seconds);
    /** Amounts are for each second, until it is ended: heat in W, push in N, kg a second. Land of the world itself that was away is given them for all that time; a frame that was away, and a gift asleep after a start, is not. */
    Gift steady();
}
