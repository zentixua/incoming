package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/** All that the engine hears of the world, each with its place in one order. What is heard is what is logged, and to play the log again is to hear it again: there is no other way in. */
public sealed interface Line {
    /** Something given, to come so many ticks from now. */
    record Give(long in, Laws.Mail mail) implements Line {}
    /** The game or a player changed a block, in a chunk last saved at that time. */
    record Set(long at, int was, Held now, long saved) implements Line {}
    /** A chunk came into memory or left it. */
    /** @param saved the time of its save that is on the disk as it comes, so that a save made without us is known for one; 0: there is none, or nobody says */
    record Present(long chunk, boolean is, long saved) implements Line {
        public Present(long chunk, boolean is) { this(chunk, is, 0); }
    }
    /**
     * A chunk as it stands at this moment; {@code blocks} null: the game never made it.
     *
     * @param saved the time of its last save
     * @param whole all of it in the game's saved form, where it is newer in memory than that save, made by whoever first asks (the log's thread, as a rule); null: the copy on the disk is as new
     */
    record Land(long chunk, long saved, Whole whole, Ground blocks) implements Line {}
    /** Gives the same bytes each time; any thread. Two with the same bytes say the same. */
    interface Whole { byte[] bytes(); }
    /** A guard's answer. */
    record Answer(long deed, long at, boolean lays, boolean keeps) implements Line {}
    /** The tick is over: all that comes from now on is of the next. */
    record Tick() implements Line {}
    /** Nothing was under way or unwritten, and the land was let go: it is the game's alone again, and comes anew when it is needed. */
    record LetGo() implements Line {}
    /**
     * The game has another state of that chunk than it ever had with us: it counts as it is found. What was taken out of it and is not laid down yet may stand there again, so it is nowhere else; what was still to be done to
     * it is not done. What is another block there than we know is told beside this ({@link Set}).
     *
     * @param saved  the time of the save it was found in
     * @param opened the last tick before the world was opened this time: what was on its way until then is not done to land nobody here had seen yet
     */
    record Found(long chunk, long saved, long opened) implements Line {}
    /** Between one thing under way and the next nobody tells of saves: what was known of them for land we never touched is of no use any more. */
    record Rests() implements Line {}
    /** What was said ahead for that deed and has not come yet does not come: nothing of it has happened. Said again with the same deed, it has moved. */
    record Off(long deed) implements Line {}
    /** What that deed takes away lets nothing come down, from now on. Said before anything of it is given. */
    record Holds(long deed) implements Line {}
    /** That holds from this tick on in the name of its deed, in place of what held in that name before; what it means the laws say. Null: nothing does any more. */
    record Rule(long deed, Laws.Mail what) implements Line {}
    /** A write of ours was done, or could not be. {@code value}: what was taken or laid, with its contents. */
    record Wrote(Write.Key key, Write.How how, Held value) implements Line {}
    /**
     * So many writes of ours to one chunk were done as they were meant, all at once and none of a block that holds anything; in the order in which they were due. The same as each of them for itself.
     *
     * @param of    of which only the names are written down: one that is read again knows no more
     * @param value with which block each was done
     */
    record Wrotes(long chunk, Write[] of, Held[] value) implements Line {
        void write(DataOutput o) throws IOException {
            o.writeLong(chunk);
            o.writeInt(of.length);
            if (of.length == 0) return;
            long first = of[0].tick();
            o.writeLong(first);
            // a city writes millions: what is the same for most is not written
            for (int i = 0; i < of.length; i++) {
                Write k = of[i];
                int late = (int) (k.tick() - first);
                boolean own = k.piece().at() == k.at() && k.piece().tick() == k.tick();
                o.writeByte(k.what().ordinal() | (own ? 8 : 0) | (late == 0 ? 0 : 16));
                if (late != 0) o.writeInt(late);
                o.writeInt(At.in(k.at()));
                o.writeInt(value[i].code());
                if (!own) k.piece().write(o);
            }
        }
        static Wrotes read(DataInput i) throws IOException {
            long chunk = i.readLong();
            Write[] of = new Write[i.readInt()];
            Held[] value = new Held[of.length];
            long first = of.length == 0 ? 0 : i.readLong();
            for (int k = 0; k < of.length; k++) {
                int b = i.readByte();
                long tick = first + ((b & 16) == 0 ? 0 : i.readInt()), at = At.out(chunk, i.readInt());
                int code = i.readInt();
                of[k] = new Write(tick, at, Write.What.values()[b & 7], (b & 8) != 0 ? new Write.Piece(at, tick) : Write.Piece.read(i), 0, code, 0);
                value[k] = new Held(code, null);
            }
            return new Wrotes(chunk, of, value);
        }
    }
    /**
     * The game is about to save this chunk under this time, or the save that is there is of this time.
     *
     * @param things what lies about in it, which the game saves apart; else its blocks
     */
    record Saving(long chunk, long time, boolean things) implements Line {}

