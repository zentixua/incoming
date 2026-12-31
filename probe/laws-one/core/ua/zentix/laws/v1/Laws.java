package ua.zentix.laws.v1;

import java.util.List;
import java.util.function.Consumer;

/**
 * One world's matter. A mod says what it puts there, or what is different there; the engine works out the rest, later than the call: never in it, and not before the next tick.
 * Units: m (a block is one), s, kg, J, N·s, Pa, K. Any thread may call; what is heard and guarded comes on the thread that owns the place. Ears and guards live until the world closes.
 */
public interface Laws {
    /** Amounts put into the world. They add up; the order of calls means nothing. Throws at once at a word nobody knows. */
    Deed give(Gift gift);

    /** A number is another one in a place, or on the matter now in it, while this lasts. Its beginning and its end are both a touch. */
    Deed hold(Rule rule);

    /** The caller has changed blocks in this box by himself: what is in it and beside it is judged again, in his name. */
    void touched(Place from, Place to, Cause by);

    /** What is there, after the last finished step. Never waits, never loads. */
    Reading read(Place at);

    /** This mod's deeds that still go on. After a start its endless gifts sleep until it has asked for them here; its rules hold on. */
    List<Deed> deeds(String mod);

    /** Told after it is done, once for each block or body: "broken", "laid", "turned", "struck", "done". */
    Handle hear(String what, Consumer<News> ear);

    /** Asked before it is done, only about the words named here. */
    Handle guard(Guard guard, String... what);

    /** Why the last changes here were made: cause, what bore on it and what it could bear. Kept for some minutes. */
    List<News> why(Place at);
}
