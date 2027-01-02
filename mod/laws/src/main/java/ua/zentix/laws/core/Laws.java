package ua.zentix.laws.core;

import java.io.*;

/** What the account asks of the laws. They are asked by any thread, keep nothing, and answer by what the step shows them alone. */
public interface Laws {
    /** All that comes to some chunks in one tick, answered at once. */
    void step(Step s);

    /** Nothing goes on and the land was let go: what they remembered of it to save time may go too. */
    default void rests() {}

    /** Something may still come of it that no answer has said yet. */
    default boolean open(Mail m) { return true; }

    /** Milligrams of a block. */
    long mg(int code);
    /** Nothing stands there. */
    boolean bare(int code);
    /** How far that block can do anything if it is reached, blocks; 0: it does nothing of itself. */
    double store(int code);

    /** How far, over open ground, anything can come that this may set off by itself, blocks. */
    double range(Mail m);
    /** By how many blocks its quickest effect can be ahead of {@link Wait#SPEED}. */
    double head(Mail m);

    /** Somebody outside has said it, and it can be called off until it comes. */
    default boolean said(Mail m) { return false; }

    /** So many blocks round it are asked about, and it is worth working before its time; below nought: it is not. */
    default int ahead(Mail m) { return -1; }

    /** It only looks whether anything has been done to what is awake: for that alone nobody is kept busy, and at rest it waits. */
    default boolean looks(Mail m) { return false; }
    /** It is over once nothing has been under way for a while ({@link Line.Sleeps}). */
    default boolean sleeps(Kept k) { return false; }

    /** What of the pieces' amounts is in this mail, and how many milligrams of a block that stands are not there any more: what the books are held against. */
    long has(Mail m, int kind);
    long lacks(Kept k);
    long has(Loose l, int kind);
    /** The piece flown outside that this mail says has landed, or null. */
    default Write.Piece lands(Mail m) { return null; }

    Mail mail(DataInput i) throws IOException;
    Kept kept(DataInput i) throws IOException;

    /** A guard is asked whether it keeps this block from that deed; {@code lays}: whether it keeps the deed from laying something there, which is another question. */
    record Ask(long deed, long at, boolean lays) {}

    /** Something on its way to one or more chunks, with the tick at which it comes. Never changes. Two that say the same are the same. */
    interface Mail { long[] chunks(); long deed(); void write(DataOutput o) throws IOException; }

    /** Something the laws keep about a place from one step to the next: a building that is awake, a fire. Never changes. */
    interface Kept {
        interface Goes { void goes(long deed, long at, long tick); }
        /** What it knows to go, each with whose doing it is. */
        default void goes(Goes to) {}
        /** The last tick at which a step may still ask for it. */
        long until();
        long[] chunks(); long deed(); void write(DataOutput o) throws IOException; }
}
