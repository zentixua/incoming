package ua.zentix.laws.v1;

import java.util.UUID;

/** Something given that goes on, or is over. Saved with the world; found again by {@link Laws#deeds}. On a frame that is gone it ends by itself; on one that is not in memory it waits. */
public interface Deed {
    /** Its own, never shared. */
    UUID id();
    Cause cause();
    /** What has really been moved so far: kg of a substance by its name, "heat" J, "work" J that a rule did. A gift that takes may get less than it asked. */
    double moved(String what);
    /** From the next tick on so: a flame that moves, a wind that turns. Time already gone by stays, and so does its first cause. Of two in one tick the later call holds: change a deed from one thread. A gift cannot become a rule. */
    void change(Gift gift);
    void change(Rule rule);
    /** No more is given; what was given lives on. */
    void end();
}
