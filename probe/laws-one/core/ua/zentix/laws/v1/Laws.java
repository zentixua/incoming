package ua.zentix.laws.v1;

import java.util.function.Consumer;

/**
 * One world's matter. A mod says what it puts there, or what is different there; the engine works out the rest, later than the call: never in it, and not before the next tick.
 * Units: m (a block is one), s, kg, J, N·s, Pa, K. Any thread may call; what is heard and guarded comes on the thread that owns the place.
 */
public interface Laws {
    /** Amounts put into the world. They add up; the order of calls means nothing. */
    Deed give(Gift gift);

    /** A number is another one in a place, or on the matter now in it, while this lasts. Its beginning and its end are both a touch. */
    Deed hold(Rule rule);

    /** The caller has changed blocks in this box by himself, or wants them looked at: what they carried is judged again. */
    Deed touched(Place from, Place to, Cause by);

    /** What is there, after the last finished step. Never waits, never loads. */
    Reading read(Place at);

    /** Told of every change after it is done: "broken", "laid", "turned", "struck", "done". */
    AutoCloseable hear(String what, Consumer<News> ear);

    /** Asked before every change. */
    AutoCloseable guard(Guard guard);

    /** Why the last change here was made: cause, what bore on it and what it could bear. Kept for some minutes. */
    Iterable<News> why(Place at);
}