    default void write(Laws laws, DataOutput o) throws IOException {
        switch (this) {
            case Give(long in, Laws.Mail m) -> { o.writeByte(0); o.writeLong(in); m.write(o); }
            case Set(long at, int was, Held now, long saved) -> { o.writeByte(1); o.writeLong(at); o.writeInt(was); now.write(o); o.writeLong(saved); }
            case Present(long c, boolean is, long t) -> { o.writeByte(2); o.writeLong(c); o.writeBoolean(is); o.writeLong(t); }
            case Land(long c, long saved, Whole of, Ground b) -> { byte[] w = of == null ? null : of.bytes(); o.writeByte(3); o.writeLong(c); o.writeLong(saved); o.writeInt(w == null ? -1 : w.length); if (w != null) o.write(w); o.writeBoolean(b != null); if (b != null) Ground.write(o, b); }
            case Answer(long d, long at, boolean l, boolean k) -> { o.writeByte(4); o.writeLong(d); o.writeLong(at); o.writeBoolean(l); o.writeBoolean(k); }
            case Tick() -> o.writeByte(5);
            case LetGo() -> o.writeByte(8);
            case Found(long c, long t, long p) -> { o.writeByte(10); o.writeLong(c); o.writeLong(t); o.writeLong(p); }
            case Rests() -> o.writeByte(11);
            case Wrote(Write.Key k, Write.How how, Held v) -> { o.writeByte(6); k.write(o); o.writeByte(how.ordinal()); v.write(o); }
            case Saving(long c, long t, boolean l) -> { o.writeByte(7); o.writeLong(c); o.writeLong(t); o.writeBoolean(l); }
            case Wrotes w -> { o.writeByte(14); w.write(o); }
            case Off(long d) -> { o.writeByte(9); o.writeLong(d); }
            case Rule(long d, Laws.Mail m) -> { o.writeByte(13); o.writeLong(d); o.writeBoolean(m != null); if (m != null) m.write(o); }
            case Holds(long d) -> { o.writeByte(12); o.writeLong(d); }
        }
    }

    static Line read(Laws laws, DataInput i) throws IOException {
        return switch (i.readByte()) {
            case 0 -> new Give(i.readLong(), laws.mail(i));
            case 1 -> new Set(i.readLong(), i.readInt(), Held.read(i), i.readLong());
            case 2 -> new Present(i.readLong(), i.readBoolean(), i.readLong());
            case 3 -> { long c = i.readLong(), t = i.readLong(); int n = i.readInt(); byte[] w = n < 0 ? null : new byte[n]; if (n > 0) i.readFully(w); yield new Land(c, t, w == null ? null : () -> w, i.readBoolean() ? Ground.read(i) : null); }
            case 4 -> new Answer(i.readLong(), i.readLong(), i.readBoolean(), i.readBoolean());
            case 5 -> new Tick();
            case 6 -> new Wrote(Write.Key.read(i), Write.How.values()[i.readByte()], Held.read(i));
            case 7 -> new Saving(i.readLong(), i.readLong(), i.readBoolean());
            case 8 -> new LetGo();
            case 9 -> new Off(i.readLong());
            case 10 -> new Found(i.readLong(), i.readLong(), i.readLong());
            case 11 -> new Rests();
            case 14 -> Wrotes.read(i);
            case 12 -> new Holds(i.readLong());
            case 13 -> new Rule(i.readLong(), i.readBoolean() ? laws.mail(i) : null);
            default -> throw new IOException("a line of a later version");
        };
    }
}
