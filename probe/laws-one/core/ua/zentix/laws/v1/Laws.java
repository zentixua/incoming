package ua.zentix.laws.v1;

import java.util.List;
import java.util.function.Consumer;

/**
 * One world's matter. A mod says what it puts there, or what is different there; the engine works out the rest, later than the call: never in it, and not before the next tick.
 * Units: m (a block is one), s (of the world's ticks, 20 to one, never of its day), kg, J, N·s, Pa, K. A place in another world throws, and so does a word nobody knows in what is given, held, spared, heard or guarded; a mod's own word or substance has its name before it, {@code mod:word}. Any thread may call; what is heard and guarded comes on the thread that owns the place. Ears and guards live until the world closes.
 */
public interface Laws {
    /** Amounts put into the world. They add up; the order of calls means nothing. Land not in memory is owed what is given to it. */
    Deed give(Gift gift);

    /** A number is another one in a place, or on the matter now in it, while this lasts. Its beginning, its end and a change of it are a touch. It holds for land not in memory too, but there the touch is not owed: it is judged once, when the land comes back, as the rule is then. */
    Deed hold(Rule rule);

    /** The caller has changed blocks in this box, both named ones included, by himself: what is in it and beside it is judged again, in his name. To be said in the tick of the change: later it counts as found. */
    void touched(Place from, Place to, Cause by);

    /** What is there, after the last finished step. Never waits, never loads. */
    Reading read(Place at);

    /** This mod's deeds that still go on. After a start its endless gifts sleep until they are said again by {@link Deed#change}; its rules hold on. Listed too, asleep: what this version cannot run. */
    List<Deed> deeds(String mod);

    /** Told after it is done, once for each block or body, and "done" once for each deed, when nothing more is given: "broken", "laid", "turned", "struck", "done". */
    Handle hear(String what, Consumer<News> ear);

    /** Asked before it is done, only about the words named here. */
    Handle guard(Guard guard, String... what);

    /** Why the last changes here were made: cause, what bore on it and what it could bear. Kept for some minutes. */
    List<News> why(Place at);
}
