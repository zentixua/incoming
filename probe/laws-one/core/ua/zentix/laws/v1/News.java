package ua.zentix.laws.v1;

/**
 * One change of one block or body: what, where, whose, with its numbers ("push" N·s, "pressure" Pa, "bore", "bears") and names ("was", "now": the game's blocks with their state; "body"; "piece": the same for
 * all that broke off or came down together).
 */
public interface News {
    String what();
    Place at();
    /** The world's tick at which it happened; the news may come later. */
    long tick();
    /** Never null: what nobody caused has the mod "world". */
    Cause cause();
    /** NaN: this news has no such number. */
    double get(String number);
    /** "": no such name. */
    String text(String name);
}
