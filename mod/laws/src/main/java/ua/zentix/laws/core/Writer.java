package ua.zentix.laws.core;

import java.util.*;
import java.util.function.BooleanSupplier;

/** The one writer: does what is due to the blocks of chunks in memory, in the order of the event, and tells how it went. What the game or a guard has kept meanwhile is a change of theirs, no fault. */
public final class Writer {
    /** The game's side of it. A value is a block with all it holds. */
    public interface Game {
        boolean loaded(long chunk);
        /** What comes next, in order, all of it to land that is there, and of each so many at most as one question has room for: to ask the guards about many at once. */
        default void next(List<Write> due) {}
        /** Whether a guard keeps that block now from the deed, or keeps it from laying something there. */
        boolean keeps(long deed, long at, boolean lays);
        /** The time of the chunk's last save. */
        long saved(long chunk);
        /** Whether that may be done now. What is to fly leaves its place only when whoever flies it shows it: else there is a hole for some ticks, and no piece. */
        default boolean ready(Write w) { return true; }
        /** What stands there. */
        Held at(long at);
        void set(long at, Held value);
        void item(long at, Held value);
        /** It broke to bits there: what a block leaves then, and all that was in it. */
        void bits(long at, Held value);
        /** That is done now, as it was meant; {@code value}: the block it was done with. Nothing may be written from here. */
        default void did(Write w, Held value) {}
    }

    /** As many as one question to the guards has room for ({@code Claims}). */
    private static final int PORTION = 1024;

    private Writer() {}

    /** @param time asked before each: false, and the rest waits for the next time
     *  @return what was done, to be told */
    public static List<Line.Wrote> write(Journal j, Game g, BooleanSupplier time) {
        Engine e = j.engine;
        Set<Long> held = new HashSet<>();
        List<Line.Wrote> done = new ArrayList<>();
        // debts of land that is not there may be many and wait for days
        Set<Long> here = new HashSet<>();
        for (long c : e.owed()) if (g.loaded(c)) here.add(c);
        Due.Portion due = null;
        while (!here.isEmpty() && !(due = e.due(here, due, PORTION)).of().isEmpty()) {
            g.next(due.of());
            for (Write w : due.of()) {
                if (!time.getAsBoolean()) return done;
                boolean lays = w.what() == Write.What.LAY || w.what() == Write.What.DROP || w.what() == Write.What.BITS, block = w.what() != Write.What.DROP && w.what() != Write.What.BITS;
                // a piece is laid down only after it was taken, and what comes later to that block only after that
                if (held.contains(w.at()) || lays && e.has(w) == Due.Has.WAITS || !g.ready(w)) { held.add(w.at()); continue; }
                Held value = lays ? e.has(w) == Due.Has.HAND ? e.hand(w.piece()) : Held.NOTHING : g.at(w.at());
                // it lies as its fall has left it
                if (w.what() == Write.What.LAY && value.code() != 0 && value.code() != w.code()) value = new Held(w.code(), value.holds());
                Write.How how = lays && e.has(w) == Due.Has.LOST ? Write.How.EMPTY : !block ? Write.How.DONE : e.gameChanged(w) ? Write.How.GONE : e.foundSince(w) || g.keeps(w.deed(), w.at(), lays) ? Write.How.KEPT : Write.How.DONE;
                // something else stands there and nobody said so: land the game has made since, or a mod that writes past the game. It is a change of the game's like any other, and told now
                if (how == Write.How.DONE && block) {
                    Held there = lays ? g.at(w.at()) : value;
                    int meant = lays ? 0 : w.code();
                    if (there.code() != meant) { j.hear(new Line.Set(w.at(), meant, there, g.saved(At.chunk(w.at())))); how = Write.How.GONE; }
                }
                Line.Wrote l = new Line.Wrote(w.key(), how, value);
                j.hear(l);
                done.add(l);
                if (how == Write.How.DONE && block) g.set(w.at(), lays ? value : Held.NOTHING);
                else if (how == Write.How.DONE && w.what() == Write.What.BITS) g.bits(w.at(), value);
                else if (lays && how != Write.How.EMPTY) g.item(w.at(), value);
                if (how == Write.How.DONE) g.did(w, value);
            }
        }
        return done;
    }
}
