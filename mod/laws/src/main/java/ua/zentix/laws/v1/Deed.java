package ua.zentix.laws.v1;

import java.util.UUID;

/** Something given that goes on, or is over. Saved with the world; found again by {@link Laws#deeds}. On a frame that is gone it ends by itself; on one that is not in memory or in another world it waits, and nothing is given or owed for that time. */
public interface Deed {
    /** Its own, never shared. */
    UUID id();
    Cause cause();
    /** What has really been moved so far: kg of a substance by its name, "heat" J, "work" J that a rule did; net, below 0 when more was taken than given, 0 for what it did not touch. A gift that takes may get less than it asked. */
    double moved(String what);
    /** From the next tick on so: a flame that moves, a wind that turns. New amounts and seconds count from the change; what was given before stays given, and so does the first cause. A rule that sticks keeps to the matter it stuck to: only its numbers change. On a deed that is over it does nothing. Of two in one tick the later call holds: change a deed from one thread. A gift cannot become a rule. */
    void change(Gift gift);
    void change(Rule rule);
    /** No more is given; what was given lives on. */
    void end();
}
