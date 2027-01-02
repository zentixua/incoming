package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Room for what one question of a {@link Frame} works with and leaves behind, as large as the building: a tower that falls asks some of them in every step, and arrays of a megabyte at such a rate make the
 * collector stop the game. Every thread has its own and works at one fall at a time; it goes when it lay idle and memory is short. Who asks for a place names it, and two that are in use together have different ones.
 */
final class Scratch {
    private static final ThreadLocal<SoftReference<Scratch>> OWN = new ThreadLocal<>();
    /** Sections kept at most, 16 KB each: a look at a whole street reads a few hundred. */
    private static final int KEPT = 512;

    private final int[][] ints = new int[7][];
    private final boolean[][] marks = new boolean[6][];
    private double[] sums = new double[0];
    private long[] bits = new long[0];
    private byte[] kinds = new byte[0];
    /** Empty for whoever takes them, who leaves them as they are. */
    private final IntArrayList[] lists = {new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList()};
    private final LongArrayList places = new LongArrayList();
    private final List<Stuff[]> sections = new ArrayList<>();
    /** For {@link Notes}, all empty. */
    final List<Notes.Page> pages = new ArrayList<>();

    static Scratch own() {
        SoftReference<Scratch> last = OWN.get();
        Scratch own = last == null ? null : last.get();
        if (own == null) OWN.set(new SoftReference<>(own = new Scratch()));
        return own;
    }

    /** Half more than asked: many falls of a town are each a little larger than the last, and made to measure nearly every one had new arrays, of 3 MB some, each of which begins a whole cycle of the collector. */
    static int room(int size) { return size + (size >> 1); }

    /** So many that are 0; the array may be longer, and what lies past them is anything. The same goes for all below. */
    int[] ints(int place, int size) {
        int[] room = ints[place];
        if (room == null || room.length < size) return ints[place] = new int[room(size)];
        Arrays.fill(room, 0, size, 0);
        return room;
    }

    /** At least so many, whatever was left there. */
    int[] used(int place, int size) {
        int[] room = ints[place];
        return room == null || room.length < size ? ints[place] = new int[room(size)] : room;
    }

    /** What is in the place already goes on in the longer one. */
    int[] longer(int place, int size) {
        return ints[place].length < size ? ints[place] = Arrays.copyOf(ints[place], room(size)) : ints[place];
    }

    byte[] kinds(int size) {
        return kinds.length < size ? kinds = Arrays.copyOf(kinds, room(size)) : kinds;
    }

    long[] bits(int size) {
        if (bits.length < size) return bits = new long[room(size)];
        Arrays.fill(bits, 0, size, 0);
        return bits;
    }

    IntArrayList list(int place) {
        lists[place].clear();
        return lists[place];
    }

    LongArrayList places() {
        places.clear();
        return places;
    }

    boolean[] marks(int place, int size) {
        boolean[] room = marks[place];
        if (room == null || room.length < size) return marks[place] = new boolean[room(size)];
        Arrays.fill(room, 0, size, false);
        return room;
    }

    double[] sums(int size) {
        if (sums.length < size) return sums = new double[room(size)];
        Arrays.fill(sums, 0, size, 0);
        return sums;
    }

    /** For {@link Shot}: cells of a section, none known. */
    Stuff[] section() {
        return sections.isEmpty() ? new Stuff[4096] : sections.remove(sections.size() - 1);
    }

    /** Nobody asks for these any more. */
    void back(Iterable<Stuff[]> done) {
        for (Stuff[] s : done) {
            if (sections.size() >= KEPT) return;
            Arrays.fill(s, null);
            sections.add(s);
        }
    }
}
