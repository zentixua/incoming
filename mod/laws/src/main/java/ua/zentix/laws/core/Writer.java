package ua.zentix.laws.core;

import java.util.*;
import java.util.function.BooleanSupplier;

/** The one writer: does what is due to the blocks of chunks in memory, in the order of the event, and tells how it went. What the game or a guard has kept meanwhile is a change of theirs, no fault. */
public final class Writer {
    /** The game's side of it. A value is a block with all it holds. */
    public interface Game {
        boolean loaded(long chunk);
        /** Whether a guard keeps that block now, for one of these deeds. */
        boolean keeps(long deed, long at);
        /** What stands there. */
        Held at(long at);
        void set(long at, Held value);
        void item(long at, Held value);
    }

    private Writer() {}

    /** @param time asked before each: false, and the rest waits for the next time
     *  @return what was done, to be told */
    public static List<Line.Wrote> write(Journal j, Game g, BooleanSupplier time) {
        Engine e = j.engine;
        Set<Long> held = new HashSet<>();
        List<Line.Wrote> done = new ArrayList<>();
        for (Write w : e.due()) {
            if (!time.getAsBoolean()) break;
            boolean lays = w.what() == Write.What.LAY || w.what() == Write.What.DROP;
            // a piece is laid down only after it was taken, and what comes later to that block only after that
            if (!g.loaded(At.chunk(w.at())) || held.contains(w.at()) || lays && e.has(w) == Due.Has.WAITS) { held.add(w.at()); continue; }
            Held value = lays ? e.has(w) == Due.Has.HAND ? e.hand(w.piece()) : Held.NOTHING : g.at(w.at());
            Write.How how = lays && e.has(w) == Due.Has.LOST ? Write.How.EMPTY : w.what() == Write.What.DROP ? Write.How.DONE : e.gameChanged(w) ? Write.How.GONE : g.keeps(w.deed(), w.at()) ? Write.How.KEPT : Write.How.DONE;
            if (how == Write.How.DONE && !lays && value.code() != w.code() || how == Write.How.DONE && w.what() == Write.What.LAY && g.at(w.at()).code() != 0) throw new IllegalStateException("not what stood there: " + w + ", " + value);
            Line.Wrote l = new Line.Wrote(w.key(), how, value);
            j.hear(l);
            done.add(l);
            if (how == Write.How.DONE && w.what() != Write.What.DROP) g.set(w.at(), lays ? value : Held.NOTHING);
            else if (lays && how != Write.How.EMPTY) g.item(w.at(), value);
        }
        return done;
    }
}
