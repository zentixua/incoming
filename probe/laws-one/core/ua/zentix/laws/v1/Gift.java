package ua.zentix.laws.v1;

/** Amounts, spread over a ball and a time. Unchangeable: every call returns another. */
public interface Gift {
    static Gift at(Place middle, double radius, Cause by) { return Values.gift(middle, radius, by); }
    /** kg of a substance, by its name; below 0 takes away, at most what is there. A substance that bursts gives its own heat. */
    Gift put(String substance, double kg);
    /** J that come with matter; below 0 cools. */
    Gift heat(double joules);
    /** J that go by sight and stop at what they meet. */
    Gift light(double joules);
    /** N·s, on what is put here and else on what is there. */
    Gift push(double x, double y, double z);
    /** Amounts are totals over so many seconds; 0: at once; infinite: the amounts are for each second, until it ends. */
    Gift over(double seconds);
    /** Comes out of this body and spares it. */
    Gift from(java.util.UUID body);
}
